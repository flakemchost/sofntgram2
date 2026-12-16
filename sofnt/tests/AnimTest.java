import com.sofnt.messenger.anim.SofntAnim;
import com.sofnt.messenger.anim.SofntAnimPack;
import com.sofnt.messenger.anim.SofntProc;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/** Checks the .fntanim format (FR-23) and the 15 built-in typing animations without Android. */
public class AnimTest {
    static int failed = 0;

    static void check(boolean ok, String what) {
        if (!ok) {
            failed++;
            System.out.println("FAIL: " + what);
        }
    }

    static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', 13, 10, 26, 10, 0, 0, 0, 0};

    /** collects what an animation draws, and checks every shape on the way */
    static final class Rec implements SofntProc.Sink {
        int count;
        String sig = "";
        String bad;

        void ok(boolean cond, String what) {
            if (!cond && bad == null) {
                bad = what;
            }
        }

        void pt(float x, float y) {
            ok(!Float.isNaN(x) && !Float.isInfinite(x) && !Float.isNaN(y) && !Float.isInfinite(y), "not finite");
            ok(x > -0.2f && x < SofntProc.W + 0.2f && y > -0.2f && y < SofntProc.H + 0.2f, "outside the box " + x + "," + y);
        }

        void a(float a) {
            ok(a >= -0.0001f && a <= 1.0001f, "alpha " + a);
        }

        void add(float... v) {
            count++;
            for (float f : v) {
                sig += Math.round(f * 100) + ",";
            }
        }

        public void circle(float cx, float cy, float r, float al) { pt(cx, cy); a(al); ok(r > 0 && r < 0.6f, "radius " + r); add(cx, cy, r, al); }
        public void ring(float cx, float cy, float r, float st, float al) { pt(cx, cy); a(al); ok(r > 0 && r < 0.6f, "ring " + r); add(cx, cy, r, al); }
        public void arc(float cx, float cy, float r, float s0, float sw, float st, float al) { pt(cx, cy); a(al); add(cx, cy, s0, al); }
        public void rect(float l, float t, float r, float b, float rad, float al) { pt(l, t); pt(r, b); a(al); ok(r >= l && b >= t, "rect order"); add(l, t, r, b, al); }
        public void line(float x1, float y1, float x2, float y2, float w, float al) { pt(x1, y1); pt(x2, y2); a(al); add(x1, y1, x2, y2, al); }
        public void poly(float[] xy, boolean fill, float st, float al) { for (int i = 0; i + 1 < xy.length; i += 2) pt(xy[i], xy[i + 1]); a(al); add(xy); add(al); }
    }

    static Rec run(String id, float t) {
        Rec r = new Rec();
        SofntProc.draw(id, t, r);
        return r;
    }

    static byte[] zip(String[] names, byte[][] data) throws Exception {
        ByteArrayOutputStream bo = new ByteArrayOutputStream();
        ZipOutputStream z = new ZipOutputStream(bo);
        for (int i = 0; i < names.length; i++) {
            z.putNextEntry(new ZipEntry(names[i]));
            z.write(data[i]);
            z.closeEntry();
        }
        z.close();
        return bo.toByteArray();
    }

    static byte[] b(String s) { return s.getBytes(StandardCharsets.UTF_8); }

    static String readCode(byte[] file) {
        try {
            SofntAnimPack.read(new ByteArrayInputStream(file));
            return "ok";
        } catch (SofntAnimPack.PackException e) {
            return e.code;
        } catch (Exception e) {
            return "EXC " + e;
        }
    }

    public static void main(String[] args) throws Exception {
        // ---- the 15 animations
        check(SofntProc.IDS.length == 15, "15 animations");
        for (String id : SofntProc.IDS) {
            check(SofntProc.known(id), id + " is known");
            java.util.Set<String> sigs = new java.util.HashSet<>();
            for (float t = 0; t < 8f; t += 0.05f) {
                Rec r = run(id, t);
                check(r.bad == null, id + " t=" + t + ": " + r.bad);
                check(r.count > 0, id + " t=" + t + " draws nothing");
                sigs.add(r.sig);
            }
            check(sigs.size() > 20, id + " must move (frames differ: " + sigs.size() + ")");
            check(run(id, 1.234f).sig.equals(run(id, 1.234f).sig), id + " same time, same picture");
            check(run(id, 0f).count > 0, id + " draws at t=0");
        }
        check(!SofntProc.known("nope") && !SofntProc.known(null == null ? "" : ""), "unknown ids");
        Rec none = run("nope", 1f);
        check(none.count == 0, "an unknown id draws nothing and does not crash");

        // ---- ids
        check(SofntAnim.validId("my-anim_2") && !SofntAnim.validId("My Anim") && !SofntAnim.validId("") && !SofntAnim.validId("../x"), "valid ids");
        check(SofntAnim.makeId("My Anim!").equals("my-anim") && SofntAnim.makeId("???").equals("anim"), "makeId");

        java.util.Set<String> taken = new java.util.HashSet<>(java.util.Arrays.asList("pulse", "pulse-2"));
        check(SofntAnim.uniqueId("pulse", taken).equals("pulse-3") && SofntAnim.uniqueId("free", taken).equals("free"), "uniqueId");
        String longId = "a234567890a234567890a234567890a2345678901";
        taken.add(longId.substring(0, 40));
        String u = SofntAnim.uniqueId(longId.substring(0, 40), taken);
        check(u.length() <= 40 && SofntAnim.validId(u) && !taken.contains(u), "uniqueId keeps the id valid");

        // ---- pack round trip (procedural + frames)
        SofntAnimPack p = new SofntAnimPack();
        p.name = "Test pack";
        p.author = "orange";
        SofntAnim a = new SofntAnim();
        a.id = "pulse-fast";
        a.name = "Fast pulse";
        a.proc = "pulse";
        a.speed = 2f;
        a.size = 1.5f;
        p.anims.add(a);
        SofntAnim f = new SofntAnim();
        f.id = "blink";
        f.name = "Blink";
        f.kind = SofntAnim.KIND_FRAMES;
        f.fps = 8;
        f.tint = false;
        f.frames.add("res/blink/0001.png");
        f.frames.add("res/blink/0002.png");
        p.anims.add(f);
        p.files.put("res/blink/0001.png", PNG);
        p.files.put("res/blink/0002.png", PNG);
        ByteArrayOutputStream bo = new ByteArrayOutputStream();
        p.write(bo);
        SofntAnimPack q = SofntAnimPack.read(new ByteArrayInputStream(bo.toByteArray()));
        check(q.anims.size() == 2 && q.skipped == 0, "round trip count");
        check(q.name.equals("Test pack") && q.author.equals("orange"), "round trip names");
        check(q.anims.get(0).proc.equals("pulse") && q.anims.get(0).speed == 2f && q.anims.get(0).size == 1.5f, "proc fields");
        check(q.anims.get(1).frames.size() == 2 && q.anims.get(1).fps == 8 && !q.anims.get(1).tint, "frames fields");
        check(q.files.size() == 2, "pictures kept");

        // ---- values are pulled into the allowed range
        String wild = "{\"format\":\"fntanim\",\"version\":1,\"anims\":[{\"id\":\"w\",\"kind\":\"proc\",\"proc\":\"wave\",\"speed\":99,\"size\":0}]}";
        SofntAnimPack w = SofntAnimPack.read(new ByteArrayInputStream(zip(new String[]{"manifest.json"}, new byte[][]{b(wild)})));
        check(w.anims.get(0).speed == SofntAnim.MAX_SPEED && w.anims.get(0).size == SofntAnim.MIN_SIZE, "range clamped");

        // ---- unknown / future parts are skipped, not fatal
        String mixed = "{\"format\":\"fntanim\",\"version\":1,\"anims\":["
                + "{\"id\":\"ok\",\"kind\":\"proc\",\"proc\":\"echo\"},"
                + "{\"id\":\"p1\",\"section\":\"particles\",\"kind\":\"proc\",\"proc\":\"echo\"},"
                + "{\"id\":\"bad id\",\"kind\":\"proc\",\"proc\":\"echo\"},"
                + "{\"id\":\"x\",\"kind\":\"proc\",\"proc\":\"does-not-exist\"},"
                + "{\"id\":\"ok\",\"kind\":\"proc\",\"proc\":\"echo\"},"
                + "{\"id\":\"y\",\"kind\":\"lottie\"}]}";
        SofntAnimPack m = SofntAnimPack.read(new ByteArrayInputStream(zip(new String[]{"manifest.json"}, new byte[][]{b(mixed)})));
        check(m.anims.size() == 1 && m.skipped == 5, "skips what it does not know: " + m.anims.size() + "/" + m.skipped);

        // ---- refusals
        check(readCode(b("not a zip at all")).equals("not_zip"), "not a zip");
        check(readCode(zip(new String[]{"readme.txt"}, new byte[][]{b("x")})).equals("bad_entry"), "unknown file inside");
        check(readCode(zip(new String[]{"res/a/1.png"}, new byte[][]{PNG})).equals("no_manifest"), "no manifest");
        check(readCode(zip(new String[]{"manifest.json"}, new byte[][]{b("{nope")})).equals("bad_manifest"), "bad json");
        check(readCode(zip(new String[]{"manifest.json"}, new byte[][]{b("{\"format\":\"ftheme\",\"anims\":[]}")})).equals("wrong_format"), "wrong format");
        check(readCode(zip(new String[]{"manifest.json"}, new byte[][]{b("{\"format\":\"fntanim\",\"version\":2,\"anims\":[]}")})).equals("newer"), "newer version");
        check(readCode(zip(new String[]{"manifest.json"}, new byte[][]{b("{\"format\":\"fntanim\",\"version\":1,\"anims\":[]}")})).equals("empty"), "nothing usable");
        check(readCode(zip(new String[]{"../evil.png", "manifest.json"}, new byte[][]{PNG, b(wild)})).equals("bad_entry"), "path traversal");
        check(readCode(zip(new String[]{"/abs/x.png", "manifest.json"}, new byte[][]{PNG, b(wild)})).equals("bad_entry"), "absolute path");
        check(readCode(zip(new String[]{"res/a/..\\x.png", "manifest.json"}, new byte[][]{PNG, b(wild)})).equals("bad_entry"), "backslash path");
        byte[] big = new byte[SofntAnimPack.MAX_FILE_BYTES + 10];
        System.arraycopy(PNG, 0, big, 0, PNG.length);
        check(readCode(zip(new String[]{"res/a/0001.png", "manifest.json"}, new byte[][]{big, b(wild)})).equals("too_big"), "file too big");
        String fr = "{\"format\":\"fntanim\",\"version\":1,\"anims\":[{\"id\":\"a\",\"kind\":\"frames\",\"frames\":[\"res/a/0001.png\"]}]}";
        check(readCode(zip(new String[]{"manifest.json", "res/a/0001.png"}, new byte[][]{b(fr), b("this is not a png!")})).equals("bad_picture"), "not a picture");
        check(readCode(zip(new String[]{"manifest.json"}, new byte[][]{b(fr)})).equals("empty"), "frame missing -> animation skipped -> nothing usable");
        String steal = "{\"format\":\"fntanim\",\"version\":1,\"anims\":[{\"id\":\"a\",\"kind\":\"frames\",\"frames\":[\"res/other/0001.png\"]}]}";
        check(readCode(zip(new String[]{"manifest.json", "res/other/0001.png"}, new byte[][]{b(steal), PNG})).equals("empty"), "frame of another animation");

        // ---- writing refuses an empty pack / a missing picture
        try {
            new SofntAnimPack().write(new ByteArrayOutputStream());
            check(false, "empty pack must not be written");
        } catch (SofntAnimPack.PackException e) {
            check(e.code.equals("empty"), "empty pack code");
        }

        System.out.println(failed == 0 ? "AnimTest: all passed" : "AnimTest: " + failed + " FAILED");
        if (failed != 0) {
            System.exit(1);
        }
    }
}
