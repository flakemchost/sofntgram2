package com.sofnt.messenger.anim;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

/**
 * The .fntanim file: a zip with manifest.json and the pictures of frame animations (res/<animation id>/NNNN.png).
 * One pack may hold many animations, so new animations can be added to the same file later.
 * A pack only describes pictures and settings, never code. It is read defensively: a pack comes from other people.
 * Pure Java; see sofnt/docs/fntanim-format.md.
 */
public final class SofntAnimPack {

    public static final String FORMAT = "fntanim";
    public static final int VERSION = 1;
    public static final String MANIFEST = "manifest.json";

    public static final int MAX_ANIMS = 64;
    public static final int MAX_ENTRIES = 1200;
    public static final long MAX_TOTAL_BYTES = 24L * 1024 * 1024;
    public static final int MAX_FILE_BYTES = 1024 * 1024;
    public static final int MAX_MANIFEST_BYTES = 512 * 1024;

    private static final Pattern RES = Pattern.compile("res/[a-z0-9_-]{1,40}/[A-Za-z0-9_.-]{1,64}");

    public static final class PackException extends Exception {
        /** not_zip, no_manifest, bad_manifest, wrong_format, newer, too_big, bad_entry, bad_picture, empty */
        public final String code;

        public PackException(String code) {
            super(code);
            this.code = code;
        }
    }

    public String name = "";
    public String author = "";
    public final List<SofntAnim> anims = new ArrayList<>();
    /** pictures by their name inside the pack */
    public final Map<String, byte[]> files = new LinkedHashMap<>();
    /** how many animations of the file were left out (unknown kind, unknown section, damaged) */
    public int skipped;

    public static boolean isPng(byte[] b) {
        return b != null && b.length > 8 && (b[0] & 0xFF) == 0x89 && b[1] == 'P' && b[2] == 'N' && b[3] == 'G';
    }

    // ------------------------------------------------------------------ write

    public void write(OutputStream out) throws IOException, PackException {
        if (anims.isEmpty()) {
            throw new PackException("empty");
        }
        try {
            JSONObject m = new JSONObject();
            m.put("format", FORMAT);
            m.put("version", VERSION);
            m.put("name", name);
            m.put("author", author);
            JSONArray arr = new JSONArray();
            for (SofntAnim a : anims) {
                arr.put(a.toJson());
            }
            m.put("anims", arr);
            ZipOutputStream zip = new ZipOutputStream(out);
            put(zip, MANIFEST, m.toString(2).getBytes(StandardCharsets.UTF_8));
            for (SofntAnim a : anims) {
                for (String f : a.frames) {
                    byte[] data = files.get(f);
                    if (data == null || !RES.matcher(f).matches()) {
                        throw new PackException("bad_entry");
                    }
                    put(zip, f, data);
                }
            }
            zip.finish();
        } catch (JSONException e) {
            throw new PackException("bad_manifest");
        }
    }

    private static void put(ZipOutputStream zip, String name, byte[] data) throws IOException {
        ZipEntry e = new ZipEntry(name);
        zip.putNextEntry(e);
        zip.write(data);
        zip.closeEntry();
    }

    // ------------------------------------------------------------------ read

    public static SofntAnimPack read(InputStream in) throws IOException, PackException {
        Map<String, byte[]> entries = new LinkedHashMap<>();
        long total = 0;
        try (ZipInputStream zip = new ZipInputStream(in)) {
            ZipEntry e;
            while ((e = zip.getNextEntry()) != null) {
                if (e.isDirectory()) {
                    continue;
                }
                if (entries.size() >= MAX_ENTRIES) {
                    throw new PackException("too_big");
                }
                String n = e.getName();
                boolean manifest = MANIFEST.equals(n);
                if (!manifest && !RES.matcher(n).matches()) {
                    throw new PackException("bad_entry"); // also catches "..", absolute paths, backslashes
                }
                int cap = manifest ? MAX_MANIFEST_BYTES : MAX_FILE_BYTES;
                byte[] data = readCapped(zip, cap);
                total += data.length;
                if (total > MAX_TOTAL_BYTES) {
                    throw new PackException("too_big");
                }
                entries.put(n, data);
            }
        } catch (java.util.zip.ZipException z) {
            throw new PackException("not_zip");
        }
        byte[] mf = entries.get(MANIFEST);
        if (mf == null) {
            throw new PackException(entries.isEmpty() ? "not_zip" : "no_manifest");
        }
        JSONObject m;
        try {
            m = new JSONObject(new String(mf, StandardCharsets.UTF_8));
        } catch (JSONException ex) {
            throw new PackException("bad_manifest");
        }
        if (!FORMAT.equals(m.optString("format"))) {
            throw new PackException("wrong_format");
        }
        if (m.optInt("version", 0) > VERSION) {
            throw new PackException("newer");
        }
        SofntAnimPack p = new SofntAnimPack();
        p.name = m.optString("name", "");
        p.author = m.optString("author", "");
        JSONArray arr = m.optJSONArray("anims");
        if (arr == null) {
            throw new PackException("bad_manifest");
        }
        java.util.Set<String> ids = new java.util.HashSet<>();
        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.optJSONObject(i);
            if (o == null || p.anims.size() >= MAX_ANIMS) {
                p.skipped++;
                continue;
            }
            try {
                SofntAnim a = SofntAnim.fromJson(o);
                if (!SofntAnim.SECTION_TYPING.equals(a.section) || !ids.add(a.id)) {
                    p.skipped++; // a section that this version does not know yet (particles...) stays in the file untouched elsewhere
                    continue;
                }
                String prefix = "res/" + a.id + "/";
                for (String f : a.frames) {
                    byte[] data = entries.get(f);
                    if (!f.startsWith(prefix) || data == null) {
                        throw new JSONException("missing picture");
                    }
                    if (!isPng(data)) {
                        throw new PackException("bad_picture");
                    }
                }
                for (String f : a.frames) {
                    p.files.put(f, entries.get(f));
                }
                p.anims.add(a);
            } catch (JSONException ex) {
                p.skipped++;
            }
        }
        if (p.anims.isEmpty()) {
            throw new PackException("empty");
        }
        return p;
    }

    private static byte[] readCapped(InputStream in, int cap) throws IOException, PackException {
        ByteArrayOutputStream bo = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = in.read(buf)) > 0) {
            if (bo.size() + n > cap) {
                throw new PackException("too_big");
            }
            bo.write(buf, 0, n);
        }
        return bo.toByteArray();
    }
}
