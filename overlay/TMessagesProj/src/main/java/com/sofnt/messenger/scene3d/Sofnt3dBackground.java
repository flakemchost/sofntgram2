package com.sofnt.messenger.scene3d;

import android.content.Context;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.net.Uri;
import android.os.Handler;
import android.os.HandlerThread;
import android.provider.OpenableColumns;
import android.view.View;

import com.sofnt.messenger.SofntConfig;
import com.sofnt.messenger.SofntKeys;

import org.telegram.messenger.AndroidUtilities;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.lang.ref.WeakReference;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * The 3D chat background: the model picked in settings is drawn by Scene3dRenderer on its own thread, and the chat background view
 * shows the latest picture instead of the wallpaper. The scroll of the chat turns the camera (SofntParallaxDriver calls setPitch).
 * draw() / setPitch() / importModel() are called from the main thread.
 */
public final class Sofnt3dBackground {
    private Sofnt3dBackground() {}

    public static final int OK = 0;
    public static final int ERR_READ = 1;
    public static final int ERR_TOO_BIG = 2;
    public static final int ERR_BAD = 3;
    public static final int ERR_EMPTY = 4;
    public static final int ERR_HEAVY = 5;

    public interface Callback {
        void done(int result); // main thread
    }

    private static final long MAX_BYTES = 50L * 1024 * 1024;
    private static final int MAX_SIDE = 720; // the picture is drawn this small and stretched: soft, but fast

    private static final Object lock = new Object();
    private static HandlerThread thread;
    private static Handler handler;
    private static Scene3dRenderer renderer; // GL thread only
    private static boolean glFailed;

    private static volatile Scene3d scene;        // the model (an empty scene when there is none), null while not loaded
    private static volatile SceneSpec spec = new SceneSpec();
    private static volatile java.util.Map<String, byte[]> images = new java.util.HashMap<>();
    private static volatile int layerCount = -1;  // pictures in the scene, -1: not read yet
    private static volatile int sceneVersion;     // bumped whenever `scene` is replaced
    private static int uploadedVersion = -1;      // GL thread only
    private static volatile boolean loading;
    private static volatile Bitmap latest;
    private static volatile float pitch;
    private static volatile int wantW, wantH;
    private static WeakReference<View> viewRef = new WeakReference<>(null);
    private static final AtomicBoolean pending = new AtomicBoolean();
    private static final Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG);
    private static final Rect dst = new Rect();

    private static Handler handler() {
        synchronized (lock) {
            if (handler == null) {
                thread = new HandlerThread("sofnt-3d");
                thread.start();
                handler = new Handler(thread.getLooper());
            }
            return handler;
        }
    }

    private static File modelFile() {
        return SofntSceneStore.modelFile();
    }

    // ---------------------------------------------------------------- state for settings

    private static volatile int modelPresent = -1; // -1: not checked yet; the check touches the disk, so it is made once

    public static boolean hasModel() {
        String name = SofntConfig.getString(SofntKeys.SCENE3D_MODEL);
        if (name == null || name.isEmpty()) {
            return false;
        }
        if (modelPresent < 0) {
            modelPresent = modelFile().isFile() ? 1 : 0;
        }
        return modelPresent == 1;
    }

    public static String modelName() {
        return hasModel() ? SofntConfig.getString(SofntKeys.SCENE3D_MODEL) : null;
    }

    public static boolean modelHasCamera() {
        return SofntConfig.getBoolean(SofntKeys.SCENE3D_CAM);
    }

    /** True when the 3D background is switched on and there is a model for it. */
    public static boolean isActive() {
        return !glFailed && SofntConfig.getBoolean(SofntKeys.SCENE3D_ENABLED) && hasContent();
    }

    /** A model or at least one picture: something to draw. */
    public static boolean hasContent() {
        if (hasModel()) {
            return true;
        }
        if (layerCount < 0) {
            layerCount = SofntSceneStore.loadSpec().layers.size();
        }
        return layerCount > 0;
    }

    /** The scene was changed (editor, theme): read it again. */
    public static void onSceneChanged() {
        layerCount = -1;
        modelPresent = -1;
        scene = null;
        loading = false;
        latest = null;
        sceneVersion++;
        onSettingsChanged();
    }

    /** Settings changed (switch, model): load the model, or let go of everything when the background is off. */
    public static void onSettingsChanged() {
        if (isActive()) {
            ensureLoaded();
            requestRender();
        } else {
            latest = null;
            scene = null;
            sceneVersion++;
            pending.set(false);
            if (handler != null) {
                handler.post(() -> {
                    if (renderer != null) {
                        renderer.release();
                        renderer = null;
                    }
                    uploadedVersion = -1;
                });
            }
        }
    }

    // ---------------------------------------------------------------- drawing

    /** Draws the 3D picture over the whole view; false when it is not ready (the normal wallpaper is drawn then). */
    public static boolean draw(View view, Canvas canvas) {
        if (!isActive()) {
            return false;
        }
        int w = view.getMeasuredWidth(), h = view.getMeasuredHeight();
        if (w <= 0 || h <= 0) {
            return false;
        }
        if (viewRef.get() != view) {
            viewRef = new WeakReference<>(view);
        }
        if (Math.abs(w * (long) wantH - h * (long) wantW) > 0.05f * w * wantH || wantW == 0) {
            wantW = w;
            wantH = h;
            requestRender();
        }
        ensureLoaded();
        Bitmap b = latest;
        if (b == null) {
            return false;
        }
        dst.set(0, 0, w, h);
        canvas.drawBitmap(b, null, dst, paint);
        return true;
    }

    /** The camera looks up by this angle (radians; negative: down). */
    public static void setPitch(View view, float radians) {
        if (!isActive()) {
            return;
        }
        viewRef = new WeakReference<>(view);
        pitch = radians;
        requestRender();
    }

    // ---------------------------------------------------------------- loading and rendering

    private static void ensureLoaded() {
        if (scene != null || loading || glFailed || !hasContent()) {
            return;
        }
        loading = true;
        handler().post(() -> {
            try {
                SceneSpec sp = SofntSceneStore.loadSpec();
                spec = sp;
                images = SofntSceneStore.readImages(sp);
                layerCount = sp.layers.size();
                scene = SofntSceneStore.loadModelScene();
                sceneVersion++;
            } catch (Throwable t) {
                scene = null;
            }
            loading = false;
            requestRender();
        });
    }

    private static byte[] readFile(File f) throws IOException {
        try (InputStream in = new FileInputStream(f)) {
            ByteArrayOutputStream out = new ByteArrayOutputStream((int) Math.min(f.length(), MAX_BYTES));
            byte[] buf = new byte[64 * 1024];
            int n;
            while ((n = in.read(buf)) > 0) {
                out.write(buf, 0, n);
            }
            return out.toByteArray();
        }
    }

    private static void requestRender() {
        if (scene == null || glFailed) {
            return;
        }
        if (pending.compareAndSet(false, true)) {
            handler().post(Sofnt3dBackground::renderNow);
        }
    }

    private static void renderNow() {
        pending.set(false); // a request that arrives while we draw makes one more run
        Scene3d s = scene;
        int vw = wantW, vh = wantH;
        if (s == null || vw <= 0 || vh <= 0 || !isActive()) {
            return;
        }
        try {
            if (renderer == null) {
                Scene3dRenderer r = new Scene3dRenderer();
                if (!r.init()) {
                    r.release();
                    glFailed = true;
                    return;
                }
                renderer = r;
                uploadedVersion = -1;
            }
            if (uploadedVersion != sceneVersion) {
                renderer.setScene(s);
                uploadedVersion = sceneVersion;
            }
            float scale = Math.min(1f, MAX_SIDE / (float) Math.max(vw, vh));
            SceneSpec sp = spec;
            Scene3d.Camera cam = sp.cameraFor(s);
            float pivot = sp.pivotFor(s, cam);
            // pitch is the turn that the scroll asks for; in the moving mode the same amount becomes a shift of the camera
            float[] view = sp.moveMode ? OrbitCamera.viewMoved(cam, pivot * (float) Math.tan(pitch)) : OrbitCamera.view(cam, pivot, 0f, pitch);
            Bitmap b = renderer.render(Math.max(64, Math.round(vw * scale)), Math.max(64, Math.round(vh * scale)), cam, view, sp.buildLayers(cam, images));
            if (b != null) {
                latest = b;
                View v = viewRef.get();
                if (v != null) {
                    v.postInvalidate();
                }
            }
        } catch (Throwable t) {
            glFailed = true;
        }
    }

    // ---------------------------------------------------------------- importing a model

    /** Reads, checks and keeps a .glb / .obj file and makes it the model. */
    public static void importModel(Context context, Uri uri, Callback callback) {
        handler().post(() -> {
            int result = ERR_READ;
            try {
                byte[] data = read(context, uri);
                if (data == null) {
                    result = ERR_READ;
                } else if (data.length == 0) {
                    result = ERR_TOO_BIG;
                } else {
                    Scene3d s = ObjParser.parseAny(data);
                    if (s.meshes.isEmpty() || s.triangleCount() == 0) {
                        result = ERR_EMPTY;
                    } else {
                        File f = modelFile();
                        File tmp = new File(f.getParentFile(), "model.tmp");
                        try (FileOutputStream out = new FileOutputStream(tmp)) {
                            out.write(data);
                        }
                        if (f.exists()) {
                            f.delete();
                        }
                        if (!tmp.renameTo(f)) {
                            throw new IOException("rename");
                        }
                        SofntConfig.put(SofntKeys.SCENE3D_MODEL, displayName(context, uri));
                        SofntConfig.put(SofntKeys.SCENE3D_CAM, s.camera != null);
                        modelPresent = -1;
                        scene = null; // read again with the pictures and the camera of the scene
                        loading = false;
                        sceneVersion++;
                        latest = null;
                        result = OK;
                    }
                }
            } catch (IOException e) {
                String m = String.valueOf(e.getMessage());
                result = m.contains("too heavy") ? ERR_HEAVY : ERR_BAD;
            } catch (Throwable t) {
                result = ERR_READ;
            }
            final int r = result;
            AndroidUtilities.runOnUIThread(() -> {
                if (r == OK) {
                    ensureLoaded();
                }
                callback.done(r);
            });
        });
    }

    /** null: could not read; a zero-length array: over the size limit. */
    private static byte[] read(Context context, Uri uri) {
        try (InputStream in = context.getContentResolver().openInputStream(uri)) {
            if (in == null) {
                return null;
            }
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[64 * 1024];
            long total = 0;
            int n;
            while ((n = in.read(buf)) > 0) {
                total += n;
                if (total > MAX_BYTES) {
                    return new byte[0];
                }
                out.write(buf, 0, n);
            }
            byte[] all = out.toByteArray();
            return all.length == 0 ? null : all;
        } catch (Throwable t) {
            return null;
        }
    }

    private static String displayName(Context context, Uri uri) {
        try (Cursor c = context.getContentResolver().query(uri, new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (c != null && c.moveToFirst()) {
                String n = c.getString(0);
                if (n != null && !n.isEmpty()) {
                    return n.replace('\t', ' ').replace('\n', ' ');
                }
            }
        } catch (Throwable ignore) {
            // fall through
        }
        String last = uri.getLastPathSegment();
        return last == null ? "model" : last;
    }

    /** Removes the model and switches the background off. */
    public static void removeModel() {
        SofntConfig.put(SofntKeys.SCENE3D_MODEL, "");
        SofntConfig.put(SofntKeys.SCENE3D_CAM, false);
        modelFile().delete();
        modelPresent = -1;
        if (!hasContent()) {
            SofntConfig.put(SofntKeys.SCENE3D_ENABLED, false);
        }
        onSceneChanged();
    }
}
