package com.sofnt.messenger.anim;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * One interface animation (FR-23: the "typing" indicator; later other sections such as particles). Pure Java, no Android classes,
 * so the format is checked by sofnt/tests/AnimTest.java. The file format is described in sofnt/docs/fntanim-format.md.
 *
 * kind "proc"   - drawn by code: {@link #proc} names one of the animations of {@link SofntProc}
 * kind "frames" - a row of PNG pictures stored in the pack ({@link #frames}, played at {@link #fps})
 */
public final class SofntAnim {

    public static final String SECTION_TYPING = "typing";

    public static final String KIND_PROC = "proc";
    public static final String KIND_FRAMES = "frames";

    public static final int MAX_FRAMES = 120;
    public static final int MIN_FPS = 1;
    public static final int MAX_FPS = 30;
    public static final float MIN_SPEED = 0.25f;
    public static final float MAX_SPEED = 4f;
    public static final float MIN_SIZE = 0.5f;
    public static final float MAX_SIZE = 2f;

    private static final Pattern ID = Pattern.compile("[a-z0-9_-]{1,40}");

    public String id = "";
    public String name = "";
    public String author = "";
    public String section = SECTION_TYPING;
    public String kind = KIND_PROC;
    /** kind proc: the id of a built-in procedural animation */
    public String proc = "";
    /** kind frames: file names inside the pack (res/<id>/0001.png ...), in playing order */
    public final List<String> frames = new ArrayList<>();
    public int fps = 12;
    public float speed = 1f;
    public float size = 1f;
    /** true: the picture is drawn in the color of the status line (kind proc always is) */
    public boolean tint = true;

    public static boolean validId(String id) {
        return id != null && ID.matcher(id).matches();
    }

    /** Turns any text into a valid id ("My Anim!" -> "my-anim"). Never empty. */
    public static String makeId(String text) {
        StringBuilder sb = new StringBuilder();
        if (text != null) {
            for (char c : text.toLowerCase(java.util.Locale.ROOT).toCharArray()) {
                if ((c >= 'a' && c <= 'z') || (c >= '0' && c <= '9') || c == '_' || c == '-') {
                    sb.append(c);
                } else if (c == ' ' && sb.length() > 0 && sb.charAt(sb.length() - 1) != '-') {
                    sb.append('-');
                }
                if (sb.length() >= 40) {
                    break;
                }
            }
        }
        return sb.length() == 0 ? "anim" : sb.toString();
    }

    /** base, or base-2, base-3 ... the first one that is not in taken (the result still fits the id rules). */
    public static String uniqueId(String base, java.util.Set<String> taken) {
        String b = validId(base) ? base : makeId(base);
        if (!taken.contains(b)) {
            return b;
        }
        for (int n = 2; ; n++) {
            String suffix = "-" + n;
            String cand = (b.length() + suffix.length() > 40 ? b.substring(0, 40 - suffix.length()) : b) + suffix;
            if (!taken.contains(cand)) {
                return cand;
            }
        }
    }

    public SofntAnim copy() {
        SofntAnim c = new SofntAnim();
        c.id = id;
        c.name = name;
        c.author = author;
        c.section = section;
        c.kind = kind;
        c.proc = proc;
        c.frames.addAll(frames);
        c.fps = fps;
        c.speed = speed;
        c.size = size;
        c.tint = tint;
        return c;
    }

    public static float clamp(float v, float lo, float hi) {
        return v < lo ? lo : (v > hi ? hi : v);
    }

    public JSONObject toJson() throws JSONException {
        JSONObject o = new JSONObject();
        o.put("id", id);
        o.put("name", name);
        if (!author.isEmpty()) {
            o.put("author", author);
        }
        o.put("section", section);
        o.put("kind", kind);
        if (KIND_PROC.equals(kind)) {
            o.put("proc", proc);
        } else {
            o.put("fps", fps);
            o.put("frames", new JSONArray(frames));
            o.put("tint", tint);
        }
        o.put("speed", (double) speed);
        o.put("size", (double) size);
        return o;
    }

    /** Reads one animation; throws on anything that makes it unusable. Numbers outside the allowed range are pulled into it. */
    public static SofntAnim fromJson(JSONObject o) throws JSONException {
        SofntAnim a = new SofntAnim();
        a.id = o.optString("id", "");
        if (!validId(a.id)) {
            throw new JSONException("bad id");
        }
        a.name = limit(o.optString("name", a.id), 60);
        a.author = limit(o.optString("author", ""), 60);
        a.section = o.optString("section", SECTION_TYPING);
        a.kind = o.optString("kind", "");
        a.speed = clamp((float) o.optDouble("speed", 1), MIN_SPEED, MAX_SPEED);
        a.size = clamp((float) o.optDouble("size", 1), MIN_SIZE, MAX_SIZE);
        if (KIND_PROC.equals(a.kind)) {
            a.proc = o.optString("proc", "");
            if (!SofntProc.known(a.proc)) {
                throw new JSONException("unknown proc " + a.proc);
            }
        } else if (KIND_FRAMES.equals(a.kind)) {
            JSONArray fr = o.optJSONArray("frames");
            if (fr == null || fr.length() == 0 || fr.length() > MAX_FRAMES) {
                throw new JSONException("bad frames");
            }
            for (int i = 0; i < fr.length(); i++) {
                a.frames.add(fr.getString(i));
            }
            a.fps = Math.round(clamp(o.optInt("fps", 12), MIN_FPS, MAX_FPS));
            a.tint = o.optBoolean("tint", true);
        } else {
            throw new JSONException("unknown kind " + a.kind);
        }
        return a;
    }

    private static String limit(String s, int max) {
        s = s == null ? "" : s.trim();
        return s.length() > max ? s.substring(0, max) : s;
    }
}
