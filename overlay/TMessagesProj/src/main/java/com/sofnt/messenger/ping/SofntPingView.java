package com.sofnt.messenger.ping;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.view.View;

import org.telegram.messenger.AndroidUtilities;

/**
 * Tiny ping indicator (FR-49): four rising bars and "42 ms", coloured by quality.
 * It never takes touches, so it does not get in the way of the screen under it.
 */
public class SofntPingView extends View {

    public static final int STATE_PING = 0;      // ping is known
    public static final int STATE_UNKNOWN = 1;   // connecting / no measurement yet
    public static final int STATE_OFFLINE = 2;   // waiting for network

    private static final int GREEN = 0xFF4CD964;
    private static final int LIME = 0xFFB5D93C;
    private static final int YELLOW = 0xFFFFCC00;
    private static final int ORANGE = 0xFFFF9500;
    private static final int RED = 0xFFFF3B30;
    private static final int GRAY = 0xFF9AA0A6;

    private final Paint barPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();

    private int state = STATE_UNKNOWN;
    private int pingMs;
    private String text = "";

    public SofntPingView(Context context) {
        super(context);
        setClickable(false);
        setFocusable(false);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        setAlpha(0.7f);
        textPaint.setTextSize(AndroidUtilities.dp(9));
        textPaint.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        textPaint.setShadowLayer(AndroidUtilities.dp(1), 0, 0, 0x99000000);
    }

    public void set(int state, int pingMs) {
        String newText = state == STATE_PING ? pingMs + " ms" : state == STATE_OFFLINE ? "offline" : "\u2026";
        if (this.state == state && this.pingMs == pingMs && newText.equals(text)) {
            return;
        }
        this.state = state;
        this.pingMs = pingMs;
        this.text = newText;
        requestLayout();
        invalidate();
    }

    /** Number of lit bars (1..4) for a ping in milliseconds. */
    static int bars(int ms) {
        return ms <= 60 ? 4 : ms <= 120 ? 3 : ms <= 250 ? 2 : 1;
    }

    static int color(int ms) {
        return ms <= 60 ? GREEN : ms <= 120 ? LIME : ms <= 250 ? YELLOW : ms <= 500 ? ORANGE : RED;
    }

    private int barsWidth() {
        return AndroidUtilities.dp(4 * 2 + 3 * 1.5f);
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        // the width is for the longest text, so the bars do not jump while the number changes
        int textWidth = (int) Math.ceil(textPaint.measureText("999 ms"));
        setMeasuredDimension(barsWidth() + AndroidUtilities.dp(4) + textWidth + AndroidUtilities.dp(2), AndroidUtilities.dp(12));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        final int lit;
        final int color;
        if (state == STATE_PING) {
            lit = bars(pingMs);
            color = color(pingMs);
        } else if (state == STATE_OFFLINE) {
            lit = 0;
            color = RED;
        } else {
            lit = 0;
            color = GRAY;
        }
        final float w = AndroidUtilities.dp(2);
        final float gap = AndroidUtilities.dp(1.5f);
        final float bottom = getMeasuredHeight() - AndroidUtilities.dp(1.5f);
        for (int i = 0; i < 4; i++) {
            float h = AndroidUtilities.dp(3 + i * 2);
            float left = i * (w + gap);
            rect.set(left, bottom - h, left + w, bottom);
            barPaint.setColor(color);
            barPaint.setAlpha(i < lit ? 255 : 70);
            canvas.drawRoundRect(rect, w / 2f, w / 2f, barPaint);
        }
        textPaint.setColor(color);
        canvas.drawText(text, barsWidth() + AndroidUtilities.dp(4), bottom - AndroidUtilities.dp(0.5f), textPaint);
    }
}
