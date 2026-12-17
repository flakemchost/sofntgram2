package com.sofnt.messenger.gifts;

import com.sofnt.messenger.gifts.wasm.GiftScript;
import com.sofnt.messenger.gifts.wasm.GiftSkinFiles;

import java.io.ByteArrayOutputStream;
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

    private static final int MAX_ENTRIES = 400;
    private static final long MAX_ENTRY_BYTES = 12L * 1024 * 1024;
    private static final long MAX_TOTAL_BYTES = 64L * 1024 * 1024;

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
        byte[] manifest = files.get("manifest.json"); // optional
        if (manifest != null) {
            try {
                new org.json.JSONObject(new String(manifest, java.nio.charset.StandardCharsets.UTF_8));
            } catch (org.json.JSONException e) {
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

    private static Map<String, byte[]> readZip(InputStream in, List<String> errors) {
        Map<String, byte[]> out = new LinkedHashMap<>();
        long total = 0;
        try (ZipInputStream zip = new ZipInputStream(in)) {
            ZipEntry e;
            byte[] buf = new byte[32 * 1024];
            while ((e = zip.getNextEntry()) != null) {
                String name = e.getName().replace('\\', '/');
                if (e.isDirectory() || name.startsWith("__MACOSX/") || name.endsWith(".DS_Store")) {
                    continue;
                }
                if (name.startsWith("/") || name.contains("../") || name.equals("..") || name.contains("//")) {
                    errors.add("zip_unsafe_path");
                    return out;
                }
                if (out.size() >= MAX_ENTRIES) {
                    errors.add("zip_too_many_files");
                    return out;
                }
                ByteArrayOutputStream data = new ByteArrayOutputStream();
                int n;
                long size = 0;
                while ((n = zip.read(buf)) > 0) {
                    size += n;
                    total += n;
                    if (size > MAX_ENTRY_BYTES || total > MAX_TOTAL_BYTES) {
                        errors.add("zip_too_big");
                        return out;
                    }
                    data.write(buf, 0, n);
                }
                out.put(name, data.toByteArray());
            }
        } catch (IOException ex) {
            errors.add("zip_unreadable");
        }
        if (out.isEmpty() && errors.isEmpty()) {
            errors.add("zip_empty");
        }
        return out;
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
