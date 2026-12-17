package com.sofnt.messenger.gifts;

import com.sofnt.messenger.gifts.wasm.GiftSkinFiles;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * The gifts on this device, in exactly the folder layout of the future server:
 *   gifts/&lt;id&gt;/gift.json, gifts/&lt;id&gt;/numbers.json, gifts/&lt;id&gt;/&lt;skin folder&gt;/info.json + card.png|card.gif, gifts/&lt;id&gt;/patterns/*.png
 *   users/&lt;user id&gt;/gifts.json (the collection of one user)
 * When the server comes, only this class is replaced by one that talks to the server.
 * Pure Java (no Android classes), so it is covered by the tests in sofnt/tests.
 */
public final class LocalGiftRepository {
    private static final Object LOCK = new Object();
    private static final Pattern SKIN_FILE_KEY = Pattern.compile("[a-z0-9]+(-[a-z0-9]+)*/card\\.(png|gif|webp|tgs|riv)");
    private static final Pattern PATTERN_FILE_KEY = Pattern.compile("patterns/[a-z0-9][a-z0-9._-]{0,63}\\.png");

    private final File root;

    public LocalGiftRepository(File root) {
        this.root = root;
    }

    private File giftsDir() {
        return new File(root, "gifts");
    }

    private File giftDir(String id) {
        if (!GiftText.isValidId(id)) {
            throw new IllegalArgumentException("bad gift id");
        }
        return new File(giftsDir(), id);
    }

    private File statusFile(long userId) {
        return new File(new File(new File(root, "users"), String.valueOf(userId)), "gift_status.json");
    }

    private File reportsFile(long userId) {
        return new File(new File(new File(root, "users"), String.valueOf(userId)), "reports.json");
    }

    private File collectionFile(long userId) {
        return new File(new File(new File(root, "users"), String.valueOf(userId)), "gifts.json");
    }

    // ------------------------------------------------------------------ gifts

    /** Ids of all gifts that have a gift.json, sorted. */
    public List<String> listGiftIds() {
        synchronized (LOCK) {
            List<String> out = new ArrayList<>();
            File[] dirs = giftsDir().listFiles();
            if (dirs != null) {
                for (File d : dirs) {
                    if (d.isDirectory() && GiftText.isValidId(d.getName()) && new File(d, "gift.json").isFile()) {
                        out.add(d.getName());
                    }
                }
            }
            java.util.Collections.sort(out);
            return out;
        }
    }

    public boolean exists(String id) {
        synchronized (LOCK) {
            return GiftText.isValidId(id) && new File(giftDir(id), "gift.json").isFile();
        }
    }

    /** @return the gift, or null when it is missing or its gift.json is broken */
    public Gift readGift(String id) {
        synchronized (LOCK) {
            if (!GiftText.isValidId(id)) {
                return null;
            }
            try {
                Gift g = GiftJson.parseGift(readText(new File(giftDir(id), "gift.json")));
                return id.equals(g.id) ? g : null;
            } catch (IOException | GiftFormatException e) {
                return null;
            }
        }
    }

    /** info.json of every skin that has a readable one, by skin id. */
    public Map<String, SkinInfo> readSkinInfos(Gift g) {
        synchronized (LOCK) {
            Map<String, SkinInfo> out = new HashMap<>();
            for (Gift.SkinEntry s : g.skins) {
                if (!GiftText.isValidId(s.directory)) {
                    continue;
                }
                try {
                    out.put(s.id, GiftJson.parseSkinInfo(readText(new File(new File(giftDir(g.id), s.directory), "info.json"))));
                } catch (IOException | GiftFormatException ignore) {
                }
            }
            return out;
        }
    }

    /** @return numbers.json of the gift, or null when it is missing or broken */
    public NumberTable readNumbers(String id) {
        synchronized (LOCK) {
            try {
                return GiftJson.parseNumbers(readText(new File(giftDir(id), "numbers.json")));
            } catch (IOException | GiftFormatException e) {
                return null;
            }
        }
    }

    /** The card image or animation of a skin (the file may not exist if the data is damaged). */
    public File skinCardFile(String giftId, Gift.SkinEntry skin, SkinInfo info) {
        if (!GiftText.isValidId(skin.directory) || !info.cardFile.matches("card\\.(png|gif|webp|tgs|riv)")) {
            return null;
        }
        return new File(new File(giftDir(giftId), skin.directory), info.cardFile);
    }

    /** The file of a pattern, or null for "no pattern". */
    public File patternFile(String giftId, Gift.PatternEntry p) {
        if (p.file == null || !PATTERN_FILE_KEY.matcher(p.file).matches()) {
            return null;
        }
        return new File(giftDir(giftId), p.file);
    }

    /**
     * Saves a whole gift. Everything is written into a temporary folder first and then moved into place,
     * so a crash never leaves half a gift. An existing gift with the same id is replaced.
     * @param files relative path in the gift folder to bytes: "&lt;skin folder&gt;/card.png|gif" and "patterns/&lt;name&gt;.png"
     */
    public void writeGift(Gift g, Map<String, SkinInfo> infos, NumberTable numbers, Map<String, byte[]> files) throws IOException {
        synchronized (LOCK) {
            File dest = giftDir(g.id);
            File parent = giftsDir();
            File tmp = new File(parent, ".tmp-" + g.id + "-" + System.nanoTime());
            try {
                if (!tmp.mkdirs()) {
                    throw new IOException("cannot create " + tmp);
                }
                writeText(new File(tmp, "gift.json"), GiftJson.toJson(g));
                writeText(new File(tmp, "numbers.json"), GiftJson.toJson(numbers));
                for (Gift.SkinEntry s : g.skins) {
                    SkinInfo info = infos.get(s.id);
                    if (info == null || !GiftText.isValidId(s.directory)) {
                        throw new IOException("skin " + s.id + " is not complete");
                    }
                    File dir = new File(tmp, s.directory);
                    if (!dir.mkdirs() && !dir.isDirectory()) {
                        throw new IOException("cannot create " + dir);
                    }
                    writeText(new File(dir, "info.json"), GiftJson.toJson(info));
                }
                for (Map.Entry<String, byte[]> f : files.entrySet()) {
                    String key = f.getKey();
                    if (key.contains("..") || !(SKIN_FILE_KEY.matcher(key).matches() || PATTERN_FILE_KEY.matcher(key).matches() || isSkinExtra(key))) {
                        throw new IOException("bad file name " + key);
                    }
                    File out = new File(tmp, key);
                    File dir = out.getParentFile();
                    if (!dir.mkdirs() && !dir.isDirectory()) {
                        throw new IOException("cannot create " + dir);
                    }
                    writeBytes(out, f.getValue());
                }
                File old = null;
                if (dest.exists()) {
                    old = new File(parent, ".old-" + g.id + "-" + System.nanoTime());
                    if (!dest.renameTo(old)) {
                        throw new IOException("cannot replace " + dest);
                    }
                }
                if (!tmp.renameTo(dest)) {
                    if (old != null) {
                        old.renameTo(dest); // put the old one back
                    }
                    throw new IOException("cannot move " + tmp + " to " + dest);
                }
                if (old != null) {
                    deleteRecursively(old);
                }
            } finally {
                if (tmp.exists()) {
                    deleteRecursively(tmp);
                }
            }
        }
    }

    private static boolean isSkinExtra(String key) {
        int slash = key.indexOf('/');
        return slash > 0 && GiftText.isValidId(key.substring(0, slash)) && !key.startsWith("patterns/")
                && GiftSkinFiles.NAME.matcher(key.substring(slash + 1)).matches()
                && !key.endsWith("/info.json");
    }

    /** One extra file of a programmable skin (scene, drawable, module), or null. */
    public byte[] readSkinExtra(String giftId, String directory, String name) {
        synchronized (LOCK) {
            if (!GiftText.isValidId(giftId) || !isSkinExtra(directory + "/" + name)) {
                return null;
            }
            File f = new File(new File(giftDir(giftId), directory), name);
            try {
                return f.isFile() && f.length() <= GiftSkinFiles.MAX_PNG_BYTES ? readBytes(f) : null;
            } catch (IOException e) {
                return null;
            }
        }
    }

    public void deleteGift(String id) {
        synchronized (LOCK) {
            deleteRecursively(giftDir(id));
        }
    }

    /**
     * The bytes of one file of a gift ("&lt;skin folder&gt;/card.png|gif" or "patterns/&lt;name&gt;.png").
     * @return null when the name is not a file name of a gift or the file is not there
     */
    public byte[] readFile(String giftId, String key) {
        synchronized (LOCK) {
            if (!GiftText.isValidId(giftId) || key == null || key.contains("..")
                    || !(SKIN_FILE_KEY.matcher(key).matches() || PATTERN_FILE_KEY.matcher(key).matches())) {
                return null;
            }
            File f = new File(giftDir(giftId), key);
            try {
                return f.isFile() ? readBytes(f) : null;
            } catch (IOException e) {
                return null;
            }
        }
    }

    // ------------------------------------------------------------------ collections

    /** The gift this user shows next to the name, or null. It is not checked against the collection here, see GiftStatus.resolve. */
    public GiftStatus.Ref readStatus(long userId) {
        synchronized (LOCK) {
            File f = statusFile(userId);
            if (!f.isFile()) {
                return null;
            }
            try {
                return GiftStatus.parse(readText(f));
            } catch (IOException | GiftFormatException e) {
                return null;
            }
        }
    }

    /** One gift only: this replaces the one that was set before. */
    public void writeStatus(long userId, GiftStatus.Ref ref) throws IOException {
        synchronized (LOCK) {
            writeText(statusFile(userId), GiftStatus.toJson(ref));
        }
    }

    public void clearStatus(long userId) {
        synchronized (LOCK) {
            statusFile(userId).delete();
        }
    }

    /** The reports a user has made (they wait here for the server). */
    public List<GiftReports.Report> readReports(long userId) {
        synchronized (LOCK) {
            File f = reportsFile(userId);
            if (!f.isFile()) {
                return new ArrayList<>();
            }
            try {
                return GiftReports.parse(readText(f));
            } catch (IOException | GiftFormatException e) {
                return new ArrayList<>();
            }
        }
    }

    public void writeReports(long userId, List<GiftReports.Report> list) throws IOException {
        synchronized (LOCK) {
            writeText(reportsFile(userId), GiftReports.toJson(list));
        }
    }

    /** Ids of all users that have a collection saved on this device. */
    public List<Long> listCollectionUsers() {
        synchronized (LOCK) {
            List<Long> out = new ArrayList<>();
            File[] dirs = new File(root, "users").listFiles();
            if (dirs != null) {
                for (File d : dirs) {
                    if (d.isDirectory() && new File(d, "gifts.json").isFile()) {
                        try {
                            out.add(Long.parseLong(d.getName()));
                        } catch (NumberFormatException ignore) {
                        }
                    }
                }
            }
            return out;
        }
    }

    public List<GiftInstance> readCollection(long userId) {
        synchronized (LOCK) {
            File f = collectionFile(userId);
            if (!f.isFile()) {
                return new ArrayList<>();
            }
            try {
                return GiftJson.parseInstances(readText(f));
            } catch (IOException | GiftFormatException e) {
                return new ArrayList<>();
            }
        }
    }

    public void writeCollection(long userId, List<GiftInstance> list) throws IOException {
        synchronized (LOCK) {
            writeText(collectionFile(userId), GiftJson.instancesToJson(list));
        }
    }

    // ------------------------------------------------------------------ files

    private static String readText(File f) throws IOException {
        return new String(readBytes(f), StandardCharsets.UTF_8);
    }

    private static byte[] readBytes(File f) throws IOException {
        try (InputStream in = new FileInputStream(f)) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[16 * 1024];
            int n;
            while ((n = in.read(buf)) > 0) {
                out.write(buf, 0, n);
            }
            return out.toByteArray();
        }
    }

    private static void writeText(File f, String text) throws IOException {
        writeBytes(f, text.getBytes(StandardCharsets.UTF_8));
    }

    /** Writes through a temporary file, so a crash never leaves a half written file. */
    private static void writeBytes(File f, byte[] data) throws IOException {
        File dir = f.getParentFile();
        if (dir != null && !dir.isDirectory() && !dir.mkdirs()) {
            throw new IOException("cannot create " + dir);
        }
        File tmp = new File(dir, "." + f.getName() + ".tmp");
        try (FileOutputStream out = new FileOutputStream(tmp)) {
            out.write(data);
            out.getFD().sync();
        }
        if (f.exists() && !f.delete()) {
            tmp.delete();
            throw new IOException("cannot replace " + f);
        }
        if (!tmp.renameTo(f)) {
            tmp.delete();
            throw new IOException("cannot write " + f);
        }
    }

    private static void deleteRecursively(File f) {
        File[] children = f.listFiles();
        if (children != null) {
            for (File c : children) {
                deleteRecursively(c);
            }
        }
        f.delete();
    }
}
