import com.sofnt.messenger.scene3d.Mat4;
import com.sofnt.messenger.scene3d.Scene3d;
import com.sofnt.messenger.scene3d.SceneSpec;

import java.io.IOException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Scene file (camera of the user, pictures on rays). Run with sofnt/tests/run_scene3d.sh */
public class SceneSpecTest {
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

    public static void main(String[] args) throws Exception {
        SceneSpec s = new SceneSpec();
        Scene3d.Camera cam = s.cameraFor(null);
        check(near(cam.world[12], 0f) && near(cam.world[13], 0f) && near(cam.world[14], 0f), "scene without a model: camera at the origin");
        check(near(cam.world[10], 1f), "camera looks along -Z");
        check(near(s.pivotFor(null, cam), 5f), "default pivot distance 5");

        // a picture in the middle sits straight ahead of the camera at distance t
        byte[] img = {1, 2, 3};
        SceneSpec.LayerSpec l = s.addLayer("p1", "png", 2f, cam, 5f);
        check(near(l.t, 5f) && l.height > 0.5f && l.height < 3f, "new picture: distance of the pivot, a part of the view high: " + l.height);
        Map<String, byte[]> images = new HashMap<>();
        images.put("p1.png", img);
        List<Scene3d.Layer> built = s.buildLayers(cam, images);
        check(built.size() == 1 && built.get(0).image == img, "layer is built with the same image object");
        float[] c = built.get(0).corners;
        float cx = (c[0] + c[3] + c[6] + c[9]) / 4, cy = (c[1] + c[4] + c[7] + c[10]) / 4, cz = (c[2] + c[5] + c[8] + c[11]) / 4;
        check(near(cx, 0f) && near(cy, 0f) && near(cz, -5f), "middle picture is straight ahead at t: " + cx + "," + cy + "," + cz);
        check(near(c[3] - c[0], l.height * 2f) && near(c[1] - c[10], l.height), "width = height * aspect");
        check(c[0] < c[3] && c[1] > c[10], "corner order: top-left first, top-right second, bottom-left last");

        // moving in depth keeps the picture on the same ray: the screen position does not change
        l.u = 0.5f;
        l.v = -0.25f;
        float[] ndc1 = project(cam, s, buildCenter(s, cam, images), 1f);
        l.t = 20f;
        float[] ndc2 = project(cam, s, buildCenter(s, cam, images), 1f);
        check(near(ndc1[0], 0.5f) && near(ndc1[1], -0.25f), "picture shows where its ray crosses the screen: " + ndc1[0] + "," + ndc1[1]);
        check(near(ndc1[0], ndc2[0]) && near(ndc1[1], ndc2[1]), "moving along the ray does not move it on the screen");

        // user camera pose
        SceneSpec.CameraPose p = new SceneSpec.CameraPose();
        p.pivot = new float[]{1, 2, 3};
        p.dist = 4f;
        p.yaw = 0.6f;
        p.pitch = 0.3f;
        s.camera = p;
        Scene3d.Camera pc = s.cameraFor(null);
        float[] w = pc.world;
        float fx = -w[8], fy = -w[9], fz = -w[10];
        check(near(w[12] + fx * 4f, 1f) && near(w[13] + fy * 4f, 2f) && near(w[14] + fz * 4f, 3f), "pose camera looks at its pivot from dist");
        check(near(s.pivotFor(null, pc), 4f), "pivot distance of a pose = dist");
        SceneSpec.CameraPose back = SceneSpec.poseFrom(pc, 4f);
        check(near(back.yaw, 0.6f) && near(back.pitch, 0.3f) && near(back.pivot[0], 1f) && near(back.pivot[2], 3f), "poseFrom is the inverse of poseToCamera");

        // json
        SceneSpec r = SceneSpec.fromJson(s.toJson());
        check(r.camera != null && near(r.camera.yaw, 0.6f) && near(r.camera.pivot[1], 2f) && r.layers.size() == 1 && r.layers.get(0).id.equals("p1")
                && near(r.layers.get(0).u, 0.5f) && near(r.layers.get(0).t, 20f), "json round trip");
        SceneSpec wild = SceneSpec.fromJson("{\"layers\":[{\"id\":\"ok\",\"u\":9,\"t\":-4,\"height\":1e9,\"aspect\":0},{\"id\":\"BAD ID\"},{\"id\":\"ok\"},{\"id\":\"x\",\"ext\":\"../x\"}],\"camera\":{\"pitch\":9,\"dist\":0}}");
        check(wild.layers.size() == 1 && wild.layers.get(0).u == 1f && wild.layers.get(0).t == SceneSpec.MIN_T
                && wild.layers.get(0).height == SceneSpec.MAX_HEIGHT && wild.layers.get(0).aspect == 0.05f, "wrong values are clamped, bad and double ids dropped");
        check(wild.camera != null && wild.camera.pitch < 1.5f && wild.camera.dist == SceneSpec.MIN_T, "camera values are clamped");
        boolean thrown = false;
        try {
            SceneSpec.fromJson("not json");
        } catch (IOException e) {
            thrown = true;
        }
        check(thrown, "broken scene.json is refused");

        // scroll mode is part of the scene
        check(!new SceneSpec().moveMode && !SceneSpec.fromJson(new SceneSpec().toJson()).moveMode, "scroll mode is off by default");
        SceneSpec mv = new SceneSpec();
        mv.moveMode = true;
        check(SceneSpec.fromJson(mv.toJson()).moveMode, "scroll mode survives json");

        // limits
        SceneSpec many = new SceneSpec();
        for (int i = 0; i < SceneSpec.MAX_LAYERS; i++) {
            many.addLayer(many.newLayerId(), "png", 1f, cam, 5f);
        }
        thrown = false;
        try {
            many.addLayer("zz", "png", 1f, cam, 5f);
        } catch (IOException e) {
            thrown = true;
        }
        check(thrown, "no more than " + SceneSpec.MAX_LAYERS + " pictures");
        thrown = false;
        try {
            many.addLayer("p1", "png", 1f, cam, 5f);
        } catch (IOException e) {
            thrown = true;
        }
        check(thrown, "a picture id cannot be used twice");

        if (failed == 0) {
            System.out.println("SceneSpecTest: all passed");
        } else {
            System.out.println("SceneSpecTest: " + failed + " failed");
            System.exit(1);
        }
    }

    static float[] buildCenter(SceneSpec s, Scene3d.Camera cam, Map<String, byte[]> images) {
        float[] c = s.buildLayers(cam, images).get(0).corners;
        return new float[]{(c[0] + c[3] + c[6] + c[9]) / 4, (c[1] + c[4] + c[7] + c[10]) / 4, (c[2] + c[5] + c[8] + c[11]) / 4};
    }

    /** NDC of a world point with the camera and the reference aspect of the scene. */
    static float[] project(Scene3d.Camera cam, SceneSpec s, float[] pt, float unused) {
        float[] pv = Mat4.mul(Mat4.perspective(cam.yfov, s.refAspect, cam.znear, cam.zfar), Mat4.invertRigid(cam.world));
        float x = pv[0] * pt[0] + pv[4] * pt[1] + pv[8] * pt[2] + pv[12];
        float y = pv[1] * pt[0] + pv[5] * pt[1] + pv[9] * pt[2] + pv[13];
        float wv = pv[3] * pt[0] + pv[7] * pt[1] + pv[11] * pt[2] + pv[15];
        return new float[]{x / wv, y / wv};
    }
}
