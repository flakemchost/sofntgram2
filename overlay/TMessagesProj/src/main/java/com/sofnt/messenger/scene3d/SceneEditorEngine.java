package com.sofnt.messenger.scene3d;

import android.graphics.Bitmap;
import android.os.Handler;
import android.os.HandlerThread;

import org.telegram.messenger.AndroidUtilities;

import java.util.List;

/**
 * Renders the scene for the editor on its own thread with its own GL context (the chat background has another one). Frames that arrive
 * while one is being drawn are merged: only the newest is drawn.
 */
public final class SceneEditorEngine {
    public interface Listener {
        void onFrame(Bitmap bitmap); // main thread
    }

    public static final class Frame {
        public Scene3d scene;
        public Scene3d.Camera cam;
        public float[] view;
        public List<Scene3d.Layer> layers;
        public int w, h;
    }

    private final HandlerThread thread = new HandlerThread("sofnt-3d-editor");
    private final Handler handler;
    private final Listener listener;
    private final Object lock = new Object();
    private Frame pending;
    private boolean scheduled;
    private boolean released;
    private boolean failed;
    private Scene3dRenderer renderer; // GL thread only
    private Scene3d uploaded;         // GL thread only

    public SceneEditorEngine(Listener listener) {
        this.listener = listener;
        thread.start();
        handler = new Handler(thread.getLooper());
    }

    public boolean failed() {
        return failed;
    }

    public void request(Frame f) {
        synchronized (lock) {
            if (released) {
                return;
            }
            pending = f;
            if (scheduled) {
                return;
            }
            scheduled = true;
        }
        handler.post(this::run);
    }

    private void run() {
        Frame f;
        synchronized (lock) {
            f = pending;
            pending = null;
            scheduled = false;
        }
        if (f == null || f.scene == null || failed) {
            return;
        }
        try {
            if (renderer == null) {
                Scene3dRenderer r = new Scene3dRenderer();
                if (!r.init()) {
                    r.release();
                    failed = true;
                    return;
                }
                renderer = r;
                uploaded = null;
            }
            if (uploaded != f.scene) {
                renderer.setScene(f.scene);
                uploaded = f.scene;
            }
            Bitmap b = renderer.render(f.w, f.h, f.cam, f.view, f.layers);
            if (b != null) {
                AndroidUtilities.runOnUIThread(() -> {
                    if (!released) {
                        listener.onFrame(b);
                    }
                });
            }
        } catch (Throwable t) {
            failed = true;
        }
    }

    public void release() {
        synchronized (lock) {
            released = true;
            pending = null;
        }
        handler.post(() -> {
            if (renderer != null) {
                renderer.release();
                renderer = null;
            }
            thread.quitSafely();
        });
    }
}
