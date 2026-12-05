package com.sofnt.messenger.theme;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * FR-50: the maths of a gradient, without Android. The screen draws with Android shaders; this class gives the same colors for tests,
 * for the end points of a linear gradient, and for the preview that needs a color at a given point.
 */
public final class SofntGradientMath {
    private SofntGradientMath() {}

    /** Stops in order of position, at most max of them (Telegram draws 4). */
    public static List<SofntFTheme.Stop> sorted(SofntFTheme.Gradient g, int max) {
        List<SofntFTheme.Stop> s = new ArrayList<>(g.stops);
        Collections.sort(s, (a, b) -> Float.compare(a.pos, b.pos));
        while (s.size() > max) {
            s.remove(s.size() - 1);
        }
        return s;
    }

    /** Color of the gradient at a position 0..1 along its axis (linear) or from the center (radial); positions outside the stops take the end colors. */
    public static int colorAt(SofntFTheme.Gradient g, float t) {
        List<SofntFTheme.Stop> s = sorted(g, SofntFTheme.MAX_STOPS);
        if (s.isEmpty()) {
            return 0;
        }
        t = Math.max(0f, Math.min(1f, t));
        if (t <= s.get(0).pos) {
            return s.get(0).color;
        }
        for (int i = 1; i < s.size(); i++) {
            SofntFTheme.Stop a = s.get(i - 1), b = s.get(i);
            if (t <= b.pos) {
                float span = b.pos - a.pos;
                float k = span <= 0 ? 1f : (t - a.pos) / span;
                return lerp(a.color, b.color, k);
            }
        }
        return s.get(s.size() - 1).color;
    }

    public static int lerp(int a, int b, float k) {
        int out = 0;
        for (int shift = 24; shift >= 0; shift -= 8) {
            int ca = (a >>> shift) & 0xFF, cb = (b >>> shift) & 0xFF;
            out |= (Math.round(ca + (cb - ca) * k) & 0xFF) << shift;
        }
        return out;
    }

    /** Color at the point (x, y), both 0..1 of the picture, for a picture of w x h pixels. */
    public static int colorAtPoint(SofntFTheme.Gradient g, float x, float y, int w, int h) {
        if ("radial".equals(g.type)) {
            float side = Math.max(w, h);
            float dx = (x - g.centerX) * w, dy = (y - g.centerY) * h;
            float r = Math.max(1f, g.radius * side);
            return colorAt(g, (float) Math.sqrt(dx * dx + dy * dy) / r);
        }
        float[] p = linearEnds(g.angle, w, h);
        float ax = p[0], ay = p[1], bx = p[2], by = p[3];
        float vx = bx - ax, vy = by - ay;
        float len2 = vx * vx + vy * vy;
        float t = len2 <= 0 ? 0 : ((x * w - ax) * vx + (y * h - ay) * vy) / len2;
        return colorAt(g, t);
    }

    /**
     * Start and end of the axis of a linear gradient in pixels: {x0, y0, x1, y1}. The angle is in degrees clockwise from "left to right"
     * (0 = to the right, 90 = downwards, as Telegram's chat_wallpaper_gradient_rotation). The axis passes through the center and its
     * length is chosen so that the corners get the end colors.
     */
    public static float[] linearEnds(int angleDeg, int w, int h) {
        double a = Math.toRadians(((angleDeg % 360) + 360) % 360);
        double dx = Math.cos(a), dy = Math.sin(a);
        double half = (Math.abs(dx) * w + Math.abs(dy) * h) / 2.0;
        double cx = w / 2.0, cy = h / 2.0;
        return new float[]{(float) (cx - dx * half), (float) (cy - dy * half), (float) (cx + dx * half), (float) (cy + dy * half)};
    }

    /** Fills pixels (w*h ARGB) with the gradient: the wallpaper of a radial gradient is rendered this way on JVM, tests use it too. */
    public static int[] render(SofntFTheme.Gradient g, int w, int h) {
        int[] px = new int[w * h];
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                px[y * w + x] = colorAtPoint(g, (x + 0.5f) / w, (y + 0.5f) / h, w, h);
            }
        }
        return px;
    }

    /** Checks and repairs what an editor produced: 2..max stops, positions 0..1, radius and center in range. Returns the gradient. */
    public static SofntFTheme.Gradient normalize(SofntFTheme.Gradient g, int maxStops) {
        while (g.stops.size() > maxStops) {
            g.stops.remove(g.stops.size() - 1);
        }
        for (SofntFTheme.Stop s : g.stops) {
            s.pos = Math.max(0f, Math.min(1f, s.pos));
        }
        Collections.sort(g.stops, (a, b) -> Float.compare(a.pos, b.pos));
        g.angle = ((g.angle % 360) + 360) % 360;
        g.radius = Math.max(0.05f, Math.min(2f, g.radius));
        g.centerX = Math.max(0f, Math.min(1f, g.centerX));
        g.centerY = Math.max(0f, Math.min(1f, g.centerY));
        return g;
    }

    /** Where a target can be drawn today: the name -> true when linear and radial are both drawn, false when only linear. */
    public static boolean supportsRadial(String target) {
        return "chat_wallpaper".equals(target); // the wallpaper is rendered into a picture; Telegram draws bubbles itself, linear only
    }
}
