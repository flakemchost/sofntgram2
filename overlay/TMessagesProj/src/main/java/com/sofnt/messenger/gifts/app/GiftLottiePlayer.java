package com.sofnt.messenger.gifts.app;

import android.graphics.Canvas;
import android.graphics.RectF;
import android.view.View;

import com.sofnt.messenger.gifts.GiftAnimationTiming;
import com.sofnt.messenger.gifts.GiftMedia;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.Utilities;
import org.telegram.ui.Components.RLottieDrawable;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Random;

/**
 * A TGS (Lottie) skin. It is played by Telegram's own RLottieDrawable, the one that plays stickers.
 * Same rhythm as the other animations: play once, wait 3 to 6 seconds, play again, only while the view is on screen.
 * The file is copied to the cache first, because RLottieDrawable deletes a file that it cannot read.
 */
public final class GiftLottiePlayer {
    private static final Random RANDOM = new Random();

    private final View host;
    private RLottieDrawable drawable;
    private boolean attached;
    private boolean playing;
    private boolean firstRound = true;
    private int token;
    private String sourceKey;
    private long durationMs;

    private final Runnable startRunnable = this::startPlaying;
    private final Runnable endRunnable = this::onEnded;

    public GiftLottiePlayer(View host) {
        this.host = host;
    }

    /** Sets the TGS to play: a file, or the bytes of one. Anything else clears the player. */
    public void setSource(File file, byte[] bytes, int targetPx) {
        boolean tgs = file != null ? file.getName().toLowerCase().endsWith(".tgs") : GiftMedia.detect(bytes) == GiftMedia.Type.TGS;
        if (!tgs) {
            clear();
            return;
        }
        String key = file != null ? file.getAbsolutePath() + "@" + file.lastModified() : "bytes@" + System.identityHashCode(bytes);
        if (key.equals(sourceKey)) {
            return;
        }
        clear();
        sourceKey = key;
        final int mine = ++token;
        Utilities.globalQueue.postRunnable(() -> {
            RLottieDrawable d = null;
            try {
                byte[] data = file != null ? readAll(file) : bytes;
                GiftMedia.Info info = GiftMedia.analyze(data);
                if (info != null && info.width > 0 && info.height > 0) {
                    float scale = (float) targetPx / Math.max(info.width, info.height);
                    int w = Math.max(1, Math.round(info.width * scale));
                    int h = Math.max(1, Math.round(info.height * scale));
                    File copy = cacheCopy(key, data);
                    d = new RLottieDrawable(copy, null, w, h, null, false, null, 0, false);
                }
            } catch (Throwable ignore) {
                d = null;
            }
            final RLottieDrawable result = d;
            AndroidUtilities.runOnUIThread(() -> {
                if (mine == token && result != null) {
                    install(result);
                } else if (result != null) {
                    result.recycle(true);
                }
            });
        });
    }

    private void install(RLottieDrawable d) {
        drawable = d;
        durationMs = Math.max(500, d.getDuration());
        d.setMasterParent(host);
        d.setAllowDecodeSingleFrame(true); // shows the first frame until it plays
        d.setAutoRepeat(2);                // plays once and goes back to the first frame
        firstRound = true;
        host.invalidate();
        if (attached) {
            startPlaying();
        }
    }

    public void clear() {
        token++;
        AndroidUtilities.cancelRunOnUIThread(startRunnable);
        AndroidUtilities.cancelRunOnUIThread(endRunnable);
        stopPlaying();
        if (drawable != null) {
            drawable.recycle(true);
            drawable = null;
        }
        sourceKey = null;
    }

    public void onAttached() {
        attached = true;
        if (drawable != null) {
            startPlaying();
        }
    }

    public void onDetached() {
        attached = false;
        AndroidUtilities.cancelRunOnUIThread(startRunnable);
        AndroidUtilities.cancelRunOnUIThread(endRunnable);
        stopPlaying();
    }

    private void startPlaying() {
        if (!attached || drawable == null || playing) {
            return;
        }
        if (!GiftPlayback.tryAcquire()) {
            scheduleNext(); // no free place now, try again after a while
            return;
        }
        playing = true;
        if (firstRound) {
            firstRound = false;
            drawable.start();
        } else {
            drawable.restart(true);
        }
        AndroidUtilities.runOnUIThread(endRunnable, durationMs + 100);
    }

    private void stopPlaying() {
        if (playing) {
            playing = false;
            GiftPlayback.release();
            if (drawable != null) {
                drawable.stop();
            }
        }
    }

    private void onEnded() {
        if (!playing) {
            return;
        }
        playing = false;
        GiftPlayback.release();
        scheduleNext();
    }

    private void scheduleNext() {
        if (attached) {
            AndroidUtilities.runOnUIThread(startRunnable, GiftAnimationTiming.nextDelay(RANDOM));
        }
    }

    /** Draws the current frame fitted into dst. @return false until the animation is ready */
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

    // ------------------------------------------------------------------ files

    private static byte[] readAll(File f) throws IOException {
        try (InputStream in = new FileInputStream(f)) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[64 * 1024];
            int n;
            while ((n = in.read(buf)) > 0) {
                out.write(buf, 0, n);
            }
            return out.toByteArray();
        }
    }

    private static File cacheCopy(String key, byte[] data) throws IOException {
        File dir = new File(ApplicationLoader.applicationContext.getCacheDir(), "sofnt_tgs");
        if (!dir.isDirectory() && !dir.mkdirs()) {
            throw new IOException("no cache folder");
        }
        File copy = new File(dir, Integer.toHexString(key.hashCode()) + "_" + data.length + ".tgs");
        if (!copy.isFile() || copy.length() != data.length) {
            try (FileOutputStream out = new FileOutputStream(copy)) {
                out.write(data);
            }
        }
        return copy;
    }
}
