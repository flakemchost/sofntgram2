package com.sofnt.messenger.gifts.app;

import android.graphics.BitmapFactory;

import com.sofnt.messenger.gifts.GiftImages;
import com.sofnt.messenger.gifts.LocalGiftRepository;

import org.telegram.messenger.ApplicationLoader;

import java.io.File;

/** The Android side of the gift storage: where the local "server" folder lives and how image sizes are read. */
public final class SofntGifts {
    private SofntGifts() {}

    private static LocalGiftRepository repo;

    /** Gifts on this device, in the layout of the future server. Until the server exists this is the only place gifts live. */
    public static synchronized LocalGiftRepository repo() {
        if (repo == null) {
            repo = new LocalGiftRepository(new File(ApplicationLoader.applicationContext.getFilesDir(), "sofnt_server"));
        }
        return repo;
    }

    public static final GiftImages.ImageProbe PROBE = data -> {
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        BitmapFactory.decodeByteArray(data, 0, data.length, o);
        return o.outWidth > 0 && o.outHeight > 0 ? new int[]{o.outWidth, o.outHeight} : null;
    };
}
