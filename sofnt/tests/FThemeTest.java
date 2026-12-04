import com.sofnt.messenger.theme.SofntFTheme;
import com.sofnt.messenger.theme.SofntFTheme.*;
import com.sofnt.messenger.theme.SofntPalette;
import com.sofnt.messenger.theme.SofntThemeLogic;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.zip.*;

/** Tests of the .ftheme core (FR-20). Run with sofnt/tests/run_theme.sh */
public class FThemeTest {
    static int failed = 0;

    static void check(boolean ok, String what) {
        if (!ok) {
            failed++;
            System.out.println("FAIL: " + what);
        }
    }

    static byte[] png() {
        byte[] b = new byte[64];
        b[0] = (byte) 0x89; b[1] = 'P'; b[2] = 'N'; b[3] = 'G';
        for (int i = 4; i < b.length; i++) b[i] = (byte) i;
        return b;
    }

    static byte[] zipOf(String[][] entries) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (ZipOutputStream z = new ZipOutputStream(out)) {
            for (String[] e : entries) {
                z.putNextEntry(new ZipEntry(e[0]));
                z.write(e[1].getBytes(StandardCharsets.UTF_8));
                z.closeEntry();
            }
        }
        return out.toByteArray();
    }

    static String code(byte[] data) throws IOException {
        try {
            SofntFTheme.read(data);
            return "ok";
        } catch (FThemeException e) {
            return e.code;
        }
    }

    static byte[] written(Theme t) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        SofntFTheme.write(t, out, 1234L, "test");
        return out.toByteArray();
    }

    static final String MANIFEST = "{\"format\":\"ftheme\",\"formatVersion\":1,\"name\":\"T\"}";
    static final String BODY = "{\"variants\":[{\"id\":\"a\",\"mode\":\"dark\",\"colors\":{\"windowBackgroundWhite\":\"#112233\"}}]}";
    static final String END = "{\"end\":true}";

    public static void main(String[] args) throws Exception {
        // round trip: variants, seed, colors, gradients, rules, wallpaper
        Theme t = new Theme();
        t.name = "  My\u0007 theme ";
        t.author = "me";
        Variant dark = new Variant();
        dark.id = "dark"; dark.name = "Dark"; dark.mode = SofntFTheme.DARK;
        dark.seed.put("accent", 0xFF3390EC);
        dark.colors.put("windowBackgroundWhite", 0xFF101010);
        dark.colors.put("sofnt_plate", 0xFFFF0000); // reserved: never written
        Gradient g = new Gradient();
        g.target = "chat_wallpaper"; g.type = "radial";
        for (float p : new float[]{0f, 0.5f, 1f}) { Stop s = new Stop(); s.pos = p; s.color = 0x80000000 | (int) (p * 255); g.stops.add(s); }
        dark.gradients.add(g);
        dark.wallpaper = png();
        Variant light = new Variant();
        light.id = "light"; light.name = "Light"; light.mode = SofntFTheme.LIGHT;
        t.variants.add(dark); t.variants.add(light);
        Rule r = new Rule(); r.use = "dark"; r.systemDark = true; r.hourFrom = 22; r.hourTo = 6; r.batteryBelow = 20;
        t.rules.add(r);
        byte[] file = written(t);
        Result res = SofntFTheme.read(file);
        check(res.theme.name.equals("My theme"), "name cleaned: " + res.theme.name);
        check(res.theme.variants.size() == 2, "two variants");
        Variant d = res.theme.variant("dark");
        check(d != null && d.mode.equals("dark") && d.seed.get("accent") == 0xFF3390EC, "seed and mode kept");
        check(d.colors.size() == 1 && d.colors.get("windowBackgroundWhite") == 0xFF101010, "reserved key not written");
        check(d.gradients.size() == 1 && d.gradients.get(0).stops.size() == 3 && "radial".equals(d.gradients.get(0).type), "gradient kept");
        check(d.gradients.get(0).stops.get(0).color == 0x80000000, "gradient alpha kept");
        check(Arrays.equals(d.wallpaper, png()) && "png".equals(d.wallpaperExt), "wallpaper kept");
        check(res.theme.variant("light").wallpaper == null, "no wallpaper on light");
        check(res.theme.rules.size() == 1 && res.theme.rules.get(0).hourFrom == 22 && res.theme.rules.get(0).batteryBelow == 20, "rule kept");
        check(res.skipped == 0 && res.blocksSkipped == 0, "nothing skipped");

        // refusals
        check(code("hello".getBytes()).equals("not_ftheme"), "text is not a theme");
        check(code(new byte[0]).equals("not_ftheme"), "empty input");
        check(code(zipOf(new String[][]{{"x.txt", "1"}})).equals("not_ftheme"), "zip without manifest");
        check(code(zipOf(new String[][]{{"manifest.json", "{\"format\":\"other\",\"formatVersion\":1}"}, {"blocks/theme.json", BODY}, {"end.json", END}})).equals("not_ftheme"), "other format");
        check(code(zipOf(new String[][]{{"manifest.json", "{\"format\":\"ftheme\",\"formatVersion\":99}"}, {"blocks/theme.json", BODY}, {"end.json", END}})).equals("too_new"), "newer container");
        check(code(zipOf(new String[][]{{"manifest.json", MANIFEST}, {"blocks/theme.json", BODY}})).equals("broken"), "no end marker (cut short)");
        check(code(zipOf(new String[][]{{"manifest.json", MANIFEST}, {"end.json", END}})).equals("broken"), "no theme block");
        check(code(zipOf(new String[][]{{"manifest.json", MANIFEST}, {"blocks/theme.json", "{\"variants\":[]}"}, {"end.json", END}})).equals("empty"), "no variants");
        check(code(zipOf(new String[][]{{"manifest.json", MANIFEST}, {"blocks/theme.json", "nope"}, {"end.json", END}})).equals("broken"), "bad json");
        check(code(zipOf(new String[][]{{"manifest.json", MANIFEST}, {"blocks/theme.json", BODY}, {"end.json", END}, {"late.json", "{}"}})).equals("broken"), "data after end");
        check(code(zipOf(new String[][]{{"manifest.json", MANIFEST}, {"blocks/theme.json", BODY}, {"end.json", END}})).equals("ok"), "minimal file is fine");
        byte[] cut = Arrays.copyOf(file, file.length / 2);
        check(!code(cut).equals("ok"), "truncated zip is refused: " + code(cut));

        // size limits
        byte[] big = new byte[(int) SofntFTheme.MAX_WALLPAPER_BYTES + 100];
        big[0] = (byte) 0x89; big[1] = 'P'; big[2] = 'N'; big[3] = 'G';
        ByteArrayOutputStream bz = new ByteArrayOutputStream();
        try (ZipOutputStream z = new ZipOutputStream(bz)) {
            z.putNextEntry(new ZipEntry("manifest.json")); z.write(MANIFEST.getBytes()); z.closeEntry();
            z.putNextEntry(new ZipEntry("blocks/theme.json")); z.write(BODY.getBytes()); z.closeEntry();
            z.putNextEntry(new ZipEntry("files/wallpapers/a.png")); z.write(big); z.closeEntry();
            z.putNextEntry(new ZipEntry("end.json")); z.write(END.getBytes()); z.closeEntry();
        }
        check(code(bz.toByteArray()).equals("too_big"), "huge wallpaper refused");
        StringBuilder many = new StringBuilder("{\"variants\":[{\"id\":\"a\",\"colors\":{");
        for (int i = 0; i < SofntFTheme.MAX_COLORS + 5; i++) many.append(i == 0 ? "" : ",").append("\"k").append(i).append("\":\"#000000\"");
        many.append("}}]}");
        check(code(zipOf(new String[][]{{"manifest.json", MANIFEST}, {"blocks/theme.json", many.toString()}, {"end.json", END}})).equals("too_big"), "too many colors refused");

        // bad parts are dropped, not fatal; a wallpaper that is not a picture is dropped
        String messy = "{\"variants\":[{\"id\":\"ok\",\"mode\":\"weird\",\"colors\":{\"good\":\"#FF0000\",\"bad\":\"red\",\"sofntPlate\":\"#00FF00\",\"9x\":\"#000000\",\"n\":5},"
                + "\"gradients\":[{\"target\":\"x\",\"stops\":[{\"pos\":0,\"color\":\"#000000\"}]},{\"target\":\"y\",\"stops\":[{\"pos\":0,\"color\":\"#000000\"},{\"pos\":2,\"color\":\"#FFFFFF\"}]}]},"
                + "{\"id\":\"Bad Id\"},{\"id\":\"ok\"}],\"rules\":[{\"use\":\"ghost\"},{\"use\":\"ok\",\"hourFrom\":3},{\"use\":\"ok\",\"batteryBelow\":500}]}";
        Result m = SofntFTheme.read(zipOf(new String[][]{{"manifest.json", MANIFEST}, {"blocks/theme.json", messy}, {"files/wallpapers/ok.png", "not a picture at all"}, {"end.json", END}}));
        Variant ok = m.theme.variant("ok");
        check(m.theme.variants.size() == 1, "bad and duplicate ids dropped: " + m.theme.variants.size());
        check(ok.mode.equals("light"), "unknown mode becomes light");
        check(ok.colors.size() == 1 && ok.colors.containsKey("good"), "only the good color stays: " + ok.colors.keySet());
        check(ok.colors.get("good") == 0xFFFF0000, "#RRGGBB is opaque");
        check(ok.gradients.size() == 1 && ok.gradients.get(0).stops.get(1).pos == 1f, "bad gradient dropped, position clamped");
        check(ok.wallpaper == null && m.blocksSkipped >= 1, "fake wallpaper dropped");
        check(m.theme.rules.size() == 1 && m.theme.rules.get(0).batteryBelow == 100, "rules: unknown target and half window dropped, percent clamped");
        check(m.skipped > 0, "skipped counted");

        // future fields are tolerated
        Result fut = SofntFTheme.read(zipOf(new String[][]{{"manifest.json", "{\"format\":\"ftheme\",\"formatVersion\":1,\"blocks\":{\"theme\":1,\"future\":1}}"},
                {"blocks/theme.json", BODY}, {"blocks/future.json", "{}"}, {"end.json", END}}));
        check(fut.blocksSkipped == 2, "unknown block counted twice (manifest + entry): " + fut.blocksSkipped);

        // .attheme in and out
        Variant av = new Variant();
        av.colors.put("windowBackgroundWhite", 0xFF202020);
        av.colors.put("chat_outBubble", 0x80FF0000);
        av.wallpaper = png();
        byte[] at = SofntFTheme.toAttheme(av);
        String atText = new String(at, 0, 80, StandardCharsets.UTF_8);
        check(atText.contains("windowBackgroundWhite=" + 0xFF202020) && atText.contains("=" + 0x80FF0000), "attheme has signed ints");
        Result back = SofntFTheme.fromAttheme(at, "Imported");
        Variant bv = back.theme.variants.get(0);
        check(bv.colors.equals(av.colors), "attheme round trip colors");
        check(Arrays.equals(bv.wallpaper, png()), "attheme round trip wallpaper");
        check(bv.mode.equals("dark"), "mode guessed dark: " + bv.mode);
        Result hexAt = SofntFTheme.fromAttheme("a=#FF0000\nb=#80112233\nc=-1\nsofntX=1\nbad\nd=zzz\n\n".getBytes(), "x");
        Map<String, Integer> hc = hexAt.theme.variants.get(0).colors;
        check(hc.get("a") == 0xFFFF0000 && hc.get("b") == 0x80112233 && hc.get("c") == -1 && hc.size() == 3, "attheme hex and decimal values: " + hc);
        check(hexAt.skipped == 3, "attheme: reserved, no '=' and bad value skipped: " + hexAt.skipped);
        boolean threw = false;
        try { SofntFTheme.fromAttheme("nothing useful".getBytes(), "x"); } catch (FThemeException e) { threw = e.code.equals("empty"); }
        check(threw, "attheme without colors is empty");
        check(SofntFTheme.looksLikeZip(written(t)) && !SofntFTheme.looksLikeZip(at), "zip detection");
        // an .ftheme variant converts to an .attheme and back
        byte[] viaAt = SofntFTheme.toAttheme(d, false); // without the dark underlay: this checks that every resolved color is kept
        Result viaRes = SofntFTheme.fromAttheme(viaAt, "v");
        check(viaRes.theme.variants.get(0).colors.size() == SofntFTheme.resolve(d).size(), "ftheme to attheme keeps every resolved color");
        check(!new String(viaAt, StandardCharsets.ISO_8859_1).contains("sofnt"), "plate keys never reach the attheme");

        // smart palette
        for (String mode : new String[]{"light", "dark", "amoled"}) {
            for (int accent : new int[]{0x3390EC, 0xFFD400, 0xFF2D55, 0x101010, 0xFFFFFF, 0x2ECC71}) {
                Map<String, Integer> p = SofntPalette.derive(mode, accent, null, null);
                String where = mode + "/" + Integer.toHexString(accent);
                check(p.size() >= 40, "palette has the main keys: " + p.size());
                check(SofntPalette.contrast(p.get("windowBackgroundWhiteBlackText"), p.get("windowBackgroundWhite")) >= 4.5, "text on page " + where);
                check(SofntPalette.contrast(p.get("windowBackgroundWhiteGrayText"), p.get("windowBackgroundWhite")) >= 4.5, "secondary text on page " + where);
                check(SofntPalette.contrast(p.get("chat_messageTextIn"), p.get("chat_inBubble")) >= 4.5, "incoming text " + where);
                check(SofntPalette.contrast(p.get("chat_messageTextOut"), p.get("chat_outBubble")) >= 4.5, "outgoing text " + where);
                check(SofntPalette.contrast(p.get("chat_outTimeText"), p.get("chat_outBubble")) >= 4.5, "outgoing time " + where);
                check(SofntPalette.contrast(p.get("windowBackgroundWhiteBlueText"), p.get("windowBackgroundWhite")) >= 3.0, "accent on page " + where);
                check(SofntPalette.contrast(p.get("chats_actionIcon"), p.get("chats_actionBackground")) >= 3.0, "button icon " + where);
                check(SofntPalette.contrast(p.get("dialogTextBlack"), p.get("dialogBackground")) >= 4.5, "dialog text " + where);
                for (int c : p.values()) check((c >>> 24) == 0xFF || c == p.get("listSelector") , "opaque except selectors " + where);
            }
        }
        check(SofntPalette.derive("amoled", 0x3390EC, null, null).get("windowBackgroundWhite") == 0xFF000000, "amoled page is pure black");
        check(SofntPalette.derive("light", 0x3390EC, null, null).get("windowBackgroundWhite") == 0xFFFFFFFF, "light page is white");
        check(SofntPalette.derive("dark", 0x3390EC, 0x222222, 0xEEEEEE).get("windowBackgroundWhite") == 0xFF222222, "own background respected");
        // a bad own text color is corrected, not trusted
        Map<String, Integer> low = SofntPalette.derive("dark", 0x3390EC, 0x222222, 0x2A2A2A);
        check(SofntPalette.contrast(low.get("windowBackgroundWhiteBlackText"), low.get("windowBackgroundWhite")) >= 4.5, "unreadable own text corrected");
        // explicit colors beat the palette
        Variant mixed = new Variant();
        mixed.mode = "dark"; mixed.seed.put("accent", 0xFF3390EC); mixed.colors.put("chat_outBubble", 0xFF123456);
        check(SofntFTheme.resolve(mixed).get("chat_outBubble") == 0xFF123456 && SofntFTheme.resolve(mixed).size() >= 40, "explicit color wins over the palette");
        check(SofntPalette.guessMode(Map.of("windowBackgroundWhite", 0xFF000000)).equals("amoled"), "guess amoled");
        check(SofntPalette.guessMode(Map.of("windowBackgroundWhite", 0xFFFFFFFF)).equals("light"), "guess light");

        // rules
        Theme three = SofntThemeLogic.fromAccent("Blue", 0x3390EC, null, true);
        check(three.variants.size() == 3 && three.rules.size() == 3, "three variants and three rules");
        SofntThemeLogic.Context c = new SofntThemeLogic.Context();
        check(SofntThemeLogic.pick(three, c).id.equals("light"), "light system -> light");
        c.systemDark = true;
        check(SofntThemeLogic.pick(three, c).id.equals("dark"), "dark system -> dark");
        c.batterySaver = true;
        check(SofntThemeLogic.pick(three, c).id.equals("amoled"), "battery saver -> amoled");
        Theme night = new Theme();
        night.variants.add(copyVariant("day", "light")); night.variants.add(copyVariant("night", "dark"));
        Rule nr = new Rule(); nr.use = "night"; nr.hourFrom = 22; nr.hourTo = 6; night.rules.add(nr);
        SofntThemeLogic.Context h = new SofntThemeLogic.Context();
        h.hour = 23; check(SofntThemeLogic.pick(night, h).id.equals("night"), "23:00 is night (window passes midnight)");
        h.hour = 3; check(SofntThemeLogic.pick(night, h).id.equals("night"), "03:00 is night");
        h.hour = 6; check(SofntThemeLogic.pick(night, h).id.equals("day"), "06:00 is day");
        h.hour = 12; check(SofntThemeLogic.pick(night, h).id.equals("day"), "12:00 is day");
        Theme low2 = new Theme();
        low2.variants.add(copyVariant("a", "light")); low2.variants.add(copyVariant("b", "amoled"));
        Rule lr = new Rule(); lr.use = "b"; lr.batteryBelow = 20; low2.rules.add(lr);
        SofntThemeLogic.Context lc = new SofntThemeLogic.Context();
        lc.batteryPercent = 19; check(SofntThemeLogic.pick(low2, lc).id.equals("b"), "19% < 20");
        lc.batteryPercent = 20; check(SofntThemeLogic.pick(low2, lc).id.equals("a"), "20% is not below 20");
        check(SofntThemeLogic.pick(new Theme(), c) == null, "no variants -> null");
        Theme noRules = new Theme();
        noRules.variants.add(copyVariant("x", "light")); noRules.variants.add(copyVariant("y", "dark"));
        SofntThemeLogic.Context dc = new SofntThemeLogic.Context(); dc.systemDark = true;
        check(SofntThemeLogic.pick(noRules, dc).id.equals("y"), "no rules: mode fits the system");

        // layers
        Theme base = new Theme();
        base.name = "Base";
        Variant bd = copyVariant("dark", "dark");
        bd.colors.put("a", 1); bd.colors.put("b", 2); bd.wallpaper = png(); bd.wallpaperExt = "png";
        base.variants.add(bd);
        Theme over = new Theme();
        Variant od = copyVariant("dark", "dark");
        od.colors.put("b", 99); od.colors.put("c", 3);
        Gradient og = new Gradient(); og.target = "t";
        for (int i = 0; i < 2; i++) { Stop s = new Stop(); s.pos = i; s.color = i; og.stops.add(s); }
        od.gradients.add(og);
        over.variants.add(od);
        over.variants.add(copyVariant("extra", "light"));
        Theme merged = SofntThemeLogic.layer(base, over);
        Variant md = merged.variant("dark");
        check(md.colors.get("a") == 1 && md.colors.get("b") == 99 && md.colors.get("c") == 3, "upper layer wins, lower stays");
        check(md.gradients.size() == 1 && md.wallpaper != null, "gradient added, wallpaper of the base kept");
        check(merged.variant("extra") != null && merged.name.equals("Base"), "variant only in the upper layer is added");
        check(bd.colors.size() == 2, "layering does not change the base");

        // from accent: round trip through a file and into attheme
        Theme made = SofntThemeLogic.fromAccent("Mint", 0x2ECC71, "dark", false);
        Result mr = SofntFTheme.read(written(made));
        check(mr.theme.variants.size() == 1 && mr.theme.variants.get(0).seed.get("accent") == 0xFF2ECC71, "made theme survives a file");
        check(SofntFTheme.resolve(mr.theme.variants.get(0)).size() >= 40, "made theme resolves to a full palette");

        if (failed == 0) {
            System.out.println("FThemeTest: all passed");
        } else {
            System.out.println("FThemeTest: " + failed + " failed");
            System.exit(1);
        }
    }

    static Variant copyVariant(String id, String mode) {
        Variant v = new Variant();
        v.id = id; v.name = id; v.mode = mode;
        return v;
    }
}
