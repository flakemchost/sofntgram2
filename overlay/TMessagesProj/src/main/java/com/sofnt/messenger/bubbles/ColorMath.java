package com.sofnt.messenger.bubbles;

/** Цветовая математика для тонов стилей пузырей. Чистая Java, без Android. */
public final class ColorMath {
    private ColorMath() {}

    public static int parse(String s) {
        s = s.trim().toLowerCase();
        switch (s) {
            case "white": return 0xFFFFFF;
            case "black": return 0x000000;
            case "red": return 0xFF0000;
            case "blue": return 0x0000FF;
        }
        if (s.startsWith("#")) s = s.substring(1);
        if (s.length() == 3) s = "" + s.charAt(0) + s.charAt(0) + s.charAt(1) + s.charAt(1) + s.charAt(2) + s.charAt(2);
        return Integer.parseInt(s.substring(0, 6), 16);
    }

    public static String hex(int rgb) { return String.format("#%06x", rgb & 0xFFFFFF); }

    public static double luminance(int rgb) {
        return .2126 * lin(r(rgb) / 255.0) + .7152 * lin(g(rgb) / 255.0) + .0722 * lin(b(rgb) / 255.0);
    }

    /** Цвет текста: тёмный на светлом пузыре и белый на тёмном (порог как в превью). */
    public static int textOn(int rgb) { return luminance(rgb) > .35 ? 0x14110d : 0xFFFFFF; }

    static int r(int c) { return (c >> 16) & 255; }
    static int g(int c) { return (c >> 8) & 255; }
    static int b(int c) { return c & 255; }
    static int pack(double r, double g, double b) {
        return (clamp255(r) << 16) | (clamp255(g) << 8) | clamp255(b);
    }
    static int clamp255(double v) { return (int) Math.round(Math.max(0, Math.min(1, v)) * 255); }
    static double lin(double c) { return c <= .04045 ? c / 12.92 : Math.pow((c + .055) / 1.055, 2.4); }
    static double gam(double c) { return c <= .0031308 ? 12.92 * c : 1.055 * Math.pow(c, 1 / 2.4) - .055; }

    /** color-mix(in srgb, a pa%, b): pa в долях 0..1. */
    public static int mix(int a, double pa, int b) {
        double pb = 1 - pa;
        return pack((r(a) * pa + r(b) * pb) / 255, (g(a) * pa + g(b) * pb) / 255, (b(a) * pa + b(b) * pb) / 255);
    }

    /** HSL: h в градусах, s и l в 0..100 (как в CSS relative color). */
    public static double[] toHsl(int rgb) {
        double R = r(rgb) / 255.0, G = g(rgb) / 255.0, B = b(rgb) / 255.0;
        double mx = Math.max(R, Math.max(G, B)), mn = Math.min(R, Math.min(G, B)), l = (mx + mn) / 2, h = 0, s = 0;
        if (mx != mn) {
            double d = mx - mn;
            s = l > .5 ? d / (2 - mx - mn) : d / (mx + mn);
            if (mx == R) h = (G - B) / d + (G < B ? 6 : 0);
            else if (mx == G) h = (B - R) / d + 2;
            else h = (R - G) / d + 4;
            h *= 60;
        }
        return new double[]{h, s * 100, l * 100};
    }

    public static int fromHsl(double h, double s, double l) {
        h = ((h % 360) + 360) % 360 / 360.0;
        s = Math.max(0, Math.min(100, s)) / 100;
        l = Math.max(0, Math.min(100, l)) / 100;
        if (s == 0) return pack(l, l, l);
        double q = l < .5 ? l * (1 + s) : l + s - l * s, p = 2 * l - q;
        return pack(hue(p, q, h + 1. / 3), hue(p, q, h), hue(p, q, h - 1. / 3));
    }

    private static double hue(double p, double q, double t) {
        if (t < 0) t += 1;
        if (t > 1) t -= 1;
        if (t < 1. / 6) return p + (q - p) * 6 * t;
        if (t < .5) return q;
        if (t < 2. / 3) return p + (q - p) * (2. / 3 - t) * 6;
        return p;
    }

    /** OKLCH: L 0..1, C, h в градусах. */
    public static double[] toOklch(int rgb) {
        double R = lin(r(rgb) / 255.0), G = lin(g(rgb) / 255.0), B = lin(b(rgb) / 255.0);
        double l = Math.cbrt(.4122214708 * R + .5363325363 * G + .0514459929 * B);
        double m = Math.cbrt(.2119034982 * R + .6806995451 * G + .1073969566 * B);
        double s = Math.cbrt(.0883024619 * R + .2817188376 * G + .6299787005 * B);
        double L = .2104542553 * l + .7936177850 * m - .0040720468 * s;
        double A = 1.9779984951 * l - 2.4285922050 * m + .4505937099 * s;
        double Bb = .0259040371 * l + .7827717662 * m - .8086757660 * s;
        double C = Math.hypot(A, Bb), h = Math.toDegrees(Math.atan2(Bb, A));
        if (h < 0) h += 360;
        return new double[]{L, C, h};
    }

    private static double[] oklchToLinear(double L, double C, double h) {
        double a = C * Math.cos(Math.toRadians(h)), bb = C * Math.sin(Math.toRadians(h));
        double l = L + .3963377774 * a + .2158037573 * bb;
        double m = L - .1055613458 * a - .0638541728 * bb;
        double s = L - .0894841775 * a - 1.2914855480 * bb;
        l = l * l * l; m = m * m * m; s = s * s * s;
        return new double[]{
            4.0767416621 * l - 3.3077115913 * m + .2309699292 * s,
            -1.2684380046 * l + 2.6097574011 * m - .3413193965 * s,
            -.0041960863 * l - .7034186147 * m + 1.7076147010 * s};
    }

    private static boolean inGamut(double[] c) {
        for (double v : c) if (v < -1e-6 || v > 1 + 1e-6) return false;
        return true;
    }

    /** Из OKLCH в sRGB; если вне гаммы, снижаем chroma (как это делает браузер). */
    public static int fromOklch(double L, double C, double h) {
        L = Math.max(0, Math.min(1, L));
        C = Math.max(0, C);
        double[] lin = oklchToLinear(L, C, h);
        if (!inGamut(lin)) {
            double lo = 0, hi = C;
            for (int i = 0; i < 24; i++) {
                double mid = (lo + hi) / 2;
                if (inGamut(oklchToLinear(L, mid, h))) lo = mid; else hi = mid;
            }
            lin = oklchToLinear(L, lo, h);
        }
        return pack(gam(Math.max(0, Math.min(1, lin[0]))), gam(Math.max(0, Math.min(1, lin[1]))), gam(Math.max(0, Math.min(1, lin[2]))));
    }

    /** Производный тон как в origami: HSL, saturation и lightness сдвигаются на долю (0..1), hue не меняется. */
    public static int shift(int rgb, double ds, double dl) {
        double[] h = toHsl(rgb);
        double sat = Math.max(0, Math.min(1, h[1] / 100 + ds));
        double lig = Math.max(.03, Math.min(.97, h[2] / 100 + dl));
        return fromHsl(h[0], sat * 100, lig * 100);
    }
}
