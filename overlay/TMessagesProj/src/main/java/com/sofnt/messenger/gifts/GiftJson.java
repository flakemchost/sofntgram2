package com.sofnt.messenger.gifts;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/**
 * Reading and writing the gift files. The same files will be on the server, so the format is the contract:
 * gifts/&lt;id&gt;/gift.json, gifts/&lt;id&gt;/&lt;skin&gt;/info.json, gifts/&lt;id&gt;/numbers.json, users/&lt;id&gt;/gifts.json.
 * Unknown fields are ignored when reading, so a newer file does not break an older app.
 */
public final class GiftJson {
    private GiftJson() {}

    private static final int VERSION = 1;
    private static final String[] EXTRA_KEYS = {"scene", "runtime", "colors", "params"};

    // ------------------------------------------------------------------ gift.json

    public static Gift parseGift(String json) throws GiftFormatException {
        shallow(json, "gift.json");
        try {
            JSONObject o = new JSONObject(json);
            Gift g = new Gift();
            g.id = str(o, "id");
            g.name = str(o, "name");
            JSONObject author = o.optJSONObject("author");
            if (author == null || !author.has("id")) {
                throw new GiftFormatException("gift.json: author.id is missing");
            }
            g.authorId = author.getLong("id");
            g.createdAt = o.optLong("created_at", 0);
            g.updatedAt = o.optLong("updated_at", g.createdAt);
            g.status = o.optString("status", Gift.STATUS_PUBLISHED);

            JSONArray colors = arr(o, "colors");
            for (int i = 0; i < colors.length(); i++) {
                JSONObject c = colors.getJSONObject(i);
                JSONArray rgb = arr(c, "rgb");
                if (rgb.length() != 3) {
                    throw new GiftFormatException("gift.json: rgb must have 3 numbers");
                }
                g.colors.add(new Gift.ColorEntry(str(c, "id"), str(c, "name"), rgb.getInt(0), rgb.getInt(1), rgb.getInt(2)));
            }
            JSONArray skins = arr(o, "skins");
            for (int i = 0; i < skins.length(); i++) {
                JSONObject s = skins.getJSONObject(i);
                g.skins.add(new Gift.SkinEntry(str(s, "id"), str(s, "name"), str(s, "directory")));
            }
            JSONArray patterns = arr(o, "patterns");
            for (int i = 0; i < patterns.length(); i++) {
                JSONObject p = patterns.getJSONObject(i);
                g.patterns.add(new Gift.PatternEntry(str(p, "id"), str(p, "name"), p.isNull("file") ? null : p.getString("file")));
            }
            return g;
        } catch (JSONException e) {
            throw new GiftFormatException("gift.json: " + e.getMessage());
        } catch (StackOverflowError e) {
            throw new GiftFormatException("gift.json: nested too deep");
        }
    }

    public static String toJson(Gift g) {
        try {
            JSONObject o = new JSONObject();
            o.put("id", g.id);
            o.put("name", g.name);
            o.put("author", new JSONObject().put("id", g.authorId));
            o.put("created_at", g.createdAt);
            o.put("updated_at", g.updatedAt);
            o.put("status", g.status);
            JSONArray colors = new JSONArray();
            for (Gift.ColorEntry c : g.colors) {
                colors.put(new JSONObject().put("id", c.id).put("name", c.name).put("rgb", new JSONArray().put(c.r).put(c.g).put(c.b)));
            }
            o.put("colors", colors);
            JSONArray skins = new JSONArray();
            for (Gift.SkinEntry s : g.skins) {
                skins.put(new JSONObject().put("id", s.id).put("name", s.name).put("directory", s.directory));
            }
            o.put("skins", skins);
            JSONArray patterns = new JSONArray();
            for (Gift.PatternEntry p : g.patterns) {
                patterns.put(new JSONObject().put("id", p.id).put("name", p.name).put("file", p.file == null ? JSONObject.NULL : p.file));
            }
            o.put("patterns", patterns);
            return o.toString(2);
        } catch (JSONException e) {
            throw new IllegalStateException(e);
        }
    }

    // ------------------------------------------------------------------ <skin>/info.json

    public static SkinInfo parseSkinInfo(String json) throws GiftFormatException {
        shallow(json, "info.json");
        try {
            JSONObject o = new JSONObject(json);
            JSONObject card = o.optJSONObject("card");
            if (card == null) {
                throw new GiftFormatException("info.json: card is missing");
            }
            JSONObject extras = new JSONObject();
            for (String key : EXTRA_KEYS) {
                if (o.has(key)) extras.put(key, o.get(key));
            }
            return new SkinInfo(str(o, "id"), str(o, "name"), o.optBoolean("default", false), str(card, "file"), str(card, "type"),
                    extras.length() == 0 ? null : extras.toString());
        } catch (JSONException e) {
            throw new GiftFormatException("info.json: " + e.getMessage());
        } catch (StackOverflowError e) {
            throw new GiftFormatException("info.json: nested too deep");
        }
    }

    public static String toJson(SkinInfo s) {
        try {
            JSONObject o = new JSONObject();
            o.put("id", s.id);
            o.put("name", s.name);
            o.put("default", s.isDefault);
            o.put("card", new JSONObject().put("file", s.cardFile).put("type", s.cardType));
            if (s.extras != null) {
                JSONObject extras = new JSONObject(s.extras);
                for (String key : EXTRA_KEYS) {
                    if (extras.has(key)) o.put(key, extras.get(key));
                }
            }
            return o.toString(2);
        } catch (JSONException e) {
            throw new IllegalStateException(e);
        }
    }

    // ------------------------------------------------------------------ numbers.json
    // {"version":1,"seed":123,"count":N,"combos":[["skin","color","pattern"], ...]}  - position in the list = number - 1

    public static NumberTable parseNumbers(String json) throws GiftFormatException {
        shallow(json, "numbers.json");
        try {
            JSONObject o = new JSONObject(json);
            JSONArray arr = arr(o, "combos");
            List<Combo> combos = new ArrayList<>(arr.length());
            for (int i = 0; i < arr.length(); i++) {
                JSONArray c = arr.getJSONArray(i);
                if (c.length() != 3) {
                    throw new GiftFormatException("numbers.json: a combination must have 3 ids");
                }
                combos.add(new Combo(c.getString(0), c.getString(1), c.getString(2)));
            }
            if (o.has("count") && o.getInt("count") != combos.size()) {
                throw new GiftFormatException("numbers.json: count does not match the list");
            }
            return new NumberTable(o.optLong("seed", 0), combos);
        } catch (JSONException e) {
            throw new GiftFormatException("numbers.json: " + e.getMessage());
        } catch (StackOverflowError e) {
            throw new GiftFormatException("numbers.json: nested too deep");
        }
    }

    public static String toJson(NumberTable t) {
        try {
            JSONObject o = new JSONObject();
            o.put("version", VERSION);
            o.put("seed", t.seed);
            o.put("count", t.size());
            JSONArray arr = new JSONArray();
            for (int i = 1; i <= t.size(); i++) {
                Combo c = t.comboFor(i);
                arr.put(new JSONArray().put(c.skin).put(c.color).put(c.pattern));
            }
            o.put("combos", arr);
            return o.toString();
        } catch (JSONException e) {
            throw new IllegalStateException(e);
        }
    }

    // ------------------------------------------------------------------ users/<id>/gifts.json (a collection)

    public static List<GiftInstance> parseInstances(String json) throws GiftFormatException {
        shallow(json, "gifts.json");
        try {
            JSONObject o = new JSONObject(json);
            JSONArray arr = arr(o, "gifts");
            List<GiftInstance> out = new ArrayList<>(arr.length());
            for (int i = 0; i < arr.length(); i++) {
                JSONObject g = arr.getJSONObject(i);
                int number = g.getInt("number");
                if (number < 1) {
                    throw new GiftFormatException("gifts.json: number must be 1 or more");
                }
                out.add(new GiftInstance(str(g, "gift"), new Combo(str(g, "skin"), str(g, "color"), str(g, "pattern")), number, g.optLong("added_at", 0)));
            }
            return out;
        } catch (JSONException e) {
            throw new GiftFormatException("gifts.json: " + e.getMessage());
        } catch (StackOverflowError e) {
            throw new GiftFormatException("gifts.json: nested too deep");
        }
    }

    public static String instancesToJson(List<GiftInstance> list) {
        try {
            JSONObject o = new JSONObject();
            o.put("version", VERSION);
            JSONArray arr = new JSONArray();
            for (GiftInstance g : list) {
                arr.put(new JSONObject().put("gift", g.giftId).put("skin", g.combo.skin).put("color", g.combo.color)
                        .put("pattern", g.combo.pattern).put("number", g.number).put("added_at", g.addedAt));
            }
            o.put("gifts", arr);
            return o.toString(2);
        } catch (JSONException e) {
            throw new IllegalStateException(e);
        }
    }

    // ------------------------------------------------------------------ helpers

    private static void shallow(String json, String file) throws GiftFormatException {
        if (JsonGuard.tooDeep(json, JsonGuard.MAX_DEPTH)) {
            throw new GiftFormatException(file + ": nested too deep or ambiguous");
        }
    }

    private static String str(JSONObject o, String key) throws JSONException, GiftFormatException {
        if (!o.has(key) || o.isNull(key)) {
            throw new GiftFormatException("\"" + key + "\" is missing");
        }
        return o.getString(key);
    }

    private static JSONArray arr(JSONObject o, String key) throws JSONException, GiftFormatException {
        JSONArray a = o.optJSONArray(key);
        if (a == null) {
            throw new GiftFormatException("\"" + key + "\" is missing or is not a list");
        }
        return a;
    }
}
