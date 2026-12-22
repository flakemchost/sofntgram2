package com.sofnt.messenger.gifts.wasm;

import com.sofnt.messenger.gifts.GiftFormatException;
import com.sofnt.messenger.gifts.JsonGuard;

import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.regex.Pattern;

/** The optional programmable part of a skin's info.json: "scene", "runtime", "colors", "params". */
public final class GiftScript {
    public static final int SLOTS = 16;
    private static final Pattern NAME = Pattern.compile("[a-z][a-z0-9_]{0,23}");
    private static final Pattern ENTRY = Pattern.compile("[a-z0-9_-]{1,32}\\.wasm");
    private static final Pattern SOURCE = Pattern.compile("[a-z0-9_-]{1,32}\\.(wat|wast)");
    private static final Pattern SCENE = Pattern.compile("[a-z0-9_-]{1,32}\\.json");
    private static final Pattern HEX = Pattern.compile("#[0-9A-Fa-f]{6}");

    public static final class Color {
        public final String id;
        public final int argb;
        public final boolean customizable;

        Color(String id, int argb, boolean customizable) {
            this.id = id;
            this.argb = argb;
            this.customizable = customizable;
        }
    }

    public static final class Param {
        public final String id;
        public final float def, min, max;

        Param(String id, float def, float min, float max) {
            this.id = id;
            this.def = def;
            this.min = min;
            this.max = max;
        }
    }

    /** Scene file name, or null: then the skin is just its card. */
    public String scene;
    /** Null when the skin has no runtime. */
    public String entry, source, apiVersion;
    public final List<Color> colors = new ArrayList<>();
    public final List<Param> params = new ArrayList<>();

    public boolean hasRuntime() {
        return entry != null || source != null;
    }

    /** Only 1.0 exists. A skin made for another version is shown without its logic. */
    public boolean apiSupported() {
        return "1.0".equals(apiVersion);
    }

    /** The file that is compiled: the text source when there is one (what can be read is what runs), else the binary. */
    public String moduleFile() {
        return source != null ? source : entry;
    }

    public int colorSlot(String id) {
        for (int i = 0; i < colors.size(); i++) {
            if (colors.get(i).id.equals(id)) return i;
        }
        return -1;
    }

    /** @return null when info.json has none of the new fields (an old skin) */
    public static GiftScript parse(String extrasJson) throws GiftFormatException {
        if (extrasJson == null) return null;
        if (JsonGuard.tooDeep(extrasJson, JsonGuard.MAX_DEPTH)) throw bad("nested too deep");
        try {
            JSONObject o = new JSONObject(extrasJson);
            GiftScript s = new GiftScript();
            if (o.has("scene")) {
                s.scene = match(SCENE, o.getString("scene"), "scene");
            }
            if (o.has("runtime")) {
                JSONObject r = o.getJSONObject("runtime");
                if (!"wasm".equals(r.optString("type"))) throw bad("runtime.type");
                if (r.has("entry")) s.entry = match(ENTRY, r.getString("entry"), "runtime.entry");
                if (r.has("source")) s.source = match(SOURCE, r.getString("source"), "runtime.source");
                if (!s.hasRuntime()) throw bad("runtime.entry");
                s.apiVersion = r.getString("api_version");
                if (s.scene == null) throw bad("scene is required with runtime");
            }
            JSONObject colors = o.optJSONObject("colors");
            if (colors != null) {
                for (Iterator<String> it = sorted(colors); it.hasNext(); ) {
                    String id = match(NAME, it.next(), "color name");
                    JSONObject c = colors.getJSONObject(id);
                    String hex = match(HEX, c.getString("default"), "color default");
                    s.colors.add(new Color(id, 0xFF000000 | Integer.parseInt(hex.substring(1), 16), c.optBoolean("customizable", false)));
                }
            }
            JSONObject params = o.optJSONObject("params");
            if (params != null) {
                for (Iterator<String> it = sorted(params); it.hasNext(); ) {
                    String id = match(NAME, it.next(), "param name");
                    JSONObject p = params.getJSONObject(id);
                    float min = (float) p.optDouble("min", 0), max = (float) p.optDouble("max", 1);
                    float def = (float) p.optDouble("default", min);
                    if (!(min < max && def >= min && def <= max && min >= -10000 && max <= 10000)) throw bad("param " + id);
                    s.params.add(new Param(id, def, min, max));
                }
            }
            if (s.colors.size() > SLOTS || s.params.size() > SLOTS) throw bad("too many colors or params");
            return s;
        } catch (JSONException e) {
            throw new GiftFormatException("info.json: " + e.getMessage());
        } catch (StackOverflowError e) {
            throw bad("nested too deep");
        }
    }

    /** JSON objects have no order, so the slot number of a color or param is its place in the alphabet. */
    private static Iterator<String> sorted(JSONObject o) {
        List<String> keys = new ArrayList<>();
        for (Iterator<String> it = o.keys(); it.hasNext(); ) keys.add(it.next());
        java.util.Collections.sort(keys);
        return keys.iterator();
    }

    private static String match(Pattern p, String v, String what) throws GiftFormatException {
        if (!p.matcher(v).matches()) throw bad(what);
        return v;
    }

    private static GiftFormatException bad(String what) {
        return new GiftFormatException("info.json: " + what);
    }
}
