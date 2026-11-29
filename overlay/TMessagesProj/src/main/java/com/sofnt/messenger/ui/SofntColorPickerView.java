package com.sofnt.messenger.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.MotionEvent;
import android.view.View;

import org.telegram.messenger.AndroidUtilities;

/** A rectangle to pick a color (saturation to the right, brightness upwards) and a strip under it for the hue. */
public class SofntColorPickerView extends View {

    public interface Listener {
        void onColorPicked(int rgb);
    }

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint markerPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF square = new RectF();
    private final RectF strip = new RectF();
    private final float[] hsv = {0f, 1f, 1f};
    private Listener listener;
    private int dragging; // 0 none, 1 square, 2 hue strip

    public SofntColorPickerView(Context context) {
        super(context);
        markerPaint.setStyle(Paint.Style.STROKE);
        markerPaint.setStrokeWidth(AndroidUtilities.dp(2.5f));
        markerPaint.setColor(Color.WHITE);
    }

    public void setListener(Listener listener) {
        this.listener = listener;
    }

    public void setColor(int rgb) {
        Color.colorToHSV(0xFF000000 | rgb, hsv);
        invalidate();
    }

    public int getColor() {
        return Color.HSVToColor(hsv) & 0xFFFFFF;
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), AndroidUtilities.dp(220));
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        square.set(0, 0, w, AndroidUtilities.dp(172));
        strip.set(0, AndroidUtilities.dp(190), w, AndroidUtilities.dp(212));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        final float r = AndroidUtilities.dp(8);

        // saturation: white on the left to the pure hue on the right, brightness: clear on top to black at the bottom
        int pure = Color.HSVToColor(new float[]{hsv[0], 1f, 1f});
        paint.setShader(new LinearGradient(square.left, 0, square.right, 0, Color.WHITE, pure, Shader.TileMode.CLAMP));
        canvas.drawRoundRect(square, r, r, paint);
        paint.setShader(new LinearGradient(0, square.top, 0, square.bottom, 0x00000000, 0xFF000000, Shader.TileMode.CLAMP));
        canvas.drawRoundRect(square, r, r, paint);

        int[] hues = new int[7];
        for (int i = 0; i < 7; i++) {
            hues[i] = Color.HSVToColor(new float[]{i * 60f, 1f, 1f});
        }
        paint.setShader(new LinearGradient(strip.left, 0, strip.right, 0, hues, null, Shader.TileMode.CLAMP));
        canvas.drawRoundRect(strip, strip.height() / 2f, strip.height() / 2f, paint);
        paint.setShader(null);

        // markers
        float x = square.left + hsv[1] * square.width();
        float y = square.top + (1f - hsv[2]) * square.height();
        canvas.drawCircle(x, y, AndroidUtilities.dp(9), markerPaint);
        float hx = strip.left + hsv[0] / 360f * strip.width();
        paint.setColor(Color.HSVToColor(new float[]{hsv[0], 1f, 1f}));
        canvas.drawCircle(hx, strip.centerY(), strip.height() / 2f + AndroidUtilities.dp(2), paint);
        canvas.drawCircle(hx, strip.centerY(), strip.height() / 2f + AndroidUtilities.dp(2), markerPaint);
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                if (e.getY() <= square.bottom + AndroidUtilities.dp(8)) {
                    dragging = 1;
                } else if (e.getY() >= strip.top - AndroidUtilities.dp(8)) {
                    dragging = 2;
                } else {
                    dragging = 0;
                }
                if (dragging != 0 && getParent() != null) {
                    getParent().requestDisallowInterceptTouchEvent(true);
                }
                update(e);
                return dragging != 0;
            case MotionEvent.ACTION_MOVE:
                update(e);
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                dragging = 0;
                return true;
        }
        return super.onTouchEvent(e);
    }

    private void update(MotionEvent e) {
        if (dragging == 1) {
            hsv[1] = clamp((e.getX() - square.left) / square.width());
            hsv[2] = 1f - clamp((e.getY() - square.top) / square.height());
        } else if (dragging == 2) {
            hsv[0] = clamp((e.getX() - strip.left) / strip.width()) * 359.99f;
        } else {
            return;
        }
        invalidate();
        if (listener != null) {
            listener.onColorPicked(getColor());
        }
    }

    private static float clamp(float v) {
        return Math.max(0f, Math.min(1f, v));
    }
}
