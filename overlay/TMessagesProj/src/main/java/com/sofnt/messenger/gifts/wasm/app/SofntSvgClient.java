package com.sofnt.messenger.gifts.wasm.app;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.graphics.Bitmap;
import android.os.IBinder;
import android.os.Parcel;
import android.os.RemoteException;
import android.os.SystemClock;

import com.sofnt.messenger.gifts.wasm.SvgCheck;
import com.sofnt.messenger.gifts.wasm.SvgRender;

import java.nio.ByteBuffer;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Future;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/** One client per scene load. Use from a background thread, always finish in finally. */
public final class SofntSvgClient {
    // Interrupting a Future cannot interrupt Binder. Bound stuck workers and pending requests too.
    private static final ThreadPoolExecutor IPC = new ThreadPoolExecutor(1, 1, 0,
            TimeUnit.MILLISECONDS, new ArrayBlockingQueue<>(1));
    private final Context context;
    private final SvgRender.Budget budget = new SvgRender.Budget();
    private Link link;

    public SofntSvgClient(Context context) {
        this.context = context.getApplicationContext();
    }

    private final class Link implements ServiceConnection {
        final CountDownLatch ready = new CountDownLatch(1);
        final AtomicBoolean registered = new AtomicBoolean();
        volatile boolean closed;
        volatile IBinder remote;

        @Override
        public void onServiceConnected(ComponentName name, IBinder service) {
            remote = service;
            ready.countDown();
        }

        @Override
        public void onServiceDisconnected(ComponentName name) {
            remote = null;
            ready.countDown();
        }

        IBinder connect() throws Exception {
            if (closed) throw new RemoteException();
            if (!registered.get()) {
                boolean ok = context.bindService(new Intent(context, SofntSvgService.class),
                        this, Context.BIND_AUTO_CREATE);
                registered.set(true);
                if (closed || !ok) {
                    close();
                    throw new RemoteException();
                }
            }
            ready.await();
            IBinder result = remote;
            if (result == null || closed) throw new RemoteException();
            return result;
        }

        void close() {
            closed = true;
            if (registered.getAndSet(false)) {
                try {
                    context.unbindService(this);
                } catch (RuntimeException ignored) {}
            }
        }
    }

    public void finish() {
        if (link != null) link.close();
        link = null;
    }

    public Bitmap render(byte[] svg, int w, int h) {
        int size = SvgRender.size(w, h);
        if (size == 0 || svg == null || svg.length == 0 || svg.length > SvgCheck.MAX_BYTES) return null;
        long ms = budget.allowance(SystemClock.elapsedRealtime());
        if (ms == 0) return null;
        if (link == null) link = new Link();
        Link current = link;
        Future<byte[]> task = null;
        try {
            task = IPC.submit(() -> fetch(current.connect(), svg, w, h, size));
            byte[] pixels = task.get(ms, TimeUnit.MILLISECONDS);
            if (pixels == null) return null; // ordinary rejection, not a process death
            Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            b.copyPixelsFromBuffer(ByteBuffer.wrap(pixels));
            return b;
        } catch (Exception failure) {
            if (task != null) task.cancel(true);
            IPC.purge();
            budget.failed();
            finish();
            if (failure instanceof InterruptedException) Thread.currentThread().interrupt();
            return null;
        }
    }

    private static byte[] fetch(IBinder remote, byte[] svg, int w, int h, int size) throws Exception {
        long id;
        Parcel in = Parcel.obtain(), out = Parcel.obtain();
        try {
            in.writeInterfaceToken(SofntSvgService.TOKEN);
            in.writeInt(w);
            in.writeInt(h);
            in.writeByteArray(svg);
            if (!remote.transact(SofntSvgService.RENDER, in, out, 0) || out.dataAvail() != 8)
                throw new RemoteException();
            id = out.readLong();
            if (id == 0) return null;
        } finally {
            in.recycle();
            out.recycle();
        }
        byte[] pixels = new byte[size];
        for (int offset = 0; offset < size; offset += SvgRender.CHUNK) {
            if (Thread.interrupted()) throw new InterruptedException();
            int n = SvgRender.chunk(size, offset);
            in = Parcel.obtain();
            out = Parcel.obtain();
            try {
                in.writeInterfaceToken(SofntSvgService.TOKEN);
                in.writeLong(id);
                in.writeInt(offset);
                if (!remote.transact(SofntSvgService.READ, in, out, 0) || out.dataAvail() != n + 4)
                    throw new RemoteException();
                byte[] part = new byte[n];
                out.readByteArray(part);
                System.arraycopy(part, 0, pixels, offset, n);
            } finally {
                in.recycle();
                out.recycle();
            }
        }
        return pixels;
    }
}
