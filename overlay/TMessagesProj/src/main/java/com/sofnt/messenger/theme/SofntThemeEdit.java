package com.sofnt.messenger.theme;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * FR-50: the editing operations behind the theme screens. Pure Java, so every button of the editor has a test.
 * Nothing here is a second copy of an existing mechanism: colors come from SofntFTheme.resolveFull / SofntPalette, the contrast check is
 * SofntContrast, the layer merge is SofntThemeLogic.layer, the rule choice is SofntThemeLogic.pickWithRule.
 */
public final class SofntThemeEdit {
    private SofntThemeEdit() {}

    public static final int MAX_EDITOR_STOPS = 4;
    public static final int DEFAULT_ACCENT = 0xFF3390EC;

    // ------------------------------------------------------------------ copies

    public static SofntFTheme.Theme copyTheme(SofntFTheme.Theme t) {
        SofntFTheme.Theme c = new SofntFTheme.Theme();
        c.name = t.name;
        c.author = t.author;
        c.createdAt = t.createdAt;
        for (SofntFTheme.Variant v : t.variants) {
            c.variants.add(copyVariant(v));
        }
        for (SofntFTheme.Rule r : t.rules) {
            c.rules.add(copyRule(r));
        }
        if (t.reactive != null) {
            c.reactive = copyReactive(t.reactive);
        }
        if (t.scene3d != null) {
            c.scene3d = t.scene3d.copy();
        }
        if (t.typingAnim != null) {
            c.typingAnim = t.typingAnim.clone();
        }
        for (SofntFTheme.Image im : t.images) {
            SofntFTheme.Image n = new SofntFTheme.Image();
            n.id = im.id;
            n.data = im.data;
            n.ext = im.ext;
            c.images.add(n);
        }
        return c;
    }

    /** Deep copy: colors, seed, gradients (own objects), wallpaper (bytes are shared, they are never changed in place). */
    public static SofntFTheme.Variant copyVariant(SofntFTheme.Variant v) {
        SofntFTheme.Variant c = new SofntFTheme.Variant();
        c.id = v.id;
        c.name = v.name;
        c.mode = v.mode;
        c.seed.putAll(v.seed);
        c.colors.putAll(v.colors);
        for (SofntFTheme.Gradient g : v.gradients) {
            c.gradients.add(copyGradient(g));
        }
        c.wallpaper = v.wallpaper;
        c.wallpaperExt = v.wallpaperExt;
        c.wallpaperOptions = v.wallpaperOptions == null ? null : v.wallpaperOptions.copy();
        return c;
    }

    public static SofntFTheme.Gradient copyGradient(SofntFTheme.Gradient g) {
        SofntFTheme.Gradient c = new SofntFTheme.Gradient();
        c.target = g.target;
        c.type = g.type;
        c.angle = g.angle;
        c.radius = g.radius;
        c.centerX = g.centerX;
        c.centerY = g.centerY;
        for (SofntFTheme.Stop s : g.stops) {
            SofntFTheme.Stop n = new SofntFTheme.Stop();
            n.pos = s.pos;
            n.color = s.color;
            c.stops.add(n);
        }
        return c;
    }

    public static SofntFTheme.Rule copyRule(SofntFTheme.Rule r) {
        SofntFTheme.Rule c = new SofntFTheme.Rule();
        c.use = r.use;
        c.systemDark = r.systemDark;
        c.batterySaver = r.batterySaver;
        c.batteryBelow = r.batteryBelow;
        c.hourFrom = r.hourFrom;
        c.hourTo = r.hourTo;
        c.enabled = r.enabled;
        return c;
    }

    public static SofntFTheme.Reactive copyReactive(SofntFTheme.Reactive r) {
        SofntFTheme.Reactive c = new SofntFTheme.Reactive();
        c.mode = r.mode;
        c.minIntervalSec = r.minIntervalSec;
        c.intensity = r.intensity;
        c.transitionSec = r.transitionSec;
        c.pause = r.pause;
        return c;
    }

    // ------------------------------------------------------------------ variants

    /** A free id built from a name or a mode ("dark", "dark-2", ...). */
    public static String uniqueId(SofntFTheme.Theme t, String wish) {
        String base = wish == null ? "" : wish.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_-]+", "-").replaceAll("^[^a-z0-9]+", "");
        if (base.isEmpty()) {
            base = "variant";
        }
        if (base.length() > 28) {
            base = base.substring(0, 28);
        }
        String id = base;
        int n = 2;
        while (t.variant(id) != null) {
            id = base + "-" + n++;
        }
        return id;
    }

    public static boolean canAddVariant(SofntFTheme.Theme t) {
        return t.variants.size() < SofntFTheme.MAX_VARIANTS;
    }

    /** The accent of a variant: its seed, else a color that its palette has, else the default blue. */
    public static int accentOf(SofntFTheme.Variant v) {
        Integer a = v.seed.get("accent");
        if (a == null) {
            a = v.colors.get("chats_actionBackground");
        }
        if (a == null) {
            a = v.colors.get("windowBackgroundWhiteBlueText");
        }
        return a == null ? DEFAULT_ACCENT : (0xFF000000 | a);
    }

    /** A new variant made by the existing palette generator from one accent color (SofntPalette through the seed). Null when there are 8 already. */
    public static SofntFTheme.Variant addVariant(SofntFTheme.Theme t, String name, String mode, int accent) {
        if (!canAddVariant(t)) {
            return null;
        }
        SofntFTheme.Variant v = new SofntFTheme.Variant();
        v.mode = SofntFTheme.validMode(mode) ? mode : SofntFTheme.LIGHT;
        v.name = SofntFTheme.cleanText(name, SofntFTheme.MAX_NAME, v.mode);
        v.id = uniqueId(t, name == null || name.trim().isEmpty() ? v.mode : name);
        v.seed.put("accent", 0xFF000000 | accent);
        t.variants.add(v);
        return v;
    }

    /** A copy of a variant, placed right after it. Null when there are 8 already. */
    public static SofntFTheme.Variant duplicate(SofntFTheme.Theme t, SofntFTheme.Variant v, String name) {
        if (!canAddVariant(t) || t.variants.indexOf(v) < 0) {
            return null;
        }
        SofntFTheme.Variant c = copyVariant(v);
        c.name = SofntFTheme.cleanText(name, SofntFTheme.MAX_NAME, v.name);
        c.id = uniqueId(t, name == null || name.trim().isEmpty() ? v.id : name);
        t.variants.add(t.variants.indexOf(v) + 1, c);
        return c;
    }

    /** Only the shown name changes; the id (which rules point at) stays. */
    public static void rename(SofntFTheme.Variant v, String name) {
        v.name = SofntFTheme.cleanText(name, SofntFTheme.MAX_NAME, v.name);
    }

    /** Deletes a variant and the rules that pointed at it. The last variant cannot be deleted. Returns false then. */
    public static boolean delete(SofntFTheme.Theme t, SofntFTheme.Variant v) {
        if (t.variants.size() <= 1 || !t.variants.remove(v)) {
            return false;
        }
        t.rules.removeIf(r -> r.use.equals(v.id));
        return true;
    }

    public static boolean move(SofntFTheme.Theme t, int from, int to) {
        if (from < 0 || to < 0 || from >= t.variants.size() || to >= t.variants.size() || from == to) {
            return false;
        }
        t.variants.add(to, t.variants.remove(from));
        return true;
    }

    public static void setMode(SofntFTheme.Variant v, String mode) {
        if (SofntFTheme.validMode(mode)) {
            v.mode = mode;
        }
    }

    // ------------------------------------------------------------------ colors

    /** The color that is really used for a key (palette, explicit colors, dark underlay, gradient keys); null if the variant has none. */
    public static Integer effective(SofntFTheme.Variant v, String key) {
        return SofntFTheme.resolveFull(v, true).get(key);
    }

    /** True when the key was set by hand (it is in colors) and so wins over the palette and over reactive colors. */
    public static boolean isManual(SofntFTheme.Variant v, String key) {
        return v.colors.containsKey(key);
    }

    public static boolean setColor(SofntFTheme.Variant v, String key, int argb) {
        if (!SofntFTheme.validKey(key) || v.colors.size() >= SofntFTheme.MAX_COLORS) {
            return false;
        }
        v.colors.put(key, argb);
        return true;
    }

    /** Back to the generated value. */
    public static void resetColor(SofntFTheme.Variant v, String key) {
        v.colors.remove(key);
    }

    /** Resets every manual color of a group (SofntColorKeys groups). Returns how many were reset. */
    public static int resetGroup(SofntFTheme.Variant v, String group) {
        int n = 0;
        for (String k : new ArrayList<>(v.colors.keySet())) {
            if (group.equals(SofntColorKeys.groupOf(k))) {
                v.colors.remove(k);
                n++;
            }
        }
        return n;
    }

    public static int manualCount(SofntFTheme.Variant v, String group) {
        int n = 0;
        for (String k : v.colors.keySet()) {
            if (group == null || group.equals(SofntColorKeys.groupOf(k))) {
                n++;
            }
        }
        return n;
    }

    /** Pairs of text and background that are below 4.5:1 in the variant as it will be drawn. */
    public static List<SofntContrast.Issue> contrastIssues(SofntFTheme.Variant v) {
        return SofntContrast.check(SofntFTheme.resolveFull(v, true));
    }

    /** Only the issues that involve one key (to warn right after that key was changed). */
    public static List<SofntContrast.Issue> contrastIssues(SofntFTheme.Variant v, String key) {
        return SofntContrast.checkKey(SofntFTheme.resolveFull(v, true), key);
    }

    /** "Fix it": writes the suggested colors into the manual colors. Returns how many keys changed. */
    public static int fixContrast(SofntFTheme.Variant v, List<SofntContrast.Issue> issues) {
        return SofntContrast.fix(v.colors, issues);
    }

    // ------------------------------------------------------------------ gradients

    public static SofntFTheme.Gradient gradientOf(SofntFTheme.Variant v, String target) {
        for (SofntFTheme.Gradient g : v.gradients) {
            if (g.target.equals(target)) {
                return g;
            }
        }
        return null;
    }

    /** A starting gradient for a target: two stops from the accent and the surface of the variant. */
    public static SofntFTheme.Gradient newGradient(SofntFTheme.Variant v, String target, String type) {
        SofntFTheme.Gradient g = new SofntFTheme.Gradient();
        g.target = target;
        g.type = "radial".equals(type) && SofntGradientMath.supportsRadial(target) ? "radial" : "linear";
        g.angle = 135;
        Integer from = effective(v, target);
        int a = from == null ? 0xFF202428 : from;
        int b = accentOf(v);
        g.stops.add(stop(0f, 0xFF000000 | a));
        g.stops.add(stop(1f, SofntPalette.mix(0xFF000000 | a, b, 0.6f)));
        return g;
    }

    public static SofntFTheme.Stop stop(float pos, int color) {
        SofntFTheme.Stop s = new SofntFTheme.Stop();
        s.pos = pos;
        s.color = color;
        return s;
    }

    /** Puts a gradient on the variant (replaces the one of the same target). Radial is refused for targets that cannot draw it. */
    public static boolean setGradient(SofntFTheme.Variant v, SofntFTheme.Gradient g) {
        if (g.target == null || g.target.isEmpty()) {
            return false;
        }
        if ("radial".equals(g.type) && !SofntGradientMath.supportsRadial(g.target)) {
            return false;
        }
        SofntGradientMath.normalize(g, MAX_EDITOR_STOPS);
        if (g.stops.size() < 2) {
            return false;
        }
        v.gradients.removeIf(x -> x.target.equals(g.target));
        if (v.gradients.size() >= SofntFTheme.MAX_GRADIENTS) {
            return false;
        }
        v.gradients.add(g);
        return true;
    }

    public static void removeGradient(SofntFTheme.Variant v, String target) {
        v.gradients.removeIf(x -> x.target.equals(target));
    }

    /** Adds a stop in the middle of the widest gap, colored as the gradient is there. False at 4 stops. */
    public static boolean addStop(SofntFTheme.Gradient g) {
        if (g.stops.size() >= MAX_EDITOR_STOPS) {
            return false;
        }
        SofntGradientMath.normalize(g, SofntFTheme.MAX_STOPS);
        int at = 0;
        float widest = -1;
        for (int i = 0; i + 1 < g.stops.size(); i++) {
            float gap = g.stops.get(i + 1).pos - g.stops.get(i).pos;
            if (gap > widest) {
                widest = gap;
                at = i;
            }
        }
        float pos = (g.stops.get(at).pos + g.stops.get(at + 1).pos) / 2f;
        g.stops.add(at + 1, stop(pos, SofntGradientMath.colorAt(g, pos)));
        return true;
    }

    /** Removes a stop; a gradient keeps at least two. */
    public static boolean removeStop(SofntFTheme.Gradient g, int index) {
        if (g.stops.size() <= 2 || index < 0 || index >= g.stops.size()) {
            return false;
        }
        g.stops.remove(index);
        return true;
    }

    // ------------------------------------------------------------------ wallpaper

    /** Sets the picture of a variant. False when it is not a png, jpg or webp, or is too big. */
    public static boolean setWallpaper(SofntFTheme.Variant v, byte[] data) {
        String ext = SofntFTheme.imageExt(data);
        if (ext == null || data.length > SofntFTheme.MAX_WALLPAPER_BYTES) {
            return false;
        }
        v.wallpaper = data;
        v.wallpaperExt = ext;
        if (v.wallpaperOptions != null && !SofntFTheme.WallpaperOptions.IMAGE.equals(v.wallpaperOptions.mode)) {
            v.wallpaperOptions.mode = SofntFTheme.WallpaperOptions.IMAGE;
        }
        return true;
    }

    /** Back to the standard wallpaper: no picture, no options, no wallpaper gradient. */
    public static void resetWallpaper(SofntFTheme.Variant v) {
        v.wallpaper = null;
        v.wallpaperExt = null;
        v.wallpaperOptions = null;
        removeGradient(v, "chat_wallpaper");
    }

    public static SofntFTheme.WallpaperOptions wallpaperOptions(SofntFTheme.Variant v) {
        if (v.wallpaperOptions == null) {
            v.wallpaperOptions = new SofntFTheme.WallpaperOptions();
        }
        return v.wallpaperOptions;
    }

    // ------------------------------------------------------------------ pictures of the theme

    public static String addImage(SofntFTheme.Theme t, byte[] data) {
        String ext = SofntFTheme.imageExt(data);
        if (ext == null || data.length > SofntFTheme.MAX_IMAGE_BYTES || t.images.size() >= SofntFTheme.MAX_IMAGES) {
            return null;
        }
        SofntFTheme.Image im = new SofntFTheme.Image();
        int n = 1;
        String id;
        do {
            id = "img" + n++;
        } while (image(t, id) != null);
        im.id = id;
        im.data = data;
        im.ext = ext;
        t.images.add(im);
        return id;
    }

    public static SofntFTheme.Image image(SofntFTheme.Theme t, String id) {
        for (SofntFTheme.Image im : t.images) {
            if (im.id.equals(id)) {
                return im;
            }
        }
        return null;
    }

    public static boolean replaceImage(SofntFTheme.Theme t, String id, byte[] data) {
        SofntFTheme.Image im = image(t, id);
        String ext = SofntFTheme.imageExt(data);
        if (im == null || ext == null || data.length > SofntFTheme.MAX_IMAGE_BYTES) {
            return false;
        }
        im.data = data;
        im.ext = ext;
        return true;
    }

    public static boolean removeImage(SofntFTheme.Theme t, String id) {
        return t.images.removeIf(x -> x.id.equals(id));
    }

    // ------------------------------------------------------------------ rules (priority = position in the list)

    public static boolean canAddRule(SofntFTheme.Theme t) {
        return t.rules.size() < SofntFTheme.MAX_RULES;
    }

    /** null when the rule is fine, else a short code: no_variant, no_condition, bad_hours. */
    public static String validateRule(SofntFTheme.Theme t, SofntFTheme.Rule r) {
        if (t.variant(r.use) == null) {
            return "no_variant";
        }
        if (r.hourFrom != null && r.hourTo != null && r.hourFrom.equals(r.hourTo)) {
            return "bad_hours"; // an empty window would never match
        }
        if ((r.hourFrom == null) != (r.hourTo == null)) {
            return "bad_hours";
        }
        if (r.systemDark == null && r.batterySaver == null && r.batteryBelow == null && r.hourFrom == null) {
            return "no_condition";
        }
        return null;
    }

    public static boolean addRule(SofntFTheme.Theme t, SofntFTheme.Rule r) {
        if (!canAddRule(t) || validateRule(t, r) != null) {
            return false;
        }
        t.rules.add(r);
        return true;
    }

    public static boolean replaceRule(SofntFTheme.Theme t, int index, SofntFTheme.Rule r) {
        if (index < 0 || index >= t.rules.size() || validateRule(t, r) != null) {
            return false;
        }
        t.rules.set(index, r);
        return true;
    }

    public static boolean removeRule(SofntFTheme.Theme t, int index) {
        if (index < 0 || index >= t.rules.size()) {
            return false;
        }
        t.rules.remove(index);
        return true;
    }

    public static boolean moveRule(SofntFTheme.Theme t, int from, int to) {
        if (from < 0 || to < 0 || from >= t.rules.size() || to >= t.rules.size() || from == to) {
            return false;
        }
        t.rules.add(to, t.rules.remove(from));
        return true;
    }

    public static void setRuleEnabled(SofntFTheme.Theme t, int index, boolean enabled) {
        if (index >= 0 && index < t.rules.size()) {
            t.rules.get(index).enabled = enabled;
        }
    }

    /** True when the window goes over midnight (22 -> 6). */
    public static boolean overMidnight(SofntFTheme.Rule r) {
        return r.hourFrom != null && r.hourTo != null && r.hourFrom > r.hourTo;
    }

    // ------------------------------------------------------------------ reactive

    public static SofntFTheme.Reactive ensureReactive(SofntFTheme.Theme t) {
        if (t.reactive == null) {
            t.reactive = new SofntFTheme.Reactive();
        }
        return t.reactive;
    }

    /** For tests: the number of colors the generator gives a variant. */
    public static int generatedCount(SofntFTheme.Variant v) {
        Map<String, Integer> m = SofntFTheme.resolve(v);
        return m.size();
    }
}
