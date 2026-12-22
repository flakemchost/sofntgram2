package com.sofnt.messenger.gifts.wasm.app;

import android.app.Service;
import android.content.Intent;
import android.os.Binder;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.IBinder;
import android.os.Parcel;
import android.os.Process;
import android.os.RemoteException;

import com.sofnt.messenger.gifts.wasm.GiftWasmNative;

import java.io.FileInputStream;
import java.io.InputStream;

/**
 * The sandbox process: android:isolatedProcess="true", so Android itself gives it no permissions, no network,
 * no app files and no accounts. Only bytes and numbers cross the Binder. A call that hangs kills the process.
 */
public class SofntWasmService extends Service {
    static final int COMPILE = 1, CREATE = 2, FRAME = 3, DESTROY = 4;
    private static final long CALL_LIMIT_MS = 1000, COMPILE_LIMIT_MS = 4000;
    private static final String SUFFIX = ":sofntwasm";

    /** For ApplicationLoader: nothing of the client may start in the sandbox. */
    public static boolean isSandboxProcess() {
        try (InputStream in = new FileInputStream("/proc/self/cmdline")) {
            byte[] b = new byte[256];
            int n = in.read(b), end = 0;
            while (end < n && b[end] != 0) end++;
            String name = new String(b, 0, end, "UTF-8");
            return name.endsWith(SUFFIX) || name.endsWith(":sofntsvg");
        } catch (Exception e) {
            return false;
        }
    }

    private Handler watchdog;
    private final Runnable kill = () -> Process.killProcess(Process.myPid());

    private final Binder binder = new Binder() {
        @Override
        protected boolean onTransact(int code, Parcel data, Parcel reply, int flags) throws RemoteException {
            if (code < COMPILE || code > DESTROY) {
                return super.onTransact(code, data, reply, flags);
            }
            synchronized (this) {
                if (!GiftWasmNative.available()) {
                    reply.writeInt(0);
                    return true;
                }
                reply.writeInt(1);
                watchdog.postDelayed(kill, code == COMPILE ? COMPILE_LIMIT_MS : CALL_LIMIT_MS);
                try {
                    handle(code, data, reply);
                } finally {
                    watchdog.removeCallbacks(kill);
                }
                return true;
            }
        }
    };

    private static void handle(int code, Parcel data, Parcel reply) {
        if (code == COMPILE) {
            int kind = data.readInt();
            reply.writeByteArray(GiftWasmNative.compile(data.createByteArray(), kind));
        } else if (code == CREATE) {
            long handle = GiftWasmNative.create(data.createByteArray());
            reply.writeLong(handle);
            reply.writeString(handle == 0 ? GiftWasmNative.lastError() : null);
        } else if (code == FRAME) {
            long handle = data.readLong();
            int time = data.readInt();
            int[] colors = data.createIntArray();
            float[] params = data.createFloatArray();
            int[] out = GiftWasmNative.frame(handle, time, colors, params, data.readInt(), data.readFloat(), data.readFloat());
            reply.writeIntArray(out);
            reply.writeString(out == null ? GiftWasmNative.lastError() : null);
        } else {
            GiftWasmNative.destroy(data.readLong());
        }
    }

    @Override
    public void onCreate() {
        super.onCreate();
        HandlerThread t = new HandlerThread("sofnt-wasm-watchdog");
        t.start();
        watchdog = new Handler(t.getLooper());
    }

    @Override
    public IBinder onBind(Intent intent) {
        return binder;
    }
}
