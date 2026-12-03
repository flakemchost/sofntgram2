import com.sofnt.messenger.backup.SofntBackup;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;

/** Tests of the .sofntbackup core (FR-58). Run with sofnt/tests/run_backup.sh */
public class BackupTest {
    static int failed = 0;

    static void check(boolean ok, String what) {
        if (!ok) {
            failed++;
            System.out.println("FAIL: " + what);
        }
    }

    static class FakeHost implements SofntBackup.Host {
        final File root;
        final Map<String, Object> defaults = new HashMap<>();
        Map<String, Object> config = new HashMap<>();
        Map<Long, String> profiles = new LinkedHashMap<>();

        FakeHost(File root) throws IOException {
            this.root = root;
            Files.createDirectories(root.toPath());
            defaults.put("ping_alpha", 70);
            defaults.put("streamer_mode", false);
            defaults.put("backup_big", 5L);
            defaults.put("custom_app_name", "");
        }

        public Map<String, Object> defaults() { return defaults; }
        public Map<String, Object> readConfig() { return new HashMap<>(config); }
        public void writeConfig(Map<String, Object> v) { config.putAll(v); }
        public Map<Long, String> readProfiles() { return profiles; }
        public void writeProfiles(Map<Long, String> j) { profiles.putAll(j); }
        public File filesRoot() { return root; }
    }

    static File tmp() throws IOException {
        return Files.createTempDirectory("sofntbackup").toFile();
    }

    static void write(File root, String rel, String text) throws IOException {
        File f = new File(root, rel);
        f.getParentFile().mkdirs();
        Files.write(f.toPath(), text.getBytes(StandardCharsets.UTF_8));
    }

    static String read(File root, String rel) throws IOException {
        return new String(Files.readAllBytes(new File(root, rel).toPath()), StandardCharsets.UTF_8);
    }

    static byte[] exportBytes(FakeHost h) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        SofntBackup.export(h, out, 1234L, "test");
        return out.toByteArray();
    }

    static byte[] zipOf(String[][] entries) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (ZipOutputStream z = new ZipOutputStream(out)) {
            for (String[] e : entries) {
                z.putNextEntry(new ZipEntry(e[0]));
                z.write(e[1].getBytes(StandardCharsets.UTF_8));
                z.closeEntry();
            }
        }
        return out.toByteArray();
    }

    static String failCode(FakeHost h, byte[] data) throws IOException {
        try {
            SofntBackup.importFrom(h, new ByteArrayInputStream(data));
            return "ok";
        } catch (SofntBackup.BackupException e) {
            return e.code;
        }
    }

    static final String MANIFEST = "{\"format\":\"sofntbackup\",\"formatVersion\":1,\"createdAt\":5,\"blocks\":{\"config\":1,\"profiles\":1,\"files\":1}}";

    static void roundTrip() throws Exception {
        FakeHost a = new FakeHost(tmp());
        a.config.put("ping_alpha", 40);
        a.config.put("streamer_mode", true);
        a.config.put("backup_big", 9000000000L);
        a.config.put("custom_app_name", "Заметки \"x\"");
        a.profiles.put(777L, "{\"schema\":1,\"phone\":\"+79990001122\",\"stars\":15,\"ton\":\"12.5\",\"fakeGifts\":[]}");
        write(a.root, "gifts/aurora/gift.json", "{\"id\":\"aurora\"}");
        write(a.root, "gifts/aurora/ice/card.png", "PNGDATA");
        write(a.root, "users/777/gifts.json", "[1,2]");
        write(a.root, "other/secret.txt", "nope");
        write(a.root, "gifts/bad name/x.json", "nope");

        byte[] data = exportBytes(a);
        FakeHost b = new FakeHost(tmp());
        SofntBackup.Result r = SofntBackup.importFrom(b, new ByteArrayInputStream(data));

        check(r.createdAt == 1234L, "createdAt");
        check(r.configApplied == 4 && r.configSkipped == 0, "config count " + r.configApplied);
        check(Integer.valueOf(40).equals(b.config.get("ping_alpha")), "int back");
        check(Boolean.TRUE.equals(b.config.get("streamer_mode")), "bool back");
        check(Long.valueOf(9000000000L).equals(b.config.get("backup_big")), "long back");
        check("Заметки \"x\"".equals(b.config.get("custom_app_name")), "string back");
        check(r.profiles == 1 && b.profiles.get(777L).contains("\"stars\":15") && b.profiles.get(777L).contains("12.5"), "profile with Stars and TON");
        check(r.files == 3, "files " + r.files);
        check(read(b.root, "gifts/aurora/ice/card.png").equals("PNGDATA"), "file content");
        check(read(b.root, "users/777/gifts.json").equals("[1,2]"), "users file");
        check(!new File(b.root, "other/secret.txt").exists(), "folders outside gifts/users are not exported");
        check(!new File(b.root, "gifts/bad name").exists(), "bad names are not exported");
        check(r.touchedUsers.contains(777L), "touched user");
        check(!new File(b.root, ".restore_tmp").exists(), "staging folder removed");
    }

    static void defaultsNotStored() throws Exception {
        FakeHost a = new FakeHost(tmp());
        byte[] data = exportBytes(a);
        FakeHost b = new FakeHost(tmp());
        SofntBackup.Result r = SofntBackup.importFrom(b, new ByteArrayInputStream(data));
        check(r.configApplied == 0 && b.config.isEmpty() && r.profiles == 0 && r.files == 0, "empty backup restores nothing");
    }

    static void unknownAndWrongType() throws Exception {
        String cfg = "{\"ping_alpha\":{\"t\":\"i\",\"v\":55},\"nope_key\":{\"t\":\"i\",\"v\":1},\"streamer_mode\":{\"t\":\"i\",\"v\":1},"
                + "\"custom_app_name\":{\"t\":\"s\",\"v\":5},\"backup_big\":{\"t\":\"l\",\"v\":\"x\"}}";
        byte[] data = zipOf(new String[][]{{"manifest.json", MANIFEST}, {"blocks/config.json", cfg}, {"end.json", "{}"}});
        FakeHost h = new FakeHost(tmp());
        SofntBackup.Result r = SofntBackup.importFrom(h, new ByteArrayInputStream(data));
        check(r.configApplied == 1 && r.configSkipped == 4, "skipped " + r.configSkipped);
        check(Integer.valueOf(55).equals(h.config.get("ping_alpha")) && h.config.size() == 1, "only the valid key applied");
    }

    static void pathTricks() throws Exception {
        byte[] data = zipOf(new String[][]{{"manifest.json", MANIFEST},
                {"files/gifts/../../evil.txt", "x"}, {"files//etc/passwd", "x"}, {"files/gifts/a/../b.txt", "x"},
                {"files/other/a/b.txt", "x"}, {"files/gifts/ok/gift.json", "{}"}, {"files/gifts/.hidden/x", "x"}, {"end.json", "{}"}});
        File root = tmp();
        FakeHost h = new FakeHost(root);
        SofntBackup.Result r = SofntBackup.importFrom(h, new ByteArrayInputStream(data));
        check(r.files == 1 && r.filesSkipped == 5, "files " + r.files + " skipped " + r.filesSkipped);
        check(new File(root, "gifts/ok/gift.json").isFile(), "valid file written");
        check(!new File(root.getParentFile(), "evil.txt").exists() && !new File(root, "../evil.txt").exists(), "nothing escaped");
    }

    static void badFiles() throws Exception {
        FakeHost h = new FakeHost(tmp());
        check("not_backup".equals(failCode(h, "just text".getBytes())), "random bytes");
        check("not_backup".equals(failCode(h, zipOf(new String[][]{{"a.txt", "x"}}))), "zip without manifest");
        check("not_backup".equals(failCode(h, zipOf(new String[][]{{"manifest.json", "{\"format\":\"other\",\"formatVersion\":1}"}, {"end.json", "{}"}}))), "other format");
        check("too_new".equals(failCode(h, zipOf(new String[][]{{"manifest.json", "{\"format\":\"sofntbackup\",\"formatVersion\":2}"}, {"end.json", "{}"}}))), "newer container");
        check("broken".equals(failCode(h, zipOf(new String[][]{{"manifest.json", MANIFEST}}))), "no end marker (cut short)");
        check("broken".equals(failCode(h, zipOf(new String[][]{{"manifest.json", MANIFEST}, {"blocks/config.json", "{oops"}, {"end.json", "{}"}}))), "broken json");

        FakeHost a = new FakeHost(tmp());
        a.config.put("ping_alpha", 40);
        write(a.root, "gifts/aurora/ice/card.png", new String(new char[20000]).replace('\0', 'Z'));
        byte[] good = exportBytes(a);
        byte[] cut = Arrays.copyOf(good, good.length / 2);
        check("broken".equals(failCode(h, cut)), "truncated file");
        // only the zip directory at the very end is missing, every entry incl. end.json is whole: still a complete backup
        check("ok".equals(failCode(new FakeHost(tmp()), Arrays.copyOf(good, good.length - 60))), "missing zip directory only");
        h = new FakeHost(tmp());
        check("broken".equals(failCode(h, cut)), "truncated file again on a clean host");
        check(h.config.isEmpty() && h.profiles.isEmpty() && !new File(h.root, "gifts").exists(), "a refused file changes nothing");
        check(!new File(h.root, ".restore_tmp").exists(), "staging folder removed after a failure");
    }

    static void futureBlocks() throws Exception {
        String m = "{\"format\":\"sofntbackup\",\"formatVersion\":1,\"blocks\":{\"config\":1,\"profiles\":3,\"files\":1,\"themes\":1}}";
        byte[] data = zipOf(new String[][]{{"manifest.json", m}, {"blocks/config.json", "{\"ping_alpha\":{\"t\":\"i\",\"v\":10}}"},
                {"blocks/profiles.json", "{\"5\":{\"phone\":\"1\"}}"}, {"blocks/themes.json", "{}"}, {"end.json", "{}"}});
        FakeHost h = new FakeHost(tmp());
        SofntBackup.Result r = SofntBackup.importFrom(h, new ByteArrayInputStream(data));
        check(r.configApplied == 1 && r.profiles == 0 && r.blocksSkipped == 2, "future blocks skipped, known read: blocks " + r.blocksSkipped);
    }

    static void overwritesFiles() throws Exception {
        FakeHost a = new FakeHost(tmp());
        write(a.root, "gifts/aurora/gift.json", "NEW");
        byte[] data = exportBytes(a);
        FakeHost b = new FakeHost(tmp());
        write(b.root, "gifts/aurora/gift.json", "OLD");
        write(b.root, "gifts/mine/gift.json", "KEEP");
        SofntBackup.importFrom(b, new ByteArrayInputStream(data));
        check(read(b.root, "gifts/aurora/gift.json").equals("NEW"), "same id overwritten");
        check(read(b.root, "gifts/mine/gift.json").equals("KEEP"), "other gifts stay");
    }

    public static void main(String[] args) throws Exception {
        roundTrip();
        defaultsNotStored();
        unknownAndWrongType();
        pathTricks();
        badFiles();
        futureBlocks();
        overwritesFiles();
        if (failed == 0) {
            System.out.println("BackupTest: all passed");
        } else {
            System.out.println("BackupTest: " + failed + " failed");
            System.exit(1);
        }
    }
}
