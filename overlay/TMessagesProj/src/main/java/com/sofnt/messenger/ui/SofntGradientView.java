package com.sofnt.messenger.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.MotionEvent;
import android.view.View;

import com.sofnt.messenger.theme.SofntFTheme;
import com.sofnt.messenger.theme.SofntGradientMath;

import org.telegram.messenger.AndroidUtilities;

/**
 * FR-50: the gradient constructor. A live drawing of the gradient (same shader as the interface uses), under it a bar with one handle
 * per color stop: drag a handle to move the stop, tap to choose it. For a radial gradient the drawing itself can be dragged to move the center.
 * The view changes the Gradient it was given and calls the listener.
 */
public class SofntGradientView extends View {

    public interface Listener {
        void onGradientChanged();

        void onStopSelected(int index);
    }

    private static final int PREVIEW_DP = 170;
    private static final int BAR_DP = 52;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private SofntFTheme.Gradient gradient;
    private Listener listener;
    private int selected;
    private int dragStop = -1;
    private boolean dragCenter;
    private int backdrop = 0xFF202428;

    public SofntGradientView(Context context) {
        super(context);
        ring.setStyle(Paint.Style.STROKE);
        ring.setStrokeWidth(AndroidUtilities.dp(2.5f));
    }

    public void setGradient(SofntFTheme.Gradient g) {
        gradient = g;
        selected = Math.max(0, Math.min(selected, g == null ? 0 : g.stops.size() - 1));
        invalidate();
    }

    public void setListener(Listener l) {
        listener = l;
    }

    public void setSelected(int index) {
        selected = index;
        invalidate();
    }

    public int getSelected() {
        return selected;
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), AndroidUtilities.dp(PREVIEW_DP + BAR_DP));
    }

    private float previewH() {
        return AndroidUtilities.dp(PREVIEW_DP);
    }

    private float margin() {
        return AndroidUtilities.dp(16);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (gradient == null) {
            return;
        }
        float m = margin();
        float w = getWidth() - 2 * m;
        float h = previewH() - AndroidUtilities.dp(8);
        // the surface under a gradient with transparent stops
        paint.setShader(null);
        paint.setColor(backdrop);
        rect.set(m, AndroidUtilities.dp(4), m + w, AndroidUtilities.dp(4) + h);
        canvas.drawRoundRect(rect, AndroidUtilities.dp(12), AndroidUtilities.dp(12), paint);
        canvas.save();
        canvas.translate(m, AndroidUtilities.dp(4));
        canvas.clipRect(0, 0, w, h);
        paint.setShader(SofntGradientPaint.shader(gradient, w, h));
        canvas.drawRoundRect(new RectF(0, 0, w, h), AndroidUtilities.dp(12), AndroidUtilities.dp(12), paint);
        paint.setShader(null);
        if ("radial".equals(gradient.type)) {
            ring.setColor(0xFFFFFFFF);
            canvas.drawCircle(gradient.centerX * w, gradient.centerY * h, AndroidUtilities.dp(9), ring);
            ring.setColor(0xFF000000);
            canvas.drawCircle(gradient.centerX * w, gradient.centerY * h, AndroidUtilities.dp(12), ring);
        }
        canvas.restore();

        // bar with handles
        float barTop = previewH();
        float barY = barTop + AndroidUtilities.dp(20);
        rect.set(m, barY - AndroidUtilities.dp(3), m + w, barY + AndroidUtilities.dp(3));
        paint.setShader(new android.graphics.LinearGradient(m, 0, m + w, 0, stopColors(), stopPositions(), android.graphics.Shader.TileMode.CLAMP));
        canvas.drawRoundRect(rect, AndroidUtilities.dp(3), AndroidUtilities.dp(3), paint);
        paint.setShader(null);
        for (int i = 0; i < gradient.stops.size(); i++) {
            SofntFTheme.Stop s = gradient.stops.get(i);
            float x = m + s.pos * w;
            paint.setColor(i == selected ? 0xFFFFFFFF : 0xFFB0B0B0);
            canvas.drawCircle(x, barY, AndroidUtilities.dp(i == selected ? 15 : 13), paint);
            paint.setColor(0xFF000000 | s.color);
            canvas.drawCircle(x, barY, AndroidUtilities.dp(i == selected ? 12 : 10), paint);
        }
    }

    private int[] stopColors() {
        int[] c = new int[gradient.stops.size()];
        java.util.List<SofntFTheme.Stop> s = SofntGradientMath.sorted(gradient, SofntFTheme.MAX_STOPS);
        for (int i = 0; i < c.length; i++) {
            c[i] = 0xFF000000 | s.get(i).color;
        }
        return c;
    }

    private float[] stopPositions() {
        float[] p = new float[gradient.stops.size()];
        java.util.List<SofntFTheme.Stop> s = SofntGradientMath.sorted(gradient, SofntFTheme.MAX_STOPS);
        for (int i = 0; i < p.length; i++) {
            p[i] = s.get(i).pos;
        }
        return p;
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        if (gradient == null) {
            return false;
        }
        float m = margin();
        float w = getWidth() - 2 * m;
        float x = e.getX(), y = e.getY();
        switch (e.getAction()) {
            case MotionEvent.ACTION_DOWN:
                getParent().requestDisallowInterceptTouchEvent(true);
                dragStop = -1;
                dragCenter = false;
                if (y >= previewH()) {
                    float best = AndroidUtilities.dp(28);
                    for (int i = 0; i < gradient.stops.size(); i++) {
                        float d = Math.abs(m + gradient.stops.get(i).pos * w - x);
                        if (d < best) {
                            best = d;
                            dragStop = i;
                        }
                    }
                    if (dragStop >= 0) {
                        selected = dragStop;
                        if (listener != null) {
                            listener.onStopSelected(selected);
                        }
                        invalidate();
                    }
                } else if ("radial".equals(gradient.type)) {
                    dragCenter = true;
                    moveCenter(x, y, m, w);
                }
                return true;
            case MotionEvent.ACTION_MOVE:
                if (dragStop >= 0) {
                    gradient.stops.get(dragStop).pos = Math.max(0f, Math.min(1f, (x - m) / w));
                    changed();
                } else if (dragCenter) {
                    moveCenter(x, y, m, w);
                }
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                if ((dragStop >= 0 || dragCenter) && listener != null) {
                    listener.onStopSelected(selected); // the drag is over: the screen reads the new values
                }
                dragStop = -1;
                dragCenter = false;
                return true;
            default:
                return true;
        }
    }

    private void moveCenter(float x, float y, float m, float w) {
        float h = previewH() - AndroidUtilities.dp(8);
        gradient.centerX = Math.max(0f, Math.min(1f, (x - m) / w));
        gradient.centerY = Math.max(0f, Math.min(1f, (y - AndroidUtilities.dp(4)) / h));
        changed();
    }

    private void changed() {
        invalidate();
        if (listener != null) {
            listener.onGradientChanged();
        }
    }
}
