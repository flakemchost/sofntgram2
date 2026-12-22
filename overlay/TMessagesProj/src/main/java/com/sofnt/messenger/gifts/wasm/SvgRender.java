package com.sofnt.messenger.gifts.wasm;

/** Shared bounds for the two ends of the SVG protocol. Times use elapsed realtime. */
public final class SvgRender {
    public static final int SIDE = 512, CHUNK = 192 * 1024;
    public static final int WATCHDOG_MS = 2500, CALL_MS = 4000, GIFT_MS = 8000;
    public static final long HEAP_BYTES = 160L * 1024 * 1024;

    private SvgRender() {}

    public static int size(int w, int h) {
        return w > 0 && h > 0 && w <= SIDE && h <= SIDE ? w * h * 4 : 0;
    }

    public static int chunk(int size, int offset) {
        if (size <= 0 || size > SIDE * SIDE * 4 || offset < 0 || offset >= size
                || offset % CHUNK != 0) return 0;
        return Math.min(CHUNK, size - offset);
    }

    public static final class Budget {
        private long start = -1;
        private int failures;

        public long allowance(long now) {
            if (failures >= 2) return 0;
            if (start < 0) start = now;
            return Math.max(0, Math.min(CALL_MS, GIFT_MS - (now - start)));
        }

        public void failed() {
            failures++;
        }
    }
}
