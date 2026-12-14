package com.sofnt.messenger.scene3d;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;

/**
 * Reads a Wavefront .obj: vertices, texture coordinates, normals, faces of any size (cut into triangles). Materials and textures are
 * not read: the model is drawn in one light color with simple shading. OBJ has no camera, so the scene gets none. Pure Java.
 */
public final class ObjParser {
    private ObjParser() {}

    private static final class Floats {
        float[] a = new float[3 * 1024];
        int n;

        void add(float x, float y, float z) {
            if (n + 3 > a.length) {
                a = java.util.Arrays.copyOf(a, a.length * 2);
            }
            a[n++] = x;
            a[n++] = y;
            a[n++] = z;
        }

        int count() {
            return n / 3;
        }
    }

    private static float num(String[] t, int i) {
        return i < t.length ? Float.parseFloat(t[i]) : 0f;
    }

    private static int resolve(String s, int count) throws IOException {
        if (s.isEmpty()) {
            return -1;
        }
        int v = Integer.parseInt(s);
        int r = v > 0 ? v - 1 : count + v; // negative numbers count from the end
        if (r < 0 || r >= count) {
            throw new IOException("face index out of range");
        }
        return r;
    }

    public static Scene3d parse(byte[] data) throws IOException {
        Floats v = new Floats(), vt = new Floats(), vn = new Floats();
        ArrayList<Float> pos = new ArrayList<>(), uvs = new ArrayList<>(), nrms = new ArrayList<>();
        int triangles = 0;
        try {
            String text = new String(data, StandardCharsets.UTF_8);
            for (String raw : text.split("\n")) {
                String line = raw.trim();
                if (line.isEmpty() || line.charAt(0) == '#') {
                    continue;
                }
                String[] t = line.split("\\s+");
                switch (t[0]) {
                    case "v":
                        v.add(num(t, 1), num(t, 2), num(t, 3));
                        break;
                    case "vt":
                        vt.add(num(t, 1), 1f - num(t, 2), 0f); // OBJ has v up, textures here have it down
                        break;
                    case "vn":
                        vn.add(num(t, 1), num(t, 2), num(t, 3));
                        break;
                    case "f": {
                        int k = t.length - 1;
                        if (k < 3) {
                            break;
                        }
                        int[][] corner = new int[k][3];
                        for (int i = 0; i < k; i++) {
                            String[] p = t[i + 1].split("/", -1);
                            corner[i][0] = resolve(p[0], v.count());
                            corner[i][1] = p.length > 1 ? resolve(p[1], vt.count()) : -1;
                            corner[i][2] = p.length > 2 ? resolve(p[2], vn.count()) : -1;
                        }
                        for (int i = 1; i + 1 < k; i++) {
                            triangles++;
                            if (triangles > Scene3d.MAX_TRIANGLES) {
                                throw new IOException("too heavy: more than " + Scene3d.MAX_TRIANGLES + " triangles");
                            }
                            int[][] tri = {corner[0], corner[i], corner[i + 1]};
                            // flat normal for faces that have none
                            float[] fn = null;
                            for (int[] c : tri) {
                                pos.add(v.a[c[0] * 3]);
                                pos.add(v.a[c[0] * 3 + 1]);
                                pos.add(v.a[c[0] * 3 + 2]);
                                uvs.add(c[1] >= 0 ? vt.a[c[1] * 3] : 0f);
                                uvs.add(c[1] >= 0 ? vt.a[c[1] * 3 + 1] : 0f);
                                if (c[2] >= 0) {
                                    nrms.add(vn.a[c[2] * 3]);
                                    nrms.add(vn.a[c[2] * 3 + 1]);
                                    nrms.add(vn.a[c[2] * 3 + 2]);
                                } else {
                                    if (fn == null) {
                                        fn = faceNormal(v.a, tri[0][0], tri[1][0], tri[2][0]);
                                    }
                                    nrms.add(fn[0]);
                                    nrms.add(fn[1]);
                                    nrms.add(fn[2]);
                                }
                            }
                        }
                        break;
                    }
                    default:
                        break;
                }
            }
        } catch (IOException e) {
            throw e;
        } catch (RuntimeException e) {
            throw new IOException("bad OBJ: " + e, e);
        }
        if (triangles == 0) {
            throw new IOException("OBJ without faces");
        }
        Scene3d.Mesh m = new Scene3d.Mesh();
        m.pos = toArray(pos);
        m.uv = toArray(uvs);
        m.nrm = toArray(nrms);
        m.idx = new int[triangles * 3];
        for (int i = 0; i < m.idx.length; i++) {
            m.idx[i] = i;
        }
        m.lit = true;
        m.color = new float[]{0.86f, 0.86f, 0.9f, 1f};
        Scene3d s = new Scene3d();
        s.meshes.add(m);
        return s;
    }

    private static float[] faceNormal(float[] a, int i0, int i1, int i2) {
        float ux = a[i1 * 3] - a[i0 * 3], uy = a[i1 * 3 + 1] - a[i0 * 3 + 1], uz = a[i1 * 3 + 2] - a[i0 * 3 + 2];
        float wx = a[i2 * 3] - a[i0 * 3], wy = a[i2 * 3 + 1] - a[i0 * 3 + 1], wz = a[i2 * 3 + 2] - a[i0 * 3 + 2];
        float x = uy * wz - uz * wy, y = uz * wx - ux * wz, z = ux * wy - uy * wx;
        float l = (float) Math.sqrt(x * x + y * y + z * z);
        return l == 0f ? new float[]{0, 0, 1} : new float[]{x / l, y / l, z / l};
    }

    private static float[] toArray(ArrayList<Float> l) {
        float[] a = new float[l.size()];
        for (int i = 0; i < a.length; i++) {
            a[i] = l.get(i);
        }
        return a;
    }

    /** One entry point for both formats; chosen by the content of the file. */
    public static Scene3d parseAny(byte[] data) throws IOException {
        return GlbParser.looksLikeGlb(data) ? GlbParser.parse(data) : parse(data);
    }
}
