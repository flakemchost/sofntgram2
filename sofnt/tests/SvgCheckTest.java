import com.sofnt.messenger.gifts.wasm.SvgCheck;

import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.stream.*;

/** SvgCheck: nothing from outside, and nothing that makes resvg work for ever. Needs only a JDK. */
public class SvgCheckTest {
  static int fails = 0;
  static void check(boolean ok, String m) { if (!ok) { fails++; System.out.println("FAIL " + m); } }

  static final String H = "<svg xmlns=\"http://www.w3.org/2000/svg\" xmlns:xlink=\"http://www.w3.org/1999/xlink\" viewBox=\"0 0 100 100\">";
  static String reason(String svg) { return SvgCheck.check(svg.getBytes(StandardCharsets.UTF_8)); }
  static void accepted(String name, String svg) { String r = reason(svg); check(r == null, name + " should pass, got " + r); }
  static void rejected(String name, String svg, String why) {
    String r = reason(svg);
    check(r != null && (why == null || r.equals(why)), name + " should be rejected" + (why == null ? "" : " as " + why) + ", got " + r);
  }

  // a chain of n levels; every level draws the previous one twice
  static String useBomb(int n) {
    StringBuilder b = new StringBuilder(H + "<defs><rect id=\"l0\" width=\"1\" height=\"1\"/>");
    for (int i = 1; i <= n; i++) b.append("<g id=\"l" + i + "\"><use href=\"#l" + (i - 1) + "\"/><use href=\"#l" + (i - 1) + "\" x=\"1\"/></g>");
    return b.append("</defs><use href=\"#l" + n + "\"/></svg>").toString();
  }
  static String symbolBomb(int n) {
    StringBuilder b = new StringBuilder(H + "<defs><symbol id=\"l0\"><rect width=\"1\" height=\"1\"/></symbol>");
    for (int i = 1; i <= n; i++) b.append("<symbol id=\"l" + i + "\"><use href=\"#l" + (i - 1) + "\"/><use href=\"#l" + (i - 1) + "\"/></symbol>");
    return b.append("</defs><use href=\"#l" + n + "\" width=\"10\" height=\"10\"/></svg>").toString();
  }
  static String patternBomb(int n) {
    StringBuilder b = new StringBuilder(H + "<defs><pattern id=\"p0\" width=\"1\" height=\"1\" patternUnits=\"userSpaceOnUse\"><rect width=\"1\" height=\"1\"/></pattern>");
    for (int i = 1; i <= n; i++) b.append("<pattern id=\"p" + i + "\" width=\"1\" height=\"1\" patternUnits=\"userSpaceOnUse\"><rect width=\"1\" height=\"1\" fill=\"url(#p" + (i - 1) + ")\"/><rect width=\"1\" height=\"1\" fill=\"url(#p" + (i - 1) + ")\"/></pattern>");
    return b.append("</defs><rect width=\"100\" height=\"100\" fill=\"url(#p" + n + ")\"/></svg>").toString();
  }
  static String maskBomb(int n) {
    StringBuilder b = new StringBuilder(H + "<defs><mask id=\"m0\"><rect width=\"100\" height=\"100\" fill=\"#fff\"/></mask>");
    for (int i = 1; i <= n; i++) b.append("<mask id=\"m" + i + "\"><rect width=\"100\" height=\"100\" fill=\"#fff\" mask=\"url(#m" + (i - 1) + ")\"/><rect width=\"100\" height=\"100\" fill=\"#fff\" mask=\"url(#m" + (i - 1) + ")\"/></mask>");
    return b.append("</defs><rect width=\"100\" height=\"100\" mask=\"url(#m" + n + ")\"/></svg>").toString();
  }
  static String turbulence(String octaves) {
    return H + "<filter id=\"f\"><feTurbulence baseFrequency=\"0.01\" numOctaves=\"" + octaves + "\"/></filter><rect width=\"100\" height=\"100\" filter=\"url(#f)\"/></svg>";
  }
  static String blurChain(int n) {
    StringBuilder b = new StringBuilder(H + "<filter id=\"f\">");
    for (int i = 0; i < n; i++) b.append("<feGaussianBlur stdDeviation=\"2\"/>");
    return b.append("</filter><rect width=\"100\" height=\"100\" filter=\"url(#f)\"/></svg>").toString();
  }

  static final String R = "<rect width=\"100\" height=\"100\" filter=\"url(#f)\"/>";
  static String filtered(String filterAttrs, String primitive, int elements) {
    return H + "<filter id=\"f\" " + filterAttrs + ">" + primitive + "</filter>" + R.repeat(elements) + "</svg>";
  }

  public static void main(String[] args) throws Exception {
    // --- everything the project draws itself must pass: the check may not break ordinary pictures
    int corpus = 0;
    for (String root : new String[]{System.getProperty("assets"), System.getProperty("examples")}) {
      if (root == null) continue;
      try (Stream<Path> w = Files.walk(Paths.get(root))) {
        for (Path p : w.filter(f -> f.toString().endsWith(".svg")).collect(Collectors.toList())) {
          corpus++;
          String r = SvgCheck.check(Files.readAllBytes(p));
          check(r == null, "project picture " + p.getFileName() + " should pass, got " + r);
          long price = SvgCheck.price(Files.readAllBytes(p));
          check(price >= 0 && price * 3 <= SvgCheck.MAX_COST, "project picture " + p.getFileName() + " keeps a threefold margin (price " + price + ")");
        }
      }
    }
    check(corpus >= 40, "found the project pictures (" + corpus + ")");

    // --- what was refused before is still refused
    rejected("image", H + "<image href=\"x.png\"/></svg>", "forbidden");
    rejected("prefixed image", H + "<svg:image href=\"x\"/></svg>", "forbidden");
    rejected("feImage", H + "<filter id=\"f\"><feImage href=\"#a\"/></filter></svg>", "forbidden");
    rejected("doctype", "<!DOCTYPE svg [<!ENTITY a \"b\">]>" + H + "</svg>", "forbidden");
    rejected("xml-stylesheet", "<?xml-stylesheet href=\"a.css\"?>" + H + "</svg>", "forbidden");
    rejected("script", H + "<script>1</script></svg>", "forbidden");
    rejected("import", H + "<style>@import 'x.css';</style></svg>", "forbidden");
    rejected("css escape", H + "<style>@\\69mport 'x';</style></svg>", "not_xml");
    rejected("outside href", H + "<use href=\"http://x/y.svg#a\"/></svg>", "outside_reference");
    rejected("file xlink:href", H + "<use xlink:href=\"/data/x.svg\"/></svg>", "outside_reference");
    rejected("upper XLINK:HREF", H + "<use XLINK:HREF=\"file:///x\"/></svg>", "outside_reference");
    rejected("tab before =", H + "<use href\t=\t\"file:///x\"/></svg>", "outside_reference");
    rejected("data uri", H + "<use href=\"data:image/svg+xml;base64,AAAA\"/></svg>", "outside_reference");
    rejected("entity in href", H + "<use href=\"&#x23;a\"/></svg>", "outside_reference");
    rejected("unquoted href", H + "<use href=#a /></svg>", "outside_reference");
    rejected("url outside", H + "<rect style=\"fill:url(http://x)\"/></svg>", "outside_reference");
    rejected("url quoted file", H + "<rect fill=\"url('file:///x')\"/></svg>", "outside_reference");
    rejected("font-face url", H + "<style>@font-face{src:url(x.ttf)}</style></svg>", "outside_reference");
    rejected("empty", "", "size");
    rejected("NUL (utf-16)", "<\0s\0v\0g\0>\0", "binary");
    rejected("wrong encoding", "<?xml version=\"1.0\" encoding=\"utf-16\"?>" + H + "</svg>", "encoding");
    rejected("not an svg", "<html></html>", "no_svg");
    rejected("big", H + " ".repeat(SvgCheck.MAX_BYTES) + "</svg>", "size");

    // --- ordinary spelling that the old check turned away by backtracking
    accepted("spaces around =", H + "<g id=\"a\"><rect width=\"5\" height=\"5\"/></g><use href = \"#a\"/></svg>");
    accepted("newline after =", H + "<g id=\"a\"><rect width=\"5\" height=\"5\"/></g><use href=\n\"#a\"/></svg>");
    accepted("url( #a)", H + "<defs><linearGradient id=\"a\"><stop offset=\"0\" stop-color=\"#fff\"/></linearGradient></defs><rect fill=\"url( #a)\" width=\"5\" height=\"5\"/></svg>");
    accepted("xlink:href #", H + "<g id=\"a\"><rect width=\"5\" height=\"5\"/></g><use xlink:href=\"#a\"/></svg>");
    accepted("local font", H + "<style>@font-face{src:local(Arial)}</style></svg>");
    accepted("declaration + BOM", "\uFEFF<?xml version=\"1.0\" encoding=\"UTF-8\"?>" + H + "<rect width=\"1\" height=\"1\"/></svg>");

    // --- bombs: small text, endless drawing (measured on resvg 0.45.1: use x16 1.5 s/165 MB, symbol x16 5.5 s/305 MB,
    // pattern x20 4 s, x24 63 s, mask x10 over 40 s, numOctaves 1000 18 s, 50 blurs 20 s/473 MB)
    for (String[] c : new String[][]{{"use x16", useBomb(16)}, {"use x40", useBomb(40)}, {"symbol x16", symbolBomb(16)},
        {"pattern x16", patternBomb(16)}, {"pattern x40", patternBomb(40)}, {"mask x10", maskBomb(10)}, {"mask x40", maskBomb(40)}}) {
      long t = System.nanoTime();
      rejected(c[0], c[1], "too_expensive");
      check((System.nanoTime() - t) / 1_000_000 < 500, c[0] + " is priced without drawing it (" + (System.nanoTime() - t) / 1_000_000 + " ms)");
    }
    rejected("1000 octaves", turbulence("1000"), "too_many_octaves");
    rejected("9 octaves", turbulence("9"), "too_many_octaves");
    rejected("50 blurs", blurChain(50), "too_many_filter_primitives");
    rejected("17 primitives", blurChain(17), "too_many_filter_primitives");
    // a class in <style> may be put on any element: the filter it names is paid for by every element
    StringBuilder cls = new StringBuilder(H + "<style>.a{filter:url(#f)}</style><filter id=\"f\"><feTurbulence numOctaves=\"8\"/></filter>");
    for (int i = 0; i < 300; i++) cls.append("<rect class=\"a\" width=\"1\" height=\"1\"/>");
    rejected("style class with a heavy filter", cls.append("</svg>").toString(), "too_expensive");
    rejected("reference cycle", H + "<g id=\"a\"><use href=\"#b\"/></g><g id=\"b\"><use href=\"#a\"/></g><use href=\"#a\"/></svg>", "reference_cycle");
    rejected("self reference", H + "<g id=\"a\"><use href=\"#a\"/></g></svg>", "reference_cycle");
    // the same id twice (the project has such a file): fine when cheap, and it cannot hide the dear one, in either order
    accepted("duplicate id", H + "<g id=\"a\"/><g id=\"a\"/><use href=\"#a\"/></svg>");
    rejected("duplicate id after the bomb", useBomb(16).replace("</svg>", "<g id=\"l16\"/></svg>"), "too_expensive");
    rejected("duplicate id before the bomb", useBomb(16).replace("<defs>", "<g id=\"l16\"/><defs>"), "too_expensive");
    rejected("two roots", H + "</svg><svg/>", "xml_invalid");
    rejected("broken xml", H + "<g></svg>", "xml_invalid");

    // --- what the first version let through (measured on resvg 0.45.1 at 512 x 512, desktop):
    // morphology radius 40 = 7.7 s, 100 = 43 s, 400 over 40 s; turbulence over a 9x region 17 s, over 21x over 40 s;
    // 90 elements with one blur 8.7 s; convolve order 40 = 3.4 s
    rejected("morphology radius 400", filtered("", "<feMorphology operator=\"dilate\" radius=\"400\"/>", 1), "morphology_radius");
    rejected("morphology radius 5", filtered("", "<feMorphology radius=\"5\"/>", 1), "morphology_radius");
    rejected("morphology radius '2 6'", filtered("", "<feMorphology radius=\"2 6\"/>", 1), "morphology_radius");
    accepted("morphology radius 4", filtered("", "<feMorphology radius=\"4\"/>", 1));
    rejected("convolve order 40", filtered("", "<feConvolveMatrix order=\"40\"/>", 1), "convolve_order");
    rejected("convolve order '3 9'", filtered("", "<feConvolveMatrix order=\"3 9\"/>", 1), "convolve_order");
    accepted("convolve order 5", filtered("", "<feConvolveMatrix order=\"5\" kernelMatrix=\"" + "1 ".repeat(25) + "\"/>", 1));
    String turb8 = "<feTurbulence baseFrequency=\"0.01\" numOctaves=\"8\"/>";
    rejected("turbulence over a 9x region", filtered("x=\"-4\" y=\"-4\" width=\"9\" height=\"9\"", turb8, 1), "filter_region_too_big");
    rejected("turbulence over a 21x region", filtered("x=\"-10\" y=\"-10\" width=\"21\" height=\"21\"", turb8, 1), "filter_region_too_big");
    rejected("turbulence over a 3.4x region", filtered("x=\"-1.2\" y=\"-1.2\" width=\"3.4\" height=\"3.4\"", turb8, 1), "too_expensive");
    accepted("turbulence over a 3x region", filtered("x=\"-1\" y=\"-1\" width=\"3\" height=\"3\"", turb8, 1)); // 2.2 s: the dearest thing let in
    rejected("percent region 900%", filtered("x=\"-400%\" y=\"-400%\" width=\"900%\" height=\"900%\"", turb8, 1), "filter_region_too_big");
    accepted("percent region like the project's", filtered("x=\"-20%\" y=\"-60%\" width=\"140%\" height=\"220%\"", "<feGaussianBlur stdDeviation=\"2\"/>", 1));
    accepted("user units region like the project's", filtered("filterUnits=\"userSpaceOnUse\" x=\"-10\" y=\"-10\" width=\"120\" height=\"120\"", "<feGaussianBlur stdDeviation=\"2\"/>", 1));
    rejected("user units region 100000", filtered("filterUnits=\"userSpaceOnUse\" x=\"0\" y=\"0\" width=\"100000\" height=\"100000\"", "<feOffset dx=\"1\"/>", 1), "filter_region_too_big");
    rejected("90 elements with one blur", filtered("", "<feGaussianBlur stdDeviation=\"30\"/>", 90), "too_expensive");
    rejected("20 elements with morphology radius 4", filtered("", "<feMorphology radius=\"4\"/>", 20), "too_expensive");
    rejected("26 elements with convolve order 5", filtered("", "<feConvolveMatrix order=\"5\" kernelMatrix=\"" + "1 ".repeat(25) + "\"/>", 26), "too_expensive");
    accepted("18 elements with one blur", filtered("", "<feGaussianBlur stdDeviation=\"30\"/>", 18)); // 1.5 s
    accepted("12 elements with morphology radius 4", filtered("", "<feMorphology radius=\"4\"/>", 12)); // 2.1 s
    accepted("14 elements with convolve order 5", filtered("", "<feConvolveMatrix order=\"5\" kernelMatrix=\"" + "1 ".repeat(25) + "\"/>", 14)); // 1.8 s
    check(SvgCheck.price(("<svg xmlns=\"http://www.w3.org/2000/svg\"><rect width=\"1\" height=\"1\"/></svg>").getBytes(StandardCharsets.UTF_8)) == 2, "a plain shape costs 1");
    check(SvgCheck.price("<html/>".getBytes(StandardCharsets.UTF_8)) == -1, "no price for what is refused for another reason");

    // --- limits on the shape
    rejected(SvgCheck.MAX_ELEMENTS + " elements", H + "<path d=\"M0 0\"/>".repeat(SvgCheck.MAX_ELEMENTS) + "</svg>", "too_many_elements");
    accepted((SvgCheck.MAX_ELEMENTS - 1) + " elements", H + "<path d=\"M0 0\"/>".repeat(SvgCheck.MAX_ELEMENTS - 2) + "</svg>");
    rejected("deep", H + "<g>".repeat(SvgCheck.MAX_DEPTH + 1) + "</g>".repeat(SvgCheck.MAX_DEPTH + 1) + "</svg>", "too_deep");
    accepted("deep enough", H + "<g>".repeat(SvgCheck.MAX_DEPTH - 2) + "</g>".repeat(SvgCheck.MAX_DEPTH - 2) + "</svg>");
    rejected("many use", H + "<rect id=\"a\" width=\"1\" height=\"1\"/>" + "<use href=\"#a\"/>".repeat(SvgCheck.MAX_USE + 1) + "</svg>", "too_many_use");
    StringBuilder ids = new StringBuilder(H);
    for (int i = 0; i <= SvgCheck.MAX_IDS; i++) ids.append("<g id=\"i" + i + "\"/>");
    rejected("many ids", ids.append("</svg>").toString(), "too_many_ids");

    // --- honest pictures that use the expensive things, within the budget
    accepted("one mask", maskBomb(1));
    accepted("4 octaves", turbulence("4"));
    accepted("8 octaves", turbulence("8"));
    accepted("16 primitives", blurChain(16));
    accepted("one pattern level", patternBomb(1));
    accepted("clip path", H + "<clipPath id=\"c\"><rect width=\"5\" height=\"5\"/></clipPath><g clip-path=\"url(#c)\"><rect width=\"10\" height=\"10\"/></g></svg>");
    accepted("gradient chain", H + "<defs><linearGradient id=\"g0\"><stop offset=\"0\" stop-color=\"#f00\"/></linearGradient><linearGradient id=\"g1\" href=\"#g0\"/></defs><rect fill=\"url(#g1)\" width=\"5\" height=\"5\"/></svg>");
    StringBuilder many = new StringBuilder(H + "<defs><g id=\"s\"><circle r=\"1\"/><circle r=\"2\"/></g></defs>");
    for (int i = 0; i < SvgCheck.MAX_USE; i++) many.append("<use href=\"#s\" x=\"" + i + "\"/>");
    accepted("a full set of stitches", many.append("</svg>").toString());

    System.out.println(fails == 0 ? "svg check OK (" + corpus + " project pictures)" : fails + " FAILED");
    if (fails != 0) System.exit(1);
  }
}
