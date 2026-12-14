package com.sofnt.messenger.theme;

import java.util.Map;

/** Rules, layers and ready-made themes for .ftheme (FR-20). Pure Java. */
public final class SofntThemeLogic {
    private SofntThemeLogic() {}

    /** What the device looks like right now. */
    public static final class Context {
        public boolean systemDark;
        public boolean batterySaver;
        public int batteryPercent = 100;
        public int hour;
    }

    /**
     * The variant to use now: the first rule whose conditions all match; with no matching rule, the first variant whose mode fits the system
     * (dark or AMOLED for a dark system, light for a light one); otherwise the first variant.
     */
    public static SofntFTheme.Variant pick(SofntFTheme.Theme theme, Context c) {
        return pickWithRule(theme, c).variant;
    }

    /** The choice and the rule that made it (FR-50: the screen shows which rule fired last). */
    public static final class Pick {
        public SofntFTheme.Variant variant;
        /** index in theme.rules, or -1 when no rule matched and the fallback chose */
        public int ruleIndex = -1;
    }

    public static Pick pickWithRule(SofntFTheme.Theme theme, Context c) {
        Pick pick = new Pick();
        if (theme.variants.isEmpty()) {
            return pick;
        }
        for (int i = 0; i < theme.rules.size(); i++) {
            SofntFTheme.Rule r = theme.rules.get(i);
            if (r.enabled && matches(r, c)) {
                SofntFTheme.Variant v = theme.variant(r.use);
                if (v != null) {
                    pick.variant = v;
                    pick.ruleIndex = i;
                    return pick;
                }
            }
        }
        pick.variant = fallback(theme, c);
        return pick;
    }

    private static SofntFTheme.Variant fallback(SofntFTheme.Theme theme, Context c) {
        for (SofntFTheme.Variant v : theme.variants) {
            boolean isDark = !SofntFTheme.LIGHT.equals(v.mode);
            if (isDark == c.systemDark) {
                return v;
            }
        }
        return theme.variants.get(0);
    }

    static boolean matches(SofntFTheme.Rule r, Context c) {
        if (r.systemDark != null && r.systemDark != c.systemDark) return false;
        if (r.batterySaver != null && r.batterySaver != c.batterySaver) return false;
        if (r.batteryBelow != null && c.batteryPercent >= r.batteryBelow) return false;
        if (r.hourFrom != null && r.hourTo != null) {
            int from = r.hourFrom, to = r.hourTo, h = c.hour;
            boolean in = from <= to ? (h >= from && h < to) : (h >= from || h < to); // a window may pass midnight
            if (!in) return false;
        }
        return true;
    }

    /**
     * Layers: a base theme with other themes put on top, in order. Per variant id, colors and gradients of the upper layer win,
     * a wallpaper of the upper layer replaces the lower one. A variant that only the upper layer has is added. Rules of the base stay.
     */
    public static SofntFTheme.Theme layer(SofntFTheme.Theme base, SofntFTheme.Theme... overlays) {
        SofntFTheme.Theme out = new SofntFTheme.Theme();
        out.name = base.name;
        out.author = base.author;
        out.createdAt = base.createdAt;
        for (SofntFTheme.Variant v : base.variants) {
            out.variants.add(copy(v));
        }
        out.rules.addAll(base.rules);
        out.reactive = base.reactive;
        out.images.addAll(base.images);
        out.scene3d = base.scene3d;
        for (SofntFTheme.Theme o : overlays) {
            if (o.reactive != null) {
                out.reactive = o.reactive;
            }
            if (o.scene3d != null) {
                out.scene3d = o.scene3d;
            }
            for (SofntFTheme.Image im : o.images) {
                out.images.removeIf(x -> x.id.equals(im.id));
                if (out.images.size() < SofntFTheme.MAX_IMAGES) {
                    out.images.add(im);
                }
            }
            for (SofntFTheme.Variant ov : o.variants) {
                SofntFTheme.Variant target = out.variant(ov.id);
                if (target == null) {
                    if (out.variants.size() < SofntFTheme.MAX_VARIANTS) {
                        out.variants.add(copy(ov));
                    }
                    continue;
                }
                target.seed.putAll(ov.seed);
                target.colors.putAll(ov.colors);
                for (SofntFTheme.Gradient g : ov.gradients) {
                    target.gradients.removeIf(x -> x.target.equals(g.target));
                    target.gradients.add(g);
                }
                if (ov.wallpaper != null) {
                    target.wallpaper = ov.wallpaper;
                    target.wallpaperExt = ov.wallpaperExt;
                }
                if (ov.wallpaperOptions != null) {
                    target.wallpaperOptions = ov.wallpaperOptions.copy();
                }
            }
        }
        return out;
    }

    private static SofntFTheme.Variant copy(SofntFTheme.Variant v) {
        SofntFTheme.Variant c = new SofntFTheme.Variant();
        c.id = v.id;
        c.name = v.name;
        c.mode = v.mode;
        c.seed.putAll(v.seed);
        c.colors.putAll(v.colors);
        c.gradients.addAll(v.gradients);
        c.wallpaper = v.wallpaper;
        c.wallpaperExt = v.wallpaperExt;
        c.wallpaperOptions = v.wallpaperOptions == null ? null : v.wallpaperOptions.copy();
        return c;
    }

    /**
     * "Make a theme from one color". With allModes the theme has three variants (light, dark, AMOLED) and rules that choose them:
     * battery saver gives AMOLED, a dark system gives dark, otherwise light. Otherwise one variant of the given mode.
     */
    public static SofntFTheme.Theme fromAccent(String name, int accent, String mode, boolean allModes) {
        SofntFTheme.Theme t = new SofntFTheme.Theme();
        t.name = SofntFTheme.cleanText(name, SofntFTheme.MAX_NAME, "Theme");
        String[] modes = allModes ? new String[]{SofntFTheme.LIGHT, SofntFTheme.DARK, SofntFTheme.AMOLED} : new String[]{mode};
        for (String m : modes) {
            SofntFTheme.Variant v = new SofntFTheme.Variant();
            v.id = m;
            v.name = m;
            v.mode = m;
            v.seed.put("accent", 0xFF000000 | accent);
            t.variants.add(v);
        }
        if (allModes) {
            SofntFTheme.Rule saver = new SofntFTheme.Rule();
            saver.use = SofntFTheme.AMOLED;
            saver.batterySaver = true;
            SofntFTheme.Rule dark = new SofntFTheme.Rule();
            dark.use = SofntFTheme.DARK;
            dark.systemDark = true;
            SofntFTheme.Rule light = new SofntFTheme.Rule();
            light.use = SofntFTheme.LIGHT;
            light.systemDark = false;
            t.rules.add(saver);
            t.rules.add(dark);
            t.rules.add(light);
        }
        return t;
    }

    /** For tests: how many keys the derived palette gives. */
    public static int paletteSize(Map<String, Integer> m) {
        return m.size();
    }
}
