package com.sofnt.messenger.parallax;

import android.animation.ValueAnimator;
import android.graphics.Canvas;
import android.view.View;
import android.view.animation.DecelerateInterpolator;

import com.sofnt.messenger.SofntConfig;
import com.sofnt.messenger.SofntKeys;
import com.sofnt.messenger.scene3d.Sofnt3dBackground;

/**
 * FR-24: state of the scroll parallax of one chat background. SizeNotifierFrameLayout (patched by sofnt/prepare.py) owns one;
 * ChatActivity tells it how far the list scrolled (scroll) and when scrolling stopped (release). With the 2D parallax the background
 * view draws between begin() and end(); with the 3D background (Sofnt3dBackground) the same shift turns the camera instead.
 * Only the main thread touches it.
 */
public final class SofntParallaxDriver {
    private float shift;
    private float lastMax = 1f;
    private ValueAnimator back;

    public void scroll(View background, int dy) {
        if (background == null) {
            return;
        }
        boolean three = Sofnt3dBackground.isActive();
        if (!SofntConfig.getBoolean(SofntKeys.PARALLAX_ENABLED) && !three) {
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
        // the 3D background always uses the full range: its own angle setting says how far the camera may turn
        float max = SofntParallax.maxShift(background.getHeight(), three ? 100 : SofntConfig.getInt(SofntKeys.PARALLAX_STRENGTH));
        lastMax = max;
        float next = SofntParallax.next(shift, dy, max);
        if (next != shift) {
            shift = next;
            if (three) {
                turnCamera(background);
            } else {
                background.invalidate();
            }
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
            if (Sofnt3dBackground.isActive()) {
                turnCamera(background);
            } else {
                background.invalidate();
            }
        });
        back.start();
    }

    private void turnCamera(View background) {
        float n = lastMax > 0f ? shift / lastMax : 0f; // -1 .. 1
        float angle = (float) Math.toRadians(SofntConfig.getInt(SofntKeys.SCENE3D_ANGLE));
        Sofnt3dBackground.setPitch(background, n * angle);
    }

    private void stopBack() {
        if (back != null) {
            back.cancel();
            back = null;
        }
    }

    /** Call before drawing the background; true when the canvas was saved and end() must be called. */
    public boolean begin(Canvas canvas, int width, int height) {
        if (shift == 0f || height <= 0 || Sofnt3dBackground.isActive()) {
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
