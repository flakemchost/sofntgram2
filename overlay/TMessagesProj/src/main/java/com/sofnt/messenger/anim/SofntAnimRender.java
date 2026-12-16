package com.sofnt.messenger.anim;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.RectF;

import org.telegram.messenger.FileLog;

import java.io.File;
import java.util.HashMap;
import java.util.Map;

/**
 * Draws one SofntAnim on a Canvas: a procedural animation through a Sink that turns shapes into Canvas calls, a frame animation as pictures.
 * Used by the typing indicator (SofntTypingDrawable) and by the preview rows of the animation settings. One instance per drawing place
 * (it keeps paints, not state of the animation: the caller passes the time).
 */
public final class SofntAnimRender {

    private static final int FRAME_MAX_PX = 96;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint bitmapPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Path path = new Path();
    private final RectF rect = new RectF();
    private final CanvasSink sink = new CanvasSink();

    /** frames of every animation, decoded small; dropped when the store changes */
    private static final Map<String, Bitmap[]> FRAME_CACHE = new HashMap<>();
    private static int cacheVersion = -1;

    /** Width in pixels of the animation when it is heightPx high. */
    public static float widthFor(SofntAnim a, float heightPx) {
        if (a != null && SofntAnim.KIND_FRAMES.equals(a.kind)) {
            Bitmap[] fr = frames(a);
            if (fr.length > 0 && fr[0] != null && fr[0].getHeight() > 0) {
                return Math.min(heightPx * 1.6f, heightPx * fr[0].getWidth() / fr[0].getHeight());
            }
        }
        return heightPx * SofntProc.W / SofntProc.H;
    }

    /**
     * @param seconds real time since the animation started (the speed of the animation is applied here)
     * @param left    left edge, centerY the vertical center, heightPx the height of the picture, color the color of the status line
     */
    public void draw(Canvas canvas, SofntAnim a, float seconds, float left, float centerY, float heightPx, int color) {
        if (a == null) {
            return;
        }
        float t = seconds * a.speed;
        if (SofntAnim.KIND_FRAMES.equals(a.kind)) {
            drawFrames(canvas, a, t, left, centerY, heightPx, color);
            return;
        }
        float scale = heightPx / SofntProc.H;
        sink.begin(canvas, left, centerY - heightPx / 2f, scale, color);
        SofntProc.draw(a.proc, t, sink);
    }

    private void drawFrames(Canvas canvas, SofntAnim a, float t, float left, float centerY, float heightPx, int color) {
        Bitmap[] fr = frames(a);
        if (fr.length == 0) {
            return;
        }
        int index = ((int) Math.floor(t * a.fps)) % fr.length;
        if (index < 0) {
            index += fr.length;
        }
        Bitmap b = fr[index];
        if (b == null || b.isRecycled()) {
            return;
        }
        float w = widthFor(a, heightPx);
        rect.set(left, centerY - heightPx / 2f, left + w, centerY + heightPx / 2f);
        bitmapPaint.setColorFilter(a.tint ? new PorterDuffColorFilter(color, PorterDuff.Mode.SRC_IN) : null);
        canvas.drawBitmap(b, null, rect, bitmapPaint);
    }

    private static synchronized Bitmap[] frames(SofntAnim a) {
        int v = SofntAnimStore.version();
        if (v != cacheVersion) {
            FRAME_CACHE.clear();
            cacheVersion = v;
        }
        Bitmap[] fr = FRAME_CACHE.get(a.id);
        if (fr != null) {
            return fr;
        }
        fr = new Bitmap[a.frames.size()];
        for (int i = 0; i < fr.length; i++) {
            try {
                File f = SofntAnimStore.picture(a.frames.get(i));
                if (f == null) {
                    continue;
                }
                BitmapFactory.Options o = new BitmapFactory.Options();
                o.inJustDecodeBounds = true;
                BitmapFactory.decodeFile(f.getAbsolutePath(), o);
                int sample = 1;
                while (o.outWidth / (sample * 2) >= FRAME_MAX_PX && o.outHeight / (sample * 2) >= FRAME_MAX_PX) {
                    sample *= 2;
                }
                o = new BitmapFactory.Options();
                o.inSampleSize = sample;
                fr[i] = BitmapFactory.decodeFile(f.getAbsolutePath(), o);
            } catch (Throwable e) {
                FileLog.e(e);
            }
        }
        FRAME_CACHE.put(a.id, fr);
        return fr;
    }

    // ---------------------------------------------------------------- shapes -> Canvas

    private final class CanvasSink implements SofntProc.Sink {
        private Canvas canvas;
        private float ox, oy, scale;
        private int color;

        void begin(Canvas c, float ox, float oy, float scale, int color) {
            this.canvas = c;
            this.ox = ox;
            this.oy = oy;
            this.scale = scale;
            this.color = color;
        }

        private float x(float u) { return ox + u * scale; }

        private float y(float u) { return oy + u * scale; }

        private Paint fill(float alpha) {
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(color);
            paint.setAlpha(Math.round(Color.alpha(color) * Math.max(0f, Math.min(1f, alpha))));
            return paint;
        }

        private Paint stroke(float width, float alpha) {
            fill(alpha);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(Math.max(1f, width * scale));
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setStrokeJoin(Paint.Join.ROUND);
            return paint;
        }

        @Override
        public void circle(float cx, float cy, float r, float alpha) {
            canvas.drawCircle(x(cx), y(cy), r * scale, fill(alpha));
        }

        @Override
        public void ring(float cx, float cy, float r, float stroke, float alpha) {
            canvas.drawCircle(x(cx), y(cy), r * scale, stroke(stroke, alpha));
        }

        @Override
        public void arc(float cx, float cy, float r, float startDeg, float sweepDeg, float stroke, float alpha) {
            rect.set(x(cx - r), y(cy - r), x(cx + r), y(cy + r));
            canvas.drawArc(rect, startDeg, sweepDeg, false, stroke(stroke, alpha));
        }

        @Override
        public void rect(float l, float t, float r, float b, float radius, float alpha) {
            rect.set(x(l), y(t), x(r), y(b));
            float rr = radius * scale;
            canvas.drawRoundRect(rect, rr, rr, fill(alpha));
        }

        @Override
        public void line(float x1, float y1, float x2, float y2, float width, float alpha) {
            canvas.drawLine(x(x1), y(y1), x(x2), y(y2), stroke(width, alpha));
        }

        @Override
        public void poly(float[] xy, boolean fill, float stroke, float alpha) {
            if (xy.length < 6) {
                return;
            }
            path.reset();
            path.moveTo(x(xy[0]), y(xy[1]));
            for (int i = 2; i + 1 < xy.length; i += 2) {
                path.lineTo(x(xy[i]), y(xy[i + 1]));
            }
            path.close();
            canvas.drawPath(path, fill ? fill(alpha) : stroke(stroke, alpha));
        }
    }
}
