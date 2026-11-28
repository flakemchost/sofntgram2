package com.sofnt.messenger.gifts.app;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.util.LruCache;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.Utilities;

import java.io.File;

/**
 * Pictures of gifts for the cards. Decoded off the main thread and kept in a small memory cache.
 * A GIF shows its first frame here; playing the animation comes in a later step.
 */
public final class GiftBitmaps {
    private GiftBitmaps() {}

    public interface Callback {
        void done(Bitmap bitmap); // on the main thread, null when the file cannot be read
    }

    private static final LruCache<String, Bitmap> CACHE = new LruCache<String, Bitmap>(12 * 1024 * 1024) {
        @Override
        protected int sizeOf(String key, Bitmap value) {
            return value.getByteCount();
        }
    };

    private static String key(File f, int maxPx) {
        return f.getAbsolutePath() + "@" + f.lastModified() + "@" + maxPx;
    }

    /** @return the picture if it is already in memory, otherwise null */
    public static Bitmap cached(File f, int maxPx) {
        return f == null ? null : CACHE.get(key(f, maxPx));
    }

    public static void load(File f, int maxPx, Callback callback) {
        if (f == null || !f.isFile()) {
            callback.done(null);
            return;
        }
        Utilities.globalQueue.postRunnable(() -> {
            String key = key(f, maxPx);
            Bitmap b = CACHE.get(key);
            if (b == null) {
                b = decode(f, maxPx);
                if (b != null) {
                    CACHE.put(key, b);
                }
            }
            final Bitmap result = b;
            AndroidUtilities.runOnUIThread(() -> callback.done(result));
        });
    }

    private static Bitmap decode(File f, int maxPx) {
        try {
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(f.getAbsolutePath(), o);
            if (o.outWidth <= 0 || o.outHeight <= 0) {
                return null;
            }
            int sample = 1;
            while (o.outWidth / (sample * 2) >= maxPx && o.outHeight / (sample * 2) >= maxPx) {
                sample *= 2;
            }
            BitmapFactory.Options d = new BitmapFactory.Options();
            d.inSampleSize = sample;
            return BitmapFactory.decodeFile(f.getAbsolutePath(), d);
        } catch (Throwable t) {
            return null;
        }
    }
}
