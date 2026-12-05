package com.sofnt.messenger.theme;

/** FR-50: where the wallpaper picture goes on the screen. Pure Java; SofntWallpaper (Android) draws with these numbers. */
public final class SofntWallpaperMath {
    private SofntWallpaperMath() {}

    /**
     * The rectangle of the picture on a canvas: {left, top, width, height}. At scale 100 the picture covers the canvas (the shorter fit side
     * touches both edges, the other side is cropped). A bigger scale zooms in. The offsets (-100..100) move the picture over the free space:
     * -100 shows its left/top part, 0 is centered, 100 shows its right/bottom part.
     */
    public static float[] place(int imageW, int imageH, int canvasW, int canvasH, int scalePercent, int offsetX, int offsetY) {
        if (imageW <= 0 || imageH <= 0 || canvasW <= 0 || canvasH <= 0) {
            return new float[]{0, 0, Math.max(1, canvasW), Math.max(1, canvasH)};
        }
        int scale = SofntFTheme.clamp(scalePercent, 100, 400);
        float cover = Math.max((float) canvasW / imageW, (float) canvasH / imageH);
        float k = cover * scale / 100f;
        float w = imageW * k, h = imageH * k;
        float freeX = w - canvasW, freeY = h - canvasH;
        float ox = SofntFTheme.clamp(offsetX, -100, 100) / 100f;
        float oy = SofntFTheme.clamp(offsetY, -100, 100) / 100f;
        float left = -freeX / 2f - ox * freeX / 2f;
        float top = -freeY / 2f - oy * freeY / 2f;
        return new float[]{left, top, w, h};
    }

    /** True when the options need a rendered wallpaper (anything but the picture as it is). */
    public static boolean needsBake(SofntFTheme.Variant v) {
        SofntFTheme.WallpaperOptions o = v.wallpaperOptions;
        if (o == null) {
            return false;
        }
        if (SofntFTheme.WallpaperOptions.GRADIENT.equals(o.mode)) {
            SofntFTheme.Gradient g = SofntThemeEdit.gradientOf(v, "chat_wallpaper");
            return g != null && "radial".equals(g.type); // a linear one is drawn by Telegram itself
        }
        return SofntFTheme.WallpaperOptions.IMAGE.equals(o.mode) && v.wallpaper != null && !o.isDefaultLook();
    }
}
