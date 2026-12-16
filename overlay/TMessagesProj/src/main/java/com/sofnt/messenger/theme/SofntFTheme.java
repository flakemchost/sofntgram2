package com.sofnt.messenger.theme;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

/**
 * FR-20: the .ftheme file. Pure Java (no Android classes), so it is covered by sofnt/tests/FThemeTest.java.
 * The format is documented in sofnt/docs/ftheme-format.md (NFR-2).
 *
 * A .ftheme is a ZIP archive (all text is UTF-8 JSON):
 *   manifest.json                  first entry: format, formatVersion, name, author, createdAt, app, appVersion, blocks
 *   blocks/theme.json              variants (light / dark / AMOLED / any), rules (when to use which), see below
 *   files/wallpapers/<id>.<ext>    optional wallpaper of a variant (png, jpg or webp)
 *   end.json                       last entry; a file without it was cut short and is refused
 *
 * A theme is only colors, gradients and pictures. It cannot carry code, and it cannot touch the "Changed in SoFntGram" plate (NFR-1):
 * color keys that start with "sofnt" are reserved for the plate and are dropped on import.
 * New features add new blocks or new fields; a reader skips what it does not know.
 */
public final class SofntFTheme {
    private SofntFTheme() {}

    public static final String FORMAT = "ftheme";
    public static final int FORMAT_VERSION = 1;
    public static final int THEME_BLOCK_VERSION = 1;
    public static final int WALLPAPERS_BLOCK_VERSION = 1;
    public static final int REACTIVE_BLOCK_VERSION = 1;
    public static final int IMAGES_BLOCK_VERSION = 1;
    public static final int SCENE3D_BLOCK_VERSION = 1;

    static final String MANIFEST = "manifest.json";
    static final String BLOCK_THEME = "blocks/theme.json";
    static final String BLOCK_REACTIVE = "blocks/reactive.json";
    static final String WALLPAPER_PREFIX = "files/wallpapers/";
    static final String IMAGE_PREFIX = "files/images/";
    static final String BLOCK_SCENE3D = "blocks/scene3d.json";
    static final String SCENE3D_PREFIX = "files/scene3d/";
    /** FR-23: the typing animation of the theme, a whole .fntanim file; it is checked by SofntAnimPack when the theme is applied */
    static final String ENTRY_TYPING = "files/typing.fntanim";
    public static final int TYPING_BLOCK_VERSION = 1;
    public static final long MAX_TYPING_BYTES = 8L * 1024 * 1024;
    public static final long MAX_SCENE_MODEL_BYTES = 24L * 1024 * 1024;
    public static final int MAX_SCENE_IMAGES = 8;
    static final String END = "end.json";

    public static final int MAX_COLORS = 2000;
    public static final int MAX_NAME = 64;
    public static final int MAX_VARIANTS = 8;
    public static final int MAX_RULES = 16;
    public static final int MAX_GRADIENTS = 16;
    public static final int MAX_STOPS = 8;
    public static final int MAX_IMAGES = 6;
    public static final long MAX_IMAGE_BYTES = 4L * 1024 * 1024;
    static final int MAX_ENTRIES = 32;
    static final long MAX_JSON_BYTES = 2L * 1024 * 1024;
    public static final long MAX_WALLPAPER_BYTES = 8L * 1024 * 1024;
    static final String RESERVED_PREFIX = "sofnt";

    public static final String LIGHT = "light";
    public static final String DARK = "dark";
    public static final String AMOLED = "amoled";

    private static final Pattern KEY = Pattern.compile("[A-Za-z][A-Za-z0-9_]{0,63}");
    private static final Pattern ID = Pattern.compile("[a-z0-9][a-z0-9_-]{0,31}");
    private static final Pattern COLOR = Pattern.compile("#([0-9A-Fa-f]{6}|[0-9A-Fa-f]{8})");

    public static final class Stop {
        public float pos;
        public int color;
    }

    /** A gradient for one place of the interface (target is a name the interface knows; unknown targets are stored and ignored). */
    public static final class Gradient {
        public String target = "";
        /** linear or radial */
        public String type = "linear";
        /** degrees, linear only */
        public int angle;
        /** radial only (FR-50): radius as a fraction of the longer side (0.05..2), center as fractions of width/height (0..1) */
        public float radius = 0.7f;
        public float centerX = 0.5f;
        public float centerY = 0.5f;
        public final List<Stop> stops = new ArrayList<>();
    }

    /**
     * How the wallpaper of a variant is drawn (FR-50). The picture is rendered with these settings into the wallpaper that Telegram gets.
     * mode: "image" (the picture of the variant), "gradient" (the gradient with target chat_wallpaper, linear or radial), "default" (no wallpaper of ours).
     */
    public static final class WallpaperOptions {
        public static final String IMAGE = "image";
        public static final String GRADIENT = "gradient";
        public static final String DEFAULT = "default";
        public String mode = IMAGE;
        /** zoom in percent, 100..400 (100 = the picture covers the screen) */
        public int scale = 100;
        /** shift of the picture, -100..100 percent of the free space, 0 = centered */
        public int offsetX;
        public int offsetY;
        /** darkening 0..80 percent */
        public int dim;
        /** opacity of the picture over the background color of the theme, 10..100 percent */
        public int opacity = 100;

        public boolean isDefaultLook() {
            return IMAGE.equals(mode) && scale == 100 && offsetX == 0 && offsetY == 0 && dim == 0 && opacity == 100;
        }

        public void clamp() {
            if (!IMAGE.equals(mode) && !GRADIENT.equals(mode) && !DEFAULT.equals(mode)) mode = IMAGE;
            scale = SofntFTheme.clamp(scale, 100, 400);
            offsetX = SofntFTheme.clamp(offsetX, -100, 100);
            offsetY = SofntFTheme.clamp(offsetY, -100, 100);
            dim = SofntFTheme.clamp(dim, 0, 80);
            opacity = SofntFTheme.clamp(opacity, 10, 100);
        }

        public WallpaperOptions copy() {
            WallpaperOptions c = new WallpaperOptions();
            c.mode = mode; c.scale = scale; c.offsetX = offsetX; c.offsetY = offsetY; c.dim = dim; c.opacity = opacity;
            return c;
        }
    }

    /** An extra picture of the theme (FR-50): png, jpg or webp, up to 4 MiB. It can be made the wallpaper of a variant. */
    public static final class Image {
        public String id = "";
        public byte[] data;
        public String ext = "png";
    }

    /** One look of a theme. colors are explicit values; seed (accent, background, text) is turned into a full palette by SofntPalette. */
    public static final class Variant {
        public String id = "main";
        public String name = "Main";
        public String mode = LIGHT;
        public final Map<String, Integer> seed = new LinkedHashMap<>();
        public final Map<String, Integer> colors = new LinkedHashMap<>();
        public final List<Gradient> gradients = new ArrayList<>();
        public byte[] wallpaper;
        public String wallpaperExt;
        /** null = the picture is used as it is (older files) */
        public WallpaperOptions wallpaperOptions;
    }

    /** When to use a variant. Every condition that is set must match; the first rule that matches wins. */
    public static final class Rule {
        public String use = "";
        public Boolean systemDark;
        public Boolean batterySaver;
        public Integer batteryBelow;
        public Integer hourFrom;
        public Integer hourTo;
        /** FR-50: a switched-off rule stays in the list and is skipped. Only written to the file when false. */
        public boolean enabled = true;
    }

    /**
     * Block "reactive" (v1): how the theme follows the music that plays now.
     * "static" = does not follow, "cover" = the accent is taken from the cover of the current track.
     * "mood" and "visualizer" are reserved: they are stored and read, and behave as "static" until they get an engine.
     */
    public static final class Reactive {
        public static final String STATIC = "static";
        public static final String COVER = "cover";
        public static final String MOOD = "mood";
        public static final String VISUALIZER = "visualizer";
        public String mode = STATIC;
        /** at most one change of colors per this many seconds, 5..600 */
        public int minIntervalSec = 20;
        /** FR-50: how strongly the cover color replaces the accent of the theme, 10..100 percent */
        public int intensity = 100;
        /** FR-50: seconds of the smooth change from one color to the next, 0..10 (0 = at once) */
        public int transitionSec = 0;
        /** FR-50: what a pause does: "hold" keeps the colors, "restore" goes back to the colors of the theme */
        public String pause = "hold";

        public boolean active() {
            return COVER.equals(mode) || MOOD.equals(mode) || VISUALIZER.equals(mode);
        }

        public boolean restoreOnPause() {
            return "restore".equals(pause);
        }

        public static boolean validMode(String m) {
            return STATIC.equals(m) || COVER.equals(m) || MOOD.equals(m) || VISUALIZER.equals(m);
        }
    }

    /** The 3D chat background of a theme: scene.json, the model (.glb / .obj, optional) and the pictures ("id.ext" -> bytes). */
    public static final class Scene3dData {
        public byte[] spec;
        public byte[] model;
        public String modelExt = "glb";
        public final Map<String, byte[]> images = new LinkedHashMap<>();

        public boolean valid() {
            return spec != null && spec.length > 0;
        }

        public Scene3dData copy() {
            Scene3dData c = new Scene3dData();
            c.spec = spec;
            c.model = model;
            c.modelExt = modelExt;
            c.images.putAll(images); // the bytes are never changed in place
            return c;
        }
    }

    public static final class Theme {
        public String name = "Theme";
        public String author = "";
        public long createdAt;
        public final List<Variant> variants = new ArrayList<>();
        public final List<Rule> rules = new ArrayList<>();
        /** Music-reactive behaviour (FR-84); null when the theme has none. */
        public Reactive reactive;
        /** FR-50: extra pictures (block "images") */
        public final List<Image> images = new ArrayList<>();
        /** The 3D chat background (block "scene3d"); null when the theme has none. */
        public Scene3dData scene3d;
        /** The bytes of a .fntanim with the typing animation of the theme (block "typinganim"); null when the theme has none. */
        public byte[] typingAnim;

        public Variant variant(String id) {
            for (Variant v : variants) {
                if (v.id.equals(id)) {
                    return v;
                }
            }
            return null;
        }
    }

    public static final class FThemeException extends Exception {
        /** not_ftheme, too_new, broken, too_big, empty */
        public final String code;

        public FThemeException(String code) {
            super(code);
            this.code = code;
        }
    }

    public static final class Result {
        public Theme theme;
        /** Colors, gradients, rules or variants that were dropped: bad key, bad value, a reserved key, too many. */
        public int skipped;
        /** Entries and fields of a newer format that this reader does not know. */
        public int blocksSkipped;
    }

    // ------------------------------------------------------------------ write

    public static void write(Theme theme, OutputStream out, long now, String appVersion) throws IOException {
        ZipOutputStream zip = new ZipOutputStream(out);
        try {
            JSONObject manifest = new JSONObject();
            JSONObject blocks = new JSONObject();
            JSONObject body = new JSONObject();
            JSONArray variants = new JSONArray();
            List<Variant> withWallpaper = new ArrayList<>();
            int count = 0;
            for (Variant v : theme.variants) {
                if (count++ >= MAX_VARIANTS || !validId(v.id)) {
                    continue;
                }
                JSONObject o = new JSONObject();
                o.put("id", v.id);
                o.put("name", cleanText(v.name, MAX_NAME, v.id));
                o.put("mode", validMode(v.mode) ? v.mode : LIGHT);
                if (!v.seed.isEmpty()) {
                    o.put("seed", colorsToJson(v.seed));
                }
                o.put("colors", colorsToJson(v.colors));
                if (!v.gradients.isEmpty()) {
                    JSONArray g = new JSONArray();
                    int gc = 0;
                    for (Gradient gr : v.gradients) {
                        if (gc++ >= MAX_GRADIENTS || gr.stops.size() < 2 || gr.stops.size() > MAX_STOPS) {
                            continue;
                        }
                        g.put(gradientToJson(gr));
                    }
                    o.put("gradients", g);
                }
                if (v.wallpaper != null && v.wallpaper.length > 0 && v.wallpaper.length <= MAX_WALLPAPER_BYTES && imageExt(v.wallpaper) != null) {
                    o.put("wallpaper", true);
                    withWallpaper.add(v);
                }
                if (v.wallpaperOptions != null) {
                    WallpaperOptions wo = v.wallpaperOptions.copy();
                    wo.clamp();
                    JSONObject w = new JSONObject();
                    w.put("mode", wo.mode);
                    w.put("scale", wo.scale);
                    w.put("offsetX", wo.offsetX);
                    w.put("offsetY", wo.offsetY);
                    w.put("dim", wo.dim);
                    w.put("opacity", wo.opacity);
                    o.put("wallpaperOptions", w);
                }
                variants.put(o);
            }
            body.put("variants", variants);
            JSONArray rules = new JSONArray();
            int rc = 0;
            for (Rule r : theme.rules) {
                if (rc++ >= MAX_RULES || !validId(r.use)) {
                    continue;
                }
                JSONObject o = new JSONObject();
                o.put("use", r.use);
                if (r.systemDark != null) o.put("systemDark", r.systemDark.booleanValue());
                if (r.batterySaver != null) o.put("batterySaver", r.batterySaver.booleanValue());
                if (r.batteryBelow != null) o.put("batteryBelow", r.batteryBelow.intValue());
                if (r.hourFrom != null) o.put("hourFrom", r.hourFrom.intValue());
                if (r.hourTo != null) o.put("hourTo", r.hourTo.intValue());
                if (!r.enabled) o.put("enabled", false);
                rules.put(o);
            }
            body.put("rules", rules);

            manifest.put("format", FORMAT);
            manifest.put("formatVersion", FORMAT_VERSION);
            manifest.put("name", cleanText(theme.name, MAX_NAME, "Theme"));
            manifest.put("author", cleanText(theme.author, MAX_NAME, ""));
            manifest.put("createdAt", now);
            manifest.put("app", "SoFntGram");
            manifest.put("appVersion", appVersion == null ? "" : appVersion);
            blocks.put("theme", THEME_BLOCK_VERSION);
            if (theme.reactive != null) {
                blocks.put("reactive", REACTIVE_BLOCK_VERSION);
            }
            if (!withWallpaper.isEmpty()) {
                blocks.put("wallpapers", WALLPAPERS_BLOCK_VERSION);
            }
            List<Image> images = new ArrayList<>();
            Set<String> imageIds = new HashSet<>();
            for (Image im : theme.images) {
                if (images.size() < MAX_IMAGES && validId(im.id) && im.data != null && im.data.length <= MAX_IMAGE_BYTES
                        && imageExt(im.data) != null && imageIds.add(im.id)) {
                    images.add(im);
                }
            }
            if (!images.isEmpty()) {
                blocks.put("images", IMAGES_BLOCK_VERSION);
            }
            Scene3dData sceneOut = theme.scene3d != null && theme.scene3d.valid() ? theme.scene3d : null;
            if (sceneOut != null) {
                blocks.put("scene3d", SCENE3D_BLOCK_VERSION);
            }
            byte[] typingOut = theme.typingAnim != null && theme.typingAnim.length > 0 && theme.typingAnim.length <= MAX_TYPING_BYTES ? theme.typingAnim : null;
            if (typingOut != null) {
                blocks.put("typinganim", TYPING_BLOCK_VERSION);
            }
            manifest.put("blocks", blocks);

            putText(zip, MANIFEST, manifest.toString());
            putText(zip, BLOCK_THEME, body.toString());
            if (theme.reactive != null) {
                JSONObject ro = new JSONObject();
                ro.put("mode", Reactive.validMode(theme.reactive.mode) ? theme.reactive.mode : Reactive.STATIC);
                ro.put("minIntervalSec", Math.max(5, Math.min(600, theme.reactive.minIntervalSec)));
                ro.put("intensity", clamp(theme.reactive.intensity, 10, 100));
                ro.put("transitionSec", clamp(theme.reactive.transitionSec, 0, 10));
                ro.put("pause", "restore".equals(theme.reactive.pause) ? "restore" : "hold");
                putText(zip, BLOCK_REACTIVE, ro.toString());
            }
            for (Variant v : withWallpaper) {
                putBytes(zip, WALLPAPER_PREFIX + v.id + "." + imageExt(v.wallpaper), v.wallpaper);
            }
            for (Image im : images) {
                putBytes(zip, IMAGE_PREFIX + im.id + "." + imageExt(im.data), im.data);
            }
            if (typingOut != null) {
                putBytes(zip, ENTRY_TYPING, typingOut);
            }
            if (sceneOut != null) {
                putBytes(zip, BLOCK_SCENE3D, sceneOut.spec);
                if (sceneOut.model != null && sceneOut.model.length <= MAX_SCENE_MODEL_BYTES) {
                    putBytes(zip, SCENE3D_PREFIX + "model." + ("obj".equals(sceneOut.modelExt) ? "obj" : "glb"), sceneOut.model);
                }
                int sceneImages = 0;
                for (Map.Entry<String, byte[]> e : sceneOut.images.entrySet()) {
                    String k = e.getKey();
                    int dot = k.lastIndexOf('.');
                    if (sceneImages < MAX_SCENE_IMAGES && dot > 0 && validId(k.substring(0, dot)) && k.substring(dot + 1).matches("[a-z0-9]{2,5}")
                            && e.getValue() != null && e.getValue().length <= MAX_IMAGE_BYTES) {
                        putBytes(zip, SCENE3D_PREFIX + k, e.getValue());
                        sceneImages++;
                    }
                }
            }
            putText(zip, END, "{\"end\":true}");
            zip.finish();
        } catch (JSONException e) {
            throw new IOException(e);
        } finally {
            zip.flush();
        }
    }

    private static JSONObject colorsToJson(Map<String, Integer> colors) throws JSONException {
        JSONObject o = new JSONObject();
        for (Map.Entry<String, Integer> e : new java.util.TreeMap<>(colors).entrySet()) {
            if (validKey(e.getKey())) {
                o.put(e.getKey(), hex(e.getValue()));
            }
        }
        return o;
    }

    private static JSONObject gradientToJson(Gradient g) throws JSONException {
        JSONObject o = new JSONObject();
        o.put("target", g.target);
        o.put("type", "radial".equals(g.type) ? "radial" : "linear");
        o.put("angle", g.angle);
        if ("radial".equals(g.type)) {
            o.put("radius", (double) Math.max(0.05f, Math.min(2f, g.radius)));
            o.put("centerX", (double) Math.max(0f, Math.min(1f, g.centerX)));
            o.put("centerY", (double) Math.max(0f, Math.min(1f, g.centerY)));
        }
        JSONArray stops = new JSONArray();
        for (Stop s : g.stops) {
            JSONObject so = new JSONObject();
            so.put("pos", (double) Math.max(0f, Math.min(1f, s.pos)));
            so.put("color", hex(s.color));
            stops.put(so);
        }
        o.put("stops", stops);
        return o;
    }

    // ------------------------------------------------------------------ read

    public static Result read(InputStream in) throws FThemeException, IOException {
        Result result = new Result();
        Theme theme = new Theme();
        result.theme = theme;
        boolean sawManifest = false;
        boolean sawTheme = false;
        boolean sawEnd = false;
        int entries = 0;
        Set<String> names = new HashSet<>();
        Map<String, byte[]> wallpapers = new HashMap<>();
        ZipInputStream zip = new ZipInputStream(in);
        try {
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                if (++entries > MAX_ENTRIES) {
                    throw new FThemeException("too_big");
                }
                String name = entry.getName();
                if (!names.add(name) || sawEnd) {
                    throw new FThemeException("broken");
                }
                if (entries == 1) {
                    if (!MANIFEST.equals(name)) {
                        throw new FThemeException("not_ftheme");
                    }
                    JSONObject m = parseObject(readLimited(zip, MAX_JSON_BYTES), "not_ftheme");
                    if (!FORMAT.equals(m.optString("format"))) {
                        throw new FThemeException("not_ftheme");
                    }
                    int version = m.optInt("formatVersion", 0);
                    if (version < 1) {
                        throw new FThemeException("not_ftheme");
                    }
                    if (version > FORMAT_VERSION) {
                        throw new FThemeException("too_new");
                    }
                    theme.name = cleanText(m.optString("name", ""), MAX_NAME, "Theme");
                    theme.author = cleanText(m.optString("author", ""), MAX_NAME, "");
                    theme.createdAt = m.optLong("createdAt", 0);
                    JSONObject blocks = m.optJSONObject("blocks");
                    if (blocks != null) {
                        Iterator<String> it = blocks.keys();
                        while (it.hasNext()) {
                            String b = it.next();
                            int v = blocks.optInt(b, 0);
                            boolean known = "theme".equals(b) && v <= THEME_BLOCK_VERSION
                                    || "wallpapers".equals(b) && v <= WALLPAPERS_BLOCK_VERSION
                                    || "reactive".equals(b) && v <= REACTIVE_BLOCK_VERSION
                                    || "images".equals(b) && v <= IMAGES_BLOCK_VERSION
                                    || "scene3d".equals(b) && v <= SCENE3D_BLOCK_VERSION
                                    || "typinganim".equals(b) && v <= TYPING_BLOCK_VERSION;
                            if (!known) {
                                result.blocksSkipped++;
                            }
                        }
                    }
                    sawManifest = true;
                } else if (BLOCK_THEME.equals(name)) {
                    readThemeBlock(parseObject(readLimited(zip, MAX_JSON_BYTES), "broken"), theme, result);
                    sawTheme = true;
                } else if (BLOCK_REACTIVE.equals(name)) {
                    JSONObject ro = parseObject(readLimited(zip, MAX_JSON_BYTES), "broken");
                    Reactive r = new Reactive();
                    String mode = ro.optString("mode", Reactive.STATIC);
                    r.mode = Reactive.validMode(mode) ? mode : Reactive.STATIC;
                    r.minIntervalSec = Math.max(5, Math.min(600, ro.optInt("minIntervalSec", 20)));
                    r.intensity = clamp(ro.optInt("intensity", 100), 10, 100);
                    r.transitionSec = clamp(ro.optInt("transitionSec", 0), 0, 10);
                    r.pause = "restore".equals(ro.optString("pause", "hold")) ? "restore" : "hold";
                    theme.reactive = r;
                } else if (name.startsWith(WALLPAPER_PREFIX)) {
                    String file = name.substring(WALLPAPER_PREFIX.length());
                    int dot = file.lastIndexOf('.');
                    byte[] data = readLimited(zip, MAX_WALLPAPER_BYTES);
                    if (dot > 0 && validId(file.substring(0, dot)) && imageExt(data) != null) {
                        wallpapers.put(file.substring(0, dot), data);
                    } else {
                        result.blocksSkipped++;
                    }
                } else if (name.startsWith(IMAGE_PREFIX)) {
                    String file = name.substring(IMAGE_PREFIX.length());
                    int dot = file.lastIndexOf('.');
                    byte[] data = readLimited(zip, MAX_IMAGE_BYTES);
                    if (dot > 0 && validId(file.substring(0, dot)) && imageExt(data) != null && theme.images.size() < MAX_IMAGES) {
                        Image im = new Image();
                        im.id = file.substring(0, dot);
                        im.data = data;
                        im.ext = imageExt(data);
                        theme.images.add(im);
                    } else {
                        result.blocksSkipped++;
                    }
                } else if (BLOCK_SCENE3D.equals(name)) {
                    byte[] spec = readLimited(zip, MAX_JSON_BYTES);
                    parseObject(spec, "broken");
                    if (theme.scene3d == null) {
                        theme.scene3d = new Scene3dData();
                    }
                    theme.scene3d.spec = spec;
                } else if (name.startsWith(SCENE3D_PREFIX)) {
                    String file = name.substring(SCENE3D_PREFIX.length());
                    byte[] data = readLimited(zip, MAX_SCENE_MODEL_BYTES);
                    if (theme.scene3d == null) {
                        theme.scene3d = new Scene3dData();
                    }
                    int dot = file.lastIndexOf('.');
                    if (file.equals("model.glb") && data.length >= 4 && data[0] == 'g' && data[1] == 'l' && data[2] == 'T' && data[3] == 'F') {
                        theme.scene3d.model = data;
                        theme.scene3d.modelExt = "glb";
                    } else if (file.equals("model.obj")) {
                        theme.scene3d.model = data;
                        theme.scene3d.modelExt = "obj";
                    } else if (dot > 0 && validId(file.substring(0, dot)) && file.substring(dot + 1).matches("[a-z0-9]{2,5}") && imageExt(data) != null
                            && data.length <= MAX_IMAGE_BYTES && theme.scene3d.images.size() < MAX_SCENE_IMAGES) {
                        theme.scene3d.images.put(file, data);
                    } else {
                        result.blocksSkipped++;
                    }
                } else if (ENTRY_TYPING.equals(name)) {
                    theme.typingAnim = readLimited(zip, MAX_TYPING_BYTES);
                } else if (END.equals(name)) {
                    readLimited(zip, MAX_JSON_BYTES);
                    sawEnd = true;
                } else {
                    readLimited(zip, MAX_JSON_BYTES); // unknown entry: read within the limit and ignore
                    result.blocksSkipped++;
                }
            }
        } catch (java.util.zip.ZipException | java.io.EOFException e) { // a damaged or cut-short archive
            throw new FThemeException(sawManifest ? "broken" : "not_ftheme");
        } finally {
            try {
                zip.close();
            } catch (IOException ignore) {
            }
        }
        if (!sawManifest) {
            throw new FThemeException("not_ftheme");
        }
        if (!sawEnd || !sawTheme) {
            throw new FThemeException("broken");
        }
        if (theme.scene3d != null && !theme.scene3d.valid()) {
            theme.scene3d = null; // pictures or a model without scene.json
            result.blocksSkipped++;
        }
        if (theme.variants.isEmpty()) {
            throw new FThemeException("empty");
        }
        for (Variant v : theme.variants) {
            byte[] w = wallpapers.get(v.id);
            if (w != null) {
                v.wallpaper = w;
                v.wallpaperExt = imageExt(w);
            }
        }
        return result;
    }

    private static void readThemeBlock(JSONObject body, Theme theme, Result result) throws FThemeException {
        JSONArray variants = body.optJSONArray("variants");
        if (variants == null) {
            throw new FThemeException("broken");
        }
        Set<String> ids = new HashSet<>();
        int colorsTotal = 0;
        for (int i = 0; i < variants.length(); i++) {
            JSONObject o = variants.optJSONObject(i);
            if (o == null) {
                result.skipped++;
                continue;
            }
            if (theme.variants.size() >= MAX_VARIANTS) {
                result.skipped++;
                continue;
            }
            String id = o.optString("id", "");
            if (!validId(id) || !ids.add(id)) {
                result.skipped++;
                continue;
            }
            Variant v = new Variant();
            v.id = id;
            v.name = cleanText(o.optString("name", ""), MAX_NAME, id);
            String mode = o.optString("mode", LIGHT);
            if (validMode(mode)) {
                v.mode = mode;
            } else {
                v.mode = LIGHT;
                result.skipped++;
            }
            colorsTotal += readColorMap(o.optJSONObject("seed"), v.seed, result);
            colorsTotal += readColorMap(o.optJSONObject("colors"), v.colors, result);
            if (colorsTotal > MAX_COLORS) {
                throw new FThemeException("too_big");
            }
            JSONObject wo = o.optJSONObject("wallpaperOptions");
            if (wo != null) {
                WallpaperOptions w = new WallpaperOptions();
                w.mode = wo.optString("mode", WallpaperOptions.IMAGE);
                w.scale = wo.optInt("scale", 100);
                w.offsetX = wo.optInt("offsetX", 0);
                w.offsetY = wo.optInt("offsetY", 0);
                w.dim = wo.optInt("dim", 0);
                w.opacity = wo.optInt("opacity", 100);
                w.clamp();
                v.wallpaperOptions = w;
            }
            JSONArray gs = o.optJSONArray("gradients");
            if (gs != null) {
                for (int g = 0; g < gs.length(); g++) {
                    Gradient gr = v.gradients.size() < MAX_GRADIENTS ? readGradient(gs.optJSONObject(g)) : null;
                    if (gr == null) {
                        result.skipped++;
                    } else {
                        v.gradients.add(gr);
                    }
                }
            }
            theme.variants.add(v);
        }
        JSONArray rules = body.optJSONArray("rules");
        if (rules != null) {
            for (int i = 0; i < rules.length(); i++) {
                JSONObject o = rules.optJSONObject(i);
                String use = o == null ? "" : o.optString("use", "");
                if (theme.rules.size() >= MAX_RULES || !ids.contains(use)) {
                    result.skipped++;
                    continue;
                }
                Rule r = new Rule();
                r.use = use;
                if (o.has("systemDark")) r.systemDark = o.optBoolean("systemDark");
                if (o.has("enabled")) r.enabled = o.optBoolean("enabled", true);
                if (o.has("batterySaver")) r.batterySaver = o.optBoolean("batterySaver");
                if (o.has("batteryBelow")) r.batteryBelow = clamp(o.optInt("batteryBelow"), 0, 100);
                if (o.has("hourFrom")) r.hourFrom = clamp(o.optInt("hourFrom"), 0, 23);
                if (o.has("hourTo")) r.hourTo = clamp(o.optInt("hourTo"), 0, 23);
                if ((r.hourFrom == null) != (r.hourTo == null)) {
                    result.skipped++; // a time window needs both ends
                    continue;
                }
                theme.rules.add(r);
            }
        }
    }

    private static int readColorMap(JSONObject src, Map<String, Integer> into, Result result) throws FThemeException {
        if (src == null) {
            return 0;
        }
        int seen = 0;
        Iterator<String> it = src.keys();
        while (it.hasNext()) {
            String key = it.next();
            if (++seen > MAX_COLORS) {
                throw new FThemeException("too_big");
            }
            Object v = src.opt(key);
            Integer argb = v instanceof String ? parseColor((String) v) : null;
            if (!validKey(key) || argb == null) {
                result.skipped++;
                continue;
            }
            into.put(key, argb);
        }
        return seen;
    }

    private static Gradient readGradient(JSONObject o) {
        if (o == null) {
            return null;
        }
        Gradient g = new Gradient();
        g.target = cleanText(o.optString("target", ""), MAX_NAME, "");
        if (g.target.isEmpty()) {
            return null;
        }
        g.type = "radial".equals(o.optString("type")) ? "radial" : "linear";
        g.angle = ((o.optInt("angle", 0) % 360) + 360) % 360;
        g.radius = (float) Math.max(0.05, Math.min(2.0, o.optDouble("radius", 0.7)));
        g.centerX = (float) Math.max(0.0, Math.min(1.0, o.optDouble("centerX", 0.5)));
        g.centerY = (float) Math.max(0.0, Math.min(1.0, o.optDouble("centerY", 0.5)));
        JSONArray stops = o.optJSONArray("stops");
        if (stops == null || stops.length() < 2 || stops.length() > MAX_STOPS) {
            return null;
        }
        for (int i = 0; i < stops.length(); i++) {
            JSONObject so = stops.optJSONObject(i);
            Integer c = so == null ? null : parseColor(so.optString("color", ""));
            if (c == null || !so.has("pos")) {
                return null;
            }
            Stop s = new Stop();
            s.pos = (float) Math.max(0.0, Math.min(1.0, so.optDouble("pos", 0)));
            s.color = c;
            g.stops.add(s);
        }
        return g;
    }

    // ------------------------------------------------------------------ .attheme (what the Telegram theme loader reads)

    /** The full set of colors of a variant: the palette made from its seed, with the explicit colors on top. */
    public static Map<String, Integer> resolve(Variant v) {
        Map<String, Integer> out = new LinkedHashMap<>();
        Integer accent = v.seed.get("accent");
        if (accent != null) {
            out.putAll(SofntPalette.derive(v.mode, accent, v.seed.get("background"), v.seed.get("text")));
        }
        out.putAll(v.colors);
        return out;
    }

    /**
     * Text of an .attheme: one "key=<signed int>" line per color, then the wallpaper between WPS and WPE if there is one.
     * The result is handed to Telegram's own theme loader, so the theme goes through the usual preview screen.
     */
    public static byte[] toAttheme(Variant v) {
        return toAttheme(v, true);
    }

    /**
     * Same, with a choice about the underlay: for dark and AMOLED variants the keys that the variant does not set take Telegram's dark
     * theme (SofntDarkBase) instead of the DAY defaults, so no light patches show through. Gradients of the places that Telegram can
     * draw itself (the chat wallpaper, outgoing bubbles) are turned into its own keys, see applyGradients.
     */
    public static byte[] toAttheme(Variant v, boolean darkUnderlay) {
        return toAttheme(v, darkUnderlay, null);
    }

    /**
     * The final colors of a variant as Telegram gets them: dark underlay (dark and AMOLED), palette, explicit colors, gradient keys.
     * Reserved keys are not removed here. The preview screen of the editor draws from this map, so what is shown is what is applied.
     */
    public static Map<String, Integer> resolveFull(Variant v, boolean darkUnderlay) {
        Map<String, Integer> all = new LinkedHashMap<>();
        if (darkUnderlay && (DARK.equals(v.mode) || AMOLED.equals(v.mode))) {
            all.putAll(SofntDarkBase.colors());
        }
        all.putAll(resolve(v));
        applyGradients(all, v);
        return all;
    }

    /** The wallpaper bytes that go with a variant: the baked one (rendered with WallpaperOptions) if given, else the picture itself; none in mode "default". */
    static byte[] effectiveWallpaper(Variant v, byte[] baked) {
        if (v.wallpaperOptions != null && !WallpaperOptions.IMAGE.equals(v.wallpaperOptions.mode) && baked == null) {
            return null;
        }
        byte[] w = baked != null ? baked : v.wallpaper;
        return w != null && w.length > 0 && imageExt(w) != null ? w : null;
    }

    /** Same, with a wallpaper already rendered by the Android layer (zoom, shift, dimming, opacity, radial gradient). */
    public static byte[] toAttheme(Variant v, boolean darkUnderlay, byte[] bakedWallpaper) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        StringBuilder sb = new StringBuilder();
        Map<String, Integer> all = resolveFull(v, darkUnderlay);
        for (Map.Entry<String, Integer> e : all.entrySet()) {
            if (validKey(e.getKey()) && !e.getKey().startsWith(RESERVED_PREFIX)) {
                sb.append(e.getKey()).append('=').append(e.getValue().intValue()).append('\n');
            }
        }
        byte[] text = sb.toString().getBytes(StandardCharsets.UTF_8);
        out.write(text, 0, text.length);
        byte[] wp = effectiveWallpaper(v, bakedWallpaper);
        if (wp != null) {
            byte[] start = "WPS\n".getBytes(StandardCharsets.US_ASCII);
            byte[] end = "\nWPE\n".getBytes(StandardCharsets.US_ASCII);
            out.write(start, 0, start.length);
            out.write(wp, 0, wp.length);
            out.write(end, 0, end.length);
        }
        return out.toByteArray();
    }

    /**
     * Gradient targets that are applied to the interface today. Telegram draws these two itself, from keys of its own, so no drawing
     * code of ours is needed: "chat_wallpaper" (up to 4 stops: chat_wallpaper + gradient_to, to2, to3 and the rotation = angle) and
     * "chat_outBubble" (up to 4 stops: chat_outBubble + chat_outBubbleGradient, 2, 3). Only linear gradients, stops are used in order of
     * position and made opaque (these keys have no alpha). Other targets are stored and ignored, as before.
     */
    static void applyGradients(Map<String, Integer> colors, Variant v) {
        for (Gradient g : v.gradients) {
            if (!"linear".equals(g.type) || g.stops.size() < 2) {
                continue;
            }
            List<Stop> stops = new ArrayList<>(g.stops);
            java.util.Collections.sort(stops, (a, b) -> Float.compare(a.pos, b.pos));
            int n = Math.min(4, stops.size());
            if ("chat_wallpaper".equals(g.target)) {
                String[] keys = {"chat_wallpaper", "chat_wallpaper_gradient_to", "key_chat_wallpaper_gradient_to2", "key_chat_wallpaper_gradient_to3"};
                for (int i = 0; i < n; i++) {
                    colors.put(keys[i], 0xFF000000 | stops.get(i).color);
                }
                colors.put("chat_wallpaper_gradient_rotation", ((g.angle % 360) + 360) % 360);
            } else if ("chat_outBubble".equals(g.target)) {
                String[] keys = {"chat_outBubble", "chat_outBubbleGradient", "chat_outBubbleGradient2", "chat_outBubbleGradient3"};
                for (int i = 0; i < n; i++) {
                    colors.put(keys[i], 0xFF000000 | stops.get(i).color);
                }
                colors.put("chat_outBubbleGradientAnimated", 0);
            }
        }
    }

    /** Targets that applyGradients understands (for the screen and for tests). */
    public static boolean gradientTargetApplied(String target) {
        return "chat_wallpaper".equals(target) || "chat_outBubble".equals(target);
    }

    /** Reads an .attheme into a theme of one variant. Reserved keys are dropped as on import. */
    public static Result fromAttheme(byte[] data, String name) throws FThemeException {
        Result result = new Result();
        Theme theme = new Theme();
        theme.name = cleanText(name, MAX_NAME, "Theme");
        result.theme = theme;
        Variant v = new Variant();
        v.id = "main";
        v.name = theme.name;
        theme.variants.add(v);
        int textEnd = data.length;
        int wpsAt = indexOf(data, "WPS\n".getBytes(StandardCharsets.US_ASCII));
        if (wpsAt >= 0) {
            textEnd = wpsAt;
            int from = wpsAt + 4;
            int wpeAt = lastIndexOf(data, "\nWPE\n".getBytes(StandardCharsets.US_ASCII));
            int to = wpeAt >= from ? wpeAt : data.length;
            if (to > from && to - from <= MAX_WALLPAPER_BYTES) {
                byte[] wp = java.util.Arrays.copyOfRange(data, from, to);
                String ext = imageExt(wp);
                if (ext != null) {
                    v.wallpaper = wp;
                    v.wallpaperExt = ext;
                }
            }
        }
        String text = new String(data, 0, textEnd, StandardCharsets.UTF_8);
        int lines = 0;
        for (String raw : text.split("\n")) {
            String line = raw.trim();
            if (line.isEmpty()) {
                continue;
            }
            if (++lines > MAX_COLORS * 2) {
                throw new FThemeException("too_big");
            }
            int eq = line.indexOf('=');
            if (eq <= 0) {
                result.skipped++;
                continue;
            }
            String key = line.substring(0, eq).trim();
            String value = line.substring(eq + 1).trim();
            Integer argb;
            if (value.startsWith("#")) {
                argb = parseColor(value);
            } else {
                try {
                    argb = (int) Long.parseLong(value);
                } catch (NumberFormatException ignore) {
                    argb = null;
                }
            }
            if (!validKey(key) || argb == null) {
                result.skipped++;
                continue;
            }
            v.colors.put(key, argb);
        }
        if (v.colors.size() > MAX_COLORS) {
            throw new FThemeException("too_big");
        }
        if (v.colors.isEmpty()) {
            throw new FThemeException("empty");
        }
        v.mode = SofntPalette.guessMode(v.colors);
        return result;
    }

    /** True if the bytes are a ZIP (a .ftheme); anything else is treated as an .attheme. */
    public static boolean looksLikeZip(byte[] head) {
        return head != null && head.length >= 4 && head[0] == 'P' && head[1] == 'K' && head[2] == 3 && head[3] == 4;
    }

    // ------------------------------------------------------------------ helpers

    /** A color key we accept: letters, digits and underscore, and not a name reserved for the SoFntGram plate. */
    public static boolean validKey(String key) {
        return key != null && KEY.matcher(key).matches() && !key.toLowerCase(Locale.ROOT).startsWith(RESERVED_PREFIX);
    }

    public static boolean validId(String id) {
        return id != null && ID.matcher(id).matches();
    }

    public static boolean validMode(String mode) {
        return LIGHT.equals(mode) || DARK.equals(mode) || AMOLED.equals(mode);
    }

    /** "#RRGGBB" (opaque) or "#AARRGGBB" to an ARGB int; null if it is neither. */
    public static Integer parseColor(String s) {
        if (s == null || !COLOR.matcher(s).matches()) {
            return null;
        }
        long v = Long.parseLong(s.substring(1), 16);
        if (s.length() == 7) {
            v |= 0xFF000000L;
        }
        return (int) v;
    }

    public static String hex(int argb) {
        return String.format(Locale.ROOT, "#%08X", argb);
    }

    /** png, jpg or webp by the first bytes, otherwise null. Nothing else is accepted as a picture. */
    public static String imageExt(byte[] d) {
        if (d == null || d.length < 12) {
            return null;
        }
        if ((d[0] & 0xFF) == 0x89 && d[1] == 'P' && d[2] == 'N' && d[3] == 'G') {
            return "png";
        }
        if ((d[0] & 0xFF) == 0xFF && (d[1] & 0xFF) == 0xD8 && (d[2] & 0xFF) == 0xFF) {
            return "jpg";
        }
        if (d[0] == 'R' && d[1] == 'I' && d[2] == 'F' && d[3] == 'F' && d[8] == 'W' && d[9] == 'E' && d[10] == 'B' && d[11] == 'P') {
            return "webp";
        }
        return null;
    }

    /** Trims, removes control characters and limits the length. */
    public static String cleanText(String s, int max, String fallback) {
        if (s == null) {
            return fallback;
        }
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < s.length() && sb.length() < max; i++) {
            char ch = s.charAt(i);
            if (!Character.isISOControl(ch)) {
                sb.append(ch);
            }
        }
        String out = sb.toString().trim();
        return out.isEmpty() ? fallback : out;
    }

    static int clamp(int v, int lo, int hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    private static JSONObject parseObject(byte[] data, String failCode) throws FThemeException {
        try {
            return new JSONObject(new String(data, StandardCharsets.UTF_8));
        } catch (JSONException e) {
            throw new FThemeException(failCode);
        }
    }

    private static byte[] readLimited(InputStream in, long max) throws IOException, FThemeException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[16 * 1024];
        long total = 0;
        int n;
        while ((n = in.read(buf)) > 0) {
            total += n;
            if (total > max) {
                throw new FThemeException("too_big");
            }
            out.write(buf, 0, n);
        }
        return out.toByteArray();
    }

    private static void putText(ZipOutputStream zip, String name, String text) throws IOException {
        putBytes(zip, name, text.getBytes(StandardCharsets.UTF_8));
    }

    private static void putBytes(ZipOutputStream zip, String name, byte[] data) throws IOException {
        zip.putNextEntry(new ZipEntry(name));
        zip.write(data);
        zip.closeEntry();
    }

    /** First "WPS\n" that starts a line. */
    private static int indexOf(byte[] data, byte[] pat) {
        outer:
        for (int i = 0; i <= data.length - pat.length; i++) {
            if (i > 0 && data[i - 1] != '\n') {
                continue;
            }
            for (int j = 0; j < pat.length; j++) {
                if (data[i + j] != pat[j]) {
                    continue outer;
                }
            }
            return i;
        }
        return -1;
    }

    private static int lastIndexOf(byte[] data, byte[] pat) {
        outer:
        for (int i = data.length - pat.length; i >= 0; i--) {
            for (int j = 0; j < pat.length; j++) {
                if (data[i + j] != pat[j]) {
                    continue outer;
                }
            }
            return i;
        }
        return -1;
    }

    public static Result read(byte[] data) throws FThemeException, IOException {
        return read(new ByteArrayInputStream(data));
    }
}
