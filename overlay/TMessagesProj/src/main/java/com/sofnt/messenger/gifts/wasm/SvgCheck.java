package com.sofnt.messenger.gifts.wasm;

import java.io.ByteArrayInputStream;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javax.xml.parsers.SAXParser;
import javax.xml.parsers.SAXParserFactory;

import org.xml.sax.Attributes;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;
import org.xml.sax.helpers.DefaultHandler;

/**
 * Refuses SVG that could reach outside itself or make the renderer work for ever: a native resvg call
 * cannot be interrupted safely, so the picture must be cheap before it is handed over.
 * <p>
 * Two layers. (1) Text rules: no outside references, DOCTYPE, ENTITY, image, script. (2) The file is parsed and
 * counted: sizes, nesting, filters, and a budget for how many times references (use, url(#...), href) make
 * the renderer draw things again. A chain of ten patterns or masks that each use the previous one twice is 1 KB of
 * text and hours of drawing, so counting elements alone is not enough: the cost of a reference is the cost of
 * what it points to, multiplied.
 * <p>
 * The unit of the budget is about half a millisecond of drawing at 512 x 512 on a desktop (measured on resvg 0.45.1),
 * so MAX_COST is roughly "at most two seconds". Filters are priced by their region: the same blur over
 * a region three times as wide costs nine times as much.
 * <p>
 * Not covered (the honest rest): a very fine dash, CSS filter functions. A second layer of protection is the
 * separate process that draws the picture (SofntSvgService); this check only keeps it from being worth attacking.
 */
public final class SvgCheck {
    private SvgCheck() {}

    public static final int MAX_BYTES = 128 * 1024;
    public static final int MAX_ELEMENTS = 4000;
    public static final int MAX_DEPTH = 32;
    public static final int MAX_USE = 256;
    public static final int MAX_IDS = 512;
    public static final int MAX_FILTER_PRIMITIVES = 16;
    public static final int MAX_OCTAVES = 8;
    /** About half milliseconds of drawing at 512 x 512 on a desktop (so about 2 s); the project's own pictures stay far below. */
    public static final long MAX_COST = 4_000;
    public static final double MAX_MORPHOLOGY_RADIUS = 4;
    public static final int MAX_CONVOLVE_ORDER = 5;
    /** A filter region this many times the default one (120% x 120% of the element) is refused. */
    public static final double MAX_REGION_RATIO = 16;

    private static final int MAX_REF_DEPTH = 200;
    private static final long CAP = 1L << 40; // arithmetic stops here: no overflow, nothing to wait for

    private static final Pattern FORBIDDEN = Pattern.compile(
            "<!doctype|<!entity|<\\?xml-stylesheet|@import|<\\s*([a-z0-9_.-]+:)?(image|feimage|script|foreignobject)\\b");
    // every href and url() must point inside the same file; possessive, so that "href = '#a'" is not rejected by backtracking
    private static final Pattern OUTSIDE = Pattern.compile("href\\s*+=\\s*+(?![\"']#)|url\\s*+\\(\\s*+(?![\"']?#)");
    private static final Pattern URL_REF = Pattern.compile("url\\(\\s*['\"]?#([^)'\"\\s]+)");

    /** Things that are drawn only when something points at them. Their children cost nothing by themselves. */
    private static final Set<String> NOT_DRAWN = new HashSet<>(Arrays.asList(
            "defs", "clipPath", "mask", "pattern", "symbol", "marker", "filter", "linearGradient", "radialGradient",
            "style", "metadata", "title", "desc"));

    public static boolean ok(byte[] data) {
        return check(data) == null;
    }

    /** What the picture would cost (see MAX_COST); -1 when it is refused for any other reason. For tuning and tests. */
    public static long price(byte[] data) {
        long[] out = {-1};
        return check(data, out) == null || out[0] > MAX_COST ? out[0] : -1;
    }

    /** null when the picture is fine, otherwise a short reason. */
    public static String check(byte[] data) {
        return check(data, null);
    }

    private static String check(byte[] data, long[] price) {
        if (data == null || data.length == 0 || data.length > MAX_BYTES) return "size";
        for (byte b : data) {
            if (b == 0) return "binary"; // UTF-16 and other encodings would hide words from this check
        }
        String s = new String(data, StandardCharsets.UTF_8).toLowerCase(java.util.Locale.ROOT);
        if (s.startsWith("\uFEFF")) s = s.substring(1);
        if (!s.trim().startsWith("<") || s.contains("\\")) return "not_xml"; // backslash: CSS escapes
        int enc = s.indexOf("encoding=");
        if (enc >= 0 && !s.startsWith("utf-8", enc + 10)) return "encoding";
        if (!s.contains("<svg")) return "no_svg";
        if (FORBIDDEN.matcher(s).find()) return "forbidden";
        if (OUTSIDE.matcher(s).find()) return "outside_reference";
        return structure(data, price);
    }

    // ---- layer 2: parse, count, price ----

    private static final class Reject extends SAXException {
        Reject(String reason) {
            super(reason);
        }
    }

    private static final class Node {
        final String name;
        final List<String> refs = new ArrayList<>();
        final List<Node> kids = new ArrayList<>();
        int octaves = 1;
        int primitives;
        Map<String, String> attrs; // only for filter: its region

        Node(String name) {
            this.name = name;
        }
    }

    private static final class Builder extends DefaultHandler {
        Node root;
        int elements;
        int uses;
        final ArrayDeque<Node> stack = new ArrayDeque<>();
        final Map<String, List<Node>> ids = new HashMap<>(); // same id twice happens in real files: the dearer one counts
        int idCount;
        final List<String> styleRefs = new ArrayList<>();
        double rootW = 100, rootH = 100; // what a filter in user units is measured against
        private StringBuilder style;

        @Override
        public InputSource resolveEntity(String publicId, String systemId) {
            return new InputSource(new StringReader("")); // nothing outside is ever opened
        }

        @Override
        public void startElement(String uri, String local, String qName, Attributes atts) throws SAXException {
            String name = local != null && !local.isEmpty() ? local : qName.substring(qName.indexOf(':') + 1);
            if (++elements > MAX_ELEMENTS) throw new Reject("too_many_elements");
            if (stack.size() >= MAX_DEPTH) throw new Reject("too_deep");
            Node n = new Node(name);
            String id = null;
            for (int i = 0; i < atts.getLength(); i++) {
                String an = atts.getLocalName(i);
                if (an == null || an.isEmpty()) an = atts.getQName(i).substring(atts.getQName(i).indexOf(':') + 1);
                String v = atts.getValue(i);
                boolean plain = atts.getURI(i) == null || atts.getURI(i).isEmpty();
                if (plain && an.equals("id")) {
                    id = v;
                } else if (an.equals("href") && v.trim().startsWith("#")) {
                    n.refs.add(v.trim().substring(1));
                } else if (plain && an.equals("numOctaves")) {
                    n.octaves = octaves(v);
                }
                if (plain && name.equals("filter")) {
                    if (n.attrs == null) n.attrs = new HashMap<>();
                    n.attrs.put(an, v);
                }
                if (plain && name.equals("feMorphology") && an.equals("radius") && biggest(v) > MAX_MORPHOLOGY_RADIUS) {
                    throw new Reject("morphology_radius"); // work grows with the square of it: 400 is minutes
                }
                if (plain && name.equals("feConvolveMatrix") && an.equals("order") && biggest(v) > MAX_CONVOLVE_ORDER) {
                    throw new Reject("convolve_order");
                }
                Matcher m = URL_REF.matcher(v);
                while (m.find()) n.refs.add(m.group(1));
            }
            if (name.equals("use") && ++uses > MAX_USE) throw new Reject("too_many_use");
            if (name.equals("feTurbulence") && n.octaves > MAX_OCTAVES) throw new Reject("too_many_octaves");
            Node parent = stack.peek();
            if (parent != null) {
                if (parent.name.equals("filter") && name.startsWith("fe") && ++parent.primitives > MAX_FILTER_PRIMITIVES) {
                    throw new Reject("too_many_filter_primitives");
                }
                parent.kids.add(n);
            } else if (root == null) {
                root = n;
                size(atts);
            } else {
                throw new Reject("two_roots");
            }
            if (id != null) {
                if (++idCount > MAX_IDS) throw new Reject("too_many_ids");
                List<Node> same = ids.get(id);
                if (same == null) ids.put(id, same = new ArrayList<>(1));
                same.add(n); // which one a reader takes differs, so a reference is paid at the dearer one
            }
            if (name.equals("style")) style = new StringBuilder();
            stack.push(n);
        }

        private void size(Attributes atts) {
            String vb = atts.getValue("viewBox");
            if (vb != null) {
                String[] t = vb.trim().split("[\\s,]+");
                if (t.length == 4 && number(t[2], 0) > 0 && number(t[3], 0) > 0) {
                    rootW = number(t[2], 0);
                    rootH = number(t[3], 0);
                    return;
                }
            }
            rootW = number(atts.getValue("width"), 100) > 0 ? number(atts.getValue("width"), 100) : 100;
            rootH = number(atts.getValue("height"), 100) > 0 ? number(atts.getValue("height"), 100) : 100;
        }

        @Override
        public void characters(char[] ch, int start, int length) {
            if (style != null && style.length() < 64 * 1024) style.append(ch, start, length);
        }

        @Override
        public void endElement(String uri, String local, String qName) {
            Node n = stack.pop();
            if (n.name.equals("style") && style != null) {
                Matcher m = URL_REF.matcher(style);
                while (m.find()) styleRefs.add(m.group(1));
                style = null;
            }
        }
    }

    private static final Pattern NUMBER = Pattern.compile("^\\s*([-+]?(?:\\d+\\.?\\d*|\\.\\d+)(?:[eE][-+]?\\d+)?)");

    /** The number at the start of v ("12px" -> 12); def when there is none. */
    private static double number(String v, double def) {
        if (v == null) return def;
        Matcher m = NUMBER.matcher(v);
        if (!m.find()) return def;
        try {
            double d = Double.parseDouble(m.group(1));
            return Double.isNaN(d) || Double.isInfinite(d) ? def : d;
        } catch (NumberFormatException e) {
            return def;
        }
    }

    /** A length: a plain number, or a percentage of ref; for the bounding-box units ref is 1 and 120% is 1.2. */
    private static double length(String v, double ref, double def) {
        if (v == null) return def;
        double d = number(v, Double.NaN);
        if (Double.isNaN(d)) return def;
        return v.trim().endsWith("%") ? d / 100 * ref : d;
    }

    /** The largest number in a list such as "3 40" or "3,40". */
    private static double biggest(String v) {
        double best = 0;
        for (String t : v.trim().split("[\\s,]+")) best = Math.max(best, number(t, 0));
        return best;
    }

    private static int octaves(String v) {
        try {
            double d = Double.parseDouble(v.trim());
            if (d != d) return 1;
            return (int) Math.max(0, Math.min(1_000_000, d));
        } catch (NumberFormatException e) {
            return 1;
        }
    }

    private static String structure(byte[] data, long[] price) {
        Builder b = new Builder();
        try {
            SAXParserFactory f = SAXParserFactory.newInstance();
            f.setNamespaceAware(true);
            // not every parser knows these; the text rules above already refuse DOCTYPE and ENTITY
            trySet(f, "http://xml.org/sax/features/external-general-entities", false);
            trySet(f, "http://xml.org/sax/features/external-parameter-entities", false);
            trySet(f, "http://apache.org/xml/features/nonvalidating/load-external-dtd", false);
            SAXParser p = f.newSAXParser();
            p.parse(new InputSource(new ByteArrayInputStream(data)), b);
            if (b.root == null) return "no_svg";
            Costs c = new Costs(b.ids, b.rootW, b.rootH);
            long total = c.render(b.root, 0);
            for (String r : b.styleRefs) { // a class may be used by any element: charge every element
                total = add(total, mul(c.reference(r, 1), b.elements));
            }
            if (price != null) price[0] = total;
            return total > MAX_COST ? "too_expensive" : null;
        } catch (Reject r) {
            return r.getMessage();
        } catch (Exception | StackOverflowError e) {
            return "xml_invalid";
        }
    }

    private static void trySet(SAXParserFactory f, String feature, boolean value) {
        try {
            f.setFeature(feature, value);
        } catch (Exception ignored) {
        }
    }

    private static long add(long a, long b) {
        return Math.min(CAP, a + b);
    }

    private static long mul(long a, long b) {
        return a == 0 || b == 0 ? 0 : (a > CAP / b ? CAP : Math.min(CAP, a * b));
    }

    /**
     * What one node costs by itself, in about half milliseconds at 512 x 512 on a desktop (measured on resvg 0.45.1):
     * a plain shape 1, a blur 200, a turbulence octave 70, a mask 80, a pattern 40. A reference to a thing costs what
     * the thing costs, so the price of a chain is the product of its fan-outs, not their sum.
     */
    private static long own(Node n) {
        switch (n.name) {
            case "feGaussianBlur":
                return 200;
            case "feMorphology":
                return 320; // radius is capped at 4; measured 155 ms at 512 x 512
            case "feConvolveMatrix":
                return 260; // order is capped at 5; measured 130 ms
            case "feTurbulence":
                return 70L * Math.max(1, n.octaves); // every octave is a pass over the region
            case "mask":
                return 80;
            case "pattern":
                return 40;
            case "marker":
                return 20;
            case "clipPath":
                return 10;
            case "filter":
                return 10;
            case "symbol":
                return 4;
            default:
                return n.name.startsWith("fe") ? 20 : 1;
        }
    }

    /** What it costs to draw a picture: every reference is paid for in full, memoized, so the sum is cheap to find. */
    private static final class Costs {
        private final Map<String, List<Node>> ids;
        private final Map<Node, Long> drawn = new IdentityHashMap<>();
        private final Map<Node, Long> contents = new IdentityHashMap<>();
        private final Set<Node> busy = java.util.Collections.newSetFromMap(new IdentityHashMap<Node, Boolean>());

        private final double rootW, rootH;

        Costs(Map<String, List<Node>> ids, double rootW, double rootH) {
            this.ids = ids;
            this.rootW = rootW;
            this.rootH = rootH;
        }

        /** How many times the default filter region (120% x 120% of the element) this filter works over, at least 1. */
        private double region(Node f) throws Reject {
            Map<String, String> a = f.attrs;
            if (a == null) return 1;
            boolean user = "userSpaceOnUse".equals(a.get("filterUnits"));
            double refW = user ? rootW : 1, refH = user ? rootH : 1;
            double w = length(a.get("width"), refW, 1.2 * refW), h = length(a.get("height"), refH, 1.2 * refH);
            double ratio = Math.max(1, (w * h) / (1.44 * refW * refH));
            if (!(ratio <= MAX_REGION_RATIO)) throw new Reject("filter_region_too_big");
            return ratio;
        }

        private void enter(Node n, int depth) throws Reject {
            if (depth > MAX_REF_DEPTH) throw new Reject("too_deep_references");
            if (!busy.add(n)) throw new Reject("reference_cycle");
        }

        /** n is drawn once: itself, its drawn children, whatever its own attributes point at. */
        long render(Node n, int depth) throws Reject {
            Long m = drawn.get(n);
            if (m != null) return m;
            enter(n, depth);
            long c = own(n);
            for (Node k : n.kids) {
                if (!NOT_DRAWN.contains(k.name)) c = add(c, render(k, depth + 1));
            }
            c = add(c, refs(n, depth));
            busy.remove(n);
            drawn.put(n, c);
            return c;
        }

        /** What a reference to t brings in: for a mask, pattern, filter and the like, everything inside it. */
        long content(Node t, int depth) throws Reject {
            if (!NOT_DRAWN.contains(t.name)) return render(t, depth);
            Long m = contents.get(t);
            if (m != null) return m;
            enter(t, depth);
            long c = own(t);
            long inside = 0;
            for (Node k : t.kids) inside = add(inside, NOT_DRAWN.contains(k.name) ? content(k, depth + 1) : render(k, depth + 1));
            if (t.name.equals("filter")) {
                inside = mul(inside, (long) Math.ceil(region(t))); // the same work over a bigger region costs more
            }
            c = add(add(c, inside), refs(t, depth));
            busy.remove(t);
            contents.put(t, c);
            return c;
        }

        private long refs(Node n, int depth) throws Reject {
            long c = 0;
            for (String r : n.refs) c = add(c, reference(r, depth + 1));
            return c;
        }

        /** What one reference to this id brings in: the cost of what it points at, whichever of the same-named targets is dearest. */
        long reference(String id, int depth) throws Reject {
            List<Node> targets = ids.get(id);
            long best = 0;
            if (targets != null) {
                for (Node t : targets) best = Math.max(best, content(t, depth));
            }
            return best;
        }
    }
}
