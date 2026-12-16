import com.sofnt.messenger.theme.SofntFTheme;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;

/** The "scene3d" block of an .ftheme: write, read back, limits. Run with sofnt/tests/run_scene_theme.sh */
public class SceneThemeTest {
    static int failed = 0;

    static void check(boolean ok, String what) {
        if (!ok) {
            failed++;
            System.out.println("FAIL: " + what);
        }
    }

    static SofntFTheme.Theme base() {
        SofntFTheme.Theme t = new SofntFTheme.Theme();
        t.name = "T";
        SofntFTheme.Variant v = new SofntFTheme.Variant();
        v.colors.put("chat_wallpaper", 0xFF112233);
        t.variants.add(v);
        return t;
    }

    static byte[] png(int n) {
        byte[] b = new byte[40];
        byte[] head = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A};
        System.arraycopy(head, 0, b, 0, 8);
        b[20] = (byte) n;
        return b;
    }

    static byte[] glb() {
        byte[] b = new byte[64];
        b[0] = 'g';
        b[1] = 'l';
        b[2] = 'T';
        b[3] = 'F';
        return b;
    }

    static byte[] roundTrip(SofntFTheme.Theme t) throws Exception {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        SofntFTheme.write(t, o, 1L, "test");
        return o.toByteArray();
    }

    public static void main(String[] args) throws Exception {
        SofntFTheme.Theme t = base();
        check(roundTrip(t).length > 0 && SofntFTheme.read(new ByteArrayInputStream(roundTrip(t))).theme.scene3d == null, "a theme without a scene has none after reading");

        t.scene3d = new SofntFTheme.Scene3dData();
        t.scene3d.spec = "{\"version\":1,\"layers\":[]}".getBytes();
        t.scene3d.model = glb();
        t.scene3d.images.put("p1.png", png(1));
        t.scene3d.images.put("p2.png", png(2));
        SofntFTheme.Result r = SofntFTheme.read(new ByteArrayInputStream(roundTrip(t)));
        SofntFTheme.Scene3dData s = r.theme.scene3d;
        check(s != null && s.valid() && new String(s.spec).contains("version"), "scene.json comes back");
        check(s != null && s.model != null && s.model.length == 64 && "glb".equals(s.modelExt), "model comes back");
        check(s != null && s.images.size() == 2 && s.images.get("p2.png") != null && s.images.get("p2.png")[20] == 2, "pictures come back");
        check(r.blocksSkipped == 0, "nothing was skipped: " + r.blocksSkipped);
        check(r.theme.variants.size() == 1, "the rest of the theme is untouched");

        // OBJ model and no model
        t.scene3d.model = "v 0 0 0\n".getBytes();
        t.scene3d.modelExt = "obj";
        s = SofntFTheme.read(new ByteArrayInputStream(roundTrip(t))).theme.scene3d;
        check(s != null && "obj".equals(s.modelExt) && s.model != null, "OBJ model comes back");
        t.scene3d.model = null;
        s = SofntFTheme.read(new ByteArrayInputStream(roundTrip(t))).theme.scene3d;
        check(s != null && s.model == null && s.images.size() == 2, "a scene may have only pictures");

        // a scene without scene.json is not written at all
        SofntFTheme.Theme u = base();
        u.scene3d = new SofntFTheme.Scene3dData();
        u.scene3d.images.put("p1.png", png(1));
        check(SofntFTheme.read(new ByteArrayInputStream(roundTrip(u))).theme.scene3d == null, "pictures without scene.json are not written");

        // limits: no more than MAX_SCENE_IMAGES pictures, bad names are dropped
        SofntFTheme.Theme w = base();
        w.scene3d = new SofntFTheme.Scene3dData();
        w.scene3d.spec = "{}".getBytes();
        for (int i = 0; i < 12; i++) {
            w.scene3d.images.put("p" + i + ".png", png(i));
        }
        w.scene3d.images.put("BAD NAME.png", png(1));
        s = SofntFTheme.read(new ByteArrayInputStream(roundTrip(w))).theme.scene3d;
        check(s != null && s.images.size() == SofntFTheme.MAX_SCENE_IMAGES, "no more than " + SofntFTheme.MAX_SCENE_IMAGES + " pictures: " + (s == null ? -1 : s.images.size()));
        check(s != null && !s.images.containsKey("BAD NAME.png"), "bad picture names are not written");

        // copy keeps the content
        SofntFTheme.Scene3dData c = t.scene3d.copy();
        check(c.spec == t.scene3d.spec && c.images.size() == 2 && c != t.scene3d, "copy");

        // FR-23: the typing animation of a theme (block "typinganim", a whole .fntanim inside)
        SofntFTheme.Theme ta = base();
        check(SofntFTheme.read(new ByteArrayInputStream(roundTrip(ta))).theme.typingAnim == null, "a theme without an animation has none after reading");
        ta.typingAnim = new byte[]{'P', 'K', 3, 4, 9, 8, 7};
        SofntFTheme.Result tr = SofntFTheme.read(new ByteArrayInputStream(roundTrip(ta)));
        check(tr.theme.typingAnim != null && java.util.Arrays.equals(tr.theme.typingAnim, ta.typingAnim) && tr.blocksSkipped == 0, "the animation survives a round trip");
        ta.typingAnim = new byte[(int) SofntFTheme.MAX_TYPING_BYTES + 1];
        check(SofntFTheme.read(new ByteArrayInputStream(roundTrip(ta))).theme.typingAnim == null, "an animation over the limit is not written");
        SofntFTheme.Theme tc = com.sofnt.messenger.theme.SofntThemeEdit.copyTheme(tr.theme);
        check(tc.typingAnim != null && tc.typingAnim != tr.theme.typingAnim && tc.typingAnim.length == 7, "copyTheme copies the animation");

        if (failed == 0) {
            System.out.println("SceneThemeTest: all passed");
        } else {
            System.out.println("SceneThemeTest: " + failed + " failed");
            System.exit(1);
        }
    }
}
