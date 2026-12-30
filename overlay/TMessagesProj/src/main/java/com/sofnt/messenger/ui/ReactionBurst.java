package com.sofnt.messenger.ui;

import android.animation.ValueAnimator;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.os.Build;
import android.os.SystemClock;

import com.sofnt.messenger.SofntConfig;
import com.sofnt.messenger.SofntKeys;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ImageReceiver;

/** One per short chat overlay. The overlay owns frame scheduling and cleanup. */
public final class ReactionBurst {
    private static final int COUNT = 9;
    private final Paint ink = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final RectF bounds = new RectF();
    private final float unit = AndroidUtilities.density;
    private final int style;
    private final double phase = Math.random() * Math.PI * 2;
    private long start = -1;

    public static ReactionBurst create() {
        if (!SofntConfig.getBoolean(SofntKeys.REACTION_BURST)
                || (Build.VERSION.SDK_INT >= 26 && !ValueAnimator.areAnimatorsEnabled())) return null;
        return new ReactionBurst(SofntConfig.getInt(SofntKeys.REACTION_STYLE));
    }

    private ReactionBurst(int choice) {
        style = choice >= 1 && choice <= 3 ? choice : 1 + (int) (Math.random() * 3);
    }

    public void draw(Canvas canvas, float x, float y, ImageReceiver source, int color) {
        long now = SystemClock.uptimeMillis();
        if (start < 0) start = now;
        float t = (now - start) / 850f;
        if (t >= 1f) return;
        // Borrow the current frame for this draw only. Never mutate receiver bounds or playback.
        Bitmap frame = source == null ? null : source.getBitmap();
        boolean loaded = frame != null && !frame.isRecycled();
        ink.setColor(color == 0 ? 0xff729bff : color);
        if (t < .42f) {
            float pulse = t / .42f;
            ink.setStyle(Paint.Style.STROKE);
            ink.setStrokeWidth(unit * (3 - 2 * pulse));
            ink.setAlpha((int) (190 * (1 - pulse)));
            canvas.drawCircle(x, y, unit * (10 + 34 * pulse), ink);
            ink.setStyle(Paint.Style.FILL);
        }
        for (int i = 0; i < COUNT; i++) {
            float p = (t - (i % 3) * .05f) / .9f;
            if (p <= 0 || p >= 1) continue;
            float ease = p * (2 - p);
            float fade = Math.min(1f, Math.min(p * 8, (1 - p) * 3));
            float dx, dy;
            if (style == 2) {
                dx = (i - 4) * 17 * p;
                dy = p * (220 * p - 222 - 24 * (i % 3));
            } else {
                double angle = phase + i * (2 * Math.PI / COUNT);
                if (style == 3) angle += 3.9 * ease;
                float radius = (style == 3 ? p : ease) * (52 + 12 * (i % 3));
                dx = (float) Math.cos(angle) * radius;
                dy = (float) Math.sin(angle) * radius + (style == 1 ? 19 * p * p : -24 * p);
            }
            float cx = x + dx * unit, cy = y + dy * unit;
            float r = unit * (8 + i % 4) * fade;
            ink.setAlpha((int) (255 * fade));
            if (loaded) {
                bounds.set(cx - r, cy - r, cx + r, cy + r);
                canvas.drawBitmap(frame, null, bounds, ink);
            }
            float sx = cx + (loaded ? r : 0), sy = cy - (loaded ? r : 0);
            float a = r * (loaded ? .24f : .52f);
            canvas.drawOval(sx - a, sy - a * .27f, sx + a, sy + a * .27f, ink);
            canvas.drawOval(sx - a * .27f, sy - a, sx + a * .27f, sy + a, ink);
        }
    }
}
