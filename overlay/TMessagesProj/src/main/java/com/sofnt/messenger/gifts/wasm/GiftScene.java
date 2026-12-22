package com.sofnt.messenger.gifts.wasm;

import com.sofnt.messenger.gifts.GiftFormatException;
import com.sofnt.messenger.gifts.JsonGuard;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

/** animation.json: the elements of a skin on a 1000 x 1000 square. The position in the list is the element number of the Gift API. */
public final class GiftScene {
    public static final int MAX_ELEMENTS = 64;
    public static final float SIZE = 1000f;
    public static final Pattern DRAWABLE = Pattern.compile("drawables/[a-z0-9_-]{1,32}\\.(svg|png)");

    public static final class Element {
        public String id;
        public String drawable;   // null for a text element
        public String text;
        public String color;      // name of a color from info.json that tints the element, or null
        public float x, y, w, h;
        public float spin;        // degrees per second
        public float pulse;       // 0..0.5, part of the size
        public float alpha = 1f;
    }

    public final List<Element> elements = new ArrayList<>();

    public boolean moves() {
        for (Element e : elements) {
            if (e.spin != 0 || e.pulse != 0) return true;
        }
        return false;
    }

    public static GiftScene parse(String json) throws GiftFormatException {
        try {
            if (JsonGuard.tooDeep(json, JsonGuard.MAX_DEPTH)) throw new GiftFormatException("scene: nested too deep");
            JSONArray a = new JSONObject(json).getJSONArray("elements");
            if (a.length() == 0 || a.length() > MAX_ELEMENTS) throw new GiftFormatException("scene: 1..64 elements");
            GiftScene s = new GiftScene();
            Set<String> ids = new HashSet<>();
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                Element e = new Element();
                e.id = o.getString("id");
                if (!ids.add(e.id)) throw new GiftFormatException("scene: duplicate id " + e.id);
                if (o.has("drawable")) {
                    e.drawable = o.getString("drawable");
                    if (!DRAWABLE.matcher(e.drawable).matches()) throw new GiftFormatException("scene: bad drawable " + e.id);
                } else {
                    e.text = o.getString("text");
                    if (e.text.length() > 120) throw new GiftFormatException("scene: text too long");
                }
                e.color = o.has("color") ? o.getString("color") : null;
                e.x = num(o, "x", 0, -SIZE, SIZE);
                e.y = num(o, "y", 0, -SIZE, SIZE);
                e.w = num(o, "w", SIZE, 1, SIZE);
                e.h = num(o, "h", SIZE, 1, SIZE);
                e.spin = num(o, "spin", 0, -720, 720);
                e.pulse = num(o, "pulse", 0, 0, 0.5f);
                e.alpha = num(o, "alpha", 1, 0, 1);
                s.elements.add(e);
            }
            return s;
        } catch (JSONException e) {
            throw new GiftFormatException("scene: " + e.getMessage());
        } catch (StackOverflowError e) {
            throw new GiftFormatException("scene: nested too deep");
        }
    }

    private static float num(JSONObject o, String key, float def, float min, float max) throws GiftFormatException, JSONException {
        if (!o.has(key)) return def;
        double v = o.getDouble(key);
        if (!(v >= min && v <= max)) throw new GiftFormatException("scene: " + key + " out of range");
        return (float) v;
    }
}
