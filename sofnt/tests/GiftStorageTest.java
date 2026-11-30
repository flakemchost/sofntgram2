import com.sofnt.messenger.gifts.*;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.*;
import java.util.zip.*;

/** Tests of the local storage and of importing a gift from a zip. */
public class GiftStorageTest {
    static int passed = 0, failed = 0;

    static void check(boolean ok, String what) {
        if (ok) { passed++; } else { failed++; System.out.println("FAIL: " + what); }
    }

    public static final GiftImages.ImageProbe PROBE = data -> {
        try {
            BufferedImage im = ImageIO.read(new ByteArrayInputStream(data));
            return im == null ? null : new int[]{im.getWidth(), im.getHeight()};
        } catch (IOException e) {
            return null;
        }
    };

    public static byte[] image(String format, int w, int h) throws IOException {
        BufferedImage im = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        for (int x = 0; x < w; x++) for (int y = 0; y < h; y++) im.setRGB(x, y, 0xFF000000 | (x * 7 + y * 13));
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(im, format, out);
        return out.toByteArray();
    }

    static final String GIFT = GiftCoreTest.GIFT_JSON;
    static final String INFO_DEFAULT = "{\"id\":\"default\",\"name\":\"Default\",\"default\":true,\"card\":{\"file\":\"card.png\",\"type\":\"image\"}}";
    static final String INFO_GOLDEN = "{\"id\":\"golden\",\"name\":\"Golden\",\"default\":false,\"card\":{\"file\":\"card.gif\",\"type\":\"animation\"}}";
    static final String INFO_BROKEN = "{\"id\":\"broken\",\"name\":\"Broken\",\"default\":false,\"card\":{\"file\":\"card.png\",\"type\":\"image\"}}";

    /** Entries of a valid gift, relative to the gift folder. */
    static LinkedHashMap<String, byte[]> goodGift() throws IOException {
        LinkedHashMap<String, byte[]> f = new LinkedHashMap<>();
        f.put("gift.json", GIFT.getBytes(StandardCharsets.UTF_8));
        f.put("default/info.json", INFO_DEFAULT.getBytes(StandardCharsets.UTF_8));
        f.put("default/card.png", image("png", 64, 64));
        f.put("golden/info.json", INFO_GOLDEN.getBytes(StandardCharsets.UTF_8));
        f.put("golden/card.gif", image("gif", 64, 48));
        f.put("broken/info.json", INFO_BROKEN.getBytes(StandardCharsets.UTF_8));
        f.put("broken/card.png", image("png", 64, 64));
        f.put("patterns/stars.png", image("png", 128, 128));
        f.put("patterns/hearts.png", image("png", 32, 32));
        return f;
    }

    static InputStream zip(Map<String, byte[]> files, String prefix) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (ZipOutputStream z = new ZipOutputStream(out)) {
            for (Map.Entry<String, byte[]> e : files.entrySet()) {
                z.putNextEntry(new ZipEntry(prefix + e.getKey()));
                z.write(e.getValue());
                z.closeEntry();
            }
        }
        return new ByteArrayInputStream(out.toByteArray());
    }

    static LocalGiftRepository newRepo() throws IOException {
        return new LocalGiftRepository(Files.createTempDirectory("sofnt-test").toFile());
    }

    static GiftZipImport.Result run(LocalGiftRepository repo, Map<String, byte[]> files, String prefix, boolean replace) throws IOException {
        return GiftZipImport.importZip(zip(files, prefix), repo, PROBE, replace, 123);
    }

    public static void main(String[] args) throws Exception {
        // ---- a good gift
        LocalGiftRepository repo = newRepo();
        GiftZipImport.Result r = run(repo, goodGift(), "", false);
        check(r.ok() && "nazvanie-podarka".equals(r.giftId), "good zip imports: " + r.errors);
        check(repo.exists("nazvanie-podarka") && repo.listGiftIds().equals(Arrays.asList("nazvanie-podarka")), "listed");
        Gift g = repo.readGift("nazvanie-podarka");
        check(g != null && g.name.equals("My Gift") && g.skins.size() == 3, "readGift");
        Map<String, SkinInfo> infos = repo.readSkinInfos(g);
        check(infos.size() == 3 && infos.get("golden").cardFile.equals("card.gif") && infos.get("default").isDefault, "readSkinInfos");
        NumberTable nums = repo.readNumbers("nazvanie-podarka");
        check(nums != null && nums.size() == 27, "numbers.json was created (27)");
        File card = repo.skinCardFile(g.id, g.skins.get(1), infos.get("golden"));
        check(card != null && card.isFile() && card.getName().equals("card.gif"), "card file on disk");
        check(repo.patternFile(g.id, g.patterns.get(0)) == null && repo.patternFile(g.id, g.patterns.get(1)).isFile(), "pattern files");
        check(GiftValidator.validate(g, infos, false).isEmpty(), "saved gift validates");

        // ---- importing the same gift again
        GiftZipImport.Result again = run(repo, goodGift(), "", false);
        check(!again.ok() && again.errors.contains("gift_exists: nazvanie-podarka"), "second import refused");
        check(run(repo, goodGift(), "", true).ok(), "replace works");

        // ---- one top-level folder in the zip
        LocalGiftRepository repo2 = newRepo();
        check(run(repo2, goodGift(), "nazvanie-podarka/", false).ok(), "zip with a top folder imports");

        // ---- numbers.json inside the zip is used
        LocalGiftRepository repo3 = newRepo();
        LinkedHashMap<String, byte[]> withNumbers = goodGift();
        Gift tmp = GiftJson.parseGift(GIFT);
        NumberTable given = GiftNumbering.create(tmp, 999);
        withNumbers.put("numbers.json", GiftJson.toJson(given).getBytes(StandardCharsets.UTF_8));
        check(run(repo3, withNumbers, "", false).ok(), "import with numbers.json");
        NumberTable kept = repo3.readNumbers("nazvanie-podarka");
        boolean same = kept.size() == 27;
        for (int i = 1; i <= 27; i++) same &= kept.comboFor(i).equals(given.comboFor(i));
        check(same, "numbers from the zip are kept as they are");

        // ---- numbers.json that does not fit the gift: survivors keep their numbers
        LocalGiftRepository repo4 = newRepo();
        LinkedHashMap<String, byte[]> stale = goodGift();
        Gift smaller = GiftJson.parseGift(GIFT);
        smaller.colors.remove(1);
        NumberTable old = GiftNumbering.create(GiftJson.parseGift(GIFT), 5);
        stale.put("numbers.json", GiftJson.toJson(old).getBytes(StandardCharsets.UTF_8));
        LinkedHashMap<String, byte[]> twoColors = stale;
        String giftTwo = GiftJson.toJson(smaller);
        twoColors.put("gift.json", giftTwo.getBytes(StandardCharsets.UTF_8));
        check(run(repo4, twoColors, "", false).ok() && repo4.readNumbers("nazvanie-podarka").size() == 18, "stale numbers.json is brought up to date (18)");

        // ---- unsafe and broken zips
        LocalGiftRepository repo5 = newRepo();
        LinkedHashMap<String, byte[]> evil = goodGift();
        evil.put("../evil.txt", new byte[]{1});
        check(run(repo5, evil, "", false).errors.contains("zip_unsafe_path"), "path traversal in zip refused");
        check(repo5.listGiftIds().isEmpty(), "nothing saved after a refused zip");
        check(run(repo5, new LinkedHashMap<>(), "", false).errors.contains("zip_empty"), "empty zip");
        check(!GiftZipImport.importZip(new ByteArrayInputStream("not a zip".getBytes()), repo5, PROBE, false, 1).ok(), "not a zip");

        LinkedHashMap<String, byte[]> noGift = goodGift(); noGift.remove("gift.json");
        check(run(repo5, noGift, "", false).errors.contains("gift_json_missing"), "gift.json missing");
        LinkedHashMap<String, byte[]> brokenJson = goodGift(); brokenJson.put("gift.json", "{oops".getBytes());
        check(run(repo5, brokenJson, "", false).errors.get(0).startsWith("gift_json_broken"), "gift.json broken");
        LinkedHashMap<String, byte[]> noInfo = goodGift(); noInfo.remove("golden/info.json");
        check(run(repo5, noInfo, "", false).errors.contains("skin_info_missing: golden"), "info.json missing");
        LinkedHashMap<String, byte[]> noCard = goodGift(); noCard.remove("broken/card.png");
        check(run(repo5, noCard, "", false).errors.contains("skin_card_missing: broken"), "card missing");
        LinkedHashMap<String, byte[]> noPattern = goodGift(); noPattern.remove("patterns/hearts.png");
        check(run(repo5, noPattern, "", false).errors.contains("pattern_file_missing: hearts"), "pattern file missing");

        // ---- image checks
        LinkedHashMap<String, byte[]> bigPattern = goodGift(); bigPattern.put("patterns/stars.png", image("png", 200, 200));
        check(run(repo5, bigPattern, "", false).errors.contains("image_too_large_px: stars"), "pattern bigger than 128 refused");
        LinkedHashMap<String, byte[]> flat = goodGift(); flat.put("patterns/stars.png", image("png", 64, 32));
        check(run(repo5, flat, "", false).errors.contains("image_not_square: stars"), "non-square pattern refused");
        LinkedHashMap<String, byte[]> fakePng = goodGift(); fakePng.put("default/card.png", "hello".getBytes());
        check(run(repo5, fakePng, "", false).errors.contains("media_unknown_format: default"), "fake png refused");
        LinkedHashMap<String, byte[]> gifAsPng = goodGift(); gifAsPng.put("golden/card.gif", image("png", 32, 32));
        check(run(repo5, gifAsPng, "", false).errors.contains("media_extension_mismatch: golden"), "png inside card.gif refused");
        LinkedHashMap<String, byte[]> hugeCard = goodGift(); hugeCard.put("default/card.png", image("png", 3000, 10));
        check(run(repo5, hugeCard, "", false).errors.contains("media_too_large_px: default"), "card side limit is 2048");
        check(repo5.listGiftIds().isEmpty(), "still nothing saved after refused imports");

        // ---- invalid gift data in the file
        LinkedHashMap<String, byte[]> badName = goodGift();
        badName.put("gift.json", GIFT.replace("\"My Gift\"", "\"My Gift 2\"").getBytes());
        check(run(repo5, badName, "", false).errors.contains("gift_name_invalid"), "invalid name refused");
        LinkedHashMap<String, byte[]> badPath = goodGift();
        badPath.put("gift.json", GIFT.replace("patterns/stars.png", "patterns/../stars.png").getBytes());
        check(run(repo5, badPath, "", false).errors.contains("pattern_file_invalid: stars"), "path in pattern refused");
        LinkedHashMap<String, byte[]> badDir = goodGift();
        badDir.put("gift.json", GIFT.replace("\"directory\": \"golden\"", "\"directory\": \"../golden\"").getBytes());
        check(run(repo5, badDir, "", false).errors.contains("skin_directory_invalid: golden"), "skin directory with .. refused");

        // ---- collection
        List<GiftInstance> col = new ArrayList<>();
        col.add(new GiftInstance("nazvanie-podarka", nums.comboFor(3), 3, 100));
        repo.writeCollection(42, col);
        List<GiftInstance> read = repo.readCollection(42);
        check(read.size() == 1 && read.get(0).number == 3 && read.get(0).combo.equals(nums.comboFor(3)), "collection saved and read");
        check(repo.readCollection(43).isEmpty(), "unknown user has an empty collection");

        // ---- delete
        repo.deleteGift("nazvanie-podarka");
        check(!repo.exists("nazvanie-podarka") && repo.listGiftIds().isEmpty() && repo.readGift("nazvanie-podarka") == null, "gift deleted");
        try { repo.readNumbers("../x"); check(false, "bad id must throw"); } catch (IllegalArgumentException ex) { check(true, ""); }
        check(repo.readGift("../x") == null && !repo.exists("../x"), "bad ids are refused, not followed");

        System.out.println("storage tests: passed " + passed + ", failed " + failed);
        System.exit(failed == 0 ? 0 : 1);
    }
}
