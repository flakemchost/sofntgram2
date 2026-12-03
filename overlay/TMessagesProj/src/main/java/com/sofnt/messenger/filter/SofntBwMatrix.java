package com.sofnt.messenger.filter;

/**
 * Colour matrix of the black and white filter (android.graphics.ColorMatrix layout: 4 rows x 5, offsets in 0..255).
 * Pure Java, checked by sofnt/tests/MenuTest.java.
 *
 * Every colour becomes its luminance (Rec. 709), then the contrast is raised by 15% around a pivot that depends on the theme:
 *  - dark theme: pivot is near black, so mid tones get lighter and accents (which lose their hue) stay visible on a dark background;
 *  - light theme: pivot is near white, so mid tones get darker and accents stay visible on a light background.
 * Black and white themselves stay black and white in both.
 */
public final class SofntBwMatrix {
    private SofntBwMatrix() {}

    public static final float CONTRAST = 1.15f;
    public static final float PIVOT_DARK = 0.18f;
    public static final float PIVOT_LIGHT = 0.82f;

    private static final float LR = 0.2126f;
    private static final float LG = 0.7152f;
    private static final float LB = 0.0722f;

    public static float[] build(boolean darkTheme) {
        float pivot = darkTheme ? PIVOT_DARK : PIVOT_LIGHT;
        float offset = pivot * (1f - CONTRAST) * 255f;
        float r = CONTRAST * LR;
        float g = CONTRAST * LG;
        float b = CONTRAST * LB;
        return new float[]{
                r, g, b, 0, offset,
                r, g, b, 0, offset,
                r, g, b, 0, offset,
                0, 0, 0, 1, 0
        };
    }

    /** What the matrix does to one colour (components 0..1, result clamped), for tests. */
    public static float[] apply(float[] m, float red, float green, float blue) {
        float[] out = new float[3];
        for (int i = 0; i < 3; i++) {
            float v = m[i * 5] * red * 255f + m[i * 5 + 1] * green * 255f + m[i * 5 + 2] * blue * 255f + m[i * 5 + 4];
            out[i] = Math.max(0f, Math.min(255f, v)) / 255f;
        }
        return out;
    }
}
