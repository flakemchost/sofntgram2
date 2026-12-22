package com.sofnt.messenger.gifts.wasm.app;

import android.app.Service;
import android.content.Intent;
import android.os.Binder;
import android.os.Debug;
import android.os.IBinder;
import android.os.Parcel;
import android.os.Process;
import android.os.RemoteException;

import com.sofnt.messenger.bubbles.SofntResvg;
import com.sofnt.messenger.gifts.wasm.SvgCheck;
import com.sofnt.messenger.gifts.wasm.SvgRender;

import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/** One bounded result slot. A stale reader must never receive another picture's pixels. */
public final class SofntSvgService extends Service {
    static final String TOKEN = "com.sofnt.messenger.svg.v1";
    static final int RENDER = IBinder.FIRST_CALL_TRANSACTION, READ = RENDER + 1;
    private final ScheduledExecutorService timer = Executors.newScheduledThreadPool(2);
    private byte[] pixels;
    private long generation;

    private byte[] guardedRender(byte[] svg, int w, int h) {
        AtomicBoolean active = new AtomicBoolean(true);
        Runnable kill = () -> {
            if (active.compareAndSet(true, false)) Process.killProcess(Process.myPid());
        };
        ScheduledFuture<?> deadline = timer.schedule(kill, SvgRender.WATCHDOG_MS, TimeUnit.MILLISECONDS);
        ScheduledFuture<?> heap = null;
        try {
            heap = timer.scheduleAtFixedRate(() -> {
                if (Debug.getNativeHeapAllocatedSize() >= SvgRender.HEAP_BYTES) kill.run();
            }, 0, 50, TimeUnit.MILLISECONDS);
            return SvgCheck.ok(svg) ? SofntResvg.renderPixels(svg, w, h) : null;
        } finally {
            active.set(false);
            deadline.cancel(false);
            if (heap != null) heap.cancel(false);
        }
    }

    private final Binder binder = new Binder() {
        @Override
        protected synchronized boolean onTransact(int code, Parcel in, Parcel out, int flags)
                throws RemoteException {
            if (code != RENDER && code != READ) return super.onTransact(code, in, out, flags);
            in.enforceInterface(TOKEN);
            if (Binder.getCallingUid() != getApplicationInfo().uid) throw new SecurityException();
            if (out == null) return false;
            if (code == RENDER) {
                pixels = null;
                int w = in.readInt(), h = in.readInt();
                if (SvgRender.size(w, h) != 0 && in.dataAvail() <= SvgCheck.MAX_BYTES + 4) {
                    pixels = guardedRender(in.createByteArray(), w, h);
                }
                out.writeLong(pixels == null ? 0 : ++generation);
            } else {
                long id = in.readLong();
                int offset = in.readInt();
                int n = pixels == null || id != generation ? 0 : SvgRender.chunk(pixels.length, offset);
                if (n == 0) {
                    out.writeByteArray(null);
                } else {
                    out.writeByteArray(pixels, offset, n);
                    if (offset + n == pixels.length) pixels = null;
                }
            }
            return true;
        }
    };

    @Override
    public IBinder onBind(Intent intent) {
        // Never arm a process-killing timer in the application if packaging is wrong.
        return SofntWasmService.isSandboxProcess() ? binder : null;
    }

    @Override
    public void onDestroy() {
        // A client can unbind during native code. Keep both guards until that call exits.
        synchronized (binder) {
            timer.shutdown();
            pixels = null;
        }
        super.onDestroy();
    }
}
