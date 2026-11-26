package com.sofnt.messenger.profile;

import com.sofnt.messenger.SofntConfig;

/**
 * Streamer mode (FR-57): one place that decides whether a personal value is shown or replaced by the mask.
 * Applies to real Telegram values and to values changed in SoFntGram alike. Nothing is changed in Telegram
 * and nothing is sent anywhere: this only affects what the screen draws.
 */
public final class StreamerMask {

    public static final String MASK = "•••";

    private StreamerMask() {}

    public static boolean active() {
        return SofntConfig.isStreamerMode();
    }

    public static String text(String real) {
        return active() ? MASK : real;
    }

    public static CharSequence text(CharSequence real) {
        return active() ? MASK : real;
    }
}
