import com.sofnt.messenger.scene3d.GlbParser;
import com.sofnt.messenger.scene3d.Mat4;
import com.sofnt.messenger.scene3d.ObjParser;
import com.sofnt.messenger.scene3d.OrbitCamera;
import com.sofnt.messenger.scene3d.Scene3d;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.List;

/** 3D background core: GLB / OBJ readers, camera search and fit, orbiting. Run with sofnt/tests/run_scene3d.sh */
public class Scene3dTest {
    static int failed = 0;

    static void check(boolean ok, String what) {
        if (!ok) {
            failed++;
            System.out.println("FAIL: " + what);
        }
    }

    static boolean near(float a, float b) {
        return Math.abs(a - b) < 1e-3f;
    }

    /** A GLB with one triangle (moved by +1 in x by its node) and a camera at (0,0,5) looking at the origin. */
    static byte[] glb(boolean withCamera) {
        ByteBuffer bin = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN);
        float[] p = {0, 0, 0, 1, 0, 0, 0, 1, 0};
        for (float f : p) {
            bin.putFloat(f);
        }
        bin.putShort((short) 0).putShort((short) 1).putShort((short) 2).putShort((short) 0); // 6 bytes + 2 padding
        String cam = withCamera ? ",\"cameras\":[{\"type\":\"perspective\",\"perspective\":{\"yfov\":0.8,\"znear\":0.1,\"zfar\":100}}]" : "";
        String camNode = withCamera ? ",{\"camera\":0,\"translation\":[0,0,5]}" : "";
        String json = "{\"asset\":{\"version\":\"2.0\"},\"scene\":0,\"scenes\":[{\"nodes\":[0" + (withCamera ? ",1" : "") + "]}],"
                + "\"nodes\":[{\"mesh\":0,\"translation\":[1,0,0]}" + camNode + "]" + cam + ","
                + "\"meshes\":[{\"primitives\":[{\"attributes\":{\"POSITION\":0},\"indices\":1,\"material\":0}]}],"
                + "\"materials\":[{\"pbrMetallicRoughness\":{\"baseColorFactor\":[0.5,0.25,1,1]}}],"
                + "\"accessors\":[{\"bufferView\":0,\"componentType\":5126,\"count\":3,\"type\":\"VEC3\"},"
                + "{\"bufferView\":1,\"componentType\":5123,\"count\":3,\"type\":\"SCALAR\"}],"
                + "\"bufferViews\":[{\"buffer\":0,\"byteOffset\":0,\"byteLength\":36},{\"buffer\":0,\"byteOffset\":36,\"byteLength\":6}],"
                + "\"buffers\":[{\"byteLength\":44}]}";
        byte[] j = json.getBytes(StandardCharsets.UTF_8);
        int jl = (j.length + 3) & ~3;
        ByteBuffer out = ByteBuffer.allocate(12 + 8 + jl + 8 + 44).order(ByteOrder.LITTLE_ENDIAN);
        out.putInt(0x46546C67).putInt(2).putInt(out.capacity());
        out.putInt(jl).putInt(0x4E4F534A).put(j);
        for (int i = j.length; i < jl; i++) {
            out.put((byte) 0x20);
        }
        out.putInt(44).putInt(0x004E4942).put(bin.array());
        return out.array();
    }

    static float[] eyeOf(float[] view) {
        float[] w = Mat4.invertRigid(view);
        return new float[]{w[12], w[13], w[14]};
    }

    public static void main(String[] args) throws Exception {
        // ---- GLB
        Scene3d s = GlbParser.parse(glb(true));
        check(s.triangleCount() == 1 && s.meshes.size() == 1, "GLB: one triangle");
        Scene3d.Mesh m = s.meshes.get(0);
        check(near(m.pos[0], 1f) && near(m.pos[3], 2f) && near(m.pos[7], 1f), "GLB: the node moved the triangle by +1 in x");
        check(near(m.color[0], 0.5f) && near(m.color[1], 0.25f), "GLB: base color factor is read");
        check(s.camera != null && near(s.camera.yfov, 0.8f) && near(s.camera.znear, 0.1f) && near(s.camera.zfar, 100f), "GLB: camera is found with its lens");
        check(s.camera != null && near(s.camera.world[12], 0f) && near(s.camera.world[14], 5f), "GLB: camera position");
        check(GlbParser.parse(glb(false)).camera == null, "GLB without a camera has none");
        check(GlbParser.looksLikeGlb(glb(true)) && !GlbParser.looksLikeGlb("v 0 0 0".getBytes()), "GLB detection by header");
        for (byte[] bad : new byte[][]{"glTFxxxxxxxxxxxx".getBytes(), "hello".getBytes(), new byte[0]}) {
            boolean thrown = false;
            try {
                GlbParser.parse(bad);
            } catch (IOException e) {
                thrown = true;
            }
            check(thrown, "broken GLB is refused with IOException");
        }
        byte[] cut = java.util.Arrays.copyOf(glb(true), 120);
        boolean thrown = false;
        try {
            GlbParser.parse(cut);
        } catch (IOException e) {
            thrown = true;
        }
        check(thrown, "cut-off GLB is refused");

        // ---- orbiting
        Scene3d.Camera cam = s.camera;
        float d = OrbitCamera.pivotDistance(s, cam);
        check(d > 4f && d < 6f, "pivot is the middle of the model, in front of the camera: " + d);
        float[] v0 = OrbitCamera.view(cam, d, 0, 0);
        float[] orig = Mat4.invertRigid(cam.world);
        boolean same = true;
        for (int i = 0; i < 16; i++) {
            same &= near(v0[i], orig[i]);
        }
        check(same, "zero angles give the original camera view");
        float[] pivot = {0, 0, 5 - d};
        float[] ey = eyeOf(OrbitCamera.view(cam, d, 0, 0.3f));
        check(ey[1] < -0.1f, "positive pitch moves the eye down (the camera looks up): " + ey[1]);
        float[] ex = eyeOf(OrbitCamera.view(cam, d, 0.3f, 0));
        check(ex[0] < -0.1f, "positive yaw moves the eye to the left (the camera looks right): " + ex[0]);
        for (float[] e : new float[][]{ey, ex, eyeOf(OrbitCamera.view(cam, d, -0.5f, 0.4f))}) {
            float dist = (float) Math.sqrt(Math.pow(e[0] - pivot[0], 2) + Math.pow(e[1] - pivot[1], 2) + Math.pow(e[2] - pivot[2], 2));
            check(near(dist, d), "the eye stays on a sphere around the pivot: " + dist + " vs " + d);
        }
        float[] vy = OrbitCamera.view(cam, d, 0.4f, -0.2f); // the pivot must stay in the middle of the view
        float[] pt = new float[3];
        Mat4.point(vy, pivot[0], pivot[1], pivot[2], pt);
        check(near(pt[0], 0f) && near(pt[1], 0f) && pt[2] < 0f, "the pivot stays in the middle of the view");

        // ---- moving instead of turning
        float[] vm = OrbitCamera.viewMoved(cam, 2f);
        float[] em = eyeOf(vm);
        check(near(em[0], 0f) && near(em[1], 2f) && near(em[2], 5f), "moved camera: 2 up along its up axis, same place otherwise: " + em[1]);
        boolean sameDir = true;
        float[] vo = OrbitCamera.viewMoved(cam, 0f);
        for (int i = 0; i < 16; i++) {
            sameDir &= near(vo[i], orig[i]);
        }
        check(sameDir, "zero move gives the original view");
        check(near(vm[0], orig[0]) && near(vm[5], orig[5]) && near(vm[10], orig[10]), "moving does not turn the camera");

        // ---- OBJ and the automatic camera
        String cube = "# cube\nv -1 -1 -1\nv 1 -1 -1\nv 1 1 -1\nv -1 1 -1\nv -1 -1 1\nv 1 -1 1\nv 1 1 1\nv -1 1 1\n"
                + "f 1 2 3 4\nf 5 6 7 8\nf 1 2 6 5\nf 2 3 7 6\nf 3 4 8 7\nf -4 -8 -5 -1\n";
        Scene3d o = ObjParser.parseAny(cube.getBytes(StandardCharsets.UTF_8));
        check(o.triangleCount() == 12, "OBJ: six quads give 12 triangles: " + o.triangleCount());
        check(o.camera == null && o.meshes.get(0).lit, "OBJ has no camera and is shaded");
        float[] nm = o.meshes.get(0).nrm;
        check(nm.length == o.meshes.get(0).pos.length && Math.abs(Math.abs(nm[2]) - 1f) < 1e-3f, "OBJ: flat normals are made for faces without them");
        Scene3d.Camera fit = o.cameraOrFit();
        float[] proj = Mat4.perspective(fit.yfov, 1f, fit.znear, fit.zfar);
        float[] pv = Mat4.mul(proj, Mat4.invertRigid(fit.world));
        boolean inside = true;
        for (int i = 0; i < 8; i++) {
            float x = (i & 1) == 0 ? -1 : 1, y = (i & 2) == 0 ? -1 : 1, z = (i & 4) == 0 ? -1 : 1;
            float cx = pv[0] * x + pv[4] * y + pv[8] * z + pv[12];
            float cy = pv[1] * x + pv[5] * y + pv[9] * z + pv[13];
            float cw = pv[3] * x + pv[7] * y + pv[11] * z + pv[15];
            inside &= cw > 0 && Math.abs(cx / cw) <= 1f && Math.abs(cy / cw) <= 1f;
        }
        check(inside, "automatic camera sees the whole model");
        for (String bad : new String[]{"v 0 0 0\nv 1 0 0\n", "f 1 2 3\n", "v 0 0 0\nv 1 0 0\nv 0 1 0\nf 1 2 9\n", "v 0 0 0\nv x y z\nv 0 1 0\nf 1 2 3\n"}) {
            boolean t2 = false;
            try {
                ObjParser.parse(bad.getBytes(StandardCharsets.UTF_8));
            } catch (IOException e) {
                t2 = true;
            }
            check(t2, "bad OBJ is refused: " + bad.replace('\n', '|'));
        }
        check(ObjParser.parseAny(glb(true)).camera != null, "parseAny picks GLB by content");

        // ---- splitting for 16-bit indices
        Scene3d.Mesh big = new Scene3d.Mesh();
        int tris = 23334;
        int verts = tris * 3;
        big.pos = new float[verts * 3];
        big.uv = new float[verts * 2];
        big.nrm = new float[verts * 3];
        big.idx = new int[verts];
        for (int i = 0; i < verts; i++) {
            big.idx[i] = i;
            big.pos[i * 3] = i;
        }
        List<Scene3d.Mesh> parts = Scene3d.splitForShortIndices(big);
        int total = 0;
        boolean small = true, valid = true;
        for (Scene3d.Mesh p : parts) {
            small &= p.vertexCount() <= 65535;
            total += p.idx.length / 3;
            for (int ix : p.idx) {
                valid &= ix >= 0 && ix < p.vertexCount();
            }
        }
        check(parts.size() == 2 && small && valid && total == tris, "big mesh is split into pieces of at most 65535 vertices: " + parts.size());
        check(Scene3d.splitForShortIndices(m).size() == 1, "small mesh stays whole");

        if (failed == 0) {
            System.out.println("Scene3dTest: all passed");
        } else {
            System.out.println("Scene3dTest: " + failed + " failed");
            System.exit(1);
        }
    }
}
