package com.sofnt.messenger.theme;

/**
 * The accent color of a cover (FR-84, reactive mode "cover"). Android-free: takes the pixels of a small copy of the cover.
 * Grey, near-black and near-white pixels are ignored; the rest vote by saturation and brightness for one of 24 hue sectors, and the
 * winning sector gives the color. The result is moved into a range that the palette can use (not washed out, not too dark).
 */
public final class SofntCoverColor {
    private SofntCoverColor() {}

    public static final int NONE = 0;

    /** @param argb pixels of the cover (any size, a 32x32 copy is enough); @return 0xFFRRGGBB or NONE when the cover has no color (grey, empty) */
    public static int dominant(int[] argb) {
        if (argb == null || argb.length == 0) {
            return NONE;
        }
        final int bins = 24;
        double[] weight = new double[bins];
        double[] r = new double[bins];
        double[] g = new double[bins];
        double[] b = new double[bins];
        double total = 0;
        for (int p : argb) {
            if (((p >>> 24) & 0xFF) < 128) {
                continue;
            }
            int pr = (p >> 16) & 0xFF, pg = (p >> 8) & 0xFF, pb = p & 0xFF;
            float[] hsv = hsv(pr, pg, pb);
            if (hsv[1] < 0.22f || hsv[2] < 0.18f || (hsv[2] > 0.97f && hsv[1] < 0.35f)) {
                continue;
            }
            int bin = Math.min(bins - 1, (int) (hsv[0] / 360f * bins));
            double w = hsv[1] * (0.4 + 0.6 * hsv[2]);
            weight[bin] += w;
            r[bin] += pr * w;
            g[bin] += pg * w;
            b[bin] += pb * w;
            total += w;
        }
        if (total < argb.length * 0.01) { // less than a hundredth of the picture has color: treat as grey
            return NONE;
        }
        int best = 0;
        for (int i = 1; i < bins; i++) {
            if (weight[i] > weight[best]) {
                best = i;
            }
        }
        int cr = (int) Math.round(r[best] / weight[best]);
        int cg = (int) Math.round(g[best] / weight[best]);
        int cb = (int) Math.round(b[best] / weight[best]);
        return usable(cr, cg, cb);
    }

    /**
     * The main colors of a cover, most important first (FR-50: the palette of the cover, used by Mood and Visualizer). Same voting as dominant();
     * a hue sector gives one color and colors closer than 60 to a stronger one are skipped. Empty when the cover has no color.
     */
    public static int[] palette(int[] argb, int count) {
        if (argb == null || argb.length == 0 || count < 1) {
            return new int[0];
        }
        final int bins = 24;
        double[] weight = new double[bins];
        double[] r = new double[bins];
        double[] g = new double[bins];
        double[] b = new double[bins];
        double total = 0;
        for (int p : argb) {
            if (((p >>> 24) & 0xFF) < 128) {
                continue;
            }
            int pr = (p >> 16) & 0xFF, pg = (p >> 8) & 0xFF, pb = p & 0xFF;
            float[] hsv = hsv(pr, pg, pb);
            if (hsv[1] < 0.22f || hsv[2] < 0.18f || (hsv[2] > 0.97f && hsv[1] < 0.35f)) {
                continue;
            }
            int bin = Math.min(bins - 1, (int) (hsv[0] / 360f * bins));
            double w = hsv[1] * (0.4 + 0.6 * hsv[2]);
            weight[bin] += w;
            r[bin] += pr * w;
            g[bin] += pg * w;
            b[bin] += pb * w;
            total += w;
        }
        if (total < argb.length * 0.01) {
            return new int[0];
        }
        Integer[] order = new Integer[bins];
        for (int i = 0; i < bins; i++) {
            order[i] = i;
        }
        java.util.Arrays.sort(order, (x, y) -> Double.compare(weight[y], weight[x]));
        int[] out = new int[count];
        int n = 0;
        for (int k = 0; k < bins && n < count; k++) {
            int i = order[k];
            if (weight[i] <= 0) {
                break;
            }
            int c = usable((int) Math.round(r[i] / weight[i]), (int) Math.round(g[i] / weight[i]), (int) Math.round(b[i] / weight[i]));
            boolean near = false;
            for (int j = 0; j < n; j++) {
                if (distance(out[j], c) < 60) {
                    near = true;
                    break;
                }
            }
            if (!near) {
                out[n++] = c;
            }
        }
        return java.util.Arrays.copyOf(out, n);
    }

    /** Moves a color to saturation >= 0.45 and brightness 0.5..0.92. */
    static int usable(int r, int g, int b) {
        float[] hsv = hsv(r, g, b);
        float s = Math.max(0.45f, hsv[1]);
        float v = Math.max(0.5f, Math.min(0.92f, hsv[2]));
        return 0xFF000000 | fromHsv(hsv[0], s, v);
    }

    /** Distance between two colors, 0..~441 (for "is the change big enough to bother the interface"). */
    public static double distance(int a, int b) {
        int dr = ((a >> 16) & 0xFF) - ((b >> 16) & 0xFF);
        int dg = ((a >> 8) & 0xFF) - ((b >> 8) & 0xFF);
        int db = (a & 0xFF) - (b & 0xFF);
        return Math.sqrt(dr * dr + dg * dg + db * db);
    }

    static float[] hsv(int r, int g, int b) {
        float rf = r / 255f, gf = g / 255f, bf = b / 255f;
        float max = Math.max(rf, Math.max(gf, bf)), min = Math.min(rf, Math.min(gf, bf));
        float d = max - min;
        float h;
        if (d == 0) {
            h = 0;
        } else if (max == rf) {
            h = 60f * (((gf - bf) / d) % 6f);
        } else if (max == gf) {
            h = 60f * ((bf - rf) / d + 2f);
        } else {
            h = 60f * ((rf - gf) / d + 4f);
        }
        if (h < 0) {
            h += 360f;
        }
        return new float[]{h, max == 0 ? 0 : d / max, max};
    }

    static int fromHsv(float h, float s, float v) {
        float c = v * s;
        float x = c * (1 - Math.abs((h / 60f) % 2f - 1));
        float m = v - c;
        float rf, gf, bf;
        if (h < 60) { rf = c; gf = x; bf = 0; }
        else if (h < 120) { rf = x; gf = c; bf = 0; }
        else if (h < 180) { rf = 0; gf = c; bf = x; }
        else if (h < 240) { rf = 0; gf = x; bf = c; }
        else if (h < 300) { rf = x; gf = 0; bf = c; }
        else { rf = c; gf = 0; bf = x; }
        int R = Math.round((rf + m) * 255), G = Math.round((gf + m) * 255), B = Math.round((bf + m) * 255);
        return (R << 16) | (G << 8) | B;
    }

    /** fromHsv with the hue wrapped into 0..360 (for turning a hue by some degrees). */
    static int fromHsl2(float h, float s, float v) {
        return fromHsv(((h % 360f) + 360f) % 360f, s, v);
    }
}
