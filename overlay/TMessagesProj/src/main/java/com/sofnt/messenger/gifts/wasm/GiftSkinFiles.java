package com.sofnt.messenger.gifts.wasm;

import com.sofnt.messenger.gifts.GiftFormatException;

import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/** The extra files of a programmable skin: which names are allowed, and the check of a whole skin. Nothing is executed. */
public final class GiftSkinFiles {
    private GiftSkinFiles() {}

    public static final int MAX_SCENE_BYTES = 64 * 1024;
    public static final int MAX_SOURCE_BYTES = 256 * 1024;
    public static final int MAX_WASM_BYTES = 128 * 1024;
    public static final int MAX_PNG_BYTES = 256 * 1024;
    public static final int MAX_PNG_SIDE = 512;
    public static final int KIND_WASM = 0, KIND_WAT = 1, KIND_WAST = 2;

    /** A path inside a skin folder. */
    public static final Pattern NAME = Pattern.compile("([a-z0-9_-]{1,32}\\.(json|wat|wast|wasm)|drawables/[a-z0-9_-]{1,32}\\.(svg|png))");

    /** Compiles a module in the sandbox without running it. @return null when it is fine, else what is wrong */
    public interface ModuleChecker {
        String check(byte[] source, int kind);
    }

    public static int kindOf(String file) {
        return file.endsWith(".wat") ? KIND_WAT : file.endsWith(".wast") ? KIND_WAST : KIND_WASM;
    }

    /**
     * @param skinPrefix "&lt;skin folder&gt;/"
     * @param checker    null when there is no sandbox on this device: the module is then checked when it is first loaded
     * @return the files to save (path inside the skin folder to bytes), or null after adding to errors
     */
    public static Map<String, byte[]> collect(GiftScript script, Map<String, byte[]> zip, String skinPrefix,
                                              ModuleChecker checker, List<String> errors, String skinId) {
        Map<String, byte[]> out = new LinkedHashMap<>();
        if (script == null || script.scene == null) return out;
        byte[] sceneBytes = zip.get(skinPrefix + script.scene);
        if (sceneBytes == null || sceneBytes.length > MAX_SCENE_BYTES) {
            errors.add("scene_missing_or_big: " + skinId);
            return null;
        }
        GiftScene scene;
        try {
            scene = GiftScene.parse(new String(sceneBytes, StandardCharsets.UTF_8));
        } catch (GiftFormatException e) {
            errors.add("scene_broken: " + skinId + " " + e.getMessage());
            return null;
        }
        out.put(script.scene, sceneBytes);
        for (GiftScene.Element e : scene.elements) {
            if (e.color != null && script.colorSlot(e.color) < 0) {
                errors.add("scene_unknown_color: " + skinId + " " + e.color);
                return null;
            }
            if (e.drawable == null) continue;
            byte[] d = zip.get(skinPrefix + e.drawable);
            boolean fine = d != null && (e.drawable.endsWith(".svg") ? SvgCheck.ok(d) : pngOk(d));
            if (!fine) {
                errors.add("drawable_invalid: " + skinId + " " + e.drawable);
                return null;
            }
            out.put(e.drawable, d);
        }
        if (script.hasRuntime()) {
            // the source wins; a prebuilt binary is used only when no source is in the zip
            String file = script.source != null && zip.containsKey(skinPrefix + script.source) ? script.source : script.entry;
            byte[] m = file == null ? null : zip.get(skinPrefix + file);
            if (m == null || m.length > (kindOf(file) == KIND_WASM ? MAX_WASM_BYTES : MAX_SOURCE_BYTES)) {
                errors.add("module_missing_or_big: " + skinId);
                return null;
            }
            String problem = checker == null || !script.apiSupported() ? null : checker.check(m, kindOf(file));
            if (problem != null) {
                errors.add("module_invalid: " + skinId + " " + problem);
                return null;
            }
            out.put(file, m);
        }
        return out;
    }

    /** Signature and IHDR size, so that a tiny file cannot ask for a huge bitmap. */
    static boolean pngOk(byte[] d) {
        if (d.length < 24 || d.length > MAX_PNG_BYTES) return false;
        if ((d[0] & 0xFF) != 0x89 || d[1] != 'P' || d[2] != 'N' || d[3] != 'G') return false;
        java.nio.ByteBuffer b = java.nio.ByteBuffer.wrap(d, 16, 8);
        int w = b.getInt(), h = b.getInt();
        return w > 0 && h > 0 && w <= MAX_PNG_SIDE && h <= MAX_PNG_SIDE;
    }
}
