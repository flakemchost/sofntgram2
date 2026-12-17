package com.sofnt.messenger.gifts.wasm.app;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.os.IBinder;
import android.os.Parcel;

import com.sofnt.messenger.gifts.wasm.GiftSkinFiles;

import org.telegram.messenger.ApplicationLoader;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.security.MessageDigest;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/** The app side of the sandbox. Every method that talks to it blocks: never call them on the main thread. */
public final class SofntWasmClient {
    private SofntWasmClient() {}

    /** One thread for all sandbox work of the screens. */
    public static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor();

    private static final long FILE_MAX = 128 * 1024;
    private static IBinder binder;
    private static ServiceConnection connection;
    private static int generation;
    private static int open;

    public static final class Module {
        private final long handle;
        private final int gen;
        public String error;
        private boolean closed;

        private Module(long handle, int gen, String error) {
            this.handle = handle;
            this.gen = gen;
            this.error = error;
        }

        public boolean ok() {
            return error == null;
        }
    }

    /** For the zip import: null = fine or no sandbox here (then the module is checked when it is loaded). */
    public static final GiftSkinFiles.ModuleChecker CHECKER = (source, kind) -> {
        byte[] r = compileRaw(source, kind);
        return r == null || r[0] == 0 ? null : new String(r, 1, r.length - 1);
    };

    private static synchronized IBinder bind() {
        if (binder != null && binder.isBinderAlive()) return binder;
        unbind();
        final CountDownLatch latch = new CountDownLatch(1);
        final Context context = ApplicationLoader.applicationContext;
        final IBinder[] got = new IBinder[1];
        connection = new ServiceConnection() {
            @Override
            public void onServiceConnected(ComponentName name, IBinder service) {
                got[0] = service;
                latch.countDown();
            }

            @Override
            public void onServiceDisconnected(ComponentName name) {
            }
        };
        try {
            if (context.bindService(new Intent(context, SofntWasmService.class), connection, Context.BIND_AUTO_CREATE)) {
                latch.await(5, TimeUnit.SECONDS);
            }
        } catch (Exception ignore) {
        }
        binder = got[0];
        generation++;
        return binder;
    }

    private static synchronized void unbind() {
        if (connection != null) {
            try {
                ApplicationLoader.applicationContext.unbindService(connection);
            } catch (Exception ignore) {
            }
            connection = null;
        }
        binder = null;
    }

    private interface Writer {
        void write(Parcel p);
    }

    private interface Reader<T> {
        T read(Parcel p);
    }

    /** @return null when there is no sandbox or it died during the call */
    private static synchronized <T> T call(int code, Writer writer, Reader<T> reader) {
        IBinder b = bind();
        if (b == null) return null;
        Parcel data = Parcel.obtain(), reply = Parcel.obtain();
        try {
            writer.write(data);
            if (!b.transact(code, data, reply, 0) || reply.readInt() != 1) return null;
            return reader.read(reply);
        } catch (Exception e) {
            unbind(); // the watchdog or a crash took the process: the next call starts a new one
            return null;
        } finally {
            data.recycle();
            reply.recycle();
        }
    }

    private static byte[] compileRaw(byte[] source, int kind) {
        return call(SofntWasmService.COMPILE, p -> {
            p.writeInt(kind);
            p.writeByteArray(source);
        }, Parcel::createByteArray);
    }

    /** Compiles (once: the result is cached by the checksum of the source and the API version) and instantiates. */
    public static Module open(byte[] source, int kind) {
        try {
            MessageDigest d = MessageDigest.getInstance("SHA-256");
            d.update(("1.0/" + kind + "/").getBytes("UTF-8"));
            StringBuilder hex = new StringBuilder();
            for (byte x : d.digest(source)) hex.append(String.format("%02x", x & 0xFF));
            File dir = new File(ApplicationLoader.applicationContext.getCacheDir(), "sofnt_wasm");
            File cached = new File(dir, hex + ".wasm");
            byte[] wasm = read(cached);
            if (wasm == null) {
                byte[] r = compileRaw(source, kind);
                if (r == null) return new Module(0, 0, "unavailable");
                if (r[0] != 0) return new Module(0, 0, new String(r, 1, r.length - 1));
                wasm = java.util.Arrays.copyOfRange(r, 1, r.length);
                if (dir.isDirectory() || dir.mkdirs()) {
                    try (FileOutputStream out = new FileOutputStream(cached)) {
                        out.write(wasm);
                    } catch (Exception e) {
                        cached.delete();
                    }
                }
            }
            final byte[] module = wasm;
            synchronized (SofntWasmClient.class) {
                Module m = call(SofntWasmService.CREATE, p -> p.writeByteArray(module), p -> {
                    long h = p.readLong();
                    String error = p.readString();
                    return new Module(h, generation, h == 0 ? String.valueOf(error) : null);
                });
                if (m == null) return new Module(0, 0, "unavailable");
                if (m.ok()) open++;
                return m;
            }
        } catch (Exception e) {
            return new Module(0, 0, "unavailable");
        }
    }

    /** @return [next_ms, commands...], or null after setting m.error */
    public static int[] frame(Module m, int timeMs, int[] colors, float[] params, int event, float x, float y) {
        synchronized (SofntWasmClient.class) {
            if (!m.ok()) return null;
            if (m.gen != generation) {
                m.error = "process_restarted";
                return null;
            }
            Object[] r = call(SofntWasmService.FRAME, p -> {
                p.writeLong(m.handle);
                p.writeInt(timeMs);
                p.writeIntArray(colors);
                p.writeFloatArray(params);
                p.writeInt(event);
                p.writeFloat(x);
                p.writeFloat(y);
            }, p -> new Object[]{p.createIntArray(), p.readString()});
            if (r == null) {
                m.error = "time_limit_or_crash";
                return null;
            }
            if (r[0] == null) m.error = String.valueOf(r[1]);
            return (int[]) r[0];
        }
    }

    public static synchronized void close(Module m) {
        if (m == null || m.closed || m.handle == 0) return;
        m.closed = true;
        open--;
        if (m.gen == generation && binder != null) {
            call(SofntWasmService.DESTROY, p -> p.writeLong(m.handle), p -> Boolean.TRUE);
        }
        if (open <= 0) {
            open = 0;
            unbind(); // the sandbox process is not kept when no gift is on the screen
        }
    }

    private static byte[] read(File f) {
        if (!f.isFile() || f.length() == 0 || f.length() > FILE_MAX) return null;
        try (FileInputStream in = new FileInputStream(f)) {
            byte[] b = new byte[(int) f.length()];
            int off = 0, n;
            while (off < b.length && (n = in.read(b, off, b.length - off)) > 0) off += n;
            return off == b.length ? b : null;
        } catch (Exception e) {
            return null;
        }
    }
}
