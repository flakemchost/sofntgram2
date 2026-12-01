package com.sofnt.messenger.hide;

import com.sofnt.messenger.SofntConfig;
import com.sofnt.messenger.SofntKeys;

import org.telegram.messenger.AndroidUtilities;

/**
 * Auto-hide of content (FR-79). It only decides whether the main window must be secure (FLAG_SECURE):
 * a secure window is black in the list of recent apps, in screen recording and in screen sharing.
 * The decision is plugged into Telegram's own FlagSecureReason in LaunchActivity (see prepare.py).
 * Nothing is sent anywhere and nothing inside Telegram changes.
 */
public final class SofntAutoHide {

    private static volatile boolean paused;
    private static Runnable invalidator;

    private SofntAutoHide() {}

    /** Called by LaunchActivity right after its FlagSecureReason is created. */
    public static void bind(Runnable invalidate) {
        invalidator = invalidate;
    }

    /** The window must be secure right now. */
    public static boolean shouldSecure() {
        if (SofntConfig.getBoolean(SofntKeys.AUTOHIDE_ALWAYS)) {
            return true;
        }
        return paused && SofntConfig.getBoolean(SofntKeys.AUTOHIDE_RECENTS);
    }

    /** onPause / onResume of the main activity. */
    public static void setPaused(boolean value) {
        paused = value;
        refresh();
    }

    /** Call after a setting changed. */
    public static void refresh() {
        final Runnable r = invalidator;
        if (r == null) {
            return;
        }
        if (android.os.Looper.myLooper() == android.os.Looper.getMainLooper()) {
            r.run();
        } else {
            AndroidUtilities.runOnUIThread(r);
        }
    }
}
