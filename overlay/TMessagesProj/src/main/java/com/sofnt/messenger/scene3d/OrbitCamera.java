package com.sofnt.messenger.scene3d;

/** Turns the camera of a scene around the point it looks at (pivot), for the scroll effect and, later, the editor. Pure Java. */
public final class OrbitCamera {
    private OrbitCamera() {}

    /** Distance from the camera to the pivot: how far the middle of the model is in front of the camera. */
    public static float pivotDistance(Scene3d scene, Scene3d.Camera cam) {
        float[] b = scene.bounds();
        float cx = (b[0] + b[3]) / 2, cy = (b[1] + b[4]) / 2, cz = (b[2] + b[5]) / 2;
        float px = cam.world[12], py = cam.world[13], pz = cam.world[14];
        float fx = -cam.world[8], fy = -cam.world[9], fz = -cam.world[10];
        float d = (cx - px) * fx + (cy - py) * fy + (cz - pz) * fz;
        if (d < 0.05f) {
            d = (float) Math.sqrt((cx - px) * (cx - px) + (cy - py) * (cy - py) + (cz - pz) * (cz - pz));
        }
        return Math.max(d, 0.05f);
    }

    private static float[] rot(float[] v, float[] axis, float angle) {
        float c = (float) Math.cos(angle), s = (float) Math.sin(angle);
        float dot = v[0] * axis[0] + v[1] * axis[1] + v[2] * axis[2];
        float cx = axis[1] * v[2] - axis[2] * v[1], cy = axis[2] * v[0] - axis[0] * v[2], cz = axis[0] * v[1] - axis[1] * v[0];
        return new float[]{
                v[0] * c + cx * s + axis[0] * dot * (1 - c),
                v[1] * c + cy * s + axis[1] * dot * (1 - c),
                v[2] * c + cz * s + axis[2] * dot * (1 - c)};
    }

    /**
     * View matrix of the camera turned by yaw (around its up axis, positive: to the right) and pitch (around its right axis,
     * positive: looks up) in radians around the pivot that lies pivotDist in front of it. Zero angles give the original view.
     */
    public static float[] view(Scene3d.Camera cam, float pivotDist, float yaw, float pitch) {
        float[] w = cam.world;
        float[] right = norm(new float[]{w[0], w[1], w[2]});
        float[] up = norm(new float[]{w[4], w[5], w[6]});
        float[] fwd = norm(new float[]{-w[8], -w[9], -w[10]});
        float[] pivot = {w[12] + fwd[0] * pivotDist, w[13] + fwd[1] * pivotDist, w[14] + fwd[2] * pivotDist};
        float[] off = {-fwd[0] * pivotDist, -fwd[1] * pivotDist, -fwd[2] * pivotDist};
        off = rot(off, up, -yaw);
        float[] right2 = rot(right, up, -yaw);
        off = rot(off, right2, pitch);
        float[] up2 = rot(up, right2, pitch);
        return Mat4.lookAt(pivot[0] + off[0], pivot[1] + off[1], pivot[2] + off[2], pivot[0], pivot[1], pivot[2], up2[0], up2[1], up2[2]);
    }

    /** View matrix of the camera moved along its own up axis by `offset` (positive: up) and not turned. */
    public static float[] viewMoved(Scene3d.Camera cam, float offset) {
        float[] w = cam.world.clone();
        float[] up = norm(new float[]{w[4], w[5], w[6]});
        w[12] += up[0] * offset;
        w[13] += up[1] * offset;
        w[14] += up[2] * offset;
        return Mat4.invertRigid(w);
    }

    private static float[] norm(float[] v) {
        float l = (float) Math.sqrt(v[0] * v[0] + v[1] * v[1] + v[2] * v[2]);
        if (l == 0f) {
            return v;
        }
        return new float[]{v[0] / l, v[1] / l, v[2] / l};
    }
}
