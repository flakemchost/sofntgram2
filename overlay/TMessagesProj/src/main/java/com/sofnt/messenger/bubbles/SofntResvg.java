package com.sofnt.messenger.bubbles;

import android.graphics.Bitmap;

import java.nio.ByteBuffer;

/** Native resvg (libsofntresvg.so). If the library is not in the APK, available() is false and the app uses Telegram's own bubbles. */
public final class SofntResvg {
    private static boolean tried;
    private static boolean ok;

    private SofntResvg() {}

    public static synchronized boolean available() {
        if (!tried) {
            tried = true;
            try {
                System.loadLibrary("sofntresvg");
                ok = true;
            } catch (Throwable t) {
                ok = false;
            }
        }
        return ok;
    }

    private static native byte[] nativeRender(byte[] svg, int w, int h);

    public static byte[] renderPixels(byte[] svg, int w, int h) {
        if (svg == null || w <= 0 || h <= 0 || !available()) return null;
        try {
            byte[] px = nativeRender(svg, w, h);
            return px != null && px.length == (long) w * h * 4 ? px : null;
        } catch (Throwable t) {
            return null;
        }
    }

    /** Renders the SVG text at w x h pixels; null on any failure. */
    public static Bitmap render(String svg, int w, int h) {
        if (!available() || w <= 0 || h <= 0) {
            return null;
        }
        try {
            byte[] px = renderPixels(svg.getBytes("UTF-8"), w, h);
            if (px == null) {
                return null;
            }
            Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            b.copyPixelsFromBuffer(ByteBuffer.wrap(px));
            return b;
        } catch (Throwable t) {
            return null;
        }
    }
}
