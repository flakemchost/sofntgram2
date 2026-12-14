package com.sofnt.messenger.scene3d;

/** Small 4x4 matrix helpers, column-major float[16] (as OpenGL and glTF want them). Pure Java. */
public final class Mat4 {
    private Mat4() {}

    public static float[] identity() {
        return new float[]{1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1};
    }

    /** a * b (b is applied first). */
    public static float[] mul(float[] a, float[] b) {
        float[] r = new float[16];
        for (int c = 0; c < 4; c++) {
            for (int row = 0; row < 4; row++) {
                float s = 0;
                for (int k = 0; k < 4; k++) {
                    s += a[k * 4 + row] * b[c * 4 + k];
                }
                r[c * 4 + row] = s;
            }
        }
        return r;
    }

    public static float[] translation(float x, float y, float z) {
        float[] m = identity();
        m[12] = x;
        m[13] = y;
        m[14] = z;
        return m;
    }

    public static float[] scale(float x, float y, float z) {
        float[] m = identity();
        m[0] = x;
        m[5] = y;
        m[10] = z;
        return m;
    }

    public static float[] fromQuat(float x, float y, float z, float w) {
        float n = (float) Math.sqrt(x * x + y * y + z * z + w * w);
        if (n == 0f) {
            return identity();
        }
        x /= n;
        y /= n;
        z /= n;
        w /= n;
        float[] m = identity();
        m[0] = 1 - 2 * (y * y + z * z);
        m[1] = 2 * (x * y + z * w);
        m[2] = 2 * (x * z - y * w);
        m[4] = 2 * (x * y - z * w);
        m[5] = 1 - 2 * (x * x + z * z);
        m[6] = 2 * (y * z + x * w);
        m[8] = 2 * (x * z + y * w);
        m[9] = 2 * (y * z - x * w);
        m[10] = 1 - 2 * (x * x + y * y);
        return m;
    }

    /** T * R * S, the order glTF uses for a node. */
    public static float[] trs(float[] t, float[] q, float[] s) {
        return mul(translation(t[0], t[1], t[2]), mul(fromQuat(q[0], q[1], q[2], q[3]), scale(s[0], s[1], s[2])));
    }

    /** Right-handed perspective; yfov in radians. */
    public static float[] perspective(float yfov, float aspect, float near, float far) {
        float f = (float) (1.0 / Math.tan(yfov / 2.0));
        float[] m = new float[16];
        m[0] = f / aspect;
        m[5] = f;
        m[10] = (far + near) / (near - far);
        m[11] = -1;
        m[14] = 2 * far * near / (near - far);
        return m;
    }

    public static float[] lookAt(float ex, float ey, float ez, float cx, float cy, float cz, float ux, float uy, float uz) {
        float fx = cx - ex, fy = cy - ey, fz = cz - ez;
        float fl = (float) Math.sqrt(fx * fx + fy * fy + fz * fz);
        fx /= fl;
        fy /= fl;
        fz /= fl;
        float sx = fy * uz - fz * uy, sy = fz * ux - fx * uz, sz = fx * uy - fy * ux;
        float sl = (float) Math.sqrt(sx * sx + sy * sy + sz * sz);
        sx /= sl;
        sy /= sl;
        sz /= sl;
        float vx = sy * fz - sz * fy, vy = sz * fx - sx * fz, vz = sx * fy - sy * fx;
        float[] m = identity();
        m[0] = sx;
        m[4] = sy;
        m[8] = sz;
        m[1] = vx;
        m[5] = vy;
        m[9] = vz;
        m[2] = -fx;
        m[6] = -fy;
        m[10] = -fz;
        m[12] = -(sx * ex + sy * ey + sz * ez);
        m[13] = -(vx * ex + vy * ey + vz * ez);
        m[14] = fx * ex + fy * ey + fz * ez;
        return m;
    }

    /** Inverse of a rigid transform (rotation + translation only), cheap and exact enough for cameras. */
    public static float[] invertRigid(float[] m) {
        float[] r = identity();
        r[0] = m[0];
        r[1] = m[4];
        r[2] = m[8];
        r[4] = m[1];
        r[5] = m[5];
        r[6] = m[9];
        r[8] = m[2];
        r[9] = m[6];
        r[10] = m[10];
        r[12] = -(r[0] * m[12] + r[4] * m[13] + r[8] * m[14]);
        r[13] = -(r[1] * m[12] + r[5] * m[13] + r[9] * m[14]);
        r[14] = -(r[2] * m[12] + r[6] * m[13] + r[10] * m[14]);
        return r;
    }

    public static void point(float[] m, float x, float y, float z, float[] out) {
        out[0] = m[0] * x + m[4] * y + m[8] * z + m[12];
        out[1] = m[1] * x + m[5] * y + m[9] * z + m[13];
        out[2] = m[2] * x + m[6] * y + m[10] * z + m[14];
    }

    public static void dir(float[] m, float x, float y, float z, float[] out) {
        out[0] = m[0] * x + m[4] * y + m[8] * z;
        out[1] = m[1] * x + m[5] * y + m[9] * z;
        out[2] = m[2] * x + m[6] * y + m[10] * z;
    }
}
