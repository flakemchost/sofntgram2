package com.sofnt.messenger.gifts;

import java.util.Random;

/** The rhythm of animated gifts: play once, wait 3 to 6 seconds, play again. And how many may play at the same time. */
public final class GiftAnimationTiming {
    private GiftAnimationTiming() {}

    public static final int MIN_DELAY_MS = 3000;
    public static final int MAX_DELAY_MS = 6000;

    /** At most this many gifts animate at once, the others stay on their first frame until a place is free. Keeps the phone cool. */
    public static final int MAX_ACTIVE = 8;

    /** A random pause between two plays, from 3000 to 6000 ms. */
    public static int nextDelay(Random random) {
        return MIN_DELAY_MS + random.nextInt(MAX_DELAY_MS - MIN_DELAY_MS + 1);
    }
}
