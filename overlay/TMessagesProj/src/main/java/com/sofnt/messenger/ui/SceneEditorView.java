package com.sofnt.messenger.ui;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;

import com.sofnt.messenger.scene3d.Mat4;
import com.sofnt.messenger.scene3d.Scene3d;
import com.sofnt.messenger.scene3d.SceneEditorEngine;
import com.sofnt.messenger.scene3d.SceneSpec;

import org.telegram.messenger.AndroidUtilities;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * The scene as the chat camera sees it, in a frame of the screen shape. Gestures: one finger on the picked picture moves it along the
 * ray from the camera (or over the screen, in the other mode); one finger elsewhere turns the camera around the middle of the view;
 * two fingers move the camera. There is no zoom. A tap picks a picture (or nothing). The messages are drawn as a fixed pattern:
 * they are on the screen, not in the scene.
 */
public class SceneEditorView extends View {
    public interface Listener {
        void onSelection(String id); // null: nothing picked
        void onChanged();
    }

    private static final int M_NONE = 0, M_ORBIT = 1, M_LAYER = 2, M_PAN = 3, M_IGNORE = 4;
    private static final int MAX_SIDE = 720;

    private final SceneEditorEngine engine;
    private Listener listener;
    private SceneSpec spec = new SceneSpec();
    private Scene3d scene;
    private Map<String, byte[]> images = new java.util.HashMap<>();
    private String selected;
    private boolean rayMode = true;
    private Bitmap frame;
    private final RectF area = new RectF();
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();

    private int mode = M_NONE;
    private boolean moved;
    private float downX, downY, lastX, lastY, lastSpan;
    private final int slop;

    public SceneEditorView(Context context) {
        super(context);
        slop = ViewConfiguration.get(context).getScaledTouchSlop();
        engine = new SceneEditorEngine(b -> {
            frame = b;
            invalidate();
        });
    }

    public void setListener(Listener l) {
        listener = l;
    }

    public SceneSpec spec() {
        return spec;
    }

    public boolean failed() {
        return engine.failed();
    }

    public void release() {
        engine.release();
    }

    public void setData(SceneSpec spec, Scene3d scene, Map<String, byte[]> images) {
        this.spec = spec;
        this.scene = scene;
        this.images = images;
        updateArea(getWidth(), getHeight());
        requestFrame();
        invalidate();
    }

    public void setRayMode(boolean ray) {
        rayMode = ray;
    }

    public boolean rayMode() {
        return rayMode;
    }

    public String selected() {
        return selected;
    }

    private void select(String id) {
        selected = id;
        if (listener != null) {
            listener.onSelection(id);
        }
        invalidate();
    }

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        updateArea(w, h);
        requestFrame();
    }

    private void updateArea(int w, int h) {
        float m = AndroidUtilities.dp(10);
        float aw = w - 2 * m, ah = h - 2 * m;
        float aspect = spec.refAspect;
        if (aw / ah > aspect) {
            aw = ah * aspect;
        } else {
            ah = aw / aspect;
        }
        area.set((w - aw) / 2f, (h - ah) / 2f, (w + aw) / 2f, (h + ah) / 2f);
    }

    // ---------------------------------------------------------------- scene

    private Scene3d.Camera camera() {
        return spec.cameraFor(scene);
    }

    private void requestFrame() {
        if (scene == null || area.width() < 2) {
            return;
        }
        Scene3d.Camera cam = camera();
        SceneEditorEngine.Frame f = new SceneEditorEngine.Frame();
        f.scene = scene;
        f.cam = cam;
        f.view = Mat4.invertRigid(cam.world);
        f.layers = spec.buildLayers(cam, images);
        float scale = Math.min(1f, MAX_SIDE / Math.max(area.width(), area.height()));
        f.w = Math.max(64, Math.round(area.width() * scale));
        f.h = Math.max(64, Math.round(area.height() * scale));
        engine.request(f);
    }

    private void changed() {
        requestFrame();
        invalidate();
        if (listener != null) {
            listener.onChanged();
        }
    }

    /** The user's own camera pose, made from the current camera when there is none yet. */
    private SceneSpec.CameraPose pose() {
        if (spec.camera == null) {
            Scene3d.Camera cam = camera();
            spec.camera = SceneSpec.poseFrom(cam, spec.pivotFor(scene, cam));
        }
        return spec.camera;
    }

    /** factor < 1 brings the camera nearer to the middle of the view, > 1 takes it away. */
    public void zoom(float factor) {
        SceneSpec.CameraPose p = pose();
        p.dist = Math.max(SceneSpec.MIN_T, Math.min(SceneSpec.MAX_T, p.dist * factor));
        changed();
    }

    public void setMoveMode(boolean move) {
        spec.moveMode = move;
        if (listener != null) {
            listener.onChanged();
        }
    }

    public boolean moveMode() {
        return spec.moveMode;
    }

    public void resetCamera() {
        spec.camera = null;
        changed();
    }

    // ---------------------------------------------------------------- pictures

    public String addPicture(byte[] bytes, String ext, float aspect) {
        try {
            Scene3d.Camera cam = camera();
            String id = spec.newLayerId();
            SceneSpec.LayerSpec l = spec.addLayer(id, ext, aspect, cam, spec.pivotFor(scene, cam));
            images.put(l.fileName(), bytes);
            select(id);
            changed();
            return id;
        } catch (java.io.IOException e) {
            return null;
        }
    }

    /** Takes the picked picture out; returns its file name so that the file can be deleted. */
    public String deleteSelected() {
        SceneSpec.LayerSpec l = selected == null ? null : spec.layer(selected);
        if (l == null) {
            return null;
        }
        spec.layers.remove(l);
        images.remove(l.fileName());
        select(null);
        changed();
        return l.fileName();
    }

    public void scaleSelected(float factor) {
        SceneSpec.LayerSpec l = selected == null ? null : spec.layer(selected);
        if (l != null) {
            l.height *= factor;
            SceneSpec.clampLayer(l);
            changed();
        }
    }

    // ---------------------------------------------------------------- projection

    private float[] projection(Scene3d.Camera cam) {
        return Mat4.mul(Mat4.perspective(cam.yfov, spec.refAspect, cam.znear, cam.zfar), Mat4.invertRigid(cam.world));
    }

    /** Screen position of a world point, null when it is behind the camera. */
    private float[] toScreen(float[] pv, float x, float y, float z) {
        float cx = pv[0] * x + pv[4] * y + pv[8] * z + pv[12];
        float cy = pv[1] * x + pv[5] * y + pv[9] * z + pv[13];
        float cw = pv[3] * x + pv[7] * y + pv[11] * z + pv[15];
        if (cw <= 0.0001f) {
            return null;
        }
        return new float[]{area.left + (cx / cw * 0.5f + 0.5f) * area.width(), area.top + (0.5f - cy / cw * 0.5f) * area.height()};
    }

    private float[][] quad(float[] pv, Scene3d.Layer l) {
        float[][] q = new float[4][];
        for (int i = 0; i < 4; i++) {
            q[i] = toScreen(pv, l.corners[i * 3], l.corners[i * 3 + 1], l.corners[i * 3 + 2]);
            if (q[i] == null) {
                return null;
            }
        }
        return q;
    }

    private static boolean inside(float[][] q, float x, float y) {
        boolean pos = false, neg = false;
        for (int i = 0; i < 4; i++) {
            float[] a = q[i], b = q[(i + 1) % 4];
            float cross = (b[0] - a[0]) * (y - a[1]) - (b[1] - a[1]) * (x - a[0]);
            pos |= cross > 0;
            neg |= cross < 0;
        }
        return !(pos && neg);
    }

    /** Id of the nearest picture under the finger, null when there is none. */
    private String hit(float x, float y) {
        Scene3d.Camera cam = camera();
        float[] pv = projection(cam);
        float[] v = Mat4.invertRigid(cam.world);
        List<Scene3d.Layer> layers = spec.buildLayers(cam, images);
        String best = null;
        float bestZ = -Float.MAX_VALUE;
        for (Scene3d.Layer l : layers) {
            float[][] q = quad(pv, l);
            if (q == null || !inside(q, x, y)) {
                continue;
            }
            float z = v[2] * l.corners[0] + v[6] * l.corners[1] + v[10] * l.corners[2] + v[14]; // nearer = larger (closer to 0)
            if (z > bestZ) {
                bestZ = z;
                best = l.id;
            }
        }
        return best;
    }

    // ---------------------------------------------------------------- touch

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN: {
                downX = lastX = e.getX();
                downY = lastY = e.getY();
                moved = false;
                String h = hit(downX, downY);
                mode = h != null && h.equals(selected) ? M_LAYER : M_ORBIT;
                getParent().requestDisallowInterceptTouchEvent(true);
                return true;
            }
            case MotionEvent.ACTION_POINTER_DOWN:
                if (e.getPointerCount() == 2) {
                    mode = M_PAN;
                    lastX = (e.getX(0) + e.getX(1)) / 2f;
                    lastY = (e.getY(0) + e.getY(1)) / 2f;
                    lastSpan = (float) Math.hypot(e.getX(0) - e.getX(1), e.getY(0) - e.getY(1));
                }
                return true;
            case MotionEvent.ACTION_MOVE: {
                if (mode == M_PAN && e.getPointerCount() >= 2) {
                    float cx = (e.getX(0) + e.getX(1)) / 2f, cy = (e.getY(0) + e.getY(1)) / 2f;
                    pan(cx - lastX, cy - lastY);
                    lastX = cx;
                    lastY = cy;
                    float span = (float) Math.hypot(e.getX(0) - e.getX(1), e.getY(0) - e.getY(1));
                    if (lastSpan > 10f && span > 10f) {
                        zoom(lastSpan / span); // fingers apart: nearer
                    }
                    lastSpan = span;
                } else if (e.getPointerCount() == 1 && (mode == M_LAYER || mode == M_ORBIT)) {
                    float x = e.getX(), y = e.getY();
                    if (!moved && Math.hypot(x - downX, y - downY) > slop) {
                        moved = true;
                    }
                    if (moved) {
                        if (mode == M_LAYER) {
                            dragLayer(x - lastX, y - lastY);
                        } else {
                            orbit(x - lastX, y - lastY);
                        }
                    }
                    lastX = x;
                    lastY = y;
                }
                return true;
            }
            case MotionEvent.ACTION_POINTER_UP:
                if (e.getPointerCount() == 2) {
                    mode = M_IGNORE; // the finger that stays does nothing until it is lifted
                    moved = true;
                }
                return true;
            case MotionEvent.ACTION_UP:
                if (!moved && (mode == M_LAYER || mode == M_ORBIT)) {
                    select(hit(downX, downY));
                }
                mode = M_NONE;
                return true;
            case MotionEvent.ACTION_CANCEL:
                mode = M_NONE;
                return true;
            default:
                return true;
        }
    }

    private void orbit(float dx, float dy) {
        SceneSpec.CameraPose p = pose();
        p.yaw -= dx * 0.006f;
        p.pitch = Math.max(-1.45f, Math.min(1.45f, p.pitch + dy * 0.006f));
        changed();
    }

    private void pan(float dx, float dy) {
        SceneSpec.CameraPose p = pose();
        Scene3d.Camera cam = camera();
        float unit = 2f * p.dist * (float) Math.tan(p.yfov / 2) / Math.max(1f, area.height());
        float[] w = cam.world;
        for (int k = 0; k < 3; k++) {
            p.pivot[k] += (-w[k] * dx + w[4 + k] * dy) * unit;
        }
        changed();
    }

    private void dragLayer(float dx, float dy) {
        SceneSpec.LayerSpec l = selected == null ? null : spec.layer(selected);
        if (l == null) {
            return;
        }
        if (rayMode) {
            l.t *= (float) Math.exp(-dy * 0.005f); // up: farther, down: nearer; sideways does nothing
        } else {
            l.u += dx / (area.width() / 2f);
            l.v -= dy / (area.height() / 2f);
        }
        SceneSpec.clampLayer(l);
        changed();
    }

    // ---------------------------------------------------------------- drawing

    @Override
    protected void onDraw(Canvas canvas) {
        canvas.drawColor(Color.rgb(24, 24, 28));
        canvas.save();
        canvas.clipRect(area);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(Color.rgb(13, 13, 18));
        canvas.drawRect(area, paint);
        if (frame != null) {
            canvas.drawBitmap(frame, null, area, null);
        }
        drawMessages(canvas);
        if (scene != null) {
            Scene3d.Camera cam = camera();
            float[] pv = projection(cam);
            for (Scene3d.Layer l : spec.buildLayers(cam, images)) {
                float[][] q = quad(pv, l);
                if (q == null) {
                    continue;
                }
                path.reset();
                path.moveTo(q[0][0], q[0][1]);
                for (int i = 1; i < 4; i++) {
                    path.lineTo(q[i][0], q[i][1]);
                }
                path.close();
                boolean sel = l.id.equals(selected);
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(AndroidUtilities.dp(sel ? 2.5f : 1f));
                paint.setColor(sel ? Color.rgb(51, 144, 236) : Color.argb(110, 255, 255, 255));
                canvas.drawPath(path, paint);
                if (sel) {
                    paint.setStyle(Paint.Style.FILL);
                    for (int i = 0; i < 4; i++) {
                        canvas.drawCircle(q[i][0], q[i][1], AndroidUtilities.dp(4), paint);
                    }
                }
            }
        }
        canvas.restore();
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(AndroidUtilities.dp(1));
        paint.setColor(Color.argb(160, 255, 255, 255));
        canvas.drawRect(area, paint);
    }

    /** Where messages will be: a fixed pattern on the screen, over the scene. */
    private void drawMessages(Canvas canvas) {
        float w = area.width(), h = area.height();
        float r = AndroidUtilities.dp(10);
        paint.setStyle(Paint.Style.FILL);
        float[][] bubbles = {{0.06f, 0.56f, 0.62f, 0.66f, 0f}, {0.36f, 0.69f, 0.94f, 0.79f, 1f}, {0.06f, 0.82f, 0.50f, 0.92f, 0f}};
        for (float[] b : bubbles) {
            paint.setColor(b[4] == 1f ? Color.argb(120, 51, 144, 236) : Color.argb(110, 255, 255, 255));
            canvas.drawRoundRect(area.left + b[0] * w, area.top + b[1] * h, area.left + b[2] * w, area.top + b[3] * h, r, r, paint);
        }
    }
}
