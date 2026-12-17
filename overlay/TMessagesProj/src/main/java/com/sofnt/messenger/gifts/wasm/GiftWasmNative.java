package com.sofnt.messenger.gifts.wasm;

/** libsofntgiftwasm.so (sofnt/giftwasm-jni). On the phone it is only ever loaded inside the isolated sandbox process. */
public final class GiftWasmNative {
    private static boolean tried, ok;

    private GiftWasmNative() {}

    public static synchronized boolean available() {
        if (!tried) {
            tried = true;
            try {
                System.loadLibrary("sofntgiftwasm");
                ok = true;
            } catch (Throwable t) {
                ok = false;
            }
        }
        return ok;
    }

    public static native byte[] compile(byte[] source, int kind);

    public static native long create(byte[] wasm);

    public static native String lastError();

    public static native int[] frame(long handle, int timeMs, int[] colors, float[] params, int eventType, float x, float y);

    public static native void destroy(long handle);
}
