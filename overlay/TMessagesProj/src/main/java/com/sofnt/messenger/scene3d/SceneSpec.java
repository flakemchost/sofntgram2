package com.sofnt.messenger.scene3d;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * What the user arranged besides the model (2.5D mode and editor): an optional camera of their own and flat pictures. Every picture
 * sits on a ray that starts at the camera and goes through a point of the screen (u, v), at distance t along that ray; moving a
 * picture in depth means changing t only. Saved as scene.json (settings folder and the "scene3d" block of an .ftheme). Pure Java.
 */
public final class SceneSpec {
    public static final int VERSION = 1;
    public static final int MAX_LAYERS = 8;
    private static final Pattern ID = Pattern.compile("[a-z0-9][a-z0-9_-]{0,31}");

    public static final float MIN_T = 0.2f, MAX_T = 500f;
    public static final float MIN_HEIGHT = 0.02f, MAX_HEIGHT = 500f;

    /** The camera as the editor sets it: it looks at the pivot from `dist` away; yaw / pitch say from which side. */
    public static final class CameraPose {
        public float[] pivot = {0f, 0f, 0f};
        public float yaw;
        public float pitch;
        public float dist = 5f;
        public float yfov = (float) Math.toRadians(50);

        public CameraPose copy() {
            CameraPose c = new CameraPose();
            c.pivot = pivot.clone();
            c.yaw = yaw;
            c.pitch = pitch;
            c.dist = dist;
            c.yfov = yfov;
            return c;
        }
    }

    public static final class LayerSpec {
        public String id = "";
        public String ext = "png";
        public float aspect = 1f;  // width / height of the picture
        public float u, v;         // where the ray crosses the screen, -1..1 (0, 0 = the middle)
        public float t = 5f;       // distance from the camera along the ray
        public float height = 1f;  // height of the picture in the scene

        public String fileName() {
            return id + "." + ext;
        }
    }

    /** The camera of the user; null: the one of the model (or an automatic one). */
    public CameraPose camera;
    /** Width / height of the screen that the u, v of the pictures are meant for. */
    public float refAspect = 9f / 16f;
    /** Pivot distance of a scene without a model. */
    public float defaultPivot = 5f;
    /** What scrolling does: false turns the camera around the middle of the view, true moves the camera up and down. */
    public boolean moveMode;
    public final List<LayerSpec> layers = new ArrayList<>();

    public static boolean validId(String id) {
        return id != null && ID.matcher(id).matches();
    }

    public LayerSpec layer(String id) {
        for (LayerSpec l : layers) {
            if (l.id.equals(id)) {
                return l;
            }
        }
        return null;
    }

    private static float clamp(float v, float lo, float hi) {
        return Float.isNaN(v) ? lo : Math.max(lo, Math.min(hi, v));
    }

    public static void clampLayer(LayerSpec l) {
        l.u = clamp(l.u, -1f, 1f);
        l.v = clamp(l.v, -1f, 1f);
        l.t = clamp(l.t, MIN_T, MAX_T);
        l.height = clamp(l.height, MIN_HEIGHT, MAX_HEIGHT);
        l.aspect = clamp(l.aspect, 0.05f, 20f);
    }

    // ---------------------------------------------------------------- camera

    /** Camera for a pose. The camera has no roll: up stays up. */
    public static Scene3d.Camera poseToCamera(CameraPose p) {
        float cy = (float) Math.cos(p.yaw), sy = (float) Math.sin(p.yaw);
        float cp = (float) Math.cos(p.pitch), sp = (float) Math.sin(p.pitch);
        float ex = p.pivot[0] + p.dist * sy * cp, ey = p.pivot[1] + p.dist * sp, ez = p.pivot[2] + p.dist * cy * cp;
        Scene3d.Camera c = new Scene3d.Camera();
        c.world = Mat4.invertRigid(Mat4.lookAt(ex, ey, ez, p.pivot[0], p.pivot[1], p.pivot[2], 0f, 1f, 0f));
        c.yfov = p.yfov;
        c.znear = 0.05f;
        c.zfar = 1000f;
        return c;
    }

    /** The camera that the scene is seen with: the user's own, else the model's, else one looking at the whole model, else a default. */
    public Scene3d.Camera cameraFor(Scene3d scene) {
        if (camera != null) {
            return poseToCamera(camera);
        }
        if (scene == null || (scene.meshes.isEmpty() && scene.camera == null)) {
            CameraPose p = new CameraPose();
            p.pivot = new float[]{0f, 0f, -defaultPivot};
            p.dist = defaultPivot;
            return poseToCamera(p);
        }
        return scene.cameraOrFit();
    }

    /** How far in front of the camera the point is that the camera turns around (and where the messages are). */
    public float pivotFor(Scene3d scene, Scene3d.Camera cam) {
        if (camera != null) {
            return camera.dist;
        }
        if (scene == null || scene.meshes.isEmpty()) {
            return defaultPivot;
        }
        return OrbitCamera.pivotDistance(scene, cam);
    }

    /** A pose that equals the given camera, so that the editor can start from the camera of the model. */
    public static CameraPose poseFrom(Scene3d.Camera cam, float dist) {
        CameraPose p = new CameraPose();
        float[] w = cam.world;
        float fx = -w[8], fy = -w[9], fz = -w[10];
        p.dist = dist;
        p.pivot = new float[]{w[12] + fx * dist, w[13] + fy * dist, w[14] + fz * dist};
        p.pitch = (float) Math.asin(Math.max(-1f, Math.min(1f, -fy)));
        p.yaw = (float) Math.atan2(-fx, -fz);
        p.yfov = cam.yfov;
        return p;
    }

    // ---------------------------------------------------------------- pictures

    /** Corners of the pictures in the world for the given camera. `images` maps "id.ext" to the encoded picture. */
    public List<Scene3d.Layer> buildLayers(Scene3d.Camera cam, Map<String, byte[]> images) {
        List<Scene3d.Layer> out = new ArrayList<>();
        float[] w = cam.world;
        float[] r = {w[0], w[1], w[2]}, up = {w[4], w[5], w[6]}, f = {-w[8], -w[9], -w[10]};
        float tanV = (float) Math.tan(cam.yfov / 2), tanH = tanV * refAspect;
        for (LayerSpec l : layers) {
            byte[] img = images.get(l.fileName());
            if (img == null) {
                continue;
            }
            float dx = f[0] + r[0] * l.u * tanH + up[0] * l.v * tanV;
            float dy = f[1] + r[1] * l.u * tanH + up[1] * l.v * tanV;
            float dz = f[2] + r[2] * l.u * tanH + up[2] * l.v * tanV;
            float len = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
            float px = w[12] + dx / len * l.t, py = w[13] + dy / len * l.t, pz = w[14] + dz / len * l.t;
            float hw = l.height * l.aspect / 2f, hh = l.height / 2f;
            Scene3d.Layer layer = new Scene3d.Layer();
            layer.id = l.id;
            layer.image = img;
            float[][] k = {{-hw, hh}, {hw, hh}, {hw, -hh}, {-hw, -hh}};
            for (int i = 0; i < 4; i++) {
                layer.corners[i * 3] = px + r[0] * k[i][0] + up[0] * k[i][1];
                layer.corners[i * 3 + 1] = py + r[1] * k[i][0] + up[1] * k[i][1];
                layer.corners[i * 3 + 2] = pz + r[2] * k[i][0] + up[2] * k[i][1];
            }
            out.add(layer);
        }
        return out;
    }

    /** A new picture in the middle of the view, at the distance of the pivot, a third of the view high. */
    public LayerSpec addLayer(String id, String ext, float aspect, Scene3d.Camera cam, float pivotDist) throws IOException {
        if (layers.size() >= MAX_LAYERS || !validId(id) || layer(id) != null) {
            throw new IOException("cannot add picture");
        }
        LayerSpec l = new LayerSpec();
        l.id = id;
        l.ext = ext;
        l.aspect = aspect;
        l.t = pivotDist;
        l.height = 2f * pivotDist * (float) Math.tan(cam.yfov / 2) / 3f;
        clampLayer(l);
        layers.add(l);
        return l;
    }

    public String newLayerId() {
        for (int i = 1; i < 100; i++) {
            String id = "p" + i;
            if (layer(id) == null) {
                return id;
            }
        }
        return "p" + System.nanoTime() % 100000;
    }

    // ---------------------------------------------------------------- json

    private static JSONArray arr(float... v) throws Exception {
        JSONArray a = new JSONArray();
        for (float x : v) {
            a.put((double) x);
        }
        return a;
    }

    public String toJson() {
        try {
            JSONObject o = new JSONObject();
            o.put("version", VERSION);
            o.put("refAspect", (double) refAspect);
            o.put("defaultPivot", (double) defaultPivot);
            o.put("moveMode", moveMode);
            if (camera != null) {
                JSONObject c = new JSONObject();
                c.put("pivot", arr(camera.pivot));
                c.put("yaw", (double) camera.yaw);
                c.put("pitch", (double) camera.pitch);
                c.put("dist", (double) camera.dist);
                c.put("yfov", (double) camera.yfov);
                o.put("camera", c);
            }
            JSONArray la = new JSONArray();
            for (LayerSpec l : layers) {
                JSONObject j = new JSONObject();
                j.put("id", l.id);
                j.put("ext", l.ext);
                j.put("aspect", (double) l.aspect);
                j.put("u", (double) l.u);
                j.put("v", (double) l.v);
                j.put("t", (double) l.t);
                j.put("height", (double) l.height);
                la.put(j);
            }
            o.put("layers", la);
            return o.toString();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    /** Reads scene.json; wrong values are brought into range, pictures with bad ids are dropped. */
    public static SceneSpec fromJson(String text) throws IOException {
        try {
            JSONObject o = new JSONObject(text);
            SceneSpec s = new SceneSpec();
            s.refAspect = clamp((float) o.optDouble("refAspect", s.refAspect), 0.2f, 5f);
            s.defaultPivot = clamp((float) o.optDouble("defaultPivot", s.defaultPivot), MIN_T, MAX_T);
            s.moveMode = o.optBoolean("moveMode", false);
            JSONObject c = o.optJSONObject("camera");
            if (c != null) {
                CameraPose p = new CameraPose();
                JSONArray pv = c.optJSONArray("pivot");
                for (int i = 0; pv != null && i < Math.min(3, pv.length()); i++) {
                    double d = pv.optDouble(i, 0.0);
                    p.pivot[i] = Double.isNaN(d) || Double.isInfinite(d) ? 0f : (float) Math.max(-1e6, Math.min(1e6, d));
                }
                p.yaw = clamp((float) c.optDouble("yaw", 0.0), -100f, 100f);
                p.pitch = clamp((float) c.optDouble("pitch", 0.0), -1.48f, 1.48f);
                p.dist = clamp((float) c.optDouble("dist", 5.0), MIN_T, MAX_T);
                p.yfov = clamp((float) c.optDouble("yfov", p.yfov), 0.1f, 2.5f);
                s.camera = p;
            }
            JSONArray la = o.optJSONArray("layers");
            for (int i = 0; la != null && i < la.length() && s.layers.size() < MAX_LAYERS; i++) {
                JSONObject j = la.getJSONObject(i);
                LayerSpec l = new LayerSpec();
                l.id = j.optString("id", "");
                l.ext = j.optString("ext", "png");
                if (!validId(l.id) || s.layer(l.id) != null || !l.ext.matches("[a-z0-9]{2,5}")) {
                    continue;
                }
                l.aspect = (float) j.optDouble("aspect", 1.0);
                l.u = (float) j.optDouble("u", 0.0);
                l.v = (float) j.optDouble("v", 0.0);
                l.t = (float) j.optDouble("t", 5.0);
                l.height = (float) j.optDouble("height", 1.0);
                clampLayer(l);
                s.layers.add(l);
            }
            return s;
        } catch (Exception e) {
            throw new IOException("bad scene.json: " + e, e);
        }
    }
}
