package com.sofnt.messenger.gifts;

import com.sofnt.messenger.gifts.wasm.GiftScript;
import com.sofnt.messenger.gifts.wasm.GiftSkinFiles;

import java.io.ByteArrayOutputStream;
import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * Imports a gift from a .zip with the same layout as a gift folder on the server:
 *   gift.json, numbers.json (optional), &lt;skin&gt;/info.json + card file, patterns/*.png
 * (one extra top-level folder is fine). Everything is checked before anything is saved.
 * This is how a gift gets onto a device until the server exists.
 */
public final class GiftZipImport {
    private GiftZipImport() {}

    private static final int MAX_ENTRIES = 400;       // files that are kept
    private static final int MAX_RAW_ENTRIES = 1200;  // with folders and the __MACOSX copies of a Mac zip
    private static final long MAX_SKIPPED_BYTES = 4L * 1024 * 1024; // folders and __MACOSX: resource forks are a few KB each
    private static final long ENTRY_RATIO_FREE_BYTES = 2L * 1024 * 1024;
    private static final long ENTRY_MAX_RATIO = 150;
    private static final long RATIO_FREE_BYTES = 8L * 1024 * 1024;
    private static final long MAX_RATIO = 100;
    private static final long MAX_ENTRY_BYTES = 12L * 1024 * 1024;
    private static final long MAX_TOTAL_BYTES = 64L * 1024 * 1024;
    private static final int MAX_GIFT_JSON_BYTES = 4 * 1024 * 1024; // 1000 colors, patterns and skins are about 300 KB
    private static final int MAX_SMALL_JSON_BYTES = 64 * 1024;      // info.json, manifest.json

    public static final class Result {
        public final String giftId;          // null when nothing was imported
        public final List<String> errors;

        Result(String giftId, List<String> errors) {
            this.giftId = giftId;
            this.errors = errors;
        }

        public boolean ok() {
            return errors.isEmpty() && giftId != null;
        }
    }

    /**
     * @param replace true to overwrite a gift with the same id, false to refuse
     * @param seed    seed for the first shuffle of numbers when the zip has no (usable) numbers.json
     */
    public static Result importZip(InputStream in, LocalGiftRepository repo, GiftImages.ImageProbe probe, boolean replace, long seed) {
        return importZip(in, repo, probe, null, replace, seed);
    }

    /** @param checker compiles modules in the sandbox (never runs them), may be null */
    public static Result importZip(InputStream in, LocalGiftRepository repo, GiftImages.ImageProbe probe,
                                   GiftSkinFiles.ModuleChecker checker, boolean replace, long seed) {
        List<String> errors = new ArrayList<>();
        Map<String, byte[]> files = readZip(in, errors);
        if (!errors.isEmpty()) {
            return new Result(null, errors);
        }
        files = stripCommonFolder(files);

        byte[] giftBytes = files.get("gift.json");
        if (giftBytes == null) {
            errors.add("gift_json_missing");
            return new Result(null, errors);
        }
        if (giftBytes.length > MAX_GIFT_JSON_BYTES) {
            errors.add("gift_json_broken: too big");
            return new Result(null, errors);
        }
        byte[] manifest = files.get("manifest.json"); // optional
        if (manifest != null) {
            String text = new String(manifest, java.nio.charset.StandardCharsets.UTF_8);
            boolean fine = manifest.length <= MAX_SMALL_JSON_BYTES && !JsonGuard.tooDeep(text, JsonGuard.MAX_DEPTH);
            if (fine) {
                try {
                    new org.json.JSONObject(text);
                } catch (org.json.JSONException | StackOverflowError e) {
                    fine = false;
                }
            }
            if (!fine) {
                errors.add("manifest_broken");
                return new Result(null, errors);
            }
        }
        Gift g;
        try {
            g = GiftJson.parseGift(new String(giftBytes, java.nio.charset.StandardCharsets.UTF_8));
        } catch (GiftFormatException e) {
            errors.add("gift_json_broken: " + e.getMessage());
            return new Result(null, errors);
        }

        // info.json of every skin
        Map<String, SkinInfo> infos = new HashMap<>();
        for (Gift.SkinEntry s : g.skins) {
            byte[] b = GiftText.isValidId(s.directory) ? files.get(s.directory + "/info.json") : null;
            if (b == null) {
                continue; // the validator reports skin_info_missing
            }
            if (b.length > MAX_SMALL_JSON_BYTES) {
                errors.add("skin_info_broken: " + s.id);
                continue;
            }
            try {
                infos.put(s.id, GiftJson.parseSkinInfo(new String(b, java.nio.charset.StandardCharsets.UTF_8)));
            } catch (GiftFormatException e) {
                errors.add("skin_info_broken: " + s.id);
            }
        }
        // No skin limit here: the limit belongs to creating a gift (and the server), not to reading a file.
        errors.addAll(GiftValidator.validate(g, infos, true));
        if (!errors.isEmpty()) {
            return new Result(null, errors);
        }

        // image files
        Map<String, byte[]> toSave = new LinkedHashMap<>();
        for (Gift.SkinEntry s : g.skins) {
            SkinInfo info = infos.get(s.id);
            String key = s.directory + "/" + info.cardFile;
            byte[] data = files.get(key);
            if (data == null) {
                errors.add("skin_card_missing: " + s.id);
                continue;
            }
            String problem = GiftMedia.check(data);
            if (problem == null) {
                GiftMedia.Type real = GiftMedia.detect(data);
                String ext = info.cardFile.substring(info.cardFile.lastIndexOf('.') + 1);
                if (real == null || !real.ext.equals(ext)) {
                    problem = "media_extension_mismatch"; // card.gif that is really a PNG, and so on
                }
            }
            if (problem != null) {
                errors.add(problem + ": " + s.id);
                continue;
            }
            toSave.put(key, data);

            try {
                Map<String, byte[]> extra = GiftSkinFiles.collect(GiftScript.parse(info.extras), files, s.directory + "/",
                        checker, errors, s.id);
                if (extra != null) {
                    for (Map.Entry<String, byte[]> x : extra.entrySet()) {
                        toSave.put(s.directory + "/" + x.getKey(), x.getValue());
                    }
                }
            } catch (GiftFormatException e) {
                errors.add("skin_info_broken: " + s.id + " " + e.getMessage());
            }
        }
        for (Gift.PatternEntry p : g.patterns) {
            if (p.file == null) {
                continue;
            }
            byte[] data = files.get(p.file);
            if (data == null) {
                errors.add("pattern_file_missing: " + p.id);
                continue;
            }
            String problem = GiftImages.check(data, false, GiftLimits.PATTERN_SIDE_MAX_PX, true, GiftLimits.PATTERN_MAX_BYTES, probe);
            if (problem != null) {
                errors.add(problem + ": " + p.id);
                continue;
            }
            toSave.put(p.file, data);
        }
        if (!errors.isEmpty()) {
            return new Result(null, errors);
        }

        long total = 0;
        for (byte[] f : toSave.values()) {
            total += f.length;
        }
        if (total > GiftLimits.MAX_GIFT_BYTES_SUPPORTER) {
            errors.add("gift_too_heavy");
            return new Result(null, errors);
        }

        if (!replace && repo.exists(g.id)) {
            errors.add("gift_exists: " + g.id);
            return new Result(null, errors);
        }

        // numbers: use the file when it fits, keep what can be kept when it does not, make new ones when there is none
        NumberTable numbers = null;
        byte[] nb = files.get("numbers.json");
        if (nb != null) {
            try {
                NumberTable given = GiftJson.parseNumbers(new String(nb, java.nio.charset.StandardCharsets.UTF_8));
                Set<Combo> want = new HashSet<>(GiftNumbering.allCombos(g));
                boolean same = given.size() == want.size();
                for (int i = 1; same && i <= given.size(); i++) {
                    same = want.contains(given.comboFor(i));
                }
                numbers = same ? given : GiftNumbering.update(g, given, seed);
            } catch (GiftFormatException ignore) {
                numbers = null;
            }
        }
        if (numbers == null) {
            numbers = GiftNumbering.create(g, seed);
        }

        try {
            repo.writeGift(g, infos, numbers, toSave);
        } catch (IOException e) {
            errors.add("save_failed: " + e.getMessage());
            return new Result(null, errors);
        }
        return new Result(g.id, errors);
    }

    // ------------------------------------------------------------------ zip reading

    /**
     * Every entry is counted and unpacked here, also the ones that are not kept (folders, __MACOSX): otherwise
     * ZipInputStream would unpack them on its own, without any limit, on the way to the next entry.
     * The folders and __MACOSX copies of a Mac zip have a budget of their own, and so has the compression of each entry.
     */
    private static Map<String, byte[]> readZip(InputStream in, List<String> errors) {
        Map<String, byte[]> out = new LinkedHashMap<>();
        Set<String> names = new HashSet<>();
        long total = 0;
        long skipped = 0;
        int entries = 0;
        CountingInputStream packed = new CountingInputStream(in);
        try (ZipInputStream zip = new ZipInputStream(packed)) {
            ZipEntry e;
            byte[] buf = new byte[32 * 1024];
            while ((e = zip.getNextEntry()) != null) {
                if (++entries > MAX_RAW_ENTRIES) {
                    errors.add("zip_too_many_files");
                    return out;
                }
                String name = ZipPath.canonical(e.getName());
                if (name == null) {
                    errors.add("zip_unsafe_path");
                    return out;
                }
                boolean folder = name.endsWith("/");
                boolean keep = !(folder || name.startsWith("__MACOSX/") || name.endsWith(".DS_Store"));
                // "./a", "a" and "A" are one file; folders may repeat, they hold nothing
                if (!folder && !names.add(ZipPath.key(name))) {
                    errors.add("zip_duplicate");
                    return out;
                }
                if (keep && out.size() >= MAX_ENTRIES) {
                    errors.add("zip_too_many_files");
                    return out;
                }
                ByteArrayOutputStream data = new ByteArrayOutputStream();
                int n;
                long size = 0;
                final long packedBefore = packed.count;
                while ((n = zip.read(buf)) > 0) {
                    size += n;
                    total += n;
                    if (!keep) {
                        skipped += n;
                    }
                    if (size > MAX_ENTRY_BYTES || total > MAX_TOTAL_BYTES || skipped > MAX_SKIPPED_BYTES) {
                        errors.add("zip_too_big");
                        return out;
                    }
                    if ((size > ENTRY_RATIO_FREE_BYTES && size > ENTRY_MAX_RATIO * Math.max(1, packed.count - packedBefore))
                            || (total > RATIO_FREE_BYTES && total > MAX_RATIO * Math.max(1, packed.count))) {
                        errors.add("zip_bomb");
                        return out;
                    }
                    if (keep) {
                        data.write(buf, 0, n);
                    }
                }
                if (keep) {
                    out.put(name, data.toByteArray());
                }
            }
        } catch (IOException | IllegalArgumentException ex) { // IllegalArgumentException: a name that is not UTF-8
            errors.add("zip_unreadable");
        } catch (OutOfMemoryError oom) {
            out.clear(); // give the memory back before anything else runs
            names.clear();
            errors.add("zip_too_big");
        }
        if (out.isEmpty() && errors.isEmpty()) {
            errors.add("zip_empty");
        }
        return out;
    }

    private static final class CountingInputStream extends FilterInputStream {
        long count;

        CountingInputStream(InputStream in) {
            super(in);
        }

        @Override
        public int read() throws IOException {
            int b = super.read();
            if (b >= 0) count++;
            return b;
        }

        @Override
        public int read(byte[] b, int off, int len) throws IOException {
            int n = super.read(b, off, len);
            if (n > 0) count += n;
            return n;
        }
    }

    /** A zip made from the folder itself has "my-gift/gift.json": drop that one top-level folder. */
    private static Map<String, byte[]> stripCommonFolder(Map<String, byte[]> files) {
        if (files.containsKey("gift.json")) {
            return files;
        }
        String prefix = null;
        for (String name : files.keySet()) {
            int slash = name.indexOf('/');
            if (slash <= 0) {
                return files;
            }
            String p = name.substring(0, slash + 1);
            if (prefix == null) {
                prefix = p;
            } else if (!prefix.equals(p)) {
                return files;
            }
        }
        if (prefix == null) {
            return files;
        }
        Map<String, byte[]> out = new LinkedHashMap<>();
        for (Map.Entry<String, byte[]> f : files.entrySet()) {
            out.put(f.getKey().substring(prefix.length()), f.getValue());
        }
        return out;
    }
}
