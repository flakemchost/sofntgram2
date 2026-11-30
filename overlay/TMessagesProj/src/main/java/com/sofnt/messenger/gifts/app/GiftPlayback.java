package com.sofnt.messenger.gifts.app;

import com.sofnt.messenger.gifts.GiftAnimationTiming;

/** Places for animations that play at the same moment, shared by every kind of player. Main thread only. */
final class GiftPlayback {
    private GiftPlayback() {}

    private static int active;

    /** @return false when GiftAnimationTiming.MAX_ACTIVE are already playing */
    static boolean tryAcquire() {
        if (active >= GiftAnimationTiming.MAX_ACTIVE) {
            return false;
        }
        active++;
        return true;
    }

    static void release() {
        if (active > 0) {
            active--;
        }
    }
}
