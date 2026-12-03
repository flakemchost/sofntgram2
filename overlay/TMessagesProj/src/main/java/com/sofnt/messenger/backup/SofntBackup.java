package com.sofnt.messenger.backup;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

/**
 * FR-58: the .sofntbackup file. Pure Java (no Android classes), so it is covered by the tests in sofnt/tests.
 * The format is documented in sofnt/docs/sofntbackup-format.md (NFR-2).
 *
 * A .sofntbackup is a ZIP archive:
 *   manifest.json            first entry: format name, formatVersion, createdAt, versions of the blocks
 *   blocks/config.json       app settings (only values that were changed from their defaults)
 *   blocks/profiles.json     data of every own profile, by Telegram user id (full copy, with Stars and TON: these never leave the device otherwise)
 *   files/gifts/...          the gift storage folder as it is on the device
 *   files/users/...
 *   end.json                 last entry; a file without it was cut short and is refused
 *
 * New features add new blocks (NFR-2); a reader skips everything it does not know, so old apps can read newer files
 * as long as formatVersion (the container) is not newer than they support.
 */
public final class SofntBackup {
    private SofntBackup() {}

    public static final String FORMAT = "sofntbackup";
    public static final int FORMAT_VERSION = 1;
    public static final int CONFIG_BLOCK_VERSION = 1;
    public static final int PROFILES_BLOCK_VERSION = 1;
    public static final int FILES_BLOCK_VERSION = 1;

    static final String MANIFEST = "manifest.json";
    static final String BLOCK_CONFIG = "blocks/config.json";
    static final String BLOCK_PROFILES = "blocks/profiles.json";
    static final String FILES_PREFIX = "files/";
    static final String END = "end.json"; // last entry: tells a complete file from one cut short

    private static final int MAX_ENTRIES = 50000;
    private static final long MAX_JSON_BYTES = 16L * 1024 * 1024;
    private static final long MAX_ENTRY_BYTES = 400L * 1024 * 1024;
    private static final long MAX_TOTAL_BYTES = 1024L * 1024 * 1024;
    private static final String STAGE_DIR = ".restore_tmp";
    private static final Pattern SEGMENT = Pattern.compile("[A-Za-z0-9][A-Za-z0-9._-]{0,127}");

    /** Where the data comes from and goes to. The Android implementation is SofntBackupHost. */
    public interface Host {
        /** Every setting that may go into a backup, with its default value (decides the type of each key). Keys not listed here are never exported or imported. */
        Map<String, Object> defaults();

        /** Settings that were changed from the default, only keys from defaults(). */
        Map<String, Object> readConfig();

        void writeConfig(Map<String, Object> values);

        /** Telegram user id -> full JSON of the own profile data. */
        Map<Long, String> readProfiles();

        void writeProfiles(Map<Long, String> jsons);

        /** Folder that holds gifts/ and users/. */
        File filesRoot();
    }

    public static final class BackupException extends Exception {
        /** not_backup, too_new, broken, too_big */
        public final String code;

        public BackupException(String code) {
            super(code);
            this.code = code;
        }
    }

    public static final class Result {
        public long createdAt;
        public int configApplied;
        public int configSkipped;
        public int profiles;
        public int files;
        public int filesSkipped;
        public int blocksSkipped;
        /** Telegram user ids whose gift collection or status files were restored (the caller drops its caches for them). */
        public final List<Long> touchedUsers = new ArrayList<>();
    }

    // ------------------------------------------------------------------ export

    public static void export(Host host, OutputStream out, long now, String appVersion) throws IOException {
        ZipOutputStream zip = new ZipOutputStream(out);
        try {
            JSONObject manifest = new JSONObject();
            JSONObject blocks = new JSONObject();
            try {
                manifest.put("format", FORMAT);
                manifest.put("formatVersion", FORMAT_VERSION);
                manifest.put("createdAt", now);
                manifest.put("app", "SoFntGram");
                manifest.put("appVersion", appVersion == null ? "" : appVersion);
                blocks.put("config", CONFIG_BLOCK_VERSION);
                blocks.put("profiles", PROFILES_BLOCK_VERSION);
                blocks.put("files", FILES_BLOCK_VERSION);
                manifest.put("blocks", blocks);
            } catch (JSONException e) {
                throw new IOException(e);
            }
            putText(zip, MANIFEST, manifest.toString());
            putText(zip, BLOCK_CONFIG, configToJson(host.defaults(), host.readConfig()).toString());
            putText(zip, BLOCK_PROFILES, profilesToJson(host.readProfiles()).toString());
            File root = host.filesRoot();
            for (String top : new String[]{"gifts", "users"}) {
                addFiles(zip, new File(root, top), top, 1);
            }
            putText(zip, END, "{\"end\":true}");
            zip.finish();
        } finally {
            zip.flush();
        }
    }

    static JSONObject configToJson(Map<String, Object> defaults, Map<String, Object> values) throws IOException {
        JSONObject o = new JSONObject();
        try {
            for (Map.Entry<String, Object> e : new java.util.TreeMap<>(values).entrySet()) {
                String tag = tagOf(defaults.get(e.getKey()));
                if (tag == null || !e.getValue().getClass().equals(defaults.get(e.getKey()).getClass())) {
                    continue;
                }
                JSONObject item = new JSONObject();
                item.put("t", tag);
                item.put("v", e.getValue());
                o.put(e.getKey(), item);
            }
        } catch (JSONException e) {
            throw new IOException(e);
        }
        return o;
    }

    static JSONObject profilesToJson(Map<Long, String> profiles) throws IOException {
        JSONObject o = new JSONObject();
        try {
            for (Map.Entry<Long, String> e : new java.util.TreeMap<>(profiles).entrySet()) {
                o.put(String.valueOf(e.getKey()), new JSONObject(e.getValue()));
            }
        } catch (JSONException e) {
            throw new IOException(e);
        }
        return o;
    }

    private static String tagOf(Object def) {
        if (def instanceof Boolean) return "b";
        if (def instanceof Integer) return "i";
        if (def instanceof Long) return "l";
        if (def instanceof String) return "s";
        return null;
    }

    private static void putText(ZipOutputStream zip, String name, String text) throws IOException {
        zip.putNextEntry(new ZipEntry(name));
        zip.write(text.getBytes(StandardCharsets.UTF_8));
        zip.closeEntry();
    }

    private static void addFiles(ZipOutputStream zip, File dir, String rel, int depth) throws IOException {
        File[] children = dir.listFiles();
        if (children == null || depth > 8) {
            return;
        }
        java.util.Arrays.sort(children);
        for (File c : children) {
            String name = c.getName();
            if (!SEGMENT.matcher(name).matches()) {
                continue; // same rule as on import, so everything exported can be imported
            }
            String path = rel + "/" + name;
            if (c.isDirectory()) {
                addFiles(zip, c, path, depth + 1);
            } else if (c.isFile() && depth >= 2) {
                zip.putNextEntry(new ZipEntry(FILES_PREFIX + path));
                try (InputStream in = new FileInputStream(c)) {
                    byte[] buf = new byte[32 * 1024];
                    int n;
                    while ((n = in.read(buf)) > 0) {
                        zip.write(buf, 0, n);
                    }
                }
                zip.closeEntry();
            }
        }
    }

    // ------------------------------------------------------------------ import

    /**
     * Reads the whole file first (files go to a staging folder), and changes nothing on the device unless the whole file is good.
     */
    public static Result importFrom(Host host, InputStream in) throws BackupException, IOException {
        File stage = new File(host.filesRoot(), STAGE_DIR);
        deleteTree(stage);
        try {
            return doImport(host, in, stage);
        } finally {
            deleteTree(stage);
        }
    }

    private static Result doImport(Host host, InputStream in, File stage) throws BackupException, IOException {
        Result result = new Result();
        ZipInputStream zip = new ZipInputStream(in);
        Map<String, Integer> blockVersions = new HashMap<>();
        JSONObject configBlock = null;
        JSONObject profilesBlock = null;
        List<String> stagedFiles = new ArrayList<>();
        boolean sawManifest = false;
        boolean sawEnd = false;
        long total = 0;
        int entries = 0;
        try {
            ZipEntry e;
            while ((e = zip.getNextEntry()) != null) {
                if (++entries > MAX_ENTRIES) {
                    throw new BackupException("too_big");
                }
                String name = e.getName();
                if (e.isDirectory()) {
                    continue;
                }
                if (!sawManifest) {
                    if (!MANIFEST.equals(name)) {
                        throw new BackupException("not_backup");
                    }
                    JSONObject m = parseObject(readLimited(zip, MAX_JSON_BYTES));
                    if (!FORMAT.equals(m.optString("format"))) {
                        throw new BackupException("not_backup");
                    }
                    int version = m.optInt("formatVersion", 0);
                    if (version < 1) {
                        throw new BackupException("not_backup");
                    }
                    if (version > FORMAT_VERSION) {
                        throw new BackupException("too_new");
                    }
                    result.createdAt = m.optLong("createdAt", 0);
                    JSONObject b = m.optJSONObject("blocks");
                    if (b != null) {
                        Iterator<String> keys = b.keys();
                        while (keys.hasNext()) {
                            String k = keys.next();
                            blockVersions.put(k, b.optInt(k, 0));
                        }
                    }
                    sawManifest = true;
                } else if (END.equals(name)) {
                    sawEnd = true;
                    drain(zip);
                } else if (BLOCK_CONFIG.equals(name)) {
                    if (!known(blockVersions, "config", CONFIG_BLOCK_VERSION)) {
                        result.blocksSkipped++;
                        drain(zip);
                    } else {
                        configBlock = parseObject(readLimited(zip, MAX_JSON_BYTES));
                    }
                } else if (BLOCK_PROFILES.equals(name)) {
                    if (!known(blockVersions, "profiles", PROFILES_BLOCK_VERSION)) {
                        result.blocksSkipped++;
                        drain(zip);
                    } else {
                        profilesBlock = parseObject(readLimited(zip, MAX_JSON_BYTES));
                    }
                } else if (name.startsWith(FILES_PREFIX)) {
                    String rel = name.substring(FILES_PREFIX.length());
                    if (!known(blockVersions, "files", FILES_BLOCK_VERSION) || !validFilePath(rel)) {
                        result.filesSkipped++;
                        drain(zip);
                        continue;
                    }
                    File target = new File(stage, rel);
                    File parent = target.getParentFile();
                    if (parent != null && !parent.isDirectory() && !parent.mkdirs()) {
                        throw new IOException("cannot create " + parent);
                    }
                    long budget = Math.min(MAX_ENTRY_BYTES, MAX_TOTAL_BYTES - total);
                    long written;
                    try (OutputStream out = new FileOutputStream(target)) {
                        written = copyLimited(zip, out, budget);
                    }
                    total += written;
                    stagedFiles.add(rel);
                } else {
                    result.blocksSkipped++; // a block from a newer app: not known here, left out
                    drain(zip);
                }
            }
        } catch (BackupException be) {
            throw be;
        } catch (IOException ioe) {
            if (ioe.getMessage() != null && ioe.getMessage().startsWith("too_big")) {
                throw new BackupException("too_big");
            }
            if (ioe instanceof java.util.zip.ZipException || ioe instanceof java.io.EOFException) {
                throw new BackupException("broken");
            }
            throw ioe;
        }
        if (!sawManifest) {
            throw new BackupException("not_backup");
        }
        if (!sawEnd) {
            throw new BackupException("broken");
        }

        // everything is read and valid: now the device is changed
        Map<String, Object> config = new LinkedHashMap<>();
        if (configBlock != null) {
            Map<String, Object> defaults = host.defaults();
            Iterator<String> keys = configBlock.keys();
            while (keys.hasNext()) {
                String key = keys.next();
                Object value = readConfigValue(defaults.get(key), configBlock.optJSONObject(key));
                if (value == null) {
                    result.configSkipped++;
                } else {
                    config.put(key, value);
                }
            }
        }
        Map<Long, String> profiles = new LinkedHashMap<>();
        if (profilesBlock != null) {
            Iterator<String> keys = profilesBlock.keys();
            while (keys.hasNext()) {
                String key = keys.next();
                JSONObject p = profilesBlock.optJSONObject(key);
                long id;
                try {
                    id = Long.parseLong(key);
                } catch (NumberFormatException nfe) {
                    continue;
                }
                if (p != null && id > 0) {
                    profiles.put(id, p.toString());
                }
            }
        }

        File root = host.filesRoot();
        for (String rel : stagedFiles) {
            File from = new File(stage, rel);
            File to = new File(root, rel);
            File parent = to.getParentFile();
            if (parent != null && !parent.isDirectory() && !parent.mkdirs()) {
                throw new IOException("cannot create " + parent);
            }
            if (to.exists() && !to.delete()) {
                throw new IOException("cannot replace " + to);
            }
            if (!from.renameTo(to)) {
                try (InputStream i = new FileInputStream(from); OutputStream o = new FileOutputStream(to)) {
                    copyLimited(i, o, Long.MAX_VALUE);
                }
            }
            result.files++;
            String[] parts = rel.split("/");
            if (parts.length >= 3 && "users".equals(parts[0])) {
                try {
                    Long id = Long.valueOf(parts[1]);
                    if (!result.touchedUsers.contains(id)) {
                        result.touchedUsers.add(id);
                    }
                } catch (NumberFormatException ignore) {
                }
            }
        }
        if (!profiles.isEmpty()) {
            host.writeProfiles(profiles);
            for (Long id : profiles.keySet()) {
                if (!result.touchedUsers.contains(id)) {
                    result.touchedUsers.add(id);
                }
            }
        }
        if (!config.isEmpty()) {
            host.writeConfig(config);
        }
        result.profiles = profiles.size();
        result.configApplied = config.size();
        Collections.sort(result.touchedUsers);
        return result;
    }

    /** The block is listed in the manifest and its version is not newer than this reader knows. */
    private static boolean known(Map<String, Integer> versions, String block, int supported) {
        Integer v = versions.get(block);
        return v != null && v >= 1 && v <= supported;
    }

    /** @return the value in the type of the default, or null when the key is unknown or the type does not match */
    static Object readConfigValue(Object def, JSONObject item) {
        if (def == null || item == null) {
            return null;
        }
        String tag = tagOf(def);
        if (tag == null || !tag.equals(item.optString("t"))) {
            return null;
        }
        Object v = item.opt("v");
        switch (tag) {
            case "b":
                return v instanceof Boolean ? v : null;
            case "i":
                return v instanceof Number && ((Number) v).longValue() == (int) ((Number) v).longValue() ? (Object) Integer.valueOf(((Number) v).intValue()) : null;
            case "l":
                return v instanceof Number ? (Object) Long.valueOf(((Number) v).longValue()) : null;
            default:
                return v instanceof String ? v : null;
        }
    }

    /** files/gifts/... or files/users/..., only plain names, so nothing can leave the folder (no "..", no absolute paths). */
    static boolean validFilePath(String rel) {
        String[] parts = rel.split("/", -1);
        if (parts.length < 3 || parts.length > 8 || !("gifts".equals(parts[0]) || "users".equals(parts[0]))) {
            return false;
        }
        for (String p : parts) {
            if (!SEGMENT.matcher(p).matches()) {
                return false;
            }
        }
        return true;
    }

    private static JSONObject parseObject(byte[] data) throws BackupException {
        try {
            return new JSONObject(new String(data, StandardCharsets.UTF_8));
        } catch (JSONException e) {
            throw new BackupException("broken");
        }
    }

    private static byte[] readLimited(InputStream in, long max) throws IOException {
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        copyLimited(in, out, max);
        return out.toByteArray();
    }

    private static long copyLimited(InputStream in, OutputStream out, long max) throws IOException {
        byte[] buf = new byte[32 * 1024];
        long total = 0;
        int n;
        while ((n = in.read(buf)) > 0) {
            total += n;
            if (total > max) {
                throw new IOException("too_big");
            }
            out.write(buf, 0, n);
        }
        return total;
    }

    private static void drain(InputStream in) throws IOException {
        copyLimited(in, new OutputStream() {
            @Override
            public void write(int b) {
            }

            @Override
            public void write(byte[] b, int off, int len) {
            }
        }, MAX_ENTRY_BYTES);
    }

    private static void deleteTree(File f) {
        if (!f.exists()) {
            return;
        }
        File[] kids = f.listFiles();
        if (kids != null) {
            for (File k : kids) {
                deleteTree(k);
            }
        }
        f.delete();
    }
}
