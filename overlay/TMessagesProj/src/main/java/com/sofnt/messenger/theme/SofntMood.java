package com.sofnt.messenger.theme;

/**
 * FR-50: reactive mode "mood". It is not the cover color: from the measured look of the cover (brightness, saturation, warm or cold hues)
 * it names a mood and shapes the accent for it, and it gives a second color from the cover for a gradient.
 * Only what the app really gets goes in: the pixels of the cover. No audio, no guessing from the title.
 * Pure Java.
 */
public final class SofntMood {
    private SofntMood() {}

    public static final String DARK = "dark";
    public static final String ENERGETIC = "energetic";
    public static final String WARM = "warm";
    public static final String COOL = "cool";
    public static final String BRIGHT = "bright";
    public static final String CALM = "calm";

    public static final class Result {
        public String mood = CALM;
        /** 0xFFRRGGBB shaped for the mood, or SofntCoverColor.NONE when the cover has no color */
        public int accent = SofntCoverColor.NONE;
        /** second color of the cover (or the accent turned in hue when the cover has one color only), NONE without color */
        public int secondary = SofntCoverColor.NONE;
        public float brightness;
        public float saturation;
        /** -1 (cold) .. 1 (warm) */
        public float warmth;
    }

    public static Result analyze(int[] argb) {
        Result res = new Result();
        if (argb == null || argb.length == 0) {
            return res;
        }
        double v = 0, s = 0, warm = 0, cold = 0, n = 0;
        for (int p : argb) {
            if (((p >>> 24) & 0xFF) < 128) {
                continue;
            }
            float[] hsv = SofntCoverColor.hsv((p >> 16) & 0xFF, (p >> 8) & 0xFF, p & 0xFF);
            v += hsv[2];
            s += hsv[1];
            n++;
            double w = hsv[1] * hsv[2];
            float h = hsv[0];
            if (h < 70 || h >= 300) {
                warm += w;
            } else if (h >= 170 && h < 270) {
                cold += w;
            }
        }
        if (n == 0) {
            return res;
        }
        res.brightness = (float) (v / n);
        res.saturation = (float) (s / n);
        double span = warm + cold;
        res.warmth = span < 1e-6 ? 0f : (float) ((warm - cold) / span);

        if (res.brightness < 0.30f) {
            res.mood = DARK;
        } else if (res.saturation > 0.6f && res.brightness > 0.7f) {
            res.mood = ENERGETIC;
        } else if (res.brightness > 0.78f && res.saturation < 0.45f) {
            res.mood = BRIGHT;
        } else if (res.warmth > 0.3f && res.saturation >= 0.25f) {
            res.mood = WARM;
        } else if (res.warmth < -0.3f && res.saturation >= 0.25f) {
            res.mood = COOL;
        } else {
            res.mood = CALM;
        }

        int[] pal = SofntCoverColor.palette(argb, 2);
        if (pal.length == 0) {
            return res; // no color in the cover: nothing to shape, the theme keeps its own colors
        }
        res.accent = shape(res.mood, pal[0]);
        if (pal.length > 1) {
            res.secondary = shape(res.mood, pal[1]);
        } else {
            float[] hsv = SofntCoverColor.hsv((pal[0] >> 16) & 0xFF, (pal[0] >> 8) & 0xFF, pal[0] & 0xFF);
            res.secondary = shape(res.mood, 0xFF000000 | SofntCoverColor.fromHsl2(hsv[0] + 30f, hsv[1], hsv[2]));
        }
        return res;
    }

    /** Moves a color of the cover into the saturation and brightness range of the mood. */
    static int shape(String mood, int argb) {
        float[] hsv = SofntCoverColor.hsv((argb >> 16) & 0xFF, (argb >> 8) & 0xFF, argb & 0xFF);
        float s = hsv[1], v = hsv[2];
        switch (mood) {
            case ENERGETIC: s = Math.max(0.75f, s); v = Math.max(0.88f, v); break;
            case DARK: s = Math.max(0.55f, Math.min(0.85f, s)); v = Math.max(0.50f, Math.min(0.65f, v)); break;
            case BRIGHT: s = Math.max(0.35f, Math.min(0.5f, s)); v = 0.92f; break;
            case WARM: s = Math.max(0.55f, Math.min(0.85f, s)); v = Math.max(0.78f, Math.min(0.95f, v)); break;
            case COOL: s = Math.max(0.5f, Math.min(0.8f, s)); v = Math.max(0.65f, Math.min(0.9f, v)); break;
            default: s = Math.max(0.35f, Math.min(0.5f, s)); v = Math.max(0.60f, Math.min(0.75f, v)); break; // calm
        }
        return 0xFF000000 | SofntCoverColor.fromHsv(((hsv[0] % 360f) + 360f) % 360f, s, v);
    }
}
