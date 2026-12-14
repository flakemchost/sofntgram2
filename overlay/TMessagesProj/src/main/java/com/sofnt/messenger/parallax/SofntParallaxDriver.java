package com.sofnt.messenger.parallax;

import android.animation.ValueAnimator;
import android.graphics.Canvas;
import android.view.View;
import android.view.animation.DecelerateInterpolator;

import com.sofnt.messenger.SofntConfig;
import com.sofnt.messenger.SofntKeys;

/**
 * FR-24: state of the scroll parallax of one chat background. SizeNotifierFrameLayout (patched by sofnt/prepare.py) owns one;
 * ChatActivity tells it how far the list scrolled (scroll) and when scrolling stopped (release); the background view draws
 * between begin() and end(). Only the main thread touches it.
 */
public final class SofntParallaxDriver {
    private float shift;
    private ValueAnimator back;

    public void scroll(View background, int dy) {
        if (background == null) {
            return;
        }
        if (!SofntConfig.getBoolean(SofntKeys.PARALLAX_ENABLED)) {
            if (shift != 0f) {
                stopBack();
                shift = 0f;
                background.invalidate();
            }
            return;
        }
        if (dy == 0) {
            return;
        }
        stopBack();
        float max = SofntParallax.maxShift(background.getHeight(), SofntConfig.getInt(SofntKeys.PARALLAX_STRENGTH));
        float next = SofntParallax.next(shift, dy, max);
        if (next != shift) {
            shift = next;
            background.invalidate();
        }
    }

    /** The list stopped: the background glides back to its place. */
    public void release(View background) {
        if (background == null || shift == 0f) {
            return;
        }
        stopBack();
        back = ValueAnimator.ofFloat(shift, 0f);
        back.setDuration(450);
        back.setInterpolator(new DecelerateInterpolator(1.6f));
        back.addUpdateListener(a -> {
            shift = (float) a.getAnimatedValue();
            background.invalidate();
        });
        back.start();
    }

    private void stopBack() {
        if (back != null) {
            back.cancel();
            back = null;
        }
    }

    /** Call before drawing the background; true when the canvas was saved and end() must be called. */
    public boolean begin(Canvas canvas, int width, int height) {
        if (shift == 0f || height <= 0) {
            return false;
        }
        float scale = SofntParallax.scaleFor(shift, height);
        canvas.save();
        canvas.translate(0f, shift);
        canvas.scale(scale, scale, width / 2f, height / 2f);
        return true;
    }

    public void end(Canvas canvas, boolean saved) {
        if (saved) {
            canvas.restore();
        }
    }
}
