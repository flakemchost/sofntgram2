package com.sofnt.messenger.ui;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;

import com.sofnt.messenger.gifts.GiftLimits;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.Utilities;
import org.telegram.ui.ActionBar.BaseFragment;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;

/** Picking a PNG or GIF from the phone and reading it into memory. */
public final class SofntImagePicker {
    private SofntImagePicker() {}

    public interface Callback {
        void done(byte[] data); // main thread; null when the file could not be read or is too big
    }

    public static void pick(BaseFragment fragment, int requestCode) {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("image/*");
        intent.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{"image/png", "image/gif"});
        fragment.startActivityForResult(intent, requestCode);
    }

    /** Reads the picked file on a background thread, at most as much as the biggest allowed picture. */
    public static void read(Context context, Uri uri, Callback callback) {
        Utilities.globalQueue.postRunnable(() -> {
            byte[] result = null;
            try (InputStream in = context.getContentResolver().openInputStream(uri)) {
                if (in != null) {
                    ByteArrayOutputStream out = new ByteArrayOutputStream();
                    byte[] buf = new byte[32 * 1024];
                    int n;
                    long total = 0;
                    boolean tooBig = false;
                    while ((n = in.read(buf)) > 0) {
                        total += n;
                        if (total > GiftLimits.CARD_GIF_MAX_BYTES) {
                            tooBig = true;
                            break;
                        }
                        out.write(buf, 0, n);
                    }
                    result = tooBig ? null : out.toByteArray();
                }
            } catch (Exception ignore) {
                result = null;
            }
            final byte[] data = result;
            AndroidUtilities.runOnUIThread(() -> callback.done(data));
        });
    }
}
