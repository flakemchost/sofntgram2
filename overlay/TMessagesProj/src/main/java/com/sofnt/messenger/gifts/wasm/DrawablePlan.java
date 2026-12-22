package com.sofnt.messenger.gifts.wasm;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * What the bitmaps of one scene cost. Each file is decoded once, whatever number of elements show it, and the cost is
 * that of the real bitmap: a PNG in its own size, an SVG in the largest size one of its elements needs.
 */
public final class DrawablePlan {
    private DrawablePlan() {}

    public static final int MAX_SIDE = 512;
    public static final long MAX_PIXELS = 4_000_000; // 16 MB of ARGB

    public interface Source {
        byte[] get(String drawable);
    }

    public static final class Plan {
        /** drawable file to {width, height} of its bitmap; files over the budget are not in it */
        public final Map<String, int[]> sizes = new LinkedHashMap<>();
        public boolean overBudget;
        public long pixels;
    }

    public static Plan of(GiftScene scene, Source source) {
        Map<String, int[]> wanted = new LinkedHashMap<>();
        for (GiftScene.Element e : scene.elements) {
            if (e.drawable == null) continue;
            int[] size = wanted.get(e.drawable);
            if (e.drawable.endsWith(".png")) {
                if (size == null) {
                    int[] png = pngSize(source.get(e.drawable));
                    if (png != null) wanted.put(e.drawable, png);
                }
            } else {
                int w = side(e.w), h = side(e.h);
                if (size == null) {
                    wanted.put(e.drawable, new int[]{w, h});
                } else {
                    size[0] = Math.max(size[0], w);
                    size[1] = Math.max(size[1], h);
                }
            }
        }
        Plan plan = new Plan();
        for (Map.Entry<String, int[]> x : wanted.entrySet()) {
            long pixels = (long) x.getValue()[0] * x.getValue()[1];
            if (plan.pixels + pixels > MAX_PIXELS) {
                plan.overBudget = true;
                continue;
            }
            plan.pixels += pixels;
            plan.sizes.put(x.getKey(), x.getValue());
        }
        return plan;
    }

    private static int side(float units) {
        return Math.max(1, Math.min(MAX_SIDE, Math.round(units / 2)));
    }

    /** {width, height} from the header, or null when this is not a PNG of at most 512 x 512. */
    public static int[] pngSize(byte[] d) {
        if (d == null || d.length < 24) return null;
        if ((d[0] & 0xFF) != 0x89 || d[1] != 'P' || d[2] != 'N' || d[3] != 'G') return null;
        if (d[8] != 0 || d[9] != 0 || d[10] != 0 || d[11] != 13 || d[12] != 'I' || d[13] != 'H' || d[14] != 'D' || d[15] != 'R') return null;
        java.nio.ByteBuffer b = java.nio.ByteBuffer.wrap(d, 16, 8);
        int w = b.getInt(), h = b.getInt();
        return w > 0 && h > 0 && w <= MAX_SIDE && h <= MAX_SIDE ? new int[]{w, h} : null;
    }
}
