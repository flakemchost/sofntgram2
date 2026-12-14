package com.sofnt.messenger.scene3d;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

/**
 * Reads a binary glTF 2.0 file (.glb): triangle meshes with their node transforms, base color factor / texture (embedded images),
 * and the first perspective camera. Skins, animations, morph targets, sparse accessors and external files are ignored. Pure Java.
 */
public final class GlbParser {
    private GlbParser() {}

    private static final int MAGIC = 0x46546C67;
    private static final int CHUNK_JSON = 0x4E4F534A;
    private static final int CHUNK_BIN = 0x004E4942;

    public static boolean looksLikeGlb(byte[] d) {
        return d != null && d.length >= 12 && d[0] == 'g' && d[1] == 'l' && d[2] == 'T' && d[3] == 'F';
    }

    private static final class Ctx {
        JSONObject root;
        ByteBuffer bin;
        Scene3d scene = new Scene3d();
        Map<Integer, Integer> imageOf = new HashMap<>(); // glTF image index -> Scene3d.images index
        int triangles;
    }

    public static Scene3d parse(byte[] data) throws IOException {
        if (!looksLikeGlb(data)) {
            throw new IOException("not a GLB file");
        }
        try {
            ByteBuffer b = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN);
            if (b.getInt(0) != MAGIC || b.getInt(4) != 2) {
                throw new IOException("not glTF 2.0");
            }
            int total = Math.min(b.getInt(8), data.length);
            Ctx c = new Ctx();
            String json = null;
            int pos = 12;
            while (pos + 8 <= total) {
                int len = b.getInt(pos);
                int type = b.getInt(pos + 4);
                if (len < 0 || pos + 8 + len > data.length) {
                    throw new IOException("broken chunk");
                }
                if (type == CHUNK_JSON) {
                    json = new String(data, pos + 8, len, StandardCharsets.UTF_8);
                } else if (type == CHUNK_BIN && c.bin == null) {
                    c.bin = ByteBuffer.wrap(data, pos + 8, len).slice().order(ByteOrder.LITTLE_ENDIAN);
                }
                pos += 8 + ((len + 3) & ~3);
            }
            if (json == null || c.bin == null) {
                throw new IOException("GLB without data (external files are not supported)");
            }
            c.root = new JSONObject(json);
            walkScene(c);
            return c.scene;
        } catch (IOException e) {
            throw e;
        } catch (Exception e) {
            throw new IOException("bad GLB: " + e, e);
        }
    }

    // ---------------------------------------------------------------- scene graph

    private static void walkScene(Ctx c) throws Exception {
        JSONArray nodes = c.root.optJSONArray("nodes");
        if (nodes == null) {
            return;
        }
        JSONArray roots = null;
        JSONArray scenes = c.root.optJSONArray("scenes");
        if (scenes != null && scenes.length() > 0) {
            JSONObject s = scenes.getJSONObject(Math.min(c.root.optInt("scene", 0), scenes.length() - 1));
            roots = s.optJSONArray("nodes");
        }
        if (roots == null) { // no scene: every node nobody is a child of
            boolean[] child = new boolean[nodes.length()];
            for (int i = 0; i < nodes.length(); i++) {
                JSONArray ch = nodes.getJSONObject(i).optJSONArray("children");
                for (int k = 0; ch != null && k < ch.length(); k++) {
                    child[ch.getInt(k)] = true;
                }
            }
            roots = new JSONArray();
            for (int i = 0; i < child.length; i++) {
                if (!child[i]) {
                    roots.put(i);
                }
            }
        }
        for (int i = 0; i < roots.length(); i++) {
            visit(c, nodes, roots.getInt(i), Mat4.identity(), 0);
        }
    }

    private static float[] localMatrix(JSONObject n) throws Exception {
        JSONArray m = n.optJSONArray("matrix");
        if (m != null && m.length() == 16) {
            float[] r = new float[16];
            for (int i = 0; i < 16; i++) {
                r[i] = (float) m.getDouble(i);
            }
            return r;
        }
        float[] t = {0, 0, 0}, q = {0, 0, 0, 1}, s = {1, 1, 1};
        fill(n.optJSONArray("translation"), t);
        fill(n.optJSONArray("rotation"), q);
        fill(n.optJSONArray("scale"), s);
        return Mat4.trs(t, q, s);
    }

    private static void fill(JSONArray a, float[] out) throws Exception {
        for (int i = 0; a != null && i < Math.min(a.length(), out.length); i++) {
            out[i] = (float) a.getDouble(i);
        }
    }

    private static void visit(Ctx c, JSONArray nodes, int index, float[] parent, int depth) throws Exception {
        if (depth > 64 || index < 0 || index >= nodes.length()) {
            return;
        }
        JSONObject n = nodes.getJSONObject(index);
        float[] world = Mat4.mul(parent, localMatrix(n));
        if (n.has("mesh")) {
            addMesh(c, n.getInt("mesh"), world);
        }
        if (n.has("camera") && c.scene.camera == null) {
            readCamera(c, n.getInt("camera"), world);
        }
        JSONArray ch = n.optJSONArray("children");
        for (int i = 0; ch != null && i < ch.length(); i++) {
            visit(c, nodes, ch.getInt(i), world, depth + 1);
        }
    }

    private static void readCamera(Ctx c, int index, float[] world) throws Exception {
        JSONArray cams = c.root.optJSONArray("cameras");
        if (cams == null || index >= cams.length()) {
            return;
        }
        JSONObject cam = cams.getJSONObject(index);
        JSONObject p = cam.optJSONObject("perspective");
        if (p == null) {
            return;
        }
        Scene3d.Camera out = new Scene3d.Camera();
        out.yfov = (float) p.optDouble("yfov", out.yfov);
        out.znear = (float) p.optDouble("znear", out.znear);
        out.zfar = (float) p.optDouble("zfar", 1000.0);
        // the camera has no scale: keep its position and turn only
        float[] w = world.clone();
        for (int col = 0; col < 3; col++) {
            float l = (float) Math.sqrt(w[col * 4] * w[col * 4] + w[col * 4 + 1] * w[col * 4 + 1] + w[col * 4 + 2] * w[col * 4 + 2]);
            if (l > 0f) {
                for (int k = 0; k < 3; k++) {
                    w[col * 4 + k] /= l;
                }
            }
        }
        out.world = w;
        c.scene.camera = out;
    }

    // ---------------------------------------------------------------- meshes

    private static void addMesh(Ctx c, int meshIndex, float[] world) throws Exception {
        JSONArray meshes = c.root.optJSONArray("meshes");
        if (meshes == null || meshIndex >= meshes.length()) {
            return;
        }
        JSONArray prims = meshes.getJSONObject(meshIndex).optJSONArray("primitives");
        for (int i = 0; prims != null && i < prims.length(); i++) {
            JSONObject prim = prims.getJSONObject(i);
            if (prim.optInt("mode", 4) != 4) {
                continue; // only plain triangle lists
            }
            JSONObject attr = prim.optJSONObject("attributes");
            if (attr == null || !attr.has("POSITION")) {
                continue;
            }
            float[] pos = readFloats(c, attr.getInt("POSITION"), 3);
            int n = pos.length / 3;
            int[] idx;
            if (prim.has("indices")) {
                idx = readIndices(c, prim.getInt("indices"));
            } else {
                idx = new int[n - n % 3];
                for (int k = 0; k < idx.length; k++) {
                    idx[k] = k;
                }
            }
            c.triangles += idx.length / 3;
            if (c.triangles > Scene3d.MAX_TRIANGLES) {
                throw new IOException("too heavy: more than " + Scene3d.MAX_TRIANGLES + " triangles");
            }
            for (int k = 0; k < idx.length; k++) {
                if (idx[k] < 0 || idx[k] >= n) {
                    throw new IOException("index out of range");
                }
            }
            Scene3d.Mesh m = new Scene3d.Mesh();
            m.idx = idx;
            m.pos = new float[n * 3];
            float[] tmp = new float[3];
            for (int v = 0; v < n; v++) {
                Mat4.point(world, pos[v * 3], pos[v * 3 + 1], pos[v * 3 + 2], tmp);
                System.arraycopy(tmp, 0, m.pos, v * 3, 3);
            }
            m.uv = attr.has("TEXCOORD_0") ? readFloats(c, attr.getInt("TEXCOORD_0"), 2) : new float[n * 2];
            if (m.uv.length != n * 2) {
                m.uv = new float[n * 2];
            }
            m.nrm = new float[n * 3];
            if (attr.has("NORMAL")) {
                float[] nr = readFloats(c, attr.getInt("NORMAL"), 3);
                if (nr.length == n * 3) {
                    for (int v = 0; v < n; v++) {
                        Mat4.dir(world, nr[v * 3], nr[v * 3 + 1], nr[v * 3 + 2], tmp);
                        float l = (float) Math.sqrt(tmp[0] * tmp[0] + tmp[1] * tmp[1] + tmp[2] * tmp[2]);
                        if (l > 0f) {
                            m.nrm[v * 3] = tmp[0] / l;
                            m.nrm[v * 3 + 1] = tmp[1] / l;
                            m.nrm[v * 3 + 2] = tmp[2] / l;
                        }
                    }
                }
            }
            applyMaterial(c, prim.optInt("material", -1), m);
            c.scene.meshes.add(m);
        }
    }

    private static void applyMaterial(Ctx c, int index, Scene3d.Mesh m) throws Exception {
        JSONArray mats = c.root.optJSONArray("materials");
        if (mats == null || index < 0 || index >= mats.length()) {
            return;
        }
        JSONObject mat = mats.getJSONObject(index);
        String mode = mat.optString("alphaMode", "OPAQUE");
        m.mask = "MASK".equals(mode) || "BLEND".equals(mode);
        JSONObject pbr = mat.optJSONObject("pbrMetallicRoughness");
        if (pbr == null) {
            return;
        }
        fill(pbr.optJSONArray("baseColorFactor"), m.color);
        JSONObject bt = pbr.optJSONObject("baseColorTexture");
        if (bt == null) {
            return;
        }
        JSONArray textures = c.root.optJSONArray("textures");
        int ti = bt.optInt("index", -1);
        if (textures == null || ti < 0 || ti >= textures.length()) {
            return;
        }
        int src = textures.getJSONObject(ti).optInt("source", -1);
        JSONArray images = c.root.optJSONArray("images");
        if (images == null || src < 0 || src >= images.length()) {
            return;
        }
        Integer have = c.imageOf.get(src);
        if (have == null) {
            JSONObject img = images.getJSONObject(src);
            if (!img.has("bufferView")) {
                return; // image in a separate file: not supported
            }
            JSONObject bv = c.root.getJSONArray("bufferViews").getJSONObject(img.getInt("bufferView"));
            int off = bv.optInt("byteOffset", 0), len = bv.getInt("byteLength");
            if (off < 0 || len < 0 || off + len > c.bin.limit()) {
                throw new IOException("image out of range");
            }
            byte[] bytes = new byte[len];
            ByteBuffer d = c.bin.duplicate();
            d.position(off);
            d.get(bytes);
            have = c.scene.images.size();
            c.scene.images.add(bytes);
            c.imageOf.put(src, have);
        }
        m.texture = have;
    }

    // ---------------------------------------------------------------- accessors

    private static int sizeOf(int componentType) throws IOException {
        switch (componentType) {
            case 5120:
            case 5121:
                return 1;
            case 5122:
            case 5123:
                return 2;
            case 5125:
            case 5126:
                return 4;
            default:
                throw new IOException("unknown component type " + componentType);
        }
    }

    private static int componentsOf(String type) throws IOException {
        switch (type) {
            case "SCALAR":
                return 1;
            case "VEC2":
                return 2;
            case "VEC3":
                return 3;
            case "VEC4":
                return 4;
            default:
                throw new IOException("unsupported accessor type " + type);
        }
    }

    private static double read(ByteBuffer b, int at, int componentType, boolean normalized) {
        switch (componentType) {
            case 5120: {
                int v = b.get(at);
                return normalized ? Math.max(v / 127.0, -1.0) : v;
            }
            case 5121: {
                int v = b.get(at) & 0xFF;
                return normalized ? v / 255.0 : v;
            }
            case 5122: {
                int v = b.getShort(at);
                return normalized ? Math.max(v / 32767.0, -1.0) : v;
            }
            case 5123: {
                int v = b.getShort(at) & 0xFFFF;
                return normalized ? v / 65535.0 : v;
            }
            case 5125:
                return b.getInt(at) & 0xFFFFFFFFL;
            default:
                return b.getFloat(at);
        }
    }

    /** All values of an accessor, `comps` per element (the elements may have more components: the extra ones are skipped). */
    private static float[] readFloats(Ctx c, int accessorIndex, int comps) throws Exception {
        JSONObject a = c.root.getJSONArray("accessors").getJSONObject(accessorIndex);
        if (!a.has("bufferView") || a.has("sparse")) {
            throw new IOException("accessor without data or sparse accessor");
        }
        int count = a.getInt("count");
        int ct = a.getInt("componentType");
        int have = componentsOf(a.getString("type"));
        boolean norm = a.optBoolean("normalized", false);
        JSONObject bv = c.root.getJSONArray("bufferViews").getJSONObject(a.getInt("bufferView"));
        int start = bv.optInt("byteOffset", 0) + a.optInt("byteOffset", 0);
        int stride = bv.optInt("byteStride", 0);
        int csize = sizeOf(ct);
        if (stride == 0) {
            stride = csize * have;
        }
        if (count < 0 || count > 20_000_000 || have < comps) {
            throw new IOException("bad accessor");
        }
        long last = (long) start + (long) (count - 1) * stride + (long) csize * have;
        if (count > 0 && (start < 0 || last > c.bin.limit())) {
            throw new IOException("accessor out of range");
        }
        float[] out = new float[count * comps];
        for (int i = 0; i < count; i++) {
            for (int k = 0; k < comps; k++) {
                out[i * comps + k] = (float) read(c.bin, start + i * stride + k * csize, ct, norm);
            }
        }
        return out;
    }

    private static int[] readIndices(Ctx c, int accessorIndex) throws Exception {
        JSONObject a = c.root.getJSONArray("accessors").getJSONObject(accessorIndex);
        int count = a.getInt("count");
        int ct = a.getInt("componentType");
        if (ct != 5121 && ct != 5123 && ct != 5125) {
            throw new IOException("bad index type");
        }
        JSONObject bv = c.root.getJSONArray("bufferViews").getJSONObject(a.getInt("bufferView"));
        int start = bv.optInt("byteOffset", 0) + a.optInt("byteOffset", 0);
        int csize = sizeOf(ct);
        int stride = bv.optInt("byteStride", 0);
        if (stride == 0) {
            stride = csize;
        }
        long last = (long) start + (long) (count - 1) * stride + csize;
        if (count < 0 || count > Scene3d.MAX_TRIANGLES * 3 || (count > 0 && (start < 0 || last > c.bin.limit()))) {
            throw new IOException("indices out of range");
        }
        int[] out = new int[count - count % 3];
        for (int i = 0; i < out.length; i++) {
            out[i] = (int) read(c.bin, start + i * stride, ct, false);
        }
        return out;
    }
}
