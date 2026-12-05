import com.sofnt.messenger.theme.*;
import com.sofnt.messenger.theme.SofntFTheme.*;

import java.io.*;
import java.util.*;

/** Tests of what fix30 adds to the .ftheme core: gradients that reach the interface, the dark underlay, the reactive block, cover color. */
public class FThemeMusicTest {
    static int failed = 0;

    static void check(boolean ok, String what) {
        if (!ok) {
            failed++;
            System.out.println("FAIL: " + what);
        }
    }

    static Map<String, Integer> parse(byte[] attheme) {
        Map<String, Integer> m = new HashMap<>();
        for (String l : new String(attheme, java.nio.charset.StandardCharsets.UTF_8).split("\n")) {
            int eq = l.indexOf('=');
            if (eq > 0) {
                m.put(l.substring(0, eq), (int) Long.parseLong(l.substring(eq + 1)));
            }
        }
        return m;
    }

    static Gradient grad(String target, int angle, int... colors) {
        Gradient g = new Gradient();
        g.target = target;
        g.angle = angle;
        for (int i = 0; i < colors.length; i++) {
            Stop s = new Stop();
            s.pos = colors.length == 1 ? 0 : (float) i / (colors.length - 1);
            s.color = colors[i];
            g.stops.add(s);
        }
        return g;
    }

    public static void main(String[] a) throws Exception {
        // gradients -> Telegram's own keys
        Variant v = new Variant();
        v.id = "dark"; v.mode = "dark";
        v.seed.put("accent", 0xFF3390EC);
        v.gradients.add(grad("chat_wallpaper", 135, 0xFF101418, 0x801C2A3A, 0xFF223344));
        v.gradients.add(grad("chat_outBubble", 0, 0xFF2B5278, 0xFF1F3A5A));
        v.gradients.add(grad("actionbar", 0, 0xFF000000, 0xFFFFFFFF));
        Map<String, Integer> m = parse(SofntFTheme.toAttheme(v));
        check(m.get("chat_wallpaper") == 0xFF101418, "wallpaper gradient stop 1");
        check(m.get("chat_wallpaper_gradient_to") == 0xFF1C2A3A, "wallpaper gradient stop 2 is opaque");
        check(m.get("key_chat_wallpaper_gradient_to2") == 0xFF223344, "wallpaper gradient stop 3");
        check(m.get("chat_wallpaper_gradient_rotation") == 135, "wallpaper gradient angle");
        check(m.get("chat_outBubble") == 0xFF2B5278 && m.get("chat_outBubbleGradient") == 0xFF1F3A5A, "bubble gradient");
        check(m.get("chat_outBubbleGradientAnimated") == 0, "bubble gradient is not animated");
        check(SofntFTheme.gradientTargetApplied("chat_wallpaper") && !SofntFTheme.gradientTargetApplied("actionbar"), "applied targets");
        // an unknown target changes nothing
        Variant plain = new Variant();
        plain.id = "x"; plain.mode = "light";
        plain.seed.put("accent", 0xFF3390EC);
        plain.gradients.add(grad("actionbar", 0, 0xFF000000, 0xFFFFFFFF));
        Variant plain2 = new Variant();
        plain2.id = "x"; plain2.mode = "light";
        plain2.seed.put("accent", 0xFF3390EC);
        check(Arrays.equals(SofntFTheme.toAttheme(plain), SofntFTheme.toAttheme(plain2)), "unknown gradient target is ignored");
        // radial is not applied
        Variant radial = new Variant();
        radial.id = "x"; radial.mode = "light";
        Gradient rg = grad("chat_wallpaper", 0, 0xFF000000, 0xFFFFFFFF);
        rg.type = "radial";
        radial.gradients.add(rg);
        radial.colors.put("a", 1);
        check(!parse(SofntFTheme.toAttheme(radial)).containsKey("chat_wallpaper_gradient_rotation"), "radial gradient is not turned into Telegram keys");

        // dark underlay: more keys than the palette, palette wins, light variants get none
        Variant dk = new Variant();
        dk.id = "d"; dk.mode = "dark";
        dk.seed.put("accent", 0xFF3390EC);
        int palette = SofntFTheme.resolve(dk).size();
        Map<String, Integer> withBase = parse(SofntFTheme.toAttheme(dk));
        Map<String, Integer> without = parse(SofntFTheme.toAttheme(dk, false));
        check(withBase.size() > palette + 100, "dark underlay adds keys: " + withBase.size() + " vs palette " + palette);
        check(without.size() == palette, "no underlay = palette only");
        for (Map.Entry<String, Integer> e : SofntFTheme.resolve(dk).entrySet()) {
            check(withBase.get(e.getKey()).equals(e.getValue()), "palette wins over underlay: " + e.getKey());
        }
        Variant lt = new Variant();
        lt.id = "l"; lt.mode = "light";
        lt.seed.put("accent", 0xFF3390EC);
        check(parse(SofntFTheme.toAttheme(lt)).size() == SofntFTheme.resolve(lt).size(), "light variants get no underlay");
        // nothing from the underlay may be light: windowBackground-like keys of the underlay are dark
        int light = 0;
        for (Map.Entry<String, Integer> e : withBase.entrySet()) {
            String k = e.getKey();
            boolean surface = k.equals("windowBackgroundWhite") || k.equals("windowBackgroundGray") || k.equals("actionBarDefault")
                    || k.equals("chat_inBubble") || k.equals("chats_menuBackground") || k.equals("dialogBackground") || k.equals("chat_messagePanelBackground");
            if (surface && SofntPalette.luminance(e.getValue()) > 0.5) {
                light++;
            }
        }
        check(light == 0, "dark theme has no light window backgrounds (found " + light + ")");
        // reserved keys never come out
        dk.colors.put("sofntPlate", 0xFFFF0000);
        check(!parse(SofntFTheme.toAttheme(dk)).containsKey("sofntPlate"), "reserved key dropped");

        // reactive block round trip, unknown mode, limits
        Theme t = SofntThemeLogic.fromAccent("R", 0x2ECC71, "dark", false);
        t.reactive = new Reactive();
        t.reactive.mode = Reactive.COVER;
        t.reactive.minIntervalSec = 9999;
        ByteArrayOutputStream bo = new ByteArrayOutputStream();
        SofntFTheme.write(t, bo, 1L, "t");
        Result r = SofntFTheme.read(bo.toByteArray());
        check(r.theme.reactive != null && r.theme.reactive.active(), "reactive block survives a file");
        check(r.theme.reactive.minIntervalSec == 600, "interval is limited to 600");
        check(r.blocksSkipped == 0, "reactive block is known now, not skipped");
        t.reactive.mode = "banana";
        bo = new ByteArrayOutputStream();
        SofntFTheme.write(t, bo, 1L, "t");
        check(SofntFTheme.read(bo.toByteArray()).theme.reactive.mode.equals(Reactive.STATIC), "unknown mode becomes static");
        t.reactive.mode = Reactive.VISUALIZER;
        bo = new ByteArrayOutputStream();
        SofntFTheme.write(t, bo, 1L, "t");
        Theme vis = SofntFTheme.read(bo.toByteArray()).theme;
        check(vis.reactive.mode.equals(Reactive.VISUALIZER) && vis.reactive.active(), "visualizer mode is kept and acts since FR-50");
        Theme none = SofntThemeLogic.fromAccent("N", 0x2ECC71, "dark", false);
        bo = new ByteArrayOutputStream();
        SofntFTheme.write(none, bo, 1L, "t");
        check(SofntFTheme.read(bo.toByteArray()).theme.reactive == null, "no block, no reactive");
        // layers carry the reactive block of the upper layer
        Theme merged = SofntThemeLogic.layer(none, r.theme);
        check(merged.reactive != null, "layer takes reactive from the top");

        // cover color
        int[] red = new int[1024];
        Arrays.fill(red, 0xFFC03030);
        int c = SofntCoverColor.dominant(red);
        check(c != SofntCoverColor.NONE && ((c >> 16) & 0xFF) > 150 && (c & 0xFF) < 100, "red cover gives red");
        int[] grey = new int[1024];
        Arrays.fill(grey, 0xFF808080);
        check(SofntCoverColor.dominant(grey) == SofntCoverColor.NONE, "grey cover gives nothing");
        int[] mix = new int[1000];
        for (int i = 0; i < mix.length; i++) mix[i] = i < 700 ? 0xFF2040C0 : (i < 900 ? 0xFFC0C0C0 : 0xFFC03030);
        int blue = SofntCoverColor.dominant(mix);
        check((blue & 0xFF) > ((blue >> 16) & 0xFF), "majority color wins");
        int[] dark = new int[100];
        Arrays.fill(dark, 0xFF050505);
        check(SofntCoverColor.dominant(dark) == SofntCoverColor.NONE, "near black gives nothing");
        check(SofntCoverColor.dominant(new int[0]) == SofntCoverColor.NONE && SofntCoverColor.dominant(null) == SofntCoverColor.NONE, "empty input");
        // every result is usable as an accent: palette keeps the contrast
        for (int col : new int[]{0xFFFFFF00, 0xFF00FFFF, 0xFF102040, 0xFFFFC0C0}) {
            int[] px = new int[400];
            Arrays.fill(px, col);
            int acc = SofntCoverColor.dominant(px);
            if (acc != SofntCoverColor.NONE) {
                Map<String, Integer> pal = SofntPalette.derive("dark", acc, null, null);
                check(pal.size() >= 40, "palette from cover color");
            }
        }

        if (failed == 0) {
            System.out.println("FThemeMusicTest: all passed");
        } else {
            System.out.println("FThemeMusicTest: " + failed + " failed");
            System.exit(1);
        }
    }
}
