package com.sofnt.messenger.parallax;

/** FR-24, pure math (no Android): how far the chat background moves while the chat scrolls. */
public final class SofntParallax {
    private SofntParallax() {}

    /** Share of the scroll distance that the background follows (it is "far away", so it moves slower than the messages). */
    public static final float FOLLOW = 0.15f;
    /** At strength 100 the background may move by this share of the view height. */
    public static final float MAX_SHARE = 0.10f;

    public static int clampStrength(int strength) {
        return Math.max(0, Math.min(100, strength));
    }

    /** Largest shift in pixels for a view of the given height. */
    public static float maxShift(float viewHeight, int strength) {
        return Math.max(0f, viewHeight) * MAX_SHARE * clampStrength(strength) / 100f;
    }

    /** New shift after the list scrolled by dy pixels (dy > 0: the messages moved up, so the background moves up too, but less). */
    public static float next(float shift, int dy, float max) {
        float v = shift - dy * FOLLOW;
        return Math.max(-max, Math.min(max, v));
    }

    /** Enlargement around the center that keeps the moved background covering the whole view (exactly as much as the shift needs). */
    public static float scaleFor(float shift, float viewHeight) {
        if (viewHeight <= 0f) {
            return 1f;
        }
        return 1f + 2f * Math.abs(shift) / viewHeight;
    }
}
