package com.sofnt.messenger.ping;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.animation.Animator;
import android.graphics.Paint.Style;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;

import com.sofnt.messenger.SofntConfig;
import com.sofnt.messenger.SofntKeys;

import org.telegram.messenger.AndroidUtilities;

import java.util.Random;

/**
 * Tiny ping indicator (FR-49): four rising bars and "42 ms", coloured by quality, on an optional background
 * (opacity, colour and rounding come from the settings, see applyStyle).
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
    private final RectF bgRect = new RectF();
    private final Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint bubblePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Random random = new Random();

    // style, from the settings
    private float baseAlpha = 0.7f;
    private int bgColor;      // ARGB, 0 alpha = no background
    private int bgShape = 50; // percent of the half height

    // motion state, driven by SofntPingMotion
    private float fade = 1f;    // multiplies the opacity: 0 invisible, 1 normal
    private float glitch = 0f;  // 0..1 strength of the glitch effect
    private float bubble = 0f;  // 0..1 soap-bubble outline
    Animator motion;            // the move animation that is running now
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
        bubblePaint.setStyle(Style.STROKE);
        applyStyle(false);
        textPaint.setTextSize(AndroidUtilities.dp(9));
        textPaint.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        textPaint.setShadowLayer(AndroidUtilities.dp(1), 0, 0, 0x99000000);
    }

    /**
     * Reads the look from the settings. The editor shows the indicator fully opaque (fullOpacity), so it can be seen well
     * under the finger.
     */
    public void applyStyle(boolean fullOpacity) {
        final int alphaPct = clampInt(SofntConfig.getInt(SofntKeys.PING_ALPHA), 10, 100);
        baseAlpha = fullOpacity ? 1f : alphaPct / 100f;
        final int bgPct = clampInt(SofntConfig.getInt(SofntKeys.PING_BG_ALPHA), 0, 100);
        bgColor = (Math.round(bgPct * 2.55f) << 24) | (SofntConfig.getInt(SofntKeys.PING_BG_COLOR) & 0xFFFFFF);
        bgShape = clampInt(SofntConfig.getInt(SofntKeys.PING_BG_SHAPE), 0, 100);
        updateAlpha();
        invalidate();
    }

    private static int clampInt(int v, int min, int max) {
        return Math.max(min, Math.min(max, v));
    }

    private void updateAlpha() {
        setAlpha(baseAlpha * fade);
    }

    // properties for the move animations (SofntPingMotion)
    public void setFade(float value) {
        fade = value;
        updateAlpha();
    }

    public void setGlitch(float value) {
        glitch = value;
        invalidate();
    }

    public void setBubble(float value) {
        bubble = value;
        invalidate();
    }

    /** Stops the running move animation and puts the effects back to normal; the position stays where it is. */
    public void cancelMotion() {
        final Animator running = motion;
        motion = null;
        if (running != null) {
            running.cancel();
        }
        resetMotionState();
    }

    void resetMotionState() {
        setScaleX(1f);
        setScaleY(1f);
        setRotation(0f);
        fade = 1f;
        glitch = 0f;
        bubble = 0f;
        updateAlpha();
        invalidate();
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

    private void drawBackground(Canvas canvas) {
        if ((bgColor >>> 24) == 0) {
            return;
        }
        final float inset = AndroidUtilities.dp(2);
        bgRect.set(inset, inset, getWidth() - inset, getHeight() - inset);
        final float radius = bgShape / 100f * (bgRect.height() / 2f);
        bgPaint.setColor(bgColor);
        canvas.drawRoundRect(bgRect, radius, radius, bgPaint);
    }

    /** The bars and the text. forced != 0 paints everything in that colour (glitch ghosts) with the given opacity. */
    private void drawContent(Canvas canvas, int forced, float forcedAlpha) {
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
        final int paintColor = forced != 0 ? forced : color;
        canvas.save();
        canvas.translate(pad, pad);
        final float w = AndroidUtilities.dp(2);
        final float gap = AndroidUtilities.dp(1.5f);
        final float bottom = AndroidUtilities.dp(12) - AndroidUtilities.dp(1.5f);
        for (int i = 0; i < 4; i++) {
            float h = AndroidUtilities.dp(3 + i * 2);
            float left = i * (w + gap);
            rect.set(left, bottom - h, left + w, bottom);
            barPaint.setColor(paintColor);
            barPaint.setAlpha(Math.round((i < lit ? 255 : 70) * (forced != 0 ? forcedAlpha : 1f)));
            canvas.drawRoundRect(rect, w / 2f, w / 2f, barPaint);
        }
        textPaint.setColor(paintColor);
        textPaint.setAlpha(Math.round(255 * (forced != 0 ? forcedAlpha : 1f)));
        textPaint.setShadowLayer(forced != 0 ? 0 : AndroidUtilities.dp(1), 0, 0, 0x99000000);
        canvas.drawText(text, barsWidth() + AndroidUtilities.dp(4), bottom - AndroidUtilities.dp(0.5f), textPaint);
        canvas.restore();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        final int w = getWidth();
        final int h = getHeight();
        if (glitch <= 0.01f) {
            drawBackground(canvas);
            drawContent(canvas, 0, 1f);
        } else {
            final float d = AndroidUtilities.dp(3.5f) * glitch;
            // colour split: a red ghost to the left and a cyan one to the right
            canvas.save();
            canvas.translate(-d, 0);
            drawContent(canvas, 0xFFFF0040, 0.65f);
            canvas.restore();
            canvas.save();
            canvas.translate(d, 0);
            drawContent(canvas, 0xFF00E5FF, 0.65f);
            canvas.restore();
            // the picture itself in horizontal slices, some of them torn sideways
            final int slices = 4;
            for (int i = 0; i < slices; i++) {
                canvas.save();
                canvas.clipRect(0, h * i / (float) slices, w, h * (i + 1) / (float) slices);
                if (random.nextFloat() < 0.6f * glitch) {
                    canvas.translate((random.nextFloat() * 2f - 1f) * d * 1.6f, 0);
                }
                drawBackground(canvas);
                drawContent(canvas, 0, 1f);
                canvas.restore();
            }
        }
        if (bubble > 0.01f) {
            // soap bubble: a thin bright skin around the whole indicator and a small highlight
            final float stroke = AndroidUtilities.dp(1.2f);
            bubblePaint.setStrokeWidth(stroke);
            bubblePaint.setColor(0xFFFFFFFF);
            bubblePaint.setAlpha(Math.round(210 * bubble));
            final float inset = AndroidUtilities.dp(1) + stroke;
            bgRect.set(inset, inset, w - inset, h - inset);
            canvas.drawRoundRect(bgRect, bgRect.height() / 2f, bgRect.height() / 2f, bubblePaint);
            bubblePaint.setAlpha(Math.round(150 * bubble));
            bubblePaint.setStrokeWidth(stroke * 1.6f);
            canvas.drawArc(bgRect.left + bgRect.height() * 0.25f, bgRect.top + stroke * 2f, bgRect.left + bgRect.height() * 0.95f, bgRect.top + bgRect.height() * 0.55f, 200, 60, false, bubblePaint);
        }
    }
}
