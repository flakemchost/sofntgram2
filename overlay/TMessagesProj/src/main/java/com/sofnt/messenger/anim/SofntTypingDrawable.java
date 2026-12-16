package com.sofnt.messenger.anim;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.PixelFormat;
import android.graphics.drawable.Drawable;
import android.os.SystemClock;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.StatusDrawable;
import org.telegram.ui.Components.TypingDotsDrawable;

/**
 * The "typing" indicator of the status line (FR-23). It takes the place of exteraGram's TypingDotsDrawable (prepare.py swaps the two
 * "new TypingDotsDrawable(true)" in ChatAvatarContainer and Theme). With no animation chosen it hands everything to the stock dots, so
 * nothing changes for a person who does not use it. The choice is read again at every start(), so a change in the settings shows at once.
 */
public class SofntTypingDrawable extends StatusDrawable {

    private static final float BASE_HEIGHT_DP = 14f;
    private static final float MIN_SIZE = 0.5f;
    private static final float MAX_SIZE = 1.4f; // the line of the status is not taller than this

    private final TypingDotsDrawable stock = new TypingDotsDrawable(true);
    private final SofntAnimRender render = new SofntAnimRender();
    private SofntAnim anim;
    private int seenVersion = -1;
    private boolean started;
    private boolean isChat;
    private int color;
    private long startTime;

    public SofntTypingDrawable(boolean createPaint) {
        stock.setCallback(new Callback() {
            @Override
            public void invalidateDrawable(Drawable who) {
                invalidateSelf();
            }

            @Override
            public void scheduleDrawable(Drawable who, Runnable what, long when) {
                scheduleSelf(what, when);
            }

            @Override
            public void unscheduleDrawable(Drawable who, Runnable what) {
                unscheduleSelf(what);
            }
        });
    }

    private void resolve() {
        int v = SofntAnimStore.version();
        if (v != seenVersion) {
            seenVersion = v;
            anim = SofntAnimStore.active();
        }
    }

    private float size() {
        return anim == null ? 1f : Math.max(MIN_SIZE, Math.min(MAX_SIZE, anim.size));
    }

    @Override
    public void setColor(int color) {
        this.color = color;
        stock.setColor(color);
    }

    @Override
    public void setIsChat(boolean value) {
        isChat = value;
        stock.setIsChat(value);
    }

    @Override
    public void start() {
        seenVersion = -1;
        resolve();
        started = true;
        startTime = SystemClock.uptimeMillis();
        if (anim == null) {
            stock.start();
        }
        invalidateSelf();
    }

    @Override
    public void stop() {
        started = false;
        stock.stop();
    }

    @Override
    public void draw(Canvas canvas) {
        resolve();
        if (anim == null) {
            stock.setBounds(getBounds());
            stock.draw(canvas);
            return;
        }
        int c = color != 0 ? color : Theme.chat_statusPaint.getColor();
        float height = AndroidUtilities.dp(BASE_HEIGHT_DP) * size();
        float centerY = getBounds().top + AndroidUtilities.dp(isChat ? 8.5f : 9.3f);
        float seconds = (SystemClock.uptimeMillis() - startTime) / 1000f;
        render.draw(canvas, anim, seconds, getBounds().left, centerY, height, c);
        if (started) {
            invalidateLimited();
        }
    }

    @Override
    public void setAlpha(int alpha) {
    }

    @Override
    public void setColorFilter(ColorFilter cf) {
        stock.setColorFilter(cf);
    }

    @Override
    public int getOpacity() {
        return PixelFormat.TRANSPARENT;
    }

    @Override
    public int getIntrinsicWidth() {
        resolve();
        if (anim == null) {
            return stock.getIntrinsicWidth();
        }
        return Math.round(SofntAnimRender.widthFor(anim, AndroidUtilities.dp(BASE_HEIGHT_DP) * size())) + AndroidUtilities.dp(2);
    }

    @Override
    public int getIntrinsicHeight() {
        return AndroidUtilities.dp(18);
    }
}
