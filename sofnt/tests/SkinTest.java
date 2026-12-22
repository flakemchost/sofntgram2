import com.sofnt.messenger.gifts.*;
import com.sofnt.messenger.gifts.wasm.*;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;

/** Programmable skins: import, old gifts, editing, bad files. With the native library also the real sandbox (JNI). */
public class SkinTest {
    static final GiftImages.ImageProbe PROBE = d -> new int[]{100, 100};
    static Path example;
    static GiftSkinFiles.ModuleChecker checker;
    static int count;

    static void check(boolean ok, String what) {
        count++;
        if (!ok) throw new AssertionError(what);
    }

    static Map<String, byte[]> files() throws IOException {
        Map<String, byte[]> m = new LinkedHashMap<>();
        try (java.util.stream.Stream<Path> w = Files.walk(example)) {
            for (Path p : (Iterable<Path>) w.filter(Files::isRegularFile)::iterator) {
                m.put(example.relativize(p).toString().replace('\\', '/'), Files.readAllBytes(p));
            }
        }
        return m;
    }

    static LocalGiftRepository repo() throws IOException {
        return new LocalGiftRepository(Files.createTempDirectory("skins").toFile());
    }

    static GiftZipImport.Result load(LocalGiftRepository r, Map<String, byte[]> m) throws IOException {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        try (ZipOutputStream z = new ZipOutputStream(b)) {
            for (Map.Entry<String, byte[]> f : m.entrySet()) {
                z.putNextEntry(new ZipEntry(f.getKey()));
                z.write(f.getValue());
            }
        }
        return GiftZipImport.importZip(new ByteArrayInputStream(b.toByteArray()), r, PROBE, checker, false, 5);
    }

    static final String D = "absolute-solver/";

    static void rejected(String file, String content, String why) throws IOException {
        Map<String, byte[]> m = files();
        if (content == null) m.remove(file);
        else m.put(file, content.getBytes("UTF-8"));
        GiftZipImport.Result r = load(repo(), m);
        check(!r.ok() && r.errors.toString().contains(why), file + " " + why + " " + r.errors);
    }

    static byte[] png(int side) {
        java.nio.ByteBuffer b = java.nio.ByteBuffer.allocate(64);
        b.put(new byte[]{(byte) 0x89, 'P', 'N', 'G', 13, 10, 26, 10}).putInt(13).put(new byte[]{'I', 'H', 'D', 'R'}).putInt(side).putInt(side);
        return b.array();
    }

    /** n elements of 1 x 1 units; "same" = all show one file. */
    static Map<String, byte[]> many(int n, int side, boolean same) throws IOException {
        Map<String, byte[]> m = files();
        StringBuilder scene = new StringBuilder("{\"elements\":[");
        for (int i = 0; i < n; i++) {
            String file = "drawables/p" + (same ? 0 : i) + ".png";
            if (i > 0) scene.append(',');
            scene.append("{\"id\":\"e").append(i).append("\",\"drawable\":\"").append(file).append("\",\"w\":1,\"h\":1}");
            m.put(D + file, png(side));
        }
        m.put(D + "animation.json", scene.append("]}").toString().getBytes("UTF-8"));
        return m;
    }

    static void drawableBudget() throws Exception {
        check(load(repo(), many(64, 512, true)).ok(), "one file shown 64 times is decoded once");
        check(load(repo(), many(15, 512, false)).ok(), "15 full pictures fit");
        GiftZipImport.Result r = load(repo(), many(64, 512, false));
        check(!r.ok() && r.errors.toString().contains("drawables_too_big"), "64 tiny elements with big pictures " + r.errors);
        GiftScene scene = GiftScene.parse(new String(many(64, 512, false).get(D + "animation.json"), "UTF-8"));
        DrawablePlan.Plan plan = DrawablePlan.of(scene, name -> png(512));
        check(plan.overBudget && plan.pixels <= DrawablePlan.MAX_PIXELS && plan.sizes.size() == 15, "renderer stays in budget");
        check(DrawablePlan.pngSize(png(513)) == null, "too wide");
        byte[] bad = png(16);
        bad[12] = 'X';
        check(DrawablePlan.pngSize(bad) == null, "first chunk must be IHDR");
    }

    static String nest(String open, int n) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < n; i++) b.append(open);
        return b.toString();
    }

    static void deepJson() throws Exception {
        int n = 100_000;
        String deep = "{\"a\":" + nest("[", n);
        check(JsonGuard.tooDeep(deep, 32), "plain");
        check(JsonGuard.tooDeep("[x', " + nest("[", n), 32), "a quote inside a word opens no string");
        check(JsonGuard.tooDeep("[a ', " + nest("[", n), 32), "a quote after a word with a space");
        check(JsonGuard.tooDeep(nest("[/*]]]]*/", n), 32), "closers in a comment");
        check(JsonGuard.tooDeep(nest("[//]]]]\n", n), 32), "closers in a line comment");
        check(JsonGuard.tooDeep(nest("[#]]]]\n", n), 32), "closers after #");
        check(JsonGuard.tooDeep(nest("[\"]]]]\",", n), 32), "closers in a string");
        check(JsonGuard.tooDeep("{a=>" + nest("[", n), 32), "=> separator");
        check(!JsonGuard.tooDeep("{\"a\":\"" + nest("[", n) + "\\\"\"}", 32), "brackets in a string do not count");
        check(!JsonGuard.tooDeep(nest("[", 32), 32) && JsonGuard.tooDeep(nest("[", 33), 32), "boundary");
        check(!JsonGuard.tooDeep(new String(files().get("gift.json"), "UTF-8"), 32), "real gift.json");

        for (String file : new String[]{"gift.json", "manifest.json", D + "info.json", D + "animation.json"}) {
            Map<String, byte[]> m = files();
            m.put(file, deep.getBytes("UTF-8"));
            check(!load(repo(), m).ok(), "deep " + file); // returns, no StackOverflowError
        }
        Map<String, byte[]> m = files();
        m.put("numbers.json", deep.getBytes("UTF-8"));
        check(load(repo(), m).ok(), "a deep numbers.json is ignored like any broken one");
        for (String parser : new String[]{"gift", "info", "numbers", "instances"}) {
            try {
                if (parser.equals("gift")) GiftJson.parseGift(deep);
                else if (parser.equals("info")) GiftJson.parseSkinInfo(deep);
                else if (parser.equals("numbers")) GiftJson.parseNumbers(deep);
                else GiftJson.parseInstances(deep);
                check(false, parser);
            } catch (GiftFormatException e) {
                check(e.getMessage().contains("deep"), parser);
            }
        }
        ByteArrayOutputStream tgs = new ByteArrayOutputStream();
        try (java.util.zip.GZIPOutputStream z = new java.util.zip.GZIPOutputStream(tgs)) {
            z.write(("{\"layers\":" + nest("[", n)).getBytes("UTF-8"));
        }
        check(GiftMedia.check(tgs.toByteArray()) != null, "deep tgs is refused");

        Map<String, byte[]> big = files();
        big.put("manifest.json", ("{\"a\":\"" + nest("x", 70_000) + "\"}").getBytes("UTF-8"));
        check(!load(repo(), big).ok(), "big manifest");
    }

    static GiftZipImport.Result raw(byte[] zip) throws IOException {
        return GiftZipImport.importZip(new ByteArrayInputStream(zip), repo(), PROBE, checker, false, 5);
    }

    /** A zip of the example plus more entries. */
    static byte[] zipWith(String[] extraNames, int[] extraSizes) throws IOException {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        try (ZipOutputStream z = new ZipOutputStream(b)) {
            for (Map.Entry<String, byte[]> f : files().entrySet()) {
                z.putNextEntry(new ZipEntry(f.getKey()));
                z.write(f.getValue());
            }
            byte[] zeros = new byte[64 * 1024];
            for (int i = 0; i < extraNames.length; i++) {
                z.putNextEntry(new ZipEntry(extraNames[i]));
                for (int left = extraSizes[i]; left > 0; left -= zeros.length) z.write(zeros, 0, Math.min(left, zeros.length));
            }
        }
        return b.toByteArray();
    }

    static void zipLimits() throws Exception {
        int mb = 1024 * 1024;
        String[][] skipped = {{"__MACOSX/a"}, {".DS_Store"}, {"folder/"}};
        for (String[] name : skipped) {
            GiftZipImport.Result r = raw(zipWith(name, new int[]{11 * mb}));
            check(!r.ok() && r.errors.contains("zip_bomb"), "bomb in " + name[0] + " " + r.errors);
            r = raw(zipWith(name, new int[]{13 * mb}));
            check(!r.ok(), "over the entry limit in " + name[0]);
        }
        GiftZipImport.Result r = raw(zipWith(new String[]{"__MACOSX/a"}, new int[]{4096}));
        check(r.ok(), "an ordinary Mac zip still imports " + r.errors);

        r = raw(zipWith(new String[]{"./gift.json"}, new int[]{10}));
        check(!r.ok() && r.errors.contains("zip_duplicate"), "same file, other spelling " + r.errors);
        r = raw(zipWith(new String[]{D.replace('/', '\\') + "card.png"}, new int[]{10}));
        check(!r.ok() && r.errors.contains("zip_duplicate"), "same file, backslash " + r.errors);
        byte[] twice = zipWith(new String[]{"aaaa.txt", "bbbb.txt"}, new int[]{1, 1});
        String s = new String(twice, "ISO-8859-1").replace("bbbb.txt", "aaaa.txt");
        r = raw(s.getBytes("ISO-8859-1"));
        check(!r.ok() && r.errors.contains("zip_duplicate"), "the same name twice " + r.errors);

        String[] many = new String[1300];
        for (int i = 0; i < many.length; i++) many[i] = "d" + i + "/";
        r = raw(zipWith(many, new int[many.length]));
        check(!r.ok() && r.errors.contains("zip_too_many_files"), "1300 folders " + r.errors);
        String[] copies = new String[500];
        for (int i = 0; i < copies.length; i++) copies[i] = "__MACOSX/f" + i;
        r = raw(zipWith(copies, new int[copies.length]));
        check(r.ok(), "500 Mac copies do not count as gift files " + r.errors);
    }

    static final String Q = "'";

    static boolean guard(String s) {
        return JsonGuard.tooDeep(s, 32);
    }

    static void jsonDirected() throws Exception {
        String open = nest("[", 100_000);
        // the bypass found in the audit: characters that are not white space for Android, but were skipped by the guard
        for (char c : new char[]{0, 1, 8, 11, 14, 31}) {
            check(guard("[" + c + Q + ", " + open), "control char " + (int) c + " before a quote");
            check(guard("[" + c + "a" + ", " + open), "control char " + (int) c + " in a literal");
        }
        check(guard("[\uFEFF" + Q + ", " + open), "a BOM that is not at the start is an ordinary character");
        check(guard("[ \f" + Q + ", " + open), "form feed");
        check(!guard("\uFEFF{\"a\":[1]}"), "a BOM at the start is dropped");
        check(guard("\uFEFF" + open), "deep after a BOM");
        check(!guard("{\"a\":\"\u0001\"}"), "a control character inside a string is fine");
        check(!guard("{\"a\":1}\n// \u0001 comment\n"), "after the first value nothing is read");
        check(!guard("{} " + open), "the tokener does not read what follows the first value");
        check(guard("[/* a */" + open), "closed comment then deep");
        check(!guard("[/* never closed " + open), "unterminated comment: the parser fails");
        check(guard("[\"a\\\"b\"," + open), "escaped quote does not end the string");
        check(!guard("[\"a\\\\\"," + nest("[", 20) + "]"), "an escaped backslash does end the string correctly");
        check(guard("{a=>" + open), "=> then deep");
        check(guard("{a=" + open), "= then deep");
        check(guard("[1;" + open), "; as separator");
        check(guard("[" + Q + "]]]]]" + Q + "," + open), "single quoted string with brackets");
        check(!guard("]]]]]" + open), "a stray closer first: the parser fails");
        check(!guard(null) && !guard("") && !guard("   "), "empty input");
    }

    /** Whatever the model of the Android tokener reaches, the guard must have refused; and what it parses fine, the guard accepts. */
    static void jsonDifferential() {
        String[] tokens = {"[", "[", "[", "{\"a\":", "{a:", "{a=>", ",", ",", ":", ";", "=", ">", "]", "}", "\"", "'", "\"x\"", "'y'",
                "a", "0", "0x1", "1.5", "true", "null", " ", "\n", "\r", "\t", "/*", "*/", "//", "#", "/", "\\", "\\\"", "\\u00", "\\u0041",
                "\u0001", "\u0000", "\u000b", "\f", "\uFEFF", "\u00a0", "\u2028", "\"[[[[\"", "'[[[['", "/*[[[[*/", "#[[[[\n"};
        java.util.Random random = new java.util.Random(20261218L);
        int deepCases = 0, okCases = 0, exact = 0;
        for (int iteration = 0; iteration < 1_500_000; iteration++) {
            StringBuilder b = new StringBuilder();
            int length = 1 + random.nextInt(iteration % 3 == 0 ? 160 : 60);
            // a run of openers makes 33 levels reachable
            if (iteration % 4 == 1) {
                gen(random, b, 1 + random.nextInt(40));
                if (random.nextInt(3) == 0) b.append(tokens[random.nextInt(tokens.length)]); // something after, or a flaw
            } else {
                if (iteration % 2 == 0) b.append(nest("[", 28 + random.nextInt(10)));
                for (int i = 0; i < length; i++) b.append(tokens[random.nextInt(tokens.length)]);
            }
            String s = b.toString();
            AospTokenizerModel.Result r = AospTokenizerModel.run(s, 32);
            boolean refused = guard(s);
            if (r.deep) {
                deepCases++;
                check(refused, "the parser would go deeper than 32 but the guard let it through: " + escape(s));
            }
            boolean plain = true;
            for (int i = 0; i < s.length(); i++) {
                if (s.charAt(i) < ' ' && s.charAt(i) != '\t' && s.charAt(i) != '\n' && s.charAt(i) != '\r') plain = false;
            }
            if (r.success && !r.deep && plain) {
                okCases++;
                check(!refused, "a JSON the parser reads fine at depth " + r.maxDepth + " was refused: " + escape(s));
                if (r.maxDepth > 0) {
                    exact++;
                    check(!JsonGuard.tooDeep(s, r.maxDepth) && JsonGuard.tooDeep(s, r.maxDepth - 1), "depth " + r.maxDepth + ": " + escape(s));
                }
            }
        }
        check(deepCases > 20_000 && okCases > 5_000 && exact > 1_000, "the fuzzer must reach both kinds: deep " + deepCases + ", ok " + okCases + ", exact " + exact);
        System.out.println("json differential: deep " + deepCases + ", parsed " + okCases + ", exact depth " + exact);
    }

    /** A document the Android tokener reads, with the oddities it allows: comments, single quotes, "=>", ";", odd white space. */
    static void gen(java.util.Random r, StringBuilder b, int depth) {
        String[] gap = {"", " ", "\n", "\t", "/* c [[ */", "// [[\n", "# {{\n", " \r\n"};
        String[] quote = {"\"", "'"};
        int kind = depth <= 0 ? 2 + r.nextInt(2) : r.nextInt(4);
        b.append(gap[r.nextInt(gap.length)]);
        if (kind == 0) {
            b.append('[');
            int n = r.nextInt(3);
            for (int i = 0; i < n; i++) {
                if (i > 0) b.append(r.nextInt(5) == 0 ? ";" : ",");
                gen(r, b, depth - 1 - r.nextInt(2));
            }
            b.append(gap[r.nextInt(gap.length)]).append(']');
        } else if (kind == 1) {
            b.append('{');
            int n = r.nextInt(3);
            for (int i = 0; i < n; i++) {
                if (i > 0) b.append(r.nextInt(5) == 0 ? ";" : ",");
                String q = quote[r.nextInt(2)];
                b.append(gap[r.nextInt(gap.length)]).append(r.nextInt(4) == 0 ? "name" : q + "k]}[\\" + q.charAt(0) + "{" + q);
                b.append(gap[r.nextInt(gap.length)]).append(new String[]{":", "=", "=>"}[r.nextInt(3)]);
                gen(r, b, depth - 1 - r.nextInt(2));
            }
            b.append(gap[r.nextInt(gap.length)]).append('}');
        } else if (kind == 2) {
            String q = quote[r.nextInt(2)];
            b.append(q).append("x[{\\").append(q.charAt(0)).append("]}").append(q);
        } else {
            b.append(new String[]{"1", "-2.5", "0x1F", "true", "null", "word", "a'b"}[r.nextInt(7)]);
        }
    }

    static String escape(String s) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < Math.min(s.length(), 200); i++) {
            char c = s.charAt(i);
            if (c < ' ' || c > '~') b.append(String.format("\\u%04x", (int) c)); else b.append(c);
        }
        return b.toString();
    }

    static byte[] random(int size, long seed) {
        byte[] b = new byte[size];
        new java.util.Random(seed).nextBytes(b);
        return b;
    }

    /** The example plus extra entries with the given bytes. */
    static byte[] zipOf(Map<String, byte[]> extra, boolean withExample) throws IOException {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        try (ZipOutputStream z = new ZipOutputStream(b)) {
            Map<String, byte[]> all = new LinkedHashMap<>();
            if (withExample) all.putAll(files());
            all.putAll(extra);
            for (Map.Entry<String, byte[]> f : all.entrySet()) {
                z.putNextEntry(new ZipEntry(f.getKey()));
                z.write(f.getValue());
            }
        }
        return b.toByteArray();
    }

    static Map<String, byte[]> one(String name, byte[] data) {
        Map<String, byte[]> m = new LinkedHashMap<>();
        m.put(name, data);
        return m;
    }

    static void zipPaths() throws Exception {
        check("a/b".equals(ZipPath.canonical("./a/./b")) && "a/b/".equals(ZipPath.canonical("a\\b\\")), "canonical form");
        check("gift.json".equals(ZipPath.canonical("././gift.json")), "dot segments are dropped");
        String[] unsafe = {"a/../gift.json", "../x", "a/..", "..", "/abs", "\\\\server\\share", "C:/x", "C:\\x", "gift.json:stream", "a//b", "a\u0000b",
                "a\u0001b", "a\u007fb", "./", ".", "x".repeat(256), "\u00e9".repeat(130), "a/b/c/d/e/f/g/h/i.txt"};
        for (String name : unsafe) {
            check(ZipPath.canonical(name) == null, "refused by canonical(): " + escape(name));
        }
        check(ZipPath.canonical("a/b/c/d/e/f/g/h.txt") != null && ZipPath.canonical("x".repeat(255)) != null, "the limits themselves are allowed");
        for (String name : unsafe) {
            if (name.equals("./") || name.equals(".") || name.length() > 255) continue; // not storable in a zip entry by every writer
            GiftZipImport.Result r = raw(zipOf(one(name, new byte[]{1}), true));
            check(!r.ok() && r.errors.contains("zip_unsafe_path"), "import refuses " + escape(name) + " " + r.errors);
        }
        GiftZipImport.Result r = raw(zipOf(one("x".repeat(300), new byte[]{1}), true));
        check(!r.ok() && r.errors.contains("zip_unsafe_path"), "a 300 byte name " + r.errors);

        // old zips: "./" in front of every name, or backslashes, still import
        Map<String, byte[]> dotted = new LinkedHashMap<>(), windows = new LinkedHashMap<>();
        for (Map.Entry<String, byte[]> f : files().entrySet()) {
            dotted.put("./" + f.getKey(), f.getValue());
            windows.put(f.getKey().replace('/', '\\'), f.getValue());
        }
        check(load(repo(), dotted).ok(), "names with ./ still import");
        check(load(repo(), windows).ok(), "names with backslashes still import");

        // one file, however it is written
        String[][] same = {{"a/././b", "a/b"}, {"x/\u00e9.txt", "x/e\u0301.txt"}, {"X.TXT", "x.txt"}, {"d/f", "d\\f"}, {"./k", "k"}};
        for (String[] pair : same) {
            Map<String, byte[]> m = new LinkedHashMap<>();
            m.put(pair[0], new byte[]{1});
            m.put(pair[1], new byte[]{2});
            r = raw(zipOf(m, true));
            check(!r.ok() && r.errors.contains("zip_duplicate"), "duplicate: " + escape(pair[0]) + " and " + escape(pair[1]) + " " + r.errors);
        }
    }

    static void zipBudgets() throws Exception {
        int mb = 1024 * 1024;
        // folders and __MACOSX have 4 MB of their own, whatever they contain
        GiftZipImport.Result r = raw(zipOf(one("__MACOSX/r", random(5 * mb, 1)), true));
        check(!r.ok() && r.errors.contains("zip_too_big"), "5 MB of random data in __MACOSX " + r.errors);
        r = raw(zipOf(one("__MACOSX/r", random(3 * mb, 2)), true));
        check(r.ok(), "3 MB in __MACOSX is still fine " + r.errors);
        r = raw(zipOf(one("folder/", random(5 * mb, 3)), true));
        check(!r.ok() && r.errors.contains("zip_too_big"), "5 MB in a folder entry " + r.errors);

        // the ratio is judged per entry: random data in the archive cannot dilute a bomb
        Map<String, byte[]> m = new LinkedHashMap<>();
        m.put("pad.bin", random(3 * mb, 4));
        m.put("zeros.bin", new byte[10 * mb]);
        r = raw(zipOf(m, true));
        check(!r.ok() && r.errors.contains("zip_bomb"), "a bomb diluted with random data " + r.errors);

        // text that compresses well, but not like a bomb, passes
        StringBuilder text = new StringBuilder();
        java.util.Random random = new java.util.Random(7);
        while (text.length() < 5 * mb) text.append(random.nextInt(1000)).append(',');
        r = raw(zipOf(one("big-numbers.json", text.toString().getBytes("UTF-8")), true));
        check(r.ok(), "5 MB of numbers (ratio about 2) imports " + r.errors);
    }

    static void zipChecksums() throws Exception {
        // a damaged archive is refused, STORED and DEFLATED
        byte[] payload = random(2000, 11);
        for (boolean stored : new boolean[]{true, false}) {
            ByteArrayOutputStream b = new ByteArrayOutputStream();
            try (ZipOutputStream z = new ZipOutputStream(b)) {
                for (Map.Entry<String, byte[]> f : files().entrySet()) {
                    z.putNextEntry(new ZipEntry(f.getKey()));
                    z.write(f.getValue());
                }
                ZipEntry e = new ZipEntry("payload.bin");
                if (stored) {
                    java.util.zip.CRC32 crc = new java.util.zip.CRC32();
                    crc.update(payload);
                    e.setMethod(ZipEntry.STORED);
                    e.setSize(payload.length);
                    e.setCompressedSize(payload.length);
                    e.setCrc(crc.getValue());
                }
                z.putNextEntry(e);
                z.write(payload);
            }
            byte[] zip = b.toByteArray();
            check(raw(zip).ok(), (stored ? "stored" : "deflated") + " entry, undamaged");
            int at = -1;
            for (int i = 0; i + 64 < zip.length && at < 0; i++) {
                if (java.util.Arrays.equals(java.util.Arrays.copyOfRange(zip, i, i + 64), java.util.Arrays.copyOf(payload, 64))) at = i;
            }
            check(at > 0, "payload found in the archive");
            zip[at + 1000] ^= 0x55;
            GiftZipImport.Result r = raw(zip);
            check(!r.ok() && r.errors.contains("zip_unreadable"), (stored ? "stored" : "deflated") + " entry with a damaged byte " + r.errors);
        }
    }

    /** Runs in its own JVM with a small heap (see run_skins.sh): the archive is more than that heap, but within every limit. */
    static void outOfMemory() throws Exception {
        Path file = Files.createTempFile("big", ".zip");
        try (ZipOutputStream z = new ZipOutputStream(new BufferedOutputStream(Files.newOutputStream(file)))) {
            byte[] chunk = new byte[64 * 1024];
            java.util.Random random = new java.util.Random(3);
            for (int i = 0; i < 4; i++) { // 4 x 11 MB = 44 MB: under the entry limit (12 MB) and the total (64 MB)
                z.putNextEntry(new ZipEntry("extra" + i + ".bin"));
                for (int left = 11 * 1024 * 1024; left > 0; left -= chunk.length) {
                    random.nextBytes(chunk);
                    z.write(chunk, 0, Math.min(chunk.length, left));
                }
            }
        }
        check(Runtime.getRuntime().maxMemory() < 40L * 1024 * 1024, "this must run with a small heap");
        GiftZipImport.Result r;
        try (InputStream in = Files.newInputStream(file)) {
            r = GiftZipImport.importZip(in, repo(), PROBE, null, false, 5);
        }
        check(!r.ok() && r.errors.contains("zip_too_big"), "out of memory is an error of the import, not a crash " + r.errors);
        check(load(repo(), files()).ok(), "the next import works");
        Files.delete(file);
        System.out.println("out of memory: refused, still alive");
    }

    public static void main(String[] args) throws Exception {
        example = Paths.get(args[0]);
        if (args.length > 1 && args[1].equals("oom")) {
            outOfMemory();
            System.out.println("skin tests (small heap): " + count + " checks passed");
            return;
        }
        boolean jni = GiftWasmNative.available();
        if (jni) {
            checker = (src, kind) -> {
                byte[] r = GiftWasmNative.compile(src, kind);
                return r[0] == 0 ? null : new String(r, 1, r.length - 1);
            };
        }

        LocalGiftRepository repo = repo();
        GiftZipImport.Result r = load(repo, files());
        check(r.ok(), "example imports " + r.errors);
        check(repo.readSkinExtra(r.giftId, "absolute-solver", "interact.wat") != null, "module saved");
        check(repo.readSkinExtra(r.giftId, "absolute-solver", "../gift.json") == null, "no traversal");
        Gift g = repo.readGift(r.giftId);
        SkinInfo info = repo.readSkinInfos(g).get("absolute-solver");
        GiftScript script = GiftScript.parse(info.extras);
        check(script.hasRuntime() && script.apiSupported() && script.colorSlot("primary") == 1, "script survives storage");

        // editing keeps the programmable part
        GiftDraft d = GiftEditing.draftFrom(repo, g);
        d.name = "Solver Two";
        GiftBuilder.Built built = GiftBuilder.rebuild(g, repo.readNumbers(g.id), d, PROBE, 1797500000L, 9);
        check(built.ok(), "rebuild " + built.errors);
        repo.writeGift(built.gift, built.infos, built.numbers, built.files);
        check(repo.readSkinExtra(g.id, "absolute-solver", "drawables/eye.svg") != null, "drawables kept");
        check(repo.readSkinInfos(built.gift).get("absolute-solver").extras != null, "extras kept");

        // an old skin: the same gift without the new fields and files
        Map<String, byte[]> old = files();
        old.keySet().removeIf(k -> k.startsWith(D) && !k.endsWith("info.json") && !k.endsWith("card.png"));
        old.remove("manifest.json");
        old.put(D + "info.json", ("{\"id\":\"absolute-solver\",\"name\":\"Absolute Solver\",\"default\":true,"
                + "\"card\":{\"file\":\"card.png\",\"type\":\"image\"}}").getBytes("UTF-8"));
        LocalGiftRepository repo2 = repo();
        GiftZipImport.Result o = load(repo2, old);
        check(o.ok(), "old gift imports " + o.errors);
        check(repo2.readSkinInfos(repo2.readGift(o.giftId)).get("absolute-solver").extras == null, "old stays old");

        rejected(D + "animation.json", null, "scene_missing");
        rejected(D + "animation.json", "{\"elements\":[]}", "scene_broken");
        rejected(D + "drawables/eye.svg", "<svg><image href=\"/data/x\"/></svg>", "drawable_invalid");
        rejected(D + "drawables/eye.svg", "<!DOCTYPE svg [<!ENTITY a \"a\">]><svg/>", "drawable_invalid");
        rejected(D + "drawables/eye.svg", "<svg><use xlink:href = 'file.svg#a'/></svg>", "drawable_invalid");
        rejected("manifest.json", "nope", "manifest_broken");
        rejected("../evil", "x", "zip_unsafe_path");

        drawableBudget();
        jsonDirected();
        jsonDifferential();
        deepJson();
        zipLimits();
        zipPaths();
        zipBudgets();
        zipChecksums();

        // decoder: hostile numbers
        check(GiftCommands.decode(new int[]{1, 2}, 1, null) == null, "wrong length");
        check(GiftCommands.decode(new int[]{0, 9, 0, 0, 0, 0, 0, 0}, 1, null) == null, "unknown op");
        GiftCommands.Frame f = GiftCommands.decode(new int[]{5, 1, 0, 2, Float.floatToIntBits(1e9f), 0, 0, 0}, 1, null);
        check(f.elements[0].scale == 3 && f.nextMs == 33, "clamped");

        if (jni) {
            rejected(D + "interact.wat", "(module (func", "module_invalid");
            byte[] wasm = GiftWasmNative.compile(files().get(D + "interact.wat"), GiftSkinFiles.KIND_WAT);
            check(wasm[0] == 0, "compiles");
            long h = GiftWasmNative.create(Arrays.copyOfRange(wasm, 1, wasm.length));
            check(h > 0, "instantiates " + GiftWasmNative.lastError());
            int[] colors = {0xFFFF3030, 0xFFE7C52B, -1};
            GiftCommands.Frame a = GiftCommands.decode(GiftWasmNative.frame(h, 0, colors, new float[]{0.5f}, -1, 0, 0), 6, null);
            check(a.shapes.size() == 20 && a.shapes.get(0).argb == 0xFFE7C52B && a.nextMs == 80, "particles " + a.shapes.size());
            GiftCommands.Frame b = GiftCommands.decode(GiftWasmNative.frame(h, 80, colors, new float[]{1f}, 1, 5, 5), 6, a);
            check(b.shapes.size() >= 36, "tap and param " + b.shapes.size());
            long t0 = System.nanoTime();
            for (int i = 0; i < 1000; i++) check(GiftWasmNative.frame(h, i, colors, new float[]{1f}, -1, 0, 0) != null, "frame");
            System.out.println("frame: " + (System.nanoTime() - t0) / 1_000_000 / 1000.0 + " ms on this machine");
            GiftWasmNative.destroy(h);
        } else {
            System.out.println("native library not loaded: JNI checks skipped");
        }
        System.out.println("skin tests: " + count + " checks passed");
    }
}
