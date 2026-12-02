package com.sofnt.messenger.ping;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.view.animation.BounceInterpolator;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.LinearInterpolator;
import android.view.animation.OvershootInterpolator;

import org.telegram.messenger.AndroidUtilities;

import java.util.Random;

/**
 * Move animations of the ping indicator (FR-49). One linear ValueAnimator drives everything; every style is a
 * function of the progress p (0..1) that sets the position, scale, opacity and the glitch / bubble effects of the view.
 * The position is the translation of the view (it is laid out at 0,0 of the window).
 */
public final class SofntPingMotion {

    public static final int SLIDE = 0;   // elastic in-out
    public static final int BLOB = 1;    // the bubble pops here and appears in the new place
    public static final int GLITCH = 2;  // jitter and colour split, jumps in the middle
    public static final int FADE = 3;    // dissolves and appears
    public static final int BOUNCE = 4;  // thrown and falls with a bounce
    public static final int NONE = 5;    // instant
    public static final int COUNT = 6;

    public static final int MIN_MS = 100;
    public static final int MAX_MS = 2000;

    private static final Random RANDOM = new Random();
    private static final OvershootInterpolator OVERSHOOT = new OvershootInterpolator(2.4f);
    private static final BounceInterpolator BOUNCE_INTERPOLATOR = new BounceInterpolator();
    private static final DecelerateInterpolator DECELERATE = new DecelerateInterpolator(1.6f);

    private SofntPingMotion() {}

    /** easeInOutElastic: 0 at 0, 1 at 1, swings around the ends. */
    static float elasticInOut(float t) {
        if (t <= 0f) {
            return 0f;
        }
        if (t >= 1f) {
            return 1f;
        }
        final double c5 = (2 * Math.PI) / 4.5;
        final double s = Math.sin((20 * t - 11.125) * c5);
        return (float) (t < 0.5f ? -(Math.pow(2, 20 * t - 10) * s) / 2 : (Math.pow(2, -20 * t + 10) * s) / 2 + 1);
    }

    private static float lerp(float a, float b, float t) {
        return a + (b - a) * t;
    }

    private static float clamp01(float v) {
        return Math.max(0f, Math.min(1f, v));
    }

    /** Moves the view from where it is now to (toX, toY). Starts from the current picture if an animation is running. */
    public static void move(final SofntPingView view, final float toX, final float toY, final int style, long durationMs) {
        view.cancelMotion();
        final float fromX = view.getTranslationX();
        final float fromY = view.getTranslationY();
        if (style == NONE || style < 0 || style >= COUNT || (fromX == toX && fromY == toY) || !view.isAttachedToWindow()) {
            view.setTranslationX(toX);
            view.setTranslationY(toY);
            return;
        }
        final long ms = Math.max(MIN_MS, Math.min(MAX_MS, durationMs));
        final ValueAnimator animator = ValueAnimator.ofFloat(0f, 1f);
        animator.setInterpolator(new LinearInterpolator());
        animator.setDuration(ms);
        animator.addUpdateListener(a -> {
            if (view.motion == a) {
                apply(view, style, a.getAnimatedFraction(), fromX, fromY, toX, toY);
            }
        });
        animator.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator a) {
                if (view.motion != a) {
                    return; // cancelled: the next animation (or cancelMotion) already took over
                }
                view.motion = null;
                view.resetMotionState();
                view.setTranslationX(toX);
                view.setTranslationY(toY);
            }
        });
        view.motion = animator;
        apply(view, style, 0f, fromX, fromY, toX, toY);
        animator.start();
    }

    private static void apply(SofntPingView v, int style, float p, float fx, float fy, float tx, float ty) {
        switch (style) {
            case SLIDE: {
                final float q = elasticInOut(p);
                v.setTranslationX(lerp(fx, tx, q));
                v.setTranslationY(lerp(fy, ty, q));
                break;
            }
            case BOUNCE: {
                v.setTranslationX(lerp(fx, tx, DECELERATE.getInterpolation(p)));
                v.setTranslationY(lerp(fy, ty, BOUNCE_INTERPOLATOR.getInterpolation(p)));
                break;
            }
            case FADE: {
                final float split = 0.4f;
                if (p < split) {
                    final float u = p / split;
                    v.setTranslationX(fx);
                    v.setTranslationY(fy);
                    v.setFade(1f - u * u);
                    v.setScaleX(1f - 0.1f * u);
                    v.setScaleY(1f - 0.1f * u);
                } else {
                    final float u = (p - split) / (1f - split);
                    v.setTranslationX(tx);
                    v.setTranslationY(ty);
                    v.setFade(1f - (1f - u) * (1f - u));
                    v.setScaleX(0.9f + 0.1f * u);
                    v.setScaleY(0.9f + 0.1f * u);
                }
                break;
            }
            case BLOB: {
                final float split = 0.45f;
                if (p < split) {
                    // the bubble wobbles, swells and pops
                    final float u = p / split;
                    final float wobble = (float) Math.sin(u * Math.PI * 3) * (1f - 0.3f * u);
                    final float swell = 0.45f * u * u * u;
                    v.setTranslationX(fx);
                    v.setTranslationY(fy);
                    v.setScaleX(1f + 0.18f * wobble + swell);
                    v.setScaleY(1f - 0.14f * wobble + swell);
                    v.setBubble(clamp01(u * 2f));
                    v.setFade(1f - u * u * u * u);
                } else {
                    // a new bubble grows in the new place, squashing and stretching, and the skin goes away
                    final float u = (p - split) / (1f - split);
                    final float grow = OVERSHOOT.getInterpolation(u);
                    final float squash = (float) Math.sin(u * Math.PI * 4) * 0.15f * (1f - u);
                    v.setTranslationX(tx);
                    v.setTranslationY(ty);
                    v.setScaleX(Math.max(0f, grow * (1f + squash)));
                    v.setScaleY(Math.max(0f, grow * (1f - squash)));
                    v.setBubble(clamp01(1f - u * 2.5f));
                    v.setFade(clamp01(u * 4f));
                }
                break;
            }
            case GLITCH: {
                final boolean second = p >= 0.5f;
                final float strength = second ? 1f - (p - 0.5f) * 2f : p * 2f;       // grows, jumps, fades away
                final float jitter = AndroidUtilities.dp(7) * strength;
                v.setGlitch(strength);
                v.setFade(strength > 0.35f ? 0.55f + 0.45f * RANDOM.nextFloat() : 1f);
                final float bx = second ? tx : fx;
                final float by = second ? ty : fy;
                v.setTranslationX(bx + (RANDOM.nextFloat() * 2f - 1f) * jitter);
                v.setTranslationY(by + (RANDOM.nextFloat() * 2f - 1f) * jitter * 0.3f);
                break;
            }
            default:
                v.setTranslationX(tx);
                v.setTranslationY(ty);
        }
    }
}
