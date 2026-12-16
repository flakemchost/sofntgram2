package com.sofnt.messenger.anim;

import com.sofnt.messenger.SofntConfig;
import com.sofnt.messenger.SofntKeys;

import org.json.JSONArray;
import org.json.JSONObject;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * The animations of this device (FR-23): the 15 built-in ones, the ones imported from .fntanim files, and which one is on now.
 * Imported animations live in files/sofnt_anims (index.json + res/<id>/NNNN.png). The active one is stored in the setting
 * TYPING_ANIM_JSON as {"id":..., "speed":..., "size":...}; an empty value means the stock dots of exteraGram.
 */
public final class SofntAnimStore {
    private SofntAnimStore() {}

    private static final Object LOCK = new Object();
    private static List<SofntAnim> mine;
    private static int version = 1;

    /** grows on every change of the list or of the active animation; the typing drawable looks at it to pick the change up */
    public static int version() {
        return version;
    }

    public static File root() {
        return new File(ApplicationLoader.applicationContext.getFilesDir(), "sofnt_anims");
    }

    /** The file of a picture of a pack ("res/<id>/0001.png"), or null when the name is not one of ours. */
    public static File picture(String name) {
        try {
            if (name == null || !name.startsWith("res/") || name.contains("..") || name.contains("\\")) {
                return null;
            }
            File root = root();
            File f = new File(root, name);
            return f.getCanonicalPath().startsWith(root.getCanonicalPath() + File.separator) ? f : null;
        } catch (IOException e) {
            return null;
        }
    }

    // ---------------------------------------------------------------- lists

    public static List<SofntAnim> builtIn() {
        List<SofntAnim> out = new ArrayList<>();
        for (String id : SofntProc.IDS) {
            SofntAnim a = new SofntAnim();
            a.id = id;
            a.proc = id;
            a.name = builtInName(id);
            out.add(a);
        }
        return out;
    }

    public static boolean isBuiltIn(String id) {
        return SofntProc.known(id);
    }

    public static List<SofntAnim> mine() {
        synchronized (LOCK) {
            load();
            List<SofntAnim> copy = new ArrayList<>();
            for (SofntAnim a : mine) {
                copy.add(a.copy());
            }
            return copy;
        }
    }

    public static SofntAnim find(String id) {
        if (id == null || id.isEmpty()) {
            return null;
        }
        for (SofntAnim a : builtIn()) {
            if (a.id.equals(id)) {
                return a;
            }
        }
        synchronized (LOCK) {
            load();
            for (SofntAnim a : mine) {
                if (a.id.equals(id)) {
                    return a.copy();
                }
            }
        }
        return null;
    }

    private static String builtInName(String id) {
        int res;
        switch (id) {
            case "pulse": res = R.string.SofntAnimName_pulse; break;
            case "orbit": res = R.string.SofntAnimName_orbit; break;
            case "equalizer": res = R.string.SofntAnimName_equalizer; break;
            case "scan": res = R.string.SofntAnimName_scan; break;
            case "liquid": res = R.string.SofntAnimName_liquid; break;
            case "terminal": res = R.string.SofntAnimName_terminal; break;
            case "squares": res = R.string.SofntAnimName_squares; break;
            case "echo": res = R.string.SofntAnimName_echo; break;
            case "neural": res = R.string.SofntAnimName_neural; break;
            case "hologram": res = R.string.SofntAnimName_hologram; break;
            case "wave": res = R.string.SofntAnimName_wave; break;
            case "radar": res = R.string.SofntAnimName_radar; break;
            case "particles": res = R.string.SofntAnimName_particles; break;
            case "crystal": res = R.string.SofntAnimName_crystal; break;
            default: res = R.string.SofntAnimName_slide; break;
        }
        return LocaleController.getString(res);
    }

    // ---------------------------------------------------------------- the active animation

    /** The animation that is on now, with the speed and size the person set; null = the stock dots. */
    public static SofntAnim active() {
        String json = SofntConfig.getString(SofntKeys.TYPING_ANIM_JSON);
        if (json == null || json.isEmpty()) {
            return null;
        }
        try {
            JSONObject o = new JSONObject(json);
            SofntAnim a = find(o.optString("id", ""));
            if (a == null) {
                return null; // deleted or unknown: back to the stock dots
            }
            if (o.has("speed")) {
                a.speed = SofntAnim.clamp((float) o.optDouble("speed", a.speed), SofntAnim.MIN_SPEED, SofntAnim.MAX_SPEED);
            }
            if (o.has("size")) {
                a.size = SofntAnim.clamp((float) o.optDouble("size", a.size), SofntAnim.MIN_SIZE, SofntAnim.MAX_SIZE);
            }
            return a;
        } catch (Exception e) {
            return null;
        }
    }

    public static String activeId() {
        SofntAnim a = active();
        return a == null ? "" : a.id;
    }

    /** Tells the typing indicator to read the setting again (it may have been changed by a restored backup). */
    public static void refresh() {
        version++;
    }

    /** Turns an animation on with its own speed and size (id "" = the stock dots). */
    public static void setActive(String id) {
        try {
            if (id == null || id.isEmpty() || find(id) == null) {
                SofntConfig.put(SofntKeys.TYPING_ANIM_JSON, "");
            } else {
                SofntConfig.put(SofntKeys.TYPING_ANIM_JSON, new JSONObject().put("id", id).toString());
            }
        } catch (Exception e) {
            FileLog.e(e);
        }
        version++;
    }

    /** Changes the speed and/or size of the animation that is on (percent, 100 = as made); -1 leaves the value as it is. */
    public static void tuneActive(int speedPercent, int sizePercent) {
        SofntAnim a = active();
        if (a == null) {
            return;
        }
        try {
            JSONObject o = new JSONObject().put("id", a.id);
            o.put("speed", speedPercent >= 0 ? speedPercent / 100.0 : a.speed);
            o.put("size", sizePercent >= 0 ? sizePercent / 100.0 : a.size);
            SofntConfig.put(SofntKeys.TYPING_ANIM_JSON, o.toString());
        } catch (Exception e) {
            FileLog.e(e);
        }
        version++;
    }

    // ---------------------------------------------------------------- imported animations

    /** Adds the animations of a pack. Returns their ids (a built-in id that collides gets a new one; the same id of an imported one is replaced). */
    public static List<String> install(SofntAnimPack pack) throws IOException {
        List<String> ids = new ArrayList<>();
        synchronized (LOCK) {
            load();
            Set<String> builtIns = new HashSet<>();
            for (String s : SofntProc.IDS) {
                builtIns.add(s);
            }
            for (SofntAnim src : pack.anims) {
                SofntAnim a = src.copy();
                String id = SofntAnim.uniqueId(a.id, builtIns);
                if (!id.equals(a.id)) {
                    a.frames.clear();
                    for (String f : src.frames) {
                        a.frames.add("res/" + id + "/" + f.substring(f.lastIndexOf('/') + 1));
                    }
                    a.id = id;
                }
                removeFiles(a.id);
                for (int i = 0; i < a.frames.size(); i++) {
                    byte[] data = pack.files.get(src.frames.get(i));
                    File f = picture(a.frames.get(i));
                    if (data == null || f == null) {
                        throw new IOException("bad picture");
                    }
                    f.getParentFile().mkdirs();
                    try (FileOutputStream out = new FileOutputStream(f)) {
                        out.write(data);
                    }
                }
                for (int i = mine.size() - 1; i >= 0; i--) {
                    if (mine.get(i).id.equals(a.id)) {
                        mine.remove(i);
                    }
                }
                mine.add(a);
                ids.add(a.id);
            }
            save();
        }
        version++;
        return ids;
    }

    public static void delete(String id) {
        synchronized (LOCK) {
            load();
            for (int i = mine.size() - 1; i >= 0; i--) {
                if (mine.get(i).id.equals(id)) {
                    mine.remove(i);
                }
            }
            removeFiles(id);
            try {
                save();
            } catch (IOException e) {
                FileLog.e(e);
            }
        }
        version++;
    }

    /** The bytes of a .fntanim file with the given animations (built-in ones are written as procedural references, imported ones with their pictures). */
    public static byte[] export(List<SofntAnim> list, String name) throws IOException, SofntAnimPack.PackException {
        SofntAnimPack pack = new SofntAnimPack();
        pack.name = name;
        for (SofntAnim a : list) {
            pack.anims.add(a.copy());
            for (String f : a.frames) {
                File file = picture(f);
                if (file == null || !file.exists()) {
                    throw new IOException("missing picture");
                }
                pack.files.put(f, readFile(file));
            }
        }
        ByteArrayOutputStream bo = new ByteArrayOutputStream();
        pack.write(bo);
        return bo.toByteArray();
    }

    // ---------------------------------------------------------------- inside a .ftheme

    /** A .fntanim with the animation that is on now (for a theme that is exported); null when the stock dots are on. */
    public static byte[] exportActive() {
        try {
            SofntAnim a = active();
            if (a == null) {
                return null;
            }
            List<SofntAnim> one = new ArrayList<>();
            one.add(a);
            return export(one, a.name);
        } catch (Throwable e) {
            FileLog.e(e);
            return null;
        }
    }

    /** The theme brings an animation: it is added and switched on. Anything wrong with it is ignored (the theme still applies). */
    public static void applyFromTheme(byte[] fntanim) {
        if (fntanim == null || fntanim.length == 0) {
            return;
        }
        try {
            SofntAnimPack pack = SofntAnimPack.read(new java.io.ByteArrayInputStream(fntanim));
            List<String> ids = install(pack);
            if (!ids.isEmpty()) {
                setActive(ids.get(0));
                // keep the speed and size the author set
                SofntAnim a = pack.anims.get(0);
                tuneActive(Math.round(a.speed * 100), Math.round(a.size * 100));
            }
        } catch (Throwable e) {
            FileLog.e(e);
        }
    }

    // ---------------------------------------------------------------- storage

    private static void removeFiles(String id) {
        File dir = picture("res/" + id + "/x");
        if (dir != null && dir.getParentFile() != null && dir.getParentFile().isDirectory()) {
            File[] files = dir.getParentFile().listFiles();
            if (files != null) {
                for (File f : files) {
                    f.delete();
                }
            }
            dir.getParentFile().delete();
        }
    }

    private static void load() {
        if (mine != null) {
            return;
        }
        mine = new ArrayList<>();
        try {
            File index = new File(root(), "index.json");
            if (index.exists()) {
                JSONArray arr = new JSONArray(new String(readFile(index), StandardCharsets.UTF_8));
                for (int i = 0; i < arr.length(); i++) {
                    try {
                        SofntAnim a = SofntAnim.fromJson(arr.getJSONObject(i));
                        if (!SofntProc.known(a.id)) {
                            mine.add(a);
                        }
                    } catch (Exception e) {
                        FileLog.e(e);
                    }
                }
            }
        } catch (Exception e) {
            FileLog.e(e);
        }
    }

    private static void save() throws IOException {
        try {
            JSONArray arr = new JSONArray();
            for (SofntAnim a : mine) {
                arr.put(a.toJson());
            }
            root().mkdirs();
            File tmp = new File(root(), "index.json.tmp");
            try (FileOutputStream out = new FileOutputStream(tmp)) {
                out.write(arr.toString().getBytes(StandardCharsets.UTF_8));
            }
            File index = new File(root(), "index.json");
            if (!tmp.renameTo(index)) {
                index.delete();
                if (!tmp.renameTo(index)) {
                    throw new IOException("cannot save the list");
                }
            }
        } catch (org.json.JSONException e) {
            throw new IOException(e);
        }
    }

    private static byte[] readFile(File f) throws IOException {
        ByteArrayOutputStream bo = new ByteArrayOutputStream();
        try (java.io.FileInputStream in = new java.io.FileInputStream(f)) {
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) {
                bo.write(buf, 0, n);
            }
        }
        return bo.toByteArray();
    }
}
