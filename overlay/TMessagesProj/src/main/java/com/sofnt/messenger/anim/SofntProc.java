package com.sofnt.messenger.anim;

/**
 * The built-in "typing" animations (FR-23), drawn by code. Pure Java: every animation is a function of time that sends simple shapes
 * to a {@link Sink}; the Android side (SofntTypingDrawable) turns them into Canvas calls, the test (AnimTest) checks them without Android.
 *
 * Drawing area: x 0..W (1.5), y 0..H (1), the origin is the top left corner. Colors are not chosen here: everything is drawn in the
 * color of the status line, only the alpha (0..1) of each shape differs. The functions keep no state: the same time gives the same picture.
 */
public final class SofntProc {
    private SofntProc() {}

    public static final float W = 1.5f;
    public static final float H = 1f;

    public interface Sink {
        void circle(float cx, float cy, float r, float alpha);

        void ring(float cx, float cy, float r, float stroke, float alpha);

        /** an arc of a circle; angles in degrees, 0 = to the right, growing clockwise */
        void arc(float cx, float cy, float r, float startDeg, float sweepDeg, float stroke, float alpha);

        void rect(float l, float t, float r, float b, float radius, float alpha);

        /** a line with round ends */
        void line(float x1, float y1, float x2, float y2, float width, float alpha);

        /** a closed polygon: xy = x0, y0, x1, y1, ... */
        void poly(float[] xy, boolean fill, float stroke, float alpha);
    }

    public static final String[] IDS = {
            "pulse", "orbit", "equalizer", "scan", "liquid", "terminal", "squares", "echo",
            "neural", "hologram", "wave", "radar", "particles", "crystal", "slide"
    };

    public static boolean known(String id) {
        for (String s : IDS) {
            if (s.equals(id)) {
                return true;
            }
        }
        return false;
    }

    /** t in seconds (already multiplied by the speed of the animation). */
    public static void draw(String id, float t, Sink s) {
        switch (id) {
            case "pulse": pulse(t, s); break;
            case "orbit": orbit(t, s); break;
            case "equalizer": equalizer(t, s); break;
            case "scan": scan(t, s); break;
            case "liquid": liquid(t, s); break;
            case "terminal": terminal(t, s); break;
            case "squares": squares(t, s); break;
            case "echo": echo(t, s); break;
            case "neural": neural(t, s); break;
            case "hologram": hologram(t, s); break;
            case "wave": wave(t, s); break;
            case "radar": radar(t, s); break;
            case "particles": particles(t, s); break;
            case "crystal": crystal(t, s); break;
            case "slide": slide(t, s); break;
            default: break;
        }
    }

    // ---------------------------------------------------------------- helpers

    private static final float TAU = (float) (Math.PI * 2);
    private static final float CX = W / 2f;
    private static final float CY = H / 2f;

    private static float sin(float x) { return (float) Math.sin(x); }

    private static float cos(float x) { return (float) Math.cos(x); }

    private static float frac(float x) { return x - (float) Math.floor(x); }

    private static float clamp01(float x) { return x < 0 ? 0 : (x > 1 ? 1 : x); }

    private static float ease(float x) {
        x = clamp01(x);
        return x * x * (3 - 2 * x);
    }

    private static float lerp(float a, float b, float k) { return a + (b - a) * k; }

    // ---------------------------------------------------------------- the animations

    /** Pulse: three dots grow and shrink one after another. */
    private static void pulse(float t, Sink s) {
        for (int i = 0; i < 3; i++) {
            float k = 0.5f + 0.5f * sin(TAU * (t / 1.2f - i * 0.2f) - 1.5708f);
            s.circle(CX + (i - 1) * 0.32f, CY, 0.07f + 0.07f * k, 0.5f + 0.5f * k);
        }
    }

    /** Orbit: a small dot circles a central one and leaves a fading trail. */
    private static void orbit(float t, Sink s) {
        s.circle(CX, CY, 0.1f, 1f);
        s.ring(CX, CY, 0.32f, 0.012f, 0.25f);
        for (int k = 6; k >= 0; k--) {
            float a = TAU * (t / 1.4f) - k * 0.22f;
            s.circle(CX + 0.32f * cos(a), CY + 0.32f * sin(a), 0.055f * (1f - k * 0.09f), k == 0 ? 1f : 0.6f * (1f - k / 7f));
        }
    }

    /** Equalizer: vertical bars of different height. */
    private static void equalizer(float t, Sink s) {
        float[] f = {0.9f, 1.35f, 0.7f, 1.15f, 1.55f};
        float[] ph = {0f, 1.3f, 2.1f, 0.6f, 2.8f};
        float bw = 0.13f, gap = 0.07f;
        float x0 = (W - (5 * bw + 4 * gap)) / 2f;
        for (int i = 0; i < 5; i++) {
            float h = 0.2f + 0.72f * (0.5f + 0.5f * sin(TAU * t * f[i] + ph[i]));
            float x = x0 + i * (bw + gap);
            s.rect(x, CY - h / 2, x + bw, CY + h / 2, 0.04f, 0.95f);
        }
    }

    /** Scan: a bar of light goes from left to right and back. */
    private static void scan(float t, Sink s) {
        s.rect(0.1f, 0.44f, W - 0.1f, 0.56f, 0.06f, 0.25f);
        float u = frac(t / 1.6f);
        float p = u < 0.5f ? 2 * u : 2 - 2 * u;
        float dir = u < 0.5f ? 1f : -1f;
        float x = 0.15f + (W - 0.3f) * ease(p);
        for (int k = 6; k >= 0; k--) {
            float xx = x - dir * k * 0.045f;
            s.rect(xx - 0.025f, 0.15f, xx + 0.025f, 0.85f, 0.025f, 0.95f * (1f - k / 7f));
        }
    }

    /** Liquid: soft blobs that merge (a bridge is drawn between blobs that come close) and separate again. */
    private static void liquid(float t, Sink s) {
        float[] x = new float[3], y = new float[3], r = new float[3];
        for (int i = 0; i < 3; i++) {
            x[i] = CX + 0.34f * sin(TAU * t / 2.4f + i * 2.1f);
            y[i] = CY + 0.16f * cos(TAU * t / 2.9f + i * 1.7f);
            r[i] = 0.17f + 0.03f * sin(TAU * t / 1.9f + i);
        }
        for (int i = 0; i < 3; i++) {
            s.circle(x[i], y[i], r[i], 0.9f);
            for (int j = i + 1; j < 3; j++) {
                float dx = x[j] - x[i], dy = y[j] - y[i];
                float d = (float) Math.sqrt(dx * dx + dy * dy);
                float reach = r[i] + r[j] + 0.14f;
                if (d < reach) {
                    float k = 1f - d / reach;
                    s.line(x[i], y[i], x[j], y[j], Math.min(r[i], r[j]) * 2f * (0.35f + 0.65f * k), 0.9f);
                }
            }
        }
    }

    /** Terminal: a blinking cursor, symbols appear one by one and then the line clears. */
    private static void terminal(float t, Sink s) {
        float u = frac(t / 2.6f);
        int n = u > 0.88f ? 0 : Math.min(3, (int) (u / 0.22f));
        float x = 0.2f, y = 0.5f;
        for (int k = 0; k < n; k++) {
            float gx = x + k * 0.3f;
            if (k == 0) {
                s.line(gx, y - 0.17f, gx + 0.14f, y, 0.06f, 1f);
                s.line(gx + 0.14f, y, gx, y + 0.17f, 0.06f, 1f);
            } else if (k == 1) {
                s.line(gx, y + 0.17f, gx + 0.16f, y + 0.17f, 0.06f, 1f);
            } else {
                s.line(gx + 0.02f, y + 0.17f, gx + 0.14f, y - 0.17f, 0.06f, 1f);
            }
        }
        // a faint line under the text keeps the picture alive while the cursor is off
        s.line(0.2f, y + 0.3f, W - 0.2f, y + 0.3f, 0.02f, 0.18f + 0.1f * sin(TAU * t / 1.3f));
        float cx = x + n * 0.3f;
        s.rect(cx, y - 0.2f, cx + 0.12f, y + 0.2f, 0.01f, frac(t * 1.8f) < 0.62f ? 0.9f : 0.12f);
    }

    /** Squares: four squares turn, swap places and come back. */
    private static void squares(float t, Sink s) {
        float[] px = {0.55f, 0.95f, 0.55f, 0.95f};
        float[] py = {0.28f, 0.28f, 0.72f, 0.72f};
        float u = frac(t / 3f);
        float go = ease((u - 0.33f) / 0.33f) - ease((u - 0.66f) / 0.34f);
        for (int i = 0; i < 4; i++) {
            float x = lerp(px[i], px[3 - i], go);
            float y = lerp(py[i], py[3 - i], go);
            float a = TAU * 0.25f * 4f * u;
            float h = 0.13f;
            float[] xy = new float[8];
            for (int c = 0; c < 4; c++) {
                float ca = a + 0.7854f + c * 1.5708f;
                xy[c * 2] = x + h * 1.4142f * cos(ca);
                xy[c * 2 + 1] = y + h * 1.4142f * sin(ca);
            }
            s.poly(xy, true, 0f, 0.55f + 0.4f * (i / 3f));
        }
    }

    /** Echo: faint rings spread from the center. */
    private static void echo(float t, Sink s) {
        s.circle(CX, CY, 0.055f, 1f);
        for (int i = 0; i < 3; i++) {
            float p = frac(t / 1.8f - i / 3f);
            s.ring(CX, CY, 0.06f + 0.44f * p, 0.035f, 0.85f * (1f - p));
        }
    }

    /** Neural: glowing points drift, close ones get connected by lines. */
    private static void neural(float t, Sink s) {
        int n = 7;
        float[] x = new float[n], y = new float[n];
        for (int i = 0; i < n; i++) {
            x[i] = CX + 0.56f * sin(TAU * t / (3f + 0.4f * i) + i * 1.3f);
            y[i] = CY + 0.36f * sin(TAU * t / (2.6f + 0.3f * i) + i * 2.2f);
        }
        for (int i = 0; i < n; i++) {
            for (int j = i + 1; j < n; j++) {
                float dx = x[j] - x[i], dy = y[j] - y[i];
                float d = (float) Math.sqrt(dx * dx + dy * dy);
                if (d < 0.55f) {
                    s.line(x[i], y[i], x[j], y[j], 0.016f, 0.7f * (1f - d / 0.55f));
                }
            }
        }
        for (int i = 0; i < n; i++) {
            s.circle(x[i], y[i], 0.06f, 0.3f);
            s.circle(x[i], y[i], 0.032f, 1f);
        }
    }

    /** Hologram: a wireframe cube turns slowly. */
    private static void hologram(float t, Sink s) {
        float a = TAU * t / 6f, tilt = 0.55f;
        float[][] v = new float[8][3];
        for (int i = 0; i < 8; i++) {
            float x = (i & 1) == 0 ? -1 : 1, y = (i & 2) == 0 ? -1 : 1, z = (i & 4) == 0 ? -1 : 1;
            float x1 = x * cos(a) + z * sin(a);
            float z1 = -x * sin(a) + z * cos(a);
            float y1 = y * cos(tilt) - z1 * sin(tilt);
            float z2 = y * sin(tilt) + z1 * cos(tilt);
            float k = 0.3f / (1f - z2 * 0.18f);
            v[i][0] = CX + x1 * k;
            v[i][1] = CY + y1 * k;
            v[i][2] = z2;
        }
        int[][] edges = {{0, 1}, {2, 3}, {4, 5}, {6, 7}, {0, 2}, {1, 3}, {4, 6}, {5, 7}, {0, 4}, {1, 5}, {2, 6}, {3, 7}};
        for (int[] e : edges) {
            float depth = (v[e[0]][2] + v[e[1]][2]) / 2f;
            s.line(v[e[0]][0], v[e[0]][1], v[e[1]][0], v[e[1]][1], 0.02f, clamp01(0.5f + 0.35f * depth));
        }
        for (int i = 0; i < 8; i++) {
            s.circle(v[i][0], v[i][1], 0.022f, clamp01(0.7f + 0.3f * v[i][2]));
        }
    }

    /** Wave: a wave runs sideways, its brightness moves along it like a gradient. */
    private static void wave(float t, Sink s) {
        int n = 28;
        for (int layer = 0; layer < 2; layer++) {
            float px = 0, py = 0;
            for (int i = 0; i <= n; i++) {
                float x = 0.1f + (W - 0.2f) * i / n;
                float y = CY + (layer == 0 ? 0.26f : 0.16f) * sin(TAU * (x * 1.6f - t / 1.4f + layer * 0.35f));
                if (i > 0) {
                    float g = 0.5f + 0.5f * sin(TAU * (x * 1.1f - t / 2.2f));
                    s.line(px, py, x, y, layer == 0 ? 0.05f : 0.03f, (0.3f + 0.7f * g) * (layer == 0 ? 1f : 0.5f));
                }
                px = x;
                py = y;
            }
        }
    }

    /** Radar: a sector turns and lights up the parts of the circle one after another. */
    private static void radar(float t, Sink s) {
        float r = 0.42f;
        float a = 360f * t / 2f;
        s.ring(CX, CY, r, 0.025f, 0.35f);
        for (int k = 0; k < 8; k++) {
            s.arc(CX, CY, r, a - (k + 1) * 14f, 14f, 0.06f, 0.9f * (1f - k / 8f));
        }
        float ar = a * 0.0174533f;
        s.line(CX, CY, CX + r * cos(ar), CY + r * sin(ar), 0.025f, 0.9f);
        s.circle(CX, CY, 0.04f, 1f);
    }

    /** Particles: glowing particles drift and push each other away, near ones are linked. */
    private static void particles(float t, Sink s) {
        int n = 9;
        float[] x = new float[n], y = new float[n];
        for (int i = 0; i < n; i++) {
            x[i] = CX + 0.6f * sin(TAU * t / (4f + 0.5f * i) + i * 0.9f);
            y[i] = CY + 0.38f * sin(TAU * t / (3.3f + 0.4f * i) + i * 1.7f + 1f);
        }
        float[] bx = x.clone(), by = y.clone();
        for (int i = 0; i < n; i++) {
            for (int j = 0; j < n; j++) {
                if (i == j) {
                    continue;
                }
                float dx = bx[i] - bx[j], dy = by[i] - by[j];
                float d = (float) Math.sqrt(dx * dx + dy * dy);
                if (d < 0.3f && d > 0.0001f) {
                    float push = 0.06f * (1f - d / 0.3f);
                    x[i] += dx / d * push;
                    y[i] += dy / d * push;
                }
            }
        }
        for (int i = 0; i < n; i++) {
            for (int j = i + 1; j < n; j++) {
                float dx = x[j] - x[i], dy = y[j] - y[i];
                float d = (float) Math.sqrt(dx * dx + dy * dy);
                if (d < 0.34f) {
                    s.line(x[i], y[i], x[j], y[j], 0.01f, 0.5f * (1f - d / 0.34f));
                }
            }
        }
        for (int i = 0; i < n; i++) {
            s.circle(x[i], y[i], 0.055f, 0.3f);
            s.circle(x[i], y[i], 0.025f, 1f);
        }
    }

    /** Crystal: a rhombus turns, its facets change and a glint runs along the edge. */
    private static void crystal(float t, Sink s) {
        float a = TAU * t / 3f;
        float w = 0.3f * Math.abs(cos(a)) + 0.04f;
        float mid = CX + 0.3f * sin(a) * 0.8f;
        float top = 0.04f, bot = 0.96f;
        s.poly(new float[]{CX, top, CX + w, CY, CX, bot, CX - w, CY}, false, 0.03f, 1f);
        s.poly(new float[]{CX, top, CX + w, CY, mid, CY}, true, 0f, clamp01(0.35f + 0.3f * cos(a)));
        s.poly(new float[]{CX, top, mid, CY, CX - w, CY}, true, 0f, clamp01(0.35f - 0.3f * cos(a)));
        s.poly(new float[]{CX, bot, CX + w, CY, mid, CY}, true, 0f, clamp01(0.2f + 0.25f * sin(a)));
        s.poly(new float[]{CX, bot, mid, CY, CX - w, CY}, true, 0f, clamp01(0.2f - 0.25f * sin(a)));
        float g = frac(t / 1.5f);
        float gy = top + (bot - top) * g;
        float half = w * (1f - Math.abs(gy - CY) / (CY - top));
        s.circle(CX + half, gy, 0.04f, 1f - Math.abs(g - 0.5f) * 1.4f);
    }

    /** Slide: three bars move toward each other and spread apart. */
    private static void slide(float t, Sink s) {
        float u = frac(t / 2f);
        float p = ease(u < 0.5f ? 2 * u : 2 - 2 * u);
        for (int i = 0; i < 3; i++) {
            float cx = (i == 1) ? lerp(1.2f, CX, p) : lerp(0.3f, CX, p);
            float cy = 0.22f + 0.28f * i;
            s.rect(cx - 0.27f, cy - 0.07f, cx + 0.27f, cy + 0.07f, 0.07f, 0.55f + 0.2f * i);
        }
    }
}
