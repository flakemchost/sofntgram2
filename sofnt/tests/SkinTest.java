import com.sofnt.messenger.gifts.*;
import com.sofnt.messenger.gifts.wasm.*;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;

/** Programmable skins: import, old gifts, editing, bad files. With the native library also the real sandbox (JNI). */
public class SkinTest {
    static final GiftImages.ImageProbe PROBE = d -> new int[]{100, 100};
    static Path example;
    static GiftSkinFiles.ModuleChecker checker;
    static int count;

    static void check(boolean ok, String what) {
        count++;
        if (!ok) throw new AssertionError(what);
    }

    static Map<String, byte[]> files() throws IOException {
        Map<String, byte[]> m = new LinkedHashMap<>();
        try (java.util.stream.Stream<Path> w = Files.walk(example)) {
            for (Path p : (Iterable<Path>) w.filter(Files::isRegularFile)::iterator) {
                m.put(example.relativize(p).toString().replace('\\', '/'), Files.readAllBytes(p));
            }
        }
        return m;
    }

    static LocalGiftRepository repo() throws IOException {
        return new LocalGiftRepository(Files.createTempDirectory("skins").toFile());
    }

    static GiftZipImport.Result load(LocalGiftRepository r, Map<String, byte[]> m) throws IOException {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        try (ZipOutputStream z = new ZipOutputStream(b)) {
            for (Map.Entry<String, byte[]> f : m.entrySet()) {
                z.putNextEntry(new ZipEntry(f.getKey()));
                z.write(f.getValue());
            }
        }
        return GiftZipImport.importZip(new ByteArrayInputStream(b.toByteArray()), r, PROBE, checker, false, 5);
    }

    static final String D = "absolute-solver/";

    static void rejected(String file, String content, String why) throws IOException {
        Map<String, byte[]> m = files();
        if (content == null) m.remove(file);
        else m.put(file, content.getBytes("UTF-8"));
        GiftZipImport.Result r = load(repo(), m);
        check(!r.ok() && r.errors.toString().contains(why), file + " " + why + " " + r.errors);
    }

    public static void main(String[] args) throws Exception {
        example = Paths.get(args[0]);
        boolean jni = GiftWasmNative.available();
        if (jni) {
            checker = (src, kind) -> {
                byte[] r = GiftWasmNative.compile(src, kind);
                return r[0] == 0 ? null : new String(r, 1, r.length - 1);
            };
        }

        LocalGiftRepository repo = repo();
        GiftZipImport.Result r = load(repo, files());
        check(r.ok(), "example imports " + r.errors);
        check(repo.readSkinExtra(r.giftId, "absolute-solver", "interact.wat") != null, "module saved");
        check(repo.readSkinExtra(r.giftId, "absolute-solver", "../gift.json") == null, "no traversal");
        Gift g = repo.readGift(r.giftId);
        SkinInfo info = repo.readSkinInfos(g).get("absolute-solver");
        GiftScript script = GiftScript.parse(info.extras);
        check(script.hasRuntime() && script.apiSupported() && script.colorSlot("primary") == 1, "script survives storage");

        // editing keeps the programmable part
        GiftDraft d = GiftEditing.draftFrom(repo, g);
        d.name = "Solver Two";
        GiftBuilder.Built built = GiftBuilder.rebuild(g, repo.readNumbers(g.id), d, PROBE, 1797500000L, 9);
        check(built.ok(), "rebuild " + built.errors);
        repo.writeGift(built.gift, built.infos, built.numbers, built.files);
        check(repo.readSkinExtra(g.id, "absolute-solver", "drawables/eye.svg") != null, "drawables kept");
        check(repo.readSkinInfos(built.gift).get("absolute-solver").extras != null, "extras kept");

        // an old skin: the same gift without the new fields and files
        Map<String, byte[]> old = files();
        old.keySet().removeIf(k -> k.startsWith(D) && !k.endsWith("info.json") && !k.endsWith("card.png"));
        old.remove("manifest.json");
        old.put(D + "info.json", ("{\"id\":\"absolute-solver\",\"name\":\"Absolute Solver\",\"default\":true,"
                + "\"card\":{\"file\":\"card.png\",\"type\":\"image\"}}").getBytes("UTF-8"));
        LocalGiftRepository repo2 = repo();
        GiftZipImport.Result o = load(repo2, old);
        check(o.ok(), "old gift imports " + o.errors);
        check(repo2.readSkinInfos(repo2.readGift(o.giftId)).get("absolute-solver").extras == null, "old stays old");

        rejected(D + "animation.json", null, "scene_missing");
        rejected(D + "animation.json", "{\"elements\":[]}", "scene_broken");
        rejected(D + "drawables/eye.svg", "<svg><image href=\"/data/x\"/></svg>", "drawable_invalid");
        rejected(D + "drawables/eye.svg", "<!DOCTYPE svg [<!ENTITY a \"a\">]><svg/>", "drawable_invalid");
        rejected(D + "drawables/eye.svg", "<svg><use xlink:href = 'file.svg#a'/></svg>", "drawable_invalid");
        rejected("manifest.json", "nope", "manifest_broken");
        rejected("../evil", "x", "zip_unsafe_path");

        // decoder: hostile numbers
        check(GiftCommands.decode(new int[]{1, 2}, 1, null) == null, "wrong length");
        check(GiftCommands.decode(new int[]{0, 9, 0, 0, 0, 0, 0, 0}, 1, null) == null, "unknown op");
        GiftCommands.Frame f = GiftCommands.decode(new int[]{5, 1, 0, 2, Float.floatToIntBits(1e9f), 0, 0, 0}, 1, null);
        check(f.elements[0].scale == 3 && f.nextMs == 33, "clamped");

        if (jni) {
            rejected(D + "interact.wat", "(module (func", "module_invalid");
            byte[] wasm = GiftWasmNative.compile(files().get(D + "interact.wat"), GiftSkinFiles.KIND_WAT);
            check(wasm[0] == 0, "compiles");
            long h = GiftWasmNative.create(Arrays.copyOfRange(wasm, 1, wasm.length));
            check(h > 0, "instantiates " + GiftWasmNative.lastError());
            int[] colors = {0xFFFF3030, 0xFFE7C52B, -1};
            GiftCommands.Frame a = GiftCommands.decode(GiftWasmNative.frame(h, 0, colors, new float[]{0.5f}, -1, 0, 0), 6, null);
            check(a.shapes.size() == 20 && a.shapes.get(0).argb == 0xFFE7C52B && a.nextMs == 80, "particles " + a.shapes.size());
            GiftCommands.Frame b = GiftCommands.decode(GiftWasmNative.frame(h, 80, colors, new float[]{1f}, 1, 5, 5), 6, a);
            check(b.shapes.size() >= 36, "tap and param " + b.shapes.size());
            long t0 = System.nanoTime();
            for (int i = 0; i < 1000; i++) check(GiftWasmNative.frame(h, i, colors, new float[]{1f}, -1, 0, 0) != null, "frame");
            System.out.println("frame: " + (System.nanoTime() - t0) / 1_000_000 / 1000.0 + " ms on this machine");
            GiftWasmNative.destroy(h);
        } else {
            System.out.println("native library not loaded: JNI checks skipped");
        }
        System.out.println("skin tests: " + count + " checks passed");
    }
}
