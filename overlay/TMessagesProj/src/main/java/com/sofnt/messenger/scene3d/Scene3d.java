package com.sofnt.messenger.scene3d;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;

/** A loaded 3D model in world space: meshes (already transformed by their nodes), encoded texture images and the camera. Pure Java. */
public final class Scene3d {
    public static final int MAX_TRIANGLES = 300_000;
    public static final int MAX_VERTICES_PER_MESH = 65535; // GLES 2 draws with 16-bit indices

    public static final class Mesh {
        public float[] pos = new float[0]; // x y z per vertex, world space
        public float[] uv = new float[0];  // u v per vertex (zeros when the model has none)
        public float[] nrm = new float[0]; // normals per vertex (zeros when unknown)
        public int[] idx = new int[0];     // triangles
        public int texture = -1;           // index into Scene3d.images, -1: plain color
        public float[] color = {1f, 1f, 1f, 1f};
        public boolean lit;                // OBJ: simple shading, GLB: drawn as authored
        public boolean mask;               // transparent parts of the texture are cut out

        public int vertexCount() {
            return pos.length / 3;
        }
    }

    public static final class Camera {
        public float[] world = Mat4.identity(); // camera node in world space, looks along its -Z
        public float yfov = (float) Math.toRadians(50);
        public float znear = 0.05f;
        public float zfar = 1000f;
    }

    /** A flat picture floating in the scene (2.5D mode): four corners in world space, drawn with alpha, nearer ones over farther ones. */
    public static final class Layer {
        public String id = "";
        public byte[] image;               // encoded PNG / JPEG / WEBP; the same array object for the same picture (the renderer caches by it)
        public float[] corners = new float[12]; // top-left, top-right, bottom-right, bottom-left (x y z each)
    }

    public final List<Mesh> meshes = new ArrayList<>();
    public final List<byte[]> images = new ArrayList<>();
    /** The camera of the model, or null when the model has none. */
    public Camera camera;

    public int triangleCount() {
        int n = 0;
        for (Mesh m : meshes) {
            n += m.idx.length / 3;
        }
        return n;
    }

    /** {minX, minY, minZ, maxX, maxY, maxZ}; all zeros for an empty scene. */
    public float[] bounds() {
        float[] b = {Float.MAX_VALUE, Float.MAX_VALUE, Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE};
        boolean any = false;
        for (Mesh m : meshes) {
            for (int i = 0; i + 2 < m.pos.length; i += 3) {
                any = true;
                for (int k = 0; k < 3; k++) {
                    b[k] = Math.min(b[k], m.pos[i + k]);
                    b[3 + k] = Math.max(b[3 + k], m.pos[i + k]);
                }
            }
        }
        return any ? b : new float[6];
    }

    /** The model's camera, or one that looks at the whole model from the front. */
    public Camera cameraOrFit() {
        if (camera != null) {
            return camera;
        }
        float[] b = bounds();
        float cx = (b[0] + b[3]) / 2, cy = (b[1] + b[4]) / 2, cz = (b[2] + b[5]) / 2;
        float dx = b[3] - b[0], dy = b[4] - b[1], dz = b[5] - b[2];
        float r = Math.max(0.001f, (float) Math.sqrt(dx * dx + dy * dy + dz * dz) / 2);
        Camera c = new Camera();
        float dist = r / (float) Math.sin(c.yfov / 2) * 1.05f;
        c.world = Mat4.translation(cx, cy, cz + dist);
        c.znear = Math.max(0.001f, dist - r * 1.5f) * 0.5f;
        c.zfar = (dist + r * 2f) * 2f;
        return c;
    }

    /** Pieces of at most MAX_VERTICES_PER_MESH vertices each (a mesh that is small enough comes back as it is). */
    public static List<Mesh> splitForShortIndices(Mesh m) {
        List<Mesh> out = new ArrayList<>();
        if (m.vertexCount() <= MAX_VERTICES_PER_MESH) {
            out.add(m);
            return out;
        }
        HashMap<Integer, Integer> map = new HashMap<>();
        ArrayList<Integer> order = new ArrayList<>();
        ArrayList<Integer> tris = new ArrayList<>();
        for (int t = 0; t + 2 < m.idx.length; t += 3) {
            int fresh = 0;
            for (int k = 0; k < 3; k++) {
                if (!map.containsKey(m.idx[t + k])) {
                    fresh++;
                }
            }
            if (map.size() + fresh > MAX_VERTICES_PER_MESH) {
                out.add(piece(m, order, tris));
                map.clear();
                order.clear();
                tris.clear();
            }
            for (int k = 0; k < 3; k++) {
                Integer local = map.get(m.idx[t + k]);
                if (local == null) {
                    local = order.size();
                    map.put(m.idx[t + k], local);
                    order.add(m.idx[t + k]);
                }
                tris.add(local);
            }
        }
        if (!tris.isEmpty()) {
            out.add(piece(m, order, tris));
        }
        return out;
    }

    private static Mesh piece(Mesh m, List<Integer> order, List<Integer> tris) {
        Mesh p = new Mesh();
        int n = order.size();
        p.pos = new float[n * 3];
        p.uv = new float[n * 2];
        p.nrm = new float[n * 3];
        for (int i = 0; i < n; i++) {
            int s = order.get(i);
            System.arraycopy(m.pos, s * 3, p.pos, i * 3, 3);
            System.arraycopy(m.uv, s * 2, p.uv, i * 2, 2);
            System.arraycopy(m.nrm, s * 3, p.nrm, i * 3, 3);
        }
        p.idx = new int[tris.size()];
        for (int i = 0; i < p.idx.length; i++) {
            p.idx[i] = tris.get(i);
        }
        p.texture = m.texture;
        p.color = m.color;
        p.lit = m.lit;
        p.mask = m.mask;
        return p;
    }
}
