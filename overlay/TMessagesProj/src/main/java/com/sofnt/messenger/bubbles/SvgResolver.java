package com.sofnt.messenger.bubbles;

import java.util.HashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Подготовка SVG слоя для resvg: подставляет цвет и тона, считает var()/calc()/oklch(from)/hsl(from)/color-mix(),
 * убирает @supports и переносит CSS transform:translateX в атрибут. resvg этих CSS-функций не знает.
 */
public final class SvgResolver {
    private SvgResolver() {}

    /**
     * @param color    цвет пузыря (RGB)
     * @param numVars  числовые переменные (--gl-1, --em-h ...) без «--» не нужны: ключи вида "--gl-1"
     * @param toneVars цветовые переменные (--tone-hi ...)
     */
    public static String resolve(String svg, int color, Map<String, Double> numVars, Map<String, Integer> toneVars) {
        if (numVars == null) numVars = new HashMap<>();
        if (toneVars == null) toneVars = new HashMap<>();
        String hex = ColorMath.hex(color);
        String s = svg.replaceAll("(?s)<metadata\\b.*?</metadata>", "");
        s = stripSupports(s);
        s = replaceVars(s, numVars, toneVars);
        s = replaceRelative(s, "oklch(", color, hex);
        s = replaceRelative(s, "hsl(", color, hex);
        s = replaceMix(s, color);
        s = replaceCalc(s);
        s = s.replace("currentColor", hex);
        s = moveTransforms(s);
        return s;
    }

    static int close(String s, int open) {
        int d = 0;
        for (int i = open; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '(') d++;
            else if (c == ')' && --d == 0) return i;
        }
        throw new IllegalArgumentException("нет закрывающей скобки");
    }

    private static boolean wordStart(String s, int i) {
        return i == 0 || !(Character.isLetterOrDigit(s.charAt(i - 1)) || s.charAt(i - 1) == '-');
    }

    static String stripSupports(String s) {
        int i;
        while ((i = s.indexOf("@supports")) >= 0) {
            int ob = s.indexOf('{', i), d = 0, j = ob;
            for (; j < s.length(); j++) {
                if (s.charAt(j) == '{') d++;
                else if (s.charAt(j) == '}' && --d == 0) break;
            }
            s = s.substring(0, i) + s.substring(ob + 1, j) + s.substring(j + 1);
        }
        return s;
    }

    static String replaceVars(String s, Map<String, Double> nv, Map<String, Integer> tv) {
        int i;
        while ((i = indexOfWord(s, "var(", 0)) >= 0) {
            int o = i + 3, e = close(s, o);
            String inner = s.substring(o + 1, e);
            int comma = topComma(inner);
            String name = (comma < 0 ? inner : inner.substring(0, comma)).trim();
            String fb = comma < 0 ? "" : inner.substring(comma + 1).trim();
            String rep;
            if (nv.containsKey(name)) rep = new CssCalc.Val(nv.get(name), "").format();
            else if (tv.containsKey(name)) rep = ColorMath.hex(tv.get(name));
            else rep = fb;
            s = s.substring(0, i) + rep + s.substring(e + 1);
        }
        return s;
    }

    private static int indexOfWord(String s, String tok, int from) {
        int i = s.indexOf(tok, from);
        while (i >= 0 && !wordStart(s, i)) i = s.indexOf(tok, i + 1);
        return i;
    }

    static int topComma(String s) {
        int d = 0;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '(') d++; else if (c == ')') d--; else if (c == ',' && d == 0) return i;
        }
        return -1;
    }

    static java.util.List<String> topTokens(String s) {
        java.util.ArrayList<String> out = new java.util.ArrayList<>();
        int d = 0, st = -1;
        for (int i = 0; i <= s.length(); i++) {
            char c = i < s.length() ? s.charAt(i) : ' ';
            if (c == '(') d++; else if (c == ')') d--;
            if (Character.isWhitespace(c) && d == 0) {
                if (st >= 0) { out.add(s.substring(st, i)); st = -1; }
            } else if (st < 0) st = i;
        }
        return out;
    }

    private static int colorOf(String tok, int cur) {
        tok = tok.trim();
        return tok.equals("currentColor") ? cur : ColorMath.parse(tok);
    }

    static String replaceRelative(String s, String fn, int cur, String hex) {
        int from = 0, i;
        while ((i = indexOfWord(s, fn, from)) >= 0) {
            int o = i + fn.length() - 1, e = close(s, o);
            String inner = s.substring(o + 1, e).trim();
            if (!inner.startsWith("from")) { from = e + 1; continue; }
            java.util.List<String> t = topTokens(inner.substring(4));
            int base = colorOf(t.get(0), cur);
            Map<String, Double> v = new HashMap<>();
            int out;
            if (fn.equals("oklch(")) {
                double[] c = ColorMath.toOklch(base);
                v.put("l", c[0]); v.put("c", c[1]); v.put("h", c[2]);
                out = ColorMath.fromOklch(CssCalc.eval(t.get(1), v).v, CssCalc.eval(t.get(2), v).v, CssCalc.eval(t.get(3), v).v);
            } else {
                double[] c = ColorMath.toHsl(base);
                v.put("h", c[0]); v.put("s", c[1]); v.put("l", c[2]);
                out = ColorMath.fromHsl(CssCalc.eval(t.get(1), v).v, CssCalc.eval(t.get(2), v).v, CssCalc.eval(t.get(3), v).v);
            }
            String rep = ColorMath.hex(out);
            s = s.substring(0, i) + rep + s.substring(e + 1);
            from = i + rep.length();
        }
        return s;
    }

    static String replaceMix(String s, int cur) {
        int i;
        while ((i = indexOfWord(s, "color-mix(", 0)) >= 0) {
            int o = i + 9, e = close(s, o);
            String inner = s.substring(o + 1, e);
            java.util.ArrayList<String> parts = new java.util.ArrayList<>();
            int st = 0, d = 0;
            for (int k = 0; k < inner.length(); k++) {
                char c = inner.charAt(k);
                if (c == '(') d++; else if (c == ')') d--;
                else if (c == ',' && d == 0) { parts.add(inner.substring(st, k)); st = k + 1; }
            }
            parts.add(inner.substring(st));
            double[] pc = new double[2]; int[] col = new int[2];
            for (int k = 0; k < 2; k++) {
                java.util.List<String> tk = topTokens(parts.get(k + 1).trim());
                col[k] = colorOf(tk.get(0), cur);
                pc[k] = tk.size() > 1 ? Double.parseDouble(tk.get(1).replace("%", "")) / 100 : -1;
            }
            if (pc[0] < 0 && pc[1] < 0) { pc[0] = .5; }
            if (pc[0] < 0) pc[0] = 1 - pc[1];
            String rep = ColorMath.hex(ColorMath.mix(col[0], pc[0], col[1]));
            s = s.substring(0, i) + rep + s.substring(e + 1);
        }
        return s;
    }

    static String replaceCalc(String s) {
        int i;
        while ((i = indexOfWord(s, "calc(", 0)) >= 0) {
            int o = i + 4, e = close(s, o);
            String rep = CssCalc.eval(s.substring(i, e + 1), new HashMap<>()).format();
            s = s.substring(0, i) + rep + s.substring(e + 1);
        }
        return s;
    }

    private static final Pattern STYLE = Pattern.compile("style=\"([^\"]*)\"");
    private static final Pattern TX = Pattern.compile("transform\\s*:\\s*translateX\\(\\s*(-?[0-9.]+)(?:px)?\\s*\\)\\s*;?");

    /** resvg не читает CSS transform в style: переносим translateX в атрибут transform. */
    static String moveTransforms(String s) {
        Matcher m = STYLE.matcher(s);
        StringBuilder out = new StringBuilder();
        int last = 0;
        java.util.ArrayList<int[]> dummy = new java.util.ArrayList<>();
        while (m.find()) {
            Matcher t = TX.matcher(m.group(1));
            if (!t.find()) continue;
            String x = t.group(1);
            String rest = t.replaceFirst("").trim();
            int tagStart = s.lastIndexOf('<', m.start());
            int tagEnd = s.indexOf('>', m.end());
            String tag = s.substring(tagStart, tagEnd);
            String before = s.substring(tagStart, m.start());
            String after = s.substring(m.end(), tagEnd);
            String styleAttr = rest.isEmpty() ? "" : "style=\"" + rest + "\"";
            String tr = "translate(" + x + " 0)";
            Matcher ex = Pattern.compile("transform=\"([^\"]*)\"").matcher(before + after);
            String joined = before + styleAttr + after;
            if (ex.find()) joined = joined.replace(ex.group(0), "transform=\"" + tr + " " + ex.group(1) + "\"");
            else if (joined.endsWith("/")) joined = joined.substring(0, joined.length() - 1) + " transform=\"" + tr + "\"/";
            else joined = joined + " transform=\"" + tr + "\"";
            out.append(s, last, tagStart).append(joined);
            last = tagEnd;
        }
        out.append(s.substring(last));
        // повторный проход, если в одном теге были несколько вхождений или остались style-transform
        String r = out.toString();
        return STYLE.matcher(r).find() && TX.matcher(r).find() && !r.equals(s) ? moveTransforms(r) : r;
    }

    private static final Pattern ROOT = Pattern.compile("<svg\\b[^>]*>");

    /**
     * Ячейка nine-slice: тот же SVG с viewBox, обрезанным до исходного прямоугольника, и размером вывода в пикселях.
     * Корневые атрибуты (fill, stroke, shape-rendering) сохраняются, поэтому слои рисуются как задумано.
     */
    public static String crop(String svg, double x, double y, double w, double h, int outW, int outH) {
        Matcher m = ROOT.matcher(svg);
        if (!m.find()) throw new IllegalArgumentException("нет корневого <svg>");
        String tag = m.group();
        tag = tag.replaceAll("\\s(viewBox|width|height|preserveAspectRatio)=\"[^\"]*\"", "");
        tag = tag.substring(0, tag.length() - 1)
            + " viewBox=\"" + num(x) + " " + num(y) + " " + num(w) + " " + num(h) + "\" width=\"" + outW
            + "\" height=\"" + outH + "\" preserveAspectRatio=\"none\">";
        return svg.substring(0, m.start()) + tag + svg.substring(m.end());
    }

    private static String num(double v) { return new CssCalc.Val(v, "").format(); }
}
