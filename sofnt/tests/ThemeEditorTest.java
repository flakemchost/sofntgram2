import com.sofnt.messenger.theme.*;
import com.sofnt.messenger.theme.SofntFTheme.*;
import com.sofnt.messenger.theme.SofntReactiveEngine.*;

import java.io.*;
import java.util.*;

/** FR-50: tests of the editors behind the theme screens (variants, colors, gradients, wallpaper, layers, rules, reactive, pictures). */
public class ThemeEditorTest {
    static int failed = 0;

    static void check(boolean ok, String what) {
        if (!ok) {
            failed++;
            System.out.println("FAIL: " + what);
        }
    }

    static byte[] png() {
        byte[] b = new byte[40];
        b[0] = (byte) 0x89; b[1] = 'P'; b[2] = 'N'; b[3] = 'G';
        return b;
    }

    static Theme roundTrip(Theme t) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        SofntFTheme.write(t, out, 1L, "t");
        return SofntFTheme.read(out.toByteArray()).theme;
    }

    static int[] solid(int argb, int n) {
        int[] px = new int[n];
        Arrays.fill(px, argb);
        return px;
    }

    static int[] mix(int[] a, int[] b) {
        int[] px = new int[a.length + b.length];
        System.arraycopy(a, 0, px, 0, a.length);
        System.arraycopy(b, 0, px, a.length, b.length);
        return px;
    }

    public static void main(String[] args) throws Exception {
        variants();
        colors();
        gradients();
        wallpaper();
        images();
        rules();
        layers();
        mood();
        reactive();
        compat();
        placement();
        if (failed == 0) {
            System.out.println("ThemeEditorTest: all passed");
        } else {
            System.out.println("ThemeEditorTest: " + failed + " FAILED");
            System.exit(1);
        }
    }

    // ------------------------------------------------------------------ 2. variants
    static void variants() throws Exception {
        Theme t = SofntThemeLogic.fromAccent("T", 0x3390EC, null, true); // light, dark, amoled + 3 rules
        check(t.variants.size() == 3 && t.rules.size() == 3, "fromAccent gives 3 variants and 3 rules");
        Variant v = SofntThemeEdit.addVariant(t, "Night blue", "dark", 0x5588FF);
        check(v != null && v.id.equals("night-blue") && t.variants.size() == 4, "add variant, id from name");
        check(SofntThemeEdit.generatedCount(v) > 40, "a new variant gets the generated palette");
        check(SofntThemeEdit.addVariant(t, "Night blue", "dark", 0x5588FF).id.equals("night-blue-2"), "ids stay unique");
        while (SofntThemeEdit.canAddVariant(t)) {
            SofntThemeEdit.addVariant(t, "x", "light", 0xFF0000);
        }
        check(t.variants.size() == 8 && SofntThemeEdit.addVariant(t, "9", "light", 1) == null, "at most 8 variants");
        check(SofntThemeEdit.duplicate(t, v, "copy") == null, "duplicate refused at 8");
        SofntThemeEdit.delete(t, t.variants.get(7));
        Variant c = SofntThemeEdit.duplicate(t, v, "Night copy");
        check(c != null && c != v && t.variants.indexOf(c) == t.variants.indexOf(v) + 1, "copy goes after the original");
        c.colors.put("divider", 0xFF123456);
        check(!v.colors.containsKey("divider"), "a copy is independent");
        SofntThemeEdit.rename(c, "  Renamed  ");
        check(c.name.equals("Renamed") && c.id.equals("night-copy"), "rename changes the name, not the id");
        int from = t.variants.indexOf(c);
        check(SofntThemeEdit.move(t, from, 0) && t.variants.get(0) == c, "move");
        check(!SofntThemeEdit.move(t, 0, 99), "move out of range refused");
        SofntThemeEdit.setMode(c, "amoled");
        check(c.mode.equals("amoled"), "set mode");
        SofntThemeEdit.setMode(c, "weird");
        check(c.mode.equals("amoled"), "bad mode is ignored");
        Variant dark = t.variant("dark");
        int rulesBefore = t.rules.size();
        check(SofntThemeEdit.delete(t, dark) && t.variant("dark") == null && t.rules.size() == rulesBefore - 1, "delete drops the rules that pointed at it");
        Theme one = new Theme();
        one.variants.add(new Variant());
        check(!SofntThemeEdit.delete(one, one.variants.get(0)), "the last variant stays");
        Theme back = roundTrip(t);
        check(back.variants.size() == t.variants.size(), "all variants are saved");
        for (int i = 0; i < t.variants.size(); i++) {
            check(back.variants.get(i).id.equals(t.variants.get(i).id) && back.variants.get(i).mode.equals(t.variants.get(i).mode), "order and mode kept: " + i);
        }
    }

    // ------------------------------------------------------------------ 3. colors
    static void colors() {
        check(SofntColorKeys.all().size() > 300, "many keys: " + SofntColorKeys.all().size());
        int total = 0;
        for (Map.Entry<String, Integer> e : SofntColorKeys.counts().entrySet()) {
            total += e.getValue();
        }
        check(total == SofntColorKeys.all().size(), "every key is in a group");
        for (String g : SofntColorKeys.GROUPS) {
            check(!SofntColorKeys.keys(g, null).isEmpty(), "group is not empty: " + g);
        }
        check(SofntColorKeys.keys(null, "chat in bubble").contains("chat_inBubble"), "search by words");
        check(SofntColorKeys.keys(null, "zzzzqq").isEmpty(), "search finds nothing");
        check(SofntColorKeys.groupOf("chat_inBubble").equals(SofntColorKeys.MESSAGES), "inBubble is a message color");
        check(SofntColorKeys.groupOf("windowBackgroundWhiteLinkText").equals(SofntColorKeys.LINKS), "link color group");

        Variant v = new Variant();
        v.id = "d"; v.mode = "dark";
        v.seed.put("accent", 0xFF3390EC);
        Integer orig = SofntThemeEdit.effective(v, "chat_inBubble");
        check(orig != null, "effective color of a generated key");
        check(!SofntThemeEdit.isManual(v, "chat_inBubble"), "generated is not manual");
        SofntThemeEdit.setColor(v, "chat_inBubble", 0xFF445566);
        check(SofntThemeEdit.effective(v, "chat_inBubble") == 0xFF445566 && SofntThemeEdit.isManual(v, "chat_inBubble"), "set color wins");
        SofntThemeEdit.resetColor(v, "chat_inBubble");
        check(SofntThemeEdit.effective(v, "chat_inBubble").equals(orig), "reset goes back to the generated color");
        check(!SofntThemeEdit.setColor(v, "sofntPlate", 0xFF000000), "reserved keys are refused");
        SofntThemeEdit.setColor(v, "chat_inBubble", 0xFF445566);
        SofntThemeEdit.setColor(v, "chat_outBubble", 0xFF223344);
        SofntThemeEdit.setColor(v, "divider", 0xFF111111);
        int messages = SofntThemeEdit.manualCount(v, SofntColorKeys.MESSAGES);
        check(messages == 2, "manual count of a group");
        check(SofntThemeEdit.resetGroup(v, SofntColorKeys.MESSAGES) == 2 && v.colors.size() == 1, "reset a group");

        // contrast 4.5:1 with a warning and a fix
        Variant w = new Variant();
        w.id = "l"; w.mode = "light";
        w.seed.put("accent", 0xFF3390EC);
        check(SofntThemeEdit.contrastIssues(w).isEmpty(), "a generated palette has no contrast problems");
        SofntThemeEdit.setColor(w, "chat_messageTextIn", SofntThemeEdit.effective(w, "chat_inBubble"));
        List<SofntContrast.Issue> issues = SofntThemeEdit.contrastIssues(w, "chat_messageTextIn");
        check(!issues.isEmpty() && issues.get(0).ratio < 4.5, "unreadable text is reported");
        check(SofntThemeEdit.fixContrast(w, issues) > 0, "fix writes colors");
        check(SofntThemeEdit.contrastIssues(w, "chat_messageTextIn").isEmpty(), "after the fix the text is readable");
        check(SofntPalette.contrast(w.colors.get("chat_messageTextIn"), SofntThemeEdit.effective(w, "chat_inBubble")) >= 4.5, "fixed text is 4.5:1");
    }

    // ------------------------------------------------------------------ 4. gradients
    static void gradients() throws Exception {
        Variant v = new Variant();
        v.id = "d"; v.mode = "dark";
        v.seed.put("accent", 0xFF3390EC);
        Gradient g = SofntThemeEdit.newGradient(v, "chat_wallpaper", "radial");
        check("radial".equals(g.type) && g.stops.size() == 2, "new radial gradient for the wallpaper");
        check("linear".equals(SofntThemeEdit.newGradient(v, "chat_outBubble", "radial").type), "radial is not offered for bubbles");
        check(SofntThemeEdit.addStop(g) && g.stops.size() == 3, "add a stop");
        check(SofntThemeEdit.addStop(g) && g.stops.size() == 4, "add a fourth stop");
        check(!SofntThemeEdit.addStop(g), "no fifth stop in the editor");
        check(SofntThemeEdit.removeStop(g, 1) && g.stops.size() == 3, "remove a stop");
        SofntThemeEdit.removeStop(g, 0);
        check(!SofntThemeEdit.removeStop(g, 0) && g.stops.size() == 2, "two stops stay");
        g.radius = 0.4f; g.centerX = 0.25f; g.centerY = 0.75f;
        check(SofntThemeEdit.setGradient(v, g), "set radial wallpaper gradient");
        Gradient bad = SofntThemeEdit.newGradient(v, "chat_outBubble", "linear");
        bad.type = "radial";
        check(!SofntThemeEdit.setGradient(v, bad), "radial outgoing bubble is refused");
        Variant back = roundTrip(wrap(v)).variants.get(0);
        Gradient r = SofntThemeEdit.gradientOf(back, "chat_wallpaper");
        check(r != null && "radial".equals(r.type) && Math.abs(r.radius - 0.4f) < 1e-3 && Math.abs(r.centerX - 0.25f) < 1e-3 && Math.abs(r.centerY - 0.75f) < 1e-3, "radial parameters are saved");
        // the colors at the center and at the edge
        Gradient rg = SofntThemeEdit.copyGradient(r);
        rg.centerX = 0.5f; rg.centerY = 0.5f; rg.radius = 0.5f;
        int center = SofntGradientMath.colorAtPoint(rg, 0.5f, 0.5f, 100, 100);
        int edge = SofntGradientMath.colorAtPoint(rg, 1.0f, 0.5f, 100, 100);
        check(center == (rg.stops.get(0).color) && edge == rg.stops.get(rg.stops.size() - 1).color, "radial: first stop in the center, last at the radius");
        // linear: stops are drawn as Telegram keys, the angle is kept
        Gradient lin = SofntThemeEdit.newGradient(v, "chat_outBubble", "linear");
        lin.angle = 90;
        SofntThemeEdit.setGradient(v, lin);
        Map<String, Integer> full = SofntFTheme.resolveFull(v, true);
        check(full.get("chat_outBubbleGradient") != null, "outgoing gradient reaches Telegram's keys");
        check(!full.containsKey("chat_wallpaper_gradient_rotation"), "a radial wallpaper does not use the linear keys");
        SofntThemeEdit.removeGradient(v, "chat_outBubble");
        check(SofntThemeEdit.gradientOf(v, "chat_outBubble") == null, "remove a gradient");
        // an old reader sees v1 fields only: the file still says formatVersion 1
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        SofntFTheme.write(wrap(v), out, 1L, "t");
        check(zipText(out.toByteArray(), "manifest.json").contains("\"formatVersion\":1"), "format version is still 1");
    }

    static Theme wrap(Variant v) {
        Theme t = new Theme();
        t.variants.add(v);
        return t;
    }

    static String zipText(byte[] zip, String name) throws Exception {
        java.util.zip.ZipInputStream in = new java.util.zip.ZipInputStream(new ByteArrayInputStream(zip));
        java.util.zip.ZipEntry e;
        while ((e = in.getNextEntry()) != null) {
            if (e.getName().equals(name)) {
                ByteArrayOutputStream o = new ByteArrayOutputStream();
                byte[] b = new byte[4096];
                int n;
                while ((n = in.read(b)) > 0) o.write(b, 0, n);
                return new String(o.toByteArray(), "UTF-8");
            }
        }
        return "";
    }

    // ------------------------------------------------------------------ 5. wallpaper
    static void wallpaper() throws Exception {
        Variant v = new Variant();
        v.id = "d"; v.mode = "dark";
        v.seed.put("accent", 0xFF3390EC);
        check(!SofntThemeEdit.setWallpaper(v, new byte[]{1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13}), "a non-picture is refused");
        check(SofntThemeEdit.setWallpaper(v, png()), "a png is accepted");
        WallpaperOptions o = SofntThemeEdit.wallpaperOptions(v);
        o.scale = 900; o.offsetX = -300; o.dim = 99; o.opacity = 1;
        Variant back = roundTrip(wrap(v)).variants.get(0);
        WallpaperOptions b = back.wallpaperOptions;
        check(b != null && b.scale == 400 && b.offsetX == -100 && b.dim == 80 && b.opacity == 10, "wallpaper options are limited and saved");
        check(back.wallpaper != null && "png".equals(back.wallpaperExt), "the picture is saved with the options");
        // an old file has no options
        Variant plain = new Variant();
        plain.id = "p";
        SofntThemeEdit.setWallpaper(plain, png());
        check(roundTrip(wrap(plain)).variants.get(0).wallpaperOptions == null, "old wallpaper without options stays without");
        // baked wallpaper goes into the attheme
        byte[] baked = png();
        baked[39] = 7;
        byte[] att = SofntFTheme.toAttheme(v, true, baked);
        check(indexOf(att, "WPS\n".getBytes()) > 0 && indexOf(att, new byte[]{(byte) 0x89, 'P', 'N', 'G', 0}) > 0, "the baked wallpaper is in the attheme");
        o.mode = "default";
        check(indexOf(SofntFTheme.toAttheme(v, true), "WPS\n".getBytes()) < 0, "mode default: no wallpaper of ours");
        SofntThemeEdit.resetWallpaper(v);
        check(v.wallpaper == null && v.wallpaperOptions == null, "back to the standard wallpaper");
    }

    static int indexOf(byte[] d, byte[] p) {
        outer:
        for (int i = 0; i <= d.length - p.length; i++) {
            for (int j = 0; j < p.length; j++) if (d[i + j] != p[j]) continue outer;
            return i;
        }
        return -1;
    }

    // ------------------------------------------------------------------ 9. pictures
    static void images() throws Exception {
        Theme t = SofntThemeLogic.fromAccent("T", 0x3390EC, "dark", false);
        check(SofntThemeEdit.addImage(t, new byte[20]) == null, "a non-picture is not added");
        String id = SofntThemeEdit.addImage(t, png());
        check("img1".equals(id), "picture added");
        check(SofntThemeEdit.replaceImage(t, id, png()) && !SofntThemeEdit.replaceImage(t, id, new byte[20]), "replace checks the format");
        Theme back = roundTrip(t);
        check(back.images.size() == 1 && back.images.get(0).id.equals(id), "pictures are saved");
        for (int i = 0; i < 10; i++) SofntThemeEdit.addImage(t, png());
        check(t.images.size() == SofntFTheme.MAX_IMAGES, "picture limit");
        check(SofntThemeEdit.removeImage(t, id) && SofntThemeEdit.image(t, id) == null, "remove a picture");
        // it can become the wallpaper
        Image im = back.images.get(0);
        check(SofntThemeEdit.setWallpaper(back.variants.get(0), im.data), "a theme picture can be the wallpaper");
    }

    // ------------------------------------------------------------------ 7. rules
    static void rules() throws Exception {
        Theme t = SofntThemeLogic.fromAccent("T", 0x3390EC, null, true);
        t.rules.clear();
        SofntThemeLogic.Context c = new SofntThemeLogic.Context();
        Rule night = new Rule();
        night.use = "dark"; night.hourFrom = 22; night.hourTo = 6;
        check(SofntThemeEdit.addRule(t, night) && SofntThemeEdit.overMidnight(night), "rule over midnight");
        Rule saver = new Rule();
        saver.use = "amoled"; saver.batterySaver = true;
        SofntThemeEdit.addRule(t, saver);
        Rule low = new Rule();
        low.use = "amoled"; low.batteryBelow = 20;
        SofntThemeEdit.addRule(t, low);
        Rule sys = new Rule();
        sys.use = "light"; sys.systemDark = false;
        SofntThemeEdit.addRule(t, sys);
        check(t.rules.size() == 4, "four rules");
        c.hour = 23; c.systemDark = false;
        SofntThemeLogic.Pick p = SofntThemeLogic.pickWithRule(t, c);
        check(p.variant.id.equals("dark") && p.ruleIndex == 0, "23:00 -> dark by rule 0");
        c.hour = 3;
        check(SofntThemeLogic.pickWithRule(t, c).ruleIndex == 0, "03:00 is inside 22-6");
        c.hour = 12;
        check(SofntThemeLogic.pickWithRule(t, c).variant.id.equals("light"), "noon -> light by system");
        c.batterySaver = true;
        p = SofntThemeLogic.pickWithRule(t, c);
        check(p.variant.id.equals("amoled") && p.ruleIndex == 1, "battery saver");
        c.batterySaver = false; c.batteryPercent = 15;
        check(SofntThemeLogic.pickWithRule(t, c).ruleIndex == 2, "charge below 20");
        c.batteryPercent = 20;
        check(SofntThemeLogic.pickWithRule(t, c).ruleIndex == 3, "20 is not below 20");
        // priority
        check(SofntThemeEdit.moveRule(t, 3, 0), "move rule up");
        c.batteryPercent = 50; c.hour = 23;
        check(SofntThemeLogic.pickWithRule(t, c).variant.id.equals("light"), "priority: the first rule wins");
        // switch off
        SofntThemeEdit.setRuleEnabled(t, 0, false);
        check(SofntThemeLogic.pickWithRule(t, c).variant.id.equals("dark"), "a switched-off rule is skipped");
        Theme back = roundTrip(t);
        check(!back.rules.get(0).enabled && back.rules.get(1).enabled, "enabled flag is saved");
        // edit and delete
        Rule changed = SofntThemeEdit.copyRule(back.rules.get(1));
        changed.use = "amoled";
        check(SofntThemeEdit.replaceRule(t, 1, changed) && t.rules.get(1).use.equals("amoled"), "edit a rule");
        check(SofntThemeEdit.removeRule(t, 1) && t.rules.size() == 3, "delete a rule");
        // validation
        Rule empty = new Rule();
        empty.use = "dark";
        check("no_condition".equals(SofntThemeEdit.validateRule(t, empty)), "a rule needs a condition");
        Rule nov = new Rule();
        nov.use = "nope"; nov.systemDark = true;
        check("no_variant".equals(SofntThemeEdit.validateRule(t, nov)), "a rule needs an existing variant");
        Rule zero = new Rule();
        zero.use = "dark"; zero.hourFrom = 5; zero.hourTo = 5;
        check("bad_hours".equals(SofntThemeEdit.validateRule(t, zero)), "an empty window is refused");
        while (SofntThemeEdit.canAddRule(t)) {
            Rule r = new Rule();
            r.use = "dark"; r.systemDark = true;
            SofntThemeEdit.addRule(t, r);
        }
        check(t.rules.size() == 16, "16 rules at most");
    }

    // ------------------------------------------------------------------ 6. layers
    static void layers() {
        Theme base = SofntThemeLogic.fromAccent("Base", 0x3390EC, "dark", false);
        Variant dark = base.variants.get(0);
        Theme top1 = new Theme();
        top1.name = "Top1";
        Variant t1 = new Variant();
        t1.id = dark.id; t1.mode = "dark";
        t1.colors.put("divider", 0xFF111111);
        t1.gradients.add(SofntThemeEdit.newGradient(dark, "chat_wallpaper", "linear"));
        top1.variants.add(t1);
        Theme top2 = new Theme();
        Variant t2 = new Variant();
        t2.id = dark.id; t2.mode = "dark";
        t2.colors.put("divider", 0xFF222222);
        top2.variants.add(t2);
        SofntLayerStack s = new SofntLayerStack();
        check(s.compose() == null, "no base, no result");
        s.setBase(base);
        check(s.add(top1) && s.add(top2), "add layers");
        Variant r = s.compose().variant(dark.id);
        check(r.colors.get("divider") == 0xFF222222 && SofntThemeEdit.gradientOf(r, "chat_wallpaper") != null, "later layer wins, gradient comes from the lower layer");
        s.move(1, 0);
        check(s.compose().variant(dark.id).colors.get("divider") == 0xFF111111, "order changes the result");
        s.setEnabled(0, false);
        check(s.compose().variant(dark.id).colors.get("divider") == 0xFF111111 && s.enabledCount() == 1, "a switched-off layer is skipped");
        s.setEnabled(1, false);
        check(!s.compose().variant(dark.id).colors.containsKey("divider"), "all layers off = the base");
        check(!base.variants.get(0).colors.containsKey("divider"), "the base is not changed");
        s.remove(0);
        check(s.layers().size() == 1, "remove a layer");
        for (int i = 0; i < 6; i++) s.add(top2);
        check(s.layers().size() == SofntLayerStack.MAX_LAYERS, "4 layers at most");
        s.setBase(top2);
        check(s.base() == top2 && s.layers().size() == 4, "a new base keeps the layers");
    }

    // ------------------------------------------------------------------ 8. mood
    static void mood() {
        int[] red = solid(0xFFE03020, 400);
        SofntMood.Result e = SofntMood.analyze(red);
        check(SofntMood.ENERGETIC.equals(e.mood) && e.accent != SofntCoverColor.NONE, "bright saturated red is energetic: " + e.mood);
        SofntMood.Result d = SofntMood.analyze(solid(0xFF14101E, 400));
        check(SofntMood.DARK.equals(d.mood) && d.accent == SofntCoverColor.NONE, "a near-black cover is dark and has no color");
        SofntMood.Result grey = SofntMood.analyze(solid(0xFF909090, 400));
        check(grey.accent == SofntCoverColor.NONE, "a grey cover gives no accent");
        SofntMood.Result cool = SofntMood.analyze(solid(0xFF4070A0, 400));
        check(SofntMood.COOL.equals(cool.mood), "steel blue is cool: " + cool.mood);
        // Mood is not Cover
        check(SofntCoverColor.dominant(solid(0xFF4070A0, 400)) != cool.accent, "mood shapes the color, cover does not");
        check(SofntMood.analyze(mix(solid(0xFFE03020, 200), solid(0xFF2060E0, 200))).secondary != SofntCoverColor.NONE, "two colors give a second color");
        check(SofntMood.analyze(null).accent == SofntCoverColor.NONE, "no pixels, no result");
        int[] pal = SofntCoverColor.palette(mix(solid(0xFFE03020, 200), solid(0xFF2060E0, 150)), 3);
        check(pal.length == 2, "palette of two colors: " + pal.length);
    }

    // ------------------------------------------------------------------ 8. reactive
    static Input input(String mode) {
        Input in = new Input();
        in.reactive = new Reactive();
        in.reactive.mode = mode;
        in.reactive.minIntervalSec = 20;
        in.playback = Playback.PLAYING;
        in.trackKey = "a";
        in.cover = solid(0xFFE03020, 400);
        in.positionMs = 30_000; in.durationMs = 120_000; in.sampleAt = 1000; in.now = 1000;
        in.now = 100_000;
        in.sampleAt = 100_000;
        return in;
    }

    static Applied applied(Decision d, Input in, String key) {
        Applied a = new Applied();
        a.active = true;
        a.accent = d.layer.accent;
        a.angle = d.layer.wallpaper == null ? -1 : d.layer.wallpaper.angle;
        a.trackKey = key;
        a.at = in.now;
        a.mood = d.layer.mood;
        return a;
    }

    static void reactive() {
        Input in = input(Reactive.COVER);
        Decision d = SofntReactiveEngine.decide(in, null);
        check(d.action == Action.APPLY && d.layer.wallpaper == null, "cover: apply the accent only");
        Applied a = applied(d, in, "a");
        // same track again, nothing to do
        in.now += 5000;
        check(SofntReactiveEngine.decide(in, a).reason.equals("same"), "the same color is not applied again");
        // other track with a far color, too soon
        in.trackKey = "b";
        in.cover = solid(0xFF2060E0, 400);
        d = SofntReactiveEngine.decide(in, a);
        check(d.action == Action.KEEP && d.reason.equals("too_soon") && d.retryAfterMs > 0 && d.retryAfterMs <= 20_000, "protection from frequent updates, with a retry time");
        in.now += 30_000;
        check(SofntReactiveEngine.decide(in, a).action == Action.APPLY, "after the interval the new track is applied");
        // pause
        in.playback = Playback.PAUSED;
        check(SofntReactiveEngine.decide(in, a).reason.equals("paused_hold") && SofntReactiveEngine.decide(in, a).action == Action.KEEP, "pause holds the colors");
        in.reactive.pause = "restore";
        check(SofntReactiveEngine.decide(in, a).action == Action.RESTORE, "pause restores when asked");
        in.reactive.pause = "hold";
        // stop
        in.playback = Playback.NONE;
        check(SofntReactiveEngine.decide(in, a).action == Action.RESTORE && SofntReactiveEngine.decide(in, a).reason.equals("stopped"), "stop restores");
        check(SofntReactiveEngine.decide(in, null).action == Action.KEEP, "stop with nothing applied: nothing to do");
        // no cover
        in.playback = Playback.PLAYING;
        in.cover = null;
        check(SofntReactiveEngine.decide(in, a).action == Action.RESTORE && SofntReactiveEngine.decide(in, a).reason.equals("no_cover"), "a track without cover restores the colors");
        in.cover = solid(0xFF909090, 400);
        check(SofntReactiveEngine.decide(in, a).reason.equals("no_color"), "a grey cover restores the colors");
        // switched off
        in = input(Reactive.STATIC);
        check(SofntReactiveEngine.decide(in, a).action == Action.RESTORE && SofntReactiveEngine.decide(in, null).action == Action.KEEP, "static mode does not react");
        in = input(Reactive.COVER);
        in.musicEnabled = false;
        check(SofntReactiveEngine.decide(in, a).reason.equals("off"), "music services off: no reaction");

        // intensity: 10% stays near the accent of the theme
        in = input(Reactive.COVER);
        in.baseAccent = 0xFF3390EC;
        in.reactive.intensity = 100;
        int full = SofntReactiveEngine.layerFor(in).accent;
        in.reactive.intensity = 20;
        int weak = SofntReactiveEngine.layerFor(in).accent;
        check(SofntCoverColor.distance(weak, 0xFF3390EC) < SofntCoverColor.distance(full, 0xFF3390EC), "intensity pulls the color toward the theme");

        // mood: accent plus a wallpaper gradient
        in = input(Reactive.MOOD);
        d = SofntReactiveEngine.decide(in, null);
        check(d.action == Action.APPLY && d.layer.wallpaper != null && !d.layer.mood.isEmpty(), "mood gives an accent, a gradient and a mood");

        // visualizer: the angle follows the real position
        in = input(Reactive.VISUALIZER);
        in.positionMs = 0;
        Layer l0 = SofntReactiveEngine.layerFor(in);
        in.positionMs = 60_000;
        Layer l1 = SofntReactiveEngine.layerFor(in);
        check(l0.wallpaper.angle == 0 && l1.wallpaper.angle == 180, "visualizer angle follows the position: " + l0.wallpaper.angle + "/" + l1.wallpaper.angle);
        in.playback = Playback.PAUSED;
        check(SofntReactiveEngine.decide(in, null).action == Action.KEEP, "visualizer stands still while paused");
        check(SofntReactiveEngine.progress(10_000, 100_000, true, 0, 20_000) > 0.299f && SofntReactiveEngine.progress(10_000, 100_000, false, 0, 20_000) < 0.101f, "position advances only while playing");
        check(SofntReactiveEngine.progress(10_000, 0, false, 0, 0) >= 0f, "unknown duration is handled");
        check(SofntReactiveEngine.angleDistance(350, 10) == 20, "angle distance wraps");
        in = input(Reactive.VISUALIZER);
        in.positionMs = 0;
        d = SofntReactiveEngine.decide(in, null);
        Applied av = applied(d, in, "a");
        in.now += 30_000; in.sampleAt = in.now; in.positionMs = 2000; // +2 s: under one 15-degree step of 120 s
        check(SofntReactiveEngine.decide(in, av).reason.equals("same"), "a tiny move of the sweep is not applied");

        // the temporary layer does not overwrite the theme or manual colors
        Variant base = new Variant();
        base.id = "d"; base.mode = "dark";
        base.seed.put("accent", 0xFF3390EC);
        base.colors.put("chats_actionBackground", 0xFF00FF00);
        in = input(Reactive.MOOD);
        Layer layer = SofntReactiveEngine.layerFor(in);
        Variant over = SofntReactiveEngine.overlay(base, layer);
        check(base.seed.get("accent") == 0xFF3390EC && base.gradients.isEmpty(), "the stored variant is untouched");
        check(over.seed.get("accent") == (0xFF000000 | layer.accent) && SofntThemeEdit.gradientOf(over, "chat_wallpaper") != null, "the layer carries the accent and a gradient");
        check(SofntFTheme.resolveFull(over, true).get("chats_actionBackground") == 0xFF00FF00, "a manual color wins over the music");
        check(SofntReactiveEngine.blockedByManual(base) == 1, "manual accent colors are counted");
        Variant withWp = SofntThemeEdit.copyVariant(base);
        SofntThemeEdit.setWallpaper(withWp, png());
        check(SofntThemeEdit.gradientOf(SofntReactiveEngine.overlay(withWp, layer), "chat_wallpaper") == null, "a wallpaper picture is not covered by a gradient");
        Variant ownGrad = SofntThemeEdit.copyVariant(base);
        ownGrad.gradients.add(SofntThemeEdit.newGradient(base, "chat_wallpaper", "linear"));
        Gradient keep = SofntThemeEdit.gradientOf(ownGrad, "chat_wallpaper");
        check(SofntReactiveEngine.overlay(ownGrad, layer).gradients.size() == 1, "an own wallpaper gradient is kept");
        check(keep != null, "own gradient present");
        // the way back
        check(SofntReactiveEngine.overlay(base, null).seed.get("accent") == 0xFF3390EC, "restore = the theme as stored");

        // transitions
        check(SofntReactiveEngine.transition(0xFF000000, 0xFFFFFFFF, 0).size() == 1, "0 s: one step");
        List<Integer> steps = SofntReactiveEngine.transition(0xFF000000, 0xFFFFFFFF, 10);
        check(steps.size() == 5 && steps.get(4) == 0xFFFFFFFF, "10 s: five steps, ends at the target");
    }

    // ------------------------------------------------------------------ 5. where the wallpaper picture goes
    static void placement() {
        float[] r = SofntWallpaperMath.place(1000, 1000, 720, 1280, 100, 0, 0);
        check(Math.abs(r[3] - 1280) < 0.01 && Math.abs(r[2] - 1280) < 0.01 && Math.abs(r[0] - (-280)) < 0.01 && r[1] == 0, "square picture covers a tall screen, centered");
        float[] left = SofntWallpaperMath.place(1000, 1000, 720, 1280, 100, -100, 0);
        float[] right = SofntWallpaperMath.place(1000, 1000, 720, 1280, 100, 100, 0);
        check(Math.abs(left[0]) < 0.01 && Math.abs(right[0] + right[2] - 720) < 0.01, "shift shows the left or the right edge");
        float[] zoom = SofntWallpaperMath.place(1000, 1000, 720, 1280, 200, 0, 0);
        check(Math.abs(zoom[2] - 2560) < 0.01, "zoom 200% doubles the size");
        float[] bad = SofntWallpaperMath.place(0, 0, 720, 1280, 100, 0, 0);
        check(bad[2] == 720 && bad[3] == 1280, "an empty picture does not break");
        Variant v = new Variant();
        v.id = "d";
        check(!SofntWallpaperMath.needsBake(v), "no options, nothing to render");
        SofntThemeEdit.setWallpaper(v, png());
        SofntThemeEdit.wallpaperOptions(v).dim = 30;
        check(SofntWallpaperMath.needsBake(v), "a dimmed picture is rendered");
        SofntThemeEdit.wallpaperOptions(v).dim = 0;
        check(!SofntWallpaperMath.needsBake(v), "default look is the picture as it is");
        Variant g = new Variant();
        g.id = "g";
        g.seed.put("accent", 0xFF3390EC);
        Gradient lin = SofntThemeEdit.newGradient(g, "chat_wallpaper", "linear");
        SofntThemeEdit.setGradient(g, lin);
        SofntThemeEdit.wallpaperOptions(g).mode = WallpaperOptions.GRADIENT;
        check(!SofntWallpaperMath.needsBake(g), "a linear wallpaper gradient is drawn by Telegram, not rendered");
        Gradient rad = SofntThemeEdit.newGradient(g, "chat_wallpaper", "radial");
        SofntThemeEdit.setGradient(g, rad);
        check(SofntWallpaperMath.needsBake(g), "a radial wallpaper gradient is rendered into the wallpaper");
    }

    // ------------------------------------------------------------------ 13. compatibility
    static void compat() throws Exception {
        // an old-style file (no new fields) reads, and rules default to enabled
        Theme t = SofntThemeLogic.fromAccent("Old", 0x3390EC, null, true);
        Theme back = roundTrip(t);
        check(back.rules.size() == 3 && back.rules.get(0).enabled, "old rules are enabled");
        check(back.reactive == null && back.images.isEmpty(), "no reactive block and no pictures in an old theme");
        // reactive block written by the old reader (mode + interval only) reads with the new defaults
        Theme r = SofntThemeLogic.fromAccent("R", 0x3390EC, "dark", false);
        r.reactive = new Reactive();
        r.reactive.mode = Reactive.COVER;
        Theme rb = roundTrip(r);
        check(rb.reactive.intensity == 100 && rb.reactive.transitionSec == 0 && !rb.reactive.restoreOnPause(), "reactive defaults");
        // .attheme
        String text = "windowBackgroundWhite=-1\nchat_inBubble=-986896\nchat_wallpaper=-657931\n";
        byte[] data = text.getBytes("UTF-8");
        SofntFTheme.Result res = SofntFTheme.fromAttheme(data, "Plain");
        check(res.theme.variants.size() == 1 && res.theme.variants.get(0).colors.size() == 3, "an attheme becomes a theme of one variant");
        Variant v = res.theme.variants.get(0);
        SofntThemeEdit.setColor(v, "chat_inBubble", 0xFF112233);
        Theme saved = roundTrip(res.theme);
        check(saved.variants.get(0).colors.get("chat_inBubble") == 0xFF112233, "an attheme edited and saved as ftheme");
        // the attheme round trip keeps the colors
        byte[] att = SofntFTheme.toAttheme(saved.variants.get(0), false);
        check(new String(att, "UTF-8").contains("chat_inBubble=" + 0xFF112233), "attheme export of the edit");
    }
}
