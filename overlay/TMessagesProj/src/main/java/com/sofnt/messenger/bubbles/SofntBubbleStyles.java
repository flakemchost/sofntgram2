package com.sofnt.messenger.bubbles;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.util.LruCache;

import com.sofnt.messenger.SofntConfig;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.NotificationCenter;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * FR-22: message bubbles drawn from SVG styles. MessageDrawable.draw() asks draw() first; false means "draw Telegram's own bubble".
 * A style is rendered once per (style, color, mirror, size) into one bitmap on a background thread (resvg) and drawn as a nine-slice.
 * Until the bitmap is ready the normal bubble is drawn, then the chat is redrawn.
 */
public final class SofntBubbleStyles {
    public static final String K_STYLE = "sofnt_bubble_style";     // style id, empty = Telegram's own
    public static final String K_IN = "sofnt_bubble_in";           // RGB
    public static final String K_OUT = "sofnt_bubble_out";
    public static final String K_IN_ON = "sofnt_bubble_in_on";     // true = use K_IN instead of the theme color
    public static final String K_OUT_ON = "sofnt_bubble_out_on";
    public static final String K_SCALE = "sofnt_bubble_scale";     // 30..100, dp per 100 style units

    // text padding of a normal Telegram text bubble (dp): the style is drawn around this
    private static final float PAD_X = 11, PAD_TOP = 8, PAD_BOTTOM = 9;

    private static List<BubbleStyle> styles;
    private static boolean loadTried;
    private static final LruCache<String, Bitmap> cache = new LruCache<>(24);
    private static final Set<String> pending = new HashSet<>();
    private static final ExecutorService exec = Executors.newSingleThreadExecutor();
    private static final Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG);

    private SofntBubbleStyles() {}

    public static synchronized List<BubbleStyle> all() {
        if (styles == null && !loadTried) {
            loadTried = true;
            try {
                styles = BubbleStyle.parse(new String(readAsset("sofnt/bubbles/bubbles.json"), "UTF-8"));
            } catch (Throwable t) {
                styles = new java.util.ArrayList<>();
            }
        }
        return styles == null ? new java.util.ArrayList<>() : styles;
    }

    public static BubbleStyle find(String id) {
        for (BubbleStyle s : all()) {
            if (s.id.equals(id)) {
                return s;
            }
        }
        return null;
    }

    /** The chosen style, or null when none is chosen or resvg is not in the APK. */
    public static BubbleStyle current() {
        String id = SofntConfig.getString(K_STYLE);
        if (id == null || id.isEmpty() || !SofntResvg.available()) {
            return null;
        }
        return find(id);
    }

    public static int scalePercent() {
        int v = SofntConfig.getInt(K_SCALE);
        return v == 0 ? 50 : Math.max(30, Math.min(100, v));
    }

    public static boolean hasCustomColor(boolean out) {
        return SofntConfig.getBoolean(out ? K_OUT_ON : K_IN_ON);
    }

    public static int colorFor(boolean out, int themeColor) {
        return (hasCustomColor(out) ? SofntConfig.getInt(out ? K_OUT : K_IN) : themeColor) & 0xFFFFFF;
    }

    public static boolean mirrored(BubbleStyle s, boolean out) {
        return s.nativeTailRight ? !out : out;
    }

    // ------------------------------------------------------------------ drawing

    /** The hook in MessageDrawable.draw(). Returns true when the bubble was drawn. */
    public static boolean draw(Canvas canvas, Rect bounds, boolean out, boolean textBubble, boolean noTail, int themeColor, int alpha) {
        if (!textBubble) {
            return false;
        }
        BubbleStyle s = current();
        if (s == null) {
            return false;
        }
        float k = scalePercent() / 100f;
        Bitmap t = template(s, colorFor(out, themeColor), mirrored(s, out), ppu(), null);
        if (t == null) {
            return false;
        }
        drawTemplate(canvas, s, t, new RectF(bounds), true, noTail, mirrored(s, out), k, alpha);
        return true;
    }

    /**
     * Draws the nine-slice. When grow is true, rect is the text bubble of Telegram and the style is drawn around it
     * (the style's own text padding minus Telegram's padding is added on each side); otherwise rect is the whole style.
     * noTail: the bubble of a message inside a group has no tail. The column of the style that carries the tail is then
     * replaced by the mirrored plain column, so the bubble is symmetric.
     */
    public static void drawTemplate(Canvas c, BubbleStyle s, Bitmap t, RectF rect, boolean grow, boolean noTail, boolean mirror, float k, int alpha) {
        float dp = AndroidUtilities.density * k;       // pixels per style unit
        // width in style units of the left and right column; without a tail both are the plain column
        int colL = s.nsL, colR = s.nsR;
        if (noTail) {
            if (s.nativeTailRight) { colR = s.nsL; } else { colL = s.nsR; }
        }
        float oL = 0, oT = 0, oR = 0, oB = 0;
        if (grow) {
            float d0 = AndroidUtilities.density;
            float nl = noTail ? (s.nativeTailRight ? s.ciL : s.ciR) : (mirror ? s.ciR : s.ciL);
            float nr = noTail ? nl : (mirror ? s.ciL : s.ciR);
            oL = Math.max(0, nl * dp - PAD_X * d0);
            oR = Math.max(0, nr * dp - PAD_X * d0);
            oT = Math.max(0, s.ciT * dp - PAD_TOP * d0);
            oB = Math.max(0, s.ciB * dp - PAD_BOTTOM * d0);
        }
        RectF d = new RectF(rect.left - oL, rect.top - oT, rect.right + oR, rect.bottom + oB);
        float W = t.getWidth(), H = t.getHeight();
        float fx = W / s.vbW, fy = H / s.vbH;           // bitmap pixels per style unit
        float cl = colL * dp, cr = colR * dp, ct = s.nsT * dp, cb = s.nsB * dp;
        if (cl + cr > d.width()) {
            float f = d.width() / (cl + cr); cl *= f; cr *= f;
        }
        if (ct + cb > d.height()) {
            float f = d.height() / (ct + cb); ct *= f; cb *= f;
        }
        float[] sx = {0, s.nsL * fx, W - s.nsR * fx, W};
        float[] sy = {0, s.nsT * fy, H - s.nsB * fy, H};
        float[] dx = {d.left, d.left + cl, d.right - cr, d.right};
        float[] dy = {d.top, d.top + ct, d.bottom - cb, d.bottom};
        paint.setAlpha(Math.max(0, Math.min(255, alpha)));
        int save = c.save();
        if (mirror) {
            c.scale(-1, 1, d.centerX(), 0);
        }
        Rect src = new Rect();
        RectF dst = new RectF();
        for (int r = 0; r < 3; r++) {
            for (int q = 0; q < 3; q++) {
                // source column: with noTail the tail column takes the plain column and is flipped
                int sq = q;
                boolean flip = false;
                if (noTail && q == 0 && !s.nativeTailRight) { sq = 2; flip = true; }
                if (noTail && q == 2 && s.nativeTailRight) { sq = 0; flip = true; }
                src.set(Math.round(sx[sq]), Math.round(sy[r]), Math.round(sx[sq + 1]), Math.round(sy[r + 1]));
                dst.set(dx[q], dy[r], dx[q + 1], dy[r + 1]);
                if (src.width() > 0 && src.height() > 0 && dst.width() > 0 && dst.height() > 0) {
                    if (flip) {
                        int sv = c.save();
                        c.scale(-1, 1, dst.centerX(), 0);
                        c.drawBitmap(t, src, dst, paint);
                        c.restoreToCount(sv);
                    } else {
                        c.drawBitmap(t, src, dst, paint);
                    }
                }
            }
        }
        c.restoreToCount(save);
        paint.setAlpha(255);
    }

    public static float ppu() {
        return Math.round(AndroidUtilities.density * scalePercent() / 100f * 20f) / 20f; // bitmap pixels per style unit
    }

    // ------------------------------------------------------------------ bitmaps

    /** The ready bitmap, or null: then it is being rendered in the background and onReady (or a chat redraw) follows. */
    public static Bitmap template(BubbleStyle s, int rgb, boolean mirror, float ppu, Runnable onReady) {
        final String key = s.id + "|" + Integer.toHexString(rgb) + "|" + mirror + "|" + ppu;
        synchronized (cache) {
            Bitmap b = cache.get(key);
            if (b != null) {
                return b;
            }
            if (!pending.add(key)) {
                if (onReady != null) {
                    waiters.put(key, onReady);
                }
                return null;
            }
        }
        if (onReady != null) {
            waiters.put(key, onReady);
        }
        exec.execute(() -> {
            Bitmap built = null;
            try {
                built = build(s, rgb, mirror, ppu);
            } catch (Throwable ignored) {
            }
            synchronized (cache) {
                if (built != null) {
                    cache.put(key, built);
                }
                pending.remove(key);
            }
            final Runnable w = waiters.remove(key);
            AndroidUtilities.runOnUIThread(() -> {
                if (w != null) {
                    w.run();
                }
                NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.emojiLoaded);
            });
        });
        return null;
    }

    private static final Map<String, Runnable> waiters = new java.util.concurrent.ConcurrentHashMap<>();

    private static Bitmap build(BubbleStyle s, int rgb, boolean mirror, float ppu) throws Exception {
        int w = Math.max(1, Math.round(s.vbW * ppu)), h = Math.max(1, Math.round(s.vbH * ppu));
        Map<String, Double> nv = new HashMap<>();
        nv.put("--em-depth", 1.0);
        nv.put("--em-grain", 1.0);
        nv.put("--em-v", 1.0);
        nv.put("--em-h", mirror ? -1.0 : 1.0);   // the light stays at the top left after the mirror flip
        nv.put("--gl-b", 0.0);
        nv.put("--gl-1", 0.0);
        nv.put("--gl-2", 0.0);
        nv.put("--gl-3", 0.0);
        Map<String, Integer> tv = new HashMap<>();
        tv.put("--tone-hi", ColorMath.shift(rgb, -.04, .08));
        tv.put("--tone-lo", ColorMath.shift(rgb, 0, -.08));
        tv.put("--tone-deep", ColorMath.shift(rgb, .02, -.15));
        tv.put("--tone-back", ColorMath.shift(rgb, -.16, .17));
        tv.put("--tone-backShade", ColorMath.shift(rgb, -.12, .08));
        Bitmap out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(out);
        boolean any = false;
        for (String layer : s.layers) {
            String svg = new String(readAsset("sofnt/bubbles/" + s.id + "/" + layer + ".svg"), "UTF-8");
            String r = SvgResolver.crop(SvgResolver.resolve(svg, rgb, nv, tv), 0, 0, s.vbW, s.vbH, w, h);
            Bitmap b = SofntResvg.render(r, w, h);
            if (b != null) {
                c.drawBitmap(b, 0, 0, null);
                b.recycle();
                any = true;
            }
        }
        if (!any) {
            out.recycle();
            return null;
        }
        return out;
    }

    private static byte[] readAsset(String path) throws Exception {
        try (InputStream in = ApplicationLoader.applicationContext.getAssets().open(path)) {
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            byte[] buf = new byte[16384];
            int n;
            while ((n = in.read(buf)) > 0) {
                bo.write(buf, 0, n);
            }
            return bo.toByteArray();
        }
    }
}
