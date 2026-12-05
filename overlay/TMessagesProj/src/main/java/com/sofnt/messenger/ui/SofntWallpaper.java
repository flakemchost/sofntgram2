package com.sofnt.messenger.ui;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;

import com.sofnt.messenger.theme.SofntFTheme;
import com.sofnt.messenger.theme.SofntThemeEdit;
import com.sofnt.messenger.theme.SofntWallpaperMath;

import java.io.ByteArrayOutputStream;
import java.util.Map;

/**
 * FR-50: renders the wallpaper of a variant (picture with zoom, shift, dimming, opacity; or a radial gradient) into the one picture that
 * Telegram's own theme loader takes. Call off the UI thread. Returns null when the wallpaper needs no rendering (see SofntWallpaperMath.needsBake).
 */
public final class SofntWallpaper {
    private SofntWallpaper() {}

    public static final int W = 720;
    public static final int H = 1280;

    public static byte[] bake(SofntFTheme.Variant v) {
        if (!SofntWallpaperMath.needsBake(v)) {
            return null;
        }
        try {
            Bitmap bmp = render(v, W, H);
            if (bmp == null) {
                return null;
            }
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            // a picture wallpaper is a photo: JPEG; a gradient is smooth: PNG avoids banding
            boolean gradient = SofntFTheme.WallpaperOptions.GRADIENT.equals(v.wallpaperOptions.mode);
            bmp.compress(gradient ? Bitmap.CompressFormat.PNG : Bitmap.CompressFormat.JPEG, 90, out);
            bmp.recycle();
            byte[] data = out.toByteArray();
            return SofntFTheme.imageExt(data) != null ? data : null;
        } catch (Throwable e) {
            return null;
        }
    }

    /** The wallpaper as a bitmap of the given size (for the editor preview too). Null when there is nothing to draw. */
    public static Bitmap render(SofntFTheme.Variant v, int w, int h) {
        SofntFTheme.WallpaperOptions o = v.wallpaperOptions;
        Map<String, Integer> colors = SofntFTheme.resolveFull(v, true);
        Integer base = colors.get("chat_wallpaper");
        int baseColor = base == null ? 0xFF000000 : (0xFF000000 | base);
        Bitmap out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(out);
        canvas.drawColor(baseColor);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG | Paint.DITHER_FLAG);
        if (o != null && SofntFTheme.WallpaperOptions.GRADIENT.equals(o.mode)) {
            SofntFTheme.Gradient g = SofntThemeEdit.gradientOf(v, "chat_wallpaper");
            if (g == null) {
                out.recycle();
                return null;
            }
            paint.setShader(SofntGradientPaint.shader(g, w, h));
            canvas.drawRect(0, 0, w, h, paint);
            return out;
        }
        if (v.wallpaper == null) {
            out.recycle();
            return null;
        }
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        BitmapFactory.decodeByteArray(v.wallpaper, 0, v.wallpaper.length, bounds);
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            out.recycle();
            return null;
        }
        BitmapFactory.Options opts = new BitmapFactory.Options();
        int sample = 1;
        while (bounds.outWidth / (sample * 2) >= w && bounds.outHeight / (sample * 2) >= h) {
            sample *= 2;
        }
        opts.inSampleSize = sample;
        Bitmap pic = BitmapFactory.decodeByteArray(v.wallpaper, 0, v.wallpaper.length, opts);
        if (pic == null) {
            out.recycle();
            return null;
        }
        int scale = o == null ? 100 : o.scale;
        float[] r = SofntWallpaperMath.place(pic.getWidth(), pic.getHeight(), w, h, scale, o == null ? 0 : o.offsetX, o == null ? 0 : o.offsetY);
        paint.setAlpha(o == null ? 255 : Math.round(o.opacity * 2.55f));
        canvas.drawBitmap(pic, null, new RectF(r[0], r[1], r[0] + r[2], r[1] + r[3]), paint);
        pic.recycle();
        if (o != null && o.dim > 0) {
            canvas.drawColor(((int) Math.round(o.dim * 2.55)) << 24);
        }
        return out;
    }
}
