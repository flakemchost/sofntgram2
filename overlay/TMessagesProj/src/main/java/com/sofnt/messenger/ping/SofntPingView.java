package com.sofnt.messenger.ping;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;

import org.telegram.messenger.AndroidUtilities;

/**
 * Tiny ping indicator (FR-49): four rising bars and "42 ms", coloured by quality.
 * It takes touches only to notice a long hold (5 s) that opens the place editor; short touches are
 * swallowed by the small area of the indicator only.
 */
public class SofntPingView extends View {

    public static final int STATE_PING = 0;      // ping is known
    public static final int STATE_UNKNOWN = 1;   // connecting / no measurement yet
    public static final int STATE_OFFLINE = 2;   // waiting for network

    public static final long HOLD_MS = 5000;

    private static final int GREEN = 0xFF4CD964;
    private static final int LIME = 0xFFB5D93C;
    private static final int YELLOW = 0xFFFFCC00;
    private static final int ORANGE = 0xFFFF9500;
    private static final int RED = 0xFFFF3B30;
    private static final int GRAY = 0xFF9AA0A6;

    private final Paint barPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final int slop;
    private final int pad = AndroidUtilities.dp(6); // invisible border: a bigger area to hold

    private int state = STATE_UNKNOWN;
    private int pingMs;
    private String text = "";

    private Runnable onHold;
    private boolean holding;
    private float downX, downY;
    private final Runnable holdRunnable = new Runnable() {
        @Override
        public void run() {
            holding = false;
            if (onHold != null) {
                performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
                onHold.run();
            }
        }
    };

    public SofntPingView(Context context) {
        super(context);
        slop = ViewConfiguration.get(context).getScaledTouchSlop();
        setFocusable(false);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        setAlpha(0.7f);
        textPaint.setTextSize(AndroidUtilities.dp(9));
        textPaint.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        textPaint.setShadowLayer(AndroidUtilities.dp(1), 0, 0, 0x99000000);
    }

    /** Hold 5 seconds on the indicator to run this. Null: the view takes no touches at all. */
    public void setOnHold(Runnable onHold) {
        this.onHold = onHold;
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        if (onHold == null) {
            return false;
        }
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = e.getX();
                downY = e.getY();
                holding = true;
                removeCallbacks(holdRunnable);
                postDelayed(holdRunnable, HOLD_MS);
                return true;
            case MotionEvent.ACTION_MOVE:
                if (holding && (Math.abs(e.getX() - downX) > slop * 2 || Math.abs(e.getY() - downY) > slop * 2)) {
                    cancelHold();
                }
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                cancelHold();
                return true;
            default:
                return true;
        }
    }

    private void cancelHold() {
        holding = false;
        removeCallbacks(holdRunnable);
    }

    @Override
    protected void onDetachedFromWindow() {
        cancelHold();
        super.onDetachedFromWindow();
    }

    public void set(int state, int pingMs) {
        String newText = state == STATE_PING ? pingMs + " ms" : state == STATE_OFFLINE ? "offline" : "\u2026";
        if (this.state == state && this.pingMs == pingMs && newText.equals(text)) {
            return;
        }
        this.state = state;
        this.pingMs = pingMs;
        this.text = newText;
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
        setMeasuredDimension(pad * 2 + barsWidth() + AndroidUtilities.dp(4) + textWidth + AndroidUtilities.dp(2), pad * 2 + AndroidUtilities.dp(12));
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
        canvas.save();
        canvas.translate(pad, pad);
        final float w = AndroidUtilities.dp(2);
        final float gap = AndroidUtilities.dp(1.5f);
        final float bottom = AndroidUtilities.dp(12) - AndroidUtilities.dp(1.5f);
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
        canvas.restore();
    }
}
