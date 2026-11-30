package com.sofnt.messenger.gifts.app;

import android.graphics.Canvas;
import android.graphics.ImageDecoder;
import android.graphics.RectF;
import android.graphics.drawable.Animatable;
import android.graphics.drawable.Animatable2;
import android.graphics.drawable.AnimatedImageDrawable;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.os.SystemClock;
import android.view.View;

import androidx.annotation.RequiresApi;

import com.sofnt.messenger.gifts.GiftAnimationTiming;
import com.sofnt.messenger.gifts.GiftMedia;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.Utilities;

import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.Locale;
import java.util.Random;

/**
 * A GIF of a gift that plays once, waits 3 to 6 seconds (a random time each round) and plays again, as long as its view is on screen.
 *  - Needs Android 9 or newer. On older phones nothing animates and the first frame is shown.
 *  - Only views that are attached to the window play, and at most GiftAnimationTiming.MAX_ACTIVE at a time.
 *  - The GIF is decoded at a reduced size, so a 1000 px animation does not cost 1000 px of memory per frame.
 * The view calls onAttached() and onDetached() from its own callbacks, and draw() from onDraw().
 */
public final class GiftAnimatedImage {
    private static final Random RANDOM = new Random();

    private final View host;
    private Drawable drawable;
    private boolean attached;
    private boolean playing;
    private int token;

    private String sourceKey;
    private File sourceFile;
    private byte[] sourceBytes;
    private int sourceTarget;
    private boolean reloaded;

    private final Runnable startRunnable = this::startPlaying;

    private final Drawable.Callback drawableCallback = new Drawable.Callback() {
        @Override
        public void invalidateDrawable(Drawable who) {
            host.invalidate();
        }

        @Override
        public void scheduleDrawable(Drawable who, Runnable what, long when) {
            host.postDelayed(what, Math.max(0, when - SystemClock.uptimeMillis()));
        }

        @Override
        public void unscheduleDrawable(Drawable who, Runnable what) {
            host.removeCallbacks(what);
        }
    };

    private final Animatable2.AnimationCallback endCallback = new Animatable2.AnimationCallback() {
        @Override
        public void onAnimationEnd(Drawable d) {
            if (d == drawable) {
                onEnded();
            }
        }
    };

    public GiftAnimatedImage(View host) {
        this.host = host;
    }

    public static boolean supported() {
        return Build.VERSION.SDK_INT >= 28;
    }

    // ------------------------------------------------------------------ source

    /**
     * Sets what to animate: a GIF file or the bytes of a GIF. Anything else (a PNG) clears the animation.
     * Setting the same source again does nothing.
     * @param targetPx the size the picture is shown at, in pixels, the GIF is decoded to about this
     */
    public void setSource(File file, byte[] bytes, int targetPx) {
        if (!supported()) {
            clear();
            return;
        }
        String name = file != null ? file.getName().toLowerCase(Locale.ROOT) : "";
        GiftMedia.Type type = file != null ? null : GiftMedia.detect(bytes);
        boolean animatable = file != null ? name.endsWith(".gif") || name.endsWith(".webp")
                : type == GiftMedia.Type.GIF || type == GiftMedia.Type.WEBP;
        if (!animatable) { // a still WebP is also decoded here, but it does not animate, so the view draws its still picture
            clear();
            return;
        }
        String key = file != null ? file.getAbsolutePath() + "@" + file.lastModified() : "bytes@" + System.identityHashCode(bytes);
        if (key.equals(sourceKey)) {
            return;
        }
        clear();
        sourceKey = key;
        sourceFile = file;
        sourceBytes = bytes;
        sourceTarget = targetPx;
        reloaded = false;
        decode();
    }

    private void decode() {
        final int mine = ++token;
        final File file = sourceFile;
        final byte[] bytes = sourceBytes;
        final int target = sourceTarget;
        Utilities.globalQueue.postRunnable(() -> {
            Drawable d = null;
            try {
                d = Impl.decode(file, bytes, target);
            } catch (Throwable ignore) {
            }
            final Drawable result = d;
            AndroidUtilities.runOnUIThread(() -> {
                if (mine == token && result instanceof Animatable) {
                    install(result);
                }
            });
        });
    }

    private void install(Drawable d) {
        drawable = d;
        d.setCallback(drawableCallback);
        Impl.configure(d, endCallback);
        host.invalidate();
        if (attached) {
            startPlaying();
        }
    }

    /** Forgets the animation and everything scheduled. */
    public void clear() {
        token++;
        AndroidUtilities.cancelRunOnUIThread(startRunnable);
        stopPlaying();
        if (drawable != null) {
            drawable.setCallback(null);
            drawable = null;
        }
        sourceKey = null;
        sourceFile = null;
        sourceBytes = null;
    }

    // ------------------------------------------------------------------ lifecycle of the view

    public void onAttached() {
        attached = true;
        if (drawable != null) {
            startPlaying();
        }
    }

    public void onDetached() {
        attached = false;
        AndroidUtilities.cancelRunOnUIThread(startRunnable);
        stopPlaying();
    }

    // ------------------------------------------------------------------ the rhythm

    private void startPlaying() {
        if (!attached || drawable == null || playing) {
            return;
        }
        if (!GiftPlayback.tryAcquire()) {
            scheduleNext(); // no free place now, try again after a while
            return;
        }
        Animatable a = (Animatable) drawable;
        a.start();
        if (!a.isRunning() && !reloaded) {
            // the drawable did not start again after it had finished: make a fresh one, once
            GiftPlayback.release();
            reloaded = true;
            drawable.setCallback(null);
            drawable = null;
            decode();
            return;
        }
        playing = true;
    }

    private void stopPlaying() {
        if (playing) {
            playing = false;
            GiftPlayback.release();
            if (drawable instanceof Animatable) {
                ((Animatable) drawable).stop();
            }
        }
    }

    private void onEnded() {
        if (!playing) {
            return;
        }
        playing = false;
        GiftPlayback.release();
        reloaded = false;
        scheduleNext();
    }

    private void scheduleNext() {
        if (attached) {
            AndroidUtilities.runOnUIThread(startRunnable, GiftAnimationTiming.nextDelay(RANDOM));
        }
    }

    // ------------------------------------------------------------------ drawing

    /** Draws the current frame fitted into dst. @return false when there is no animation yet (draw the still picture then) */
    public boolean draw(Canvas canvas, RectF dst) {
        if (drawable == null) {
            return false;
        }
        int iw = drawable.getIntrinsicWidth();
        int ih = drawable.getIntrinsicHeight();
        if (iw <= 0 || ih <= 0) {
            return false;
        }
        float scale = Math.min(dst.width() / iw, dst.height() / ih);
        float dw = iw * scale;
        float dh = ih * scale;
        float left = dst.centerX() - dw / 2f;
        float top = dst.centerY() - dh / 2f;
        drawable.setBounds(Math.round(left), Math.round(top), Math.round(left + dw), Math.round(top + dh));
        drawable.draw(canvas);
        return true;
    }

    /** The calls that exist only from Android 9. */
    @RequiresApi(28)
    private static final class Impl {
        static Drawable decode(File file, byte[] bytes, int targetPx) throws IOException {
            ImageDecoder.Source source = file != null ? ImageDecoder.createSource(file) : ImageDecoder.createSource(ByteBuffer.wrap(bytes));
            return ImageDecoder.decodeDrawable(source, (decoder, info, src) -> {
                int w = info.getSize().getWidth();
                int h = info.getSize().getHeight();
                int sample = 1;
                while (w / (sample * 2) >= targetPx && h / (sample * 2) >= targetPx) {
                    sample *= 2;
                }
                decoder.setTargetSampleSize(sample);
            });
        }

        static void configure(Drawable d, Animatable2.AnimationCallback callback) {
            if (d instanceof AnimatedImageDrawable) {
                AnimatedImageDrawable a = (AnimatedImageDrawable) d;
                a.setRepeatCount(0); // play once, the pause and the next round are ours
                a.registerAnimationCallback(callback);
            }
        }
    }
}
