import com.sofnt.messenger.fonts.SofntFontSlots;
import com.sofnt.messenger.parallax.SofntParallax;

import java.util.LinkedHashMap;
import java.util.Map;

/** FR-21 (font slots) and FR-24 (parallax math). Run with sofnt/tests/run_fonts.sh */
public class FontsParallaxTest {
    static int failed = 0;

    static void check(boolean ok, String what) {
        if (!ok) {
            failed++;
            System.out.println("FAIL: " + what);
        }
    }

    public static void main(String[] args) {
        // which Telegram font goes to which slot
        check("regular".equals(SofntFontSlots.slotForAsset("fonts/rregular.ttf")), "regular asset");
        check("bold".equals(SofntFontSlots.slotForAsset("fonts/rmedium.ttf")), "medium -> bold");
        check("bold".equals(SofntFontSlots.slotForAsset("fonts/rextrabold.ttf")), "extra bold -> bold");
        check("italic".equals(SofntFontSlots.slotForAsset("fonts/ritalic.ttf")), "italic asset");
        check("italic".equals(SofntFontSlots.slotForAsset("fonts/rmediumitalic.ttf")), "medium italic -> italic");
        check("mono".equals(SofntFontSlots.slotForAsset("fonts/rmono.ttf")), "mono asset");
        check(SofntFontSlots.slotForAsset("fonts/rcondensedbold.ttf") == null, "condensed bold is left alone");
        check(SofntFontSlots.slotForAsset("fonts/emoji.ttf") == null && SofntFontSlots.slotForAsset(null) == null, "other assets are left alone");

        // font file headers
        check(SofntFontSlots.isFontHeader(new byte[]{0, 1, 0, 0, 9}, 5), "TrueType header");
        check(SofntFontSlots.isFontHeader("OTTOxx".getBytes(), 6), "OpenType header");
        check(SofntFontSlots.isFontHeader("ttcf".getBytes(), 4), "collection header");
        check(!SofntFontSlots.isFontHeader("wOFF".getBytes(), 4), "WOFF is refused");
        check(!SofntFontSlots.isFontHeader("%PDF".getBytes(), 4), "PDF is refused");
        check(!SofntFontSlots.isFontHeader(new byte[]{0, 1}, 2) && !SofntFontSlots.isFontHeader(null, 0), "too short / null");

        // names and state text
        check("font".equals(SofntFontSlots.cleanName("  ")) && "font".equals(SofntFontSlots.cleanName(null)), "empty name");
        check(!SofntFontSlots.cleanName("a\tb\nc").contains("\t") && !SofntFontSlots.cleanName("a\tb\nc").contains("\n"), "no tabs or line breaks in a name");
        check(SofntFontSlots.cleanName("x".repeat(200)).length() == 60, "name is cut to 60");
        Map<String, String> m = new LinkedHashMap<>();
        m.put("bold", "Inter Bold.ttf");
        m.put("regular", "Inter\tRegular.ttf");
        m.put("nonsense", "x");
        String text = SofntFontSlots.encode(m);
        Map<String, String> back = SofntFontSlots.decode(text);
        check(back.size() == 2 && "Inter Bold.ttf".equals(back.get("bold")) && "Inter Regular.ttf".equals(back.get("regular")), "state survives encode/decode: " + back);
        check(SofntFontSlots.decode("").isEmpty() && SofntFontSlots.decode(null).isEmpty() && SofntFontSlots.decode("junk\nbold").isEmpty(), "bad state text gives nothing");
        check(SofntFontSlots.fileName("mono").equals("font_mono.bin"), "file name of a slot");

        // parallax
        check(SofntParallax.maxShift(1000f, 100) == 100f, "strength 100 -> 10% of the height");
        check(SofntParallax.maxShift(1000f, 50) == 50f, "strength 50 -> 5% of the height");
        check(SofntParallax.maxShift(1000f, 0) == 0f && SofntParallax.maxShift(1000f, -5) == 0f, "strength 0 / negative -> no shift");
        check(SofntParallax.maxShift(1000f, 900) == 100f, "strength is clamped to 100");
        check(Math.abs(SofntParallax.next(0f, 100, 50f) - (-15f)) < 1e-4, "scrolling up moves the background up by 15%");
        check(Math.abs(SofntParallax.next(0f, -100, 50f) - 15f) < 1e-4, "scrolling down moves it down");
        check(SofntParallax.next(-49f, 100, 50f) == -50f, "shift stops at the limit (up)");
        check(SofntParallax.next(49f, -100, 50f) == 50f, "shift stops at the limit (down)");
        check(SofntParallax.next(10f, 5, 0f) == 0f, "limit 0 keeps the background still");
        float shift = 37f, h = 800f, s = SofntParallax.scaleFor(shift, h);
        // after scaling around the center and moving by shift, the top edge must not go below 0 and the bottom must not go above h
        float top = shift + h / 2 - s * (h / 2), bottom = shift + h / 2 + s * (h / 2);
        check(top <= 1e-3f && bottom >= h - 1e-3f, "moved background still covers the view: " + top + " .. " + bottom);
        shift = -37f;
        s = SofntParallax.scaleFor(shift, h);
        top = shift + h / 2 - s * (h / 2);
        bottom = shift + h / 2 + s * (h / 2);
        check(top <= 1e-3f && bottom >= h - 1e-3f, "same for the other direction");
        check(SofntParallax.scaleFor(0f, 800f) == 1f && SofntParallax.scaleFor(5f, 0f) == 1f, "no shift -> no enlargement");

        if (failed == 0) {
            System.out.println("FontsParallaxTest: all passed");
        } else {
            System.out.println("FontsParallaxTest: " + failed + " failed");
            System.exit(1);
        }
    }
}
