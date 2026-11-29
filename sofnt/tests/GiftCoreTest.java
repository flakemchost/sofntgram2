import com.sofnt.messenger.gifts.*;

import java.util.*;

/** Plain test runner (no JUnit): run with run_gifts.sh */
public class GiftCoreTest {
    static int passed = 0, failed = 0;

    static void check(boolean ok, String what) {
        if (ok) { passed++; } else { failed++; System.out.println("FAIL: " + what); }
    }

    static final String GIFT_JSON = "{\n  \"id\": \"nazvanie-podarka\",\n  \"name\": \"My Gift\",\n  \"author\": {\"id\": 123456789},\n"
            + "  \"created_at\": 1795800000,\n  \"updated_at\": 1795800000,\n  \"status\": \"published\",\n"
            + "  \"colors\": [\n    {\"id\": \"default\", \"name\": \"Default\", \"rgb\": [255, 255, 255]},\n"
            + "    {\"id\": \"red\", \"name\": \"Red\", \"rgb\": [255, 45, 45]},\n    {\"id\": \"gold\", \"name\": \"Gold\", \"rgb\": [255, 190, 50]}\n  ],\n"
            + "  \"skins\": [\n    {\"id\": \"default\", \"name\": \"Default\", \"directory\": \"default\"},\n"
            + "    {\"id\": \"golden\", \"name\": \"Golden\", \"directory\": \"golden\"},\n    {\"id\": \"broken\", \"name\": \"Broken\", \"directory\": \"broken\"}\n  ],\n"
            + "  \"patterns\": [\n    {\"id\": \"default\", \"name\": \"Default\", \"file\": null},\n"
            + "    {\"id\": \"stars\", \"name\": \"Stars\", \"file\": \"patterns/stars.png\"},\n    {\"id\": \"hearts\", \"name\": \"Hearts\", \"file\": \"patterns/hearts.png\"}\n  ]\n}";

    static Map<String, SkinInfo> infosFor(Gift g) {
        Map<String, SkinInfo> m = new HashMap<>();
        boolean first = true;
        for (Gift.SkinEntry s : g.skins) {
            boolean gif = s.id.equals("golden");
            m.put(s.id, new SkinInfo(s.id, s.name, first, gif ? "card.gif" : "card.png", gif ? SkinInfo.TYPE_ANIMATION : SkinInfo.TYPE_IMAGE));
            first = false;
        }
        return m;
    }

    static Gift bigGift(int skins, int colors, int patterns) {
        Gift g = new Gift();
        g.id = "big"; g.name = "Big"; g.authorId = 1; g.createdAt = 1; g.updatedAt = 1;
        for (int i = 0; i < skins; i++) g.skins.add(new Gift.SkinEntry("s" + i, "Skin", "s" + i));
        for (int i = 0; i < colors; i++) g.colors.add(new Gift.ColorEntry("c" + i, "Color", i % 256, 0, 0));
        for (int i = 0; i < patterns; i++) g.patterns.add(new Gift.PatternEntry("p" + i, "Pattern", null));
        return g;
    }

    static boolean permutation(NumberTable t, Gift g) {
        if (t.size() != g.combinationCount()) return false;
        Set<Combo> all = new HashSet<>(GiftNumbering.allCombos(g));
        for (int i = 1; i <= t.size(); i++) if (!all.remove(t.comboFor(i))) return false;
        return all.isEmpty();
    }

    public static void main(String[] args) throws Exception {
        // ---- gift.json from the spec
        Gift g = GiftJson.parseGift(GIFT_JSON);
        check(g.id.equals("nazvanie-podarka") && g.name.equals("My Gift") && g.authorId == 123456789L, "gift basic fields");
        check(g.colors.size() == 3 && g.skins.size() == 3 && g.patterns.size() == 3, "gift list sizes");
        check(g.colors.get(1).r == 255 && g.colors.get(1).g == 45 && g.colors.get(1).b == 45, "rgb");
        check(g.patterns.get(0).file == null && "patterns/stars.png".equals(g.patterns.get(1).file), "pattern file null / path");
        check(g.combinationCount() == 27, "27 combinations");
        check(GiftValidator.validate(g, infosFor(g), false).isEmpty(), "spec example is valid: " + GiftValidator.validate(g, infosFor(g), false));
        Gift again = GiftJson.parseGift(GiftJson.toJson(g));
        check(GiftJson.toJson(again).length() == GiftJson.toJson(g).length() && again.patterns.get(0).file == null, "gift.json round trip");

        // ---- info.json from the spec
        SkinInfo a = GiftJson.parseSkinInfo("{\"id\":\"default\",\"name\":\"Default\",\"default\":true,\"card\":{\"file\":\"card.png\",\"type\":\"image\"}}");
        SkinInfo b = GiftJson.parseSkinInfo("{\"id\":\"golden\",\"name\":\"Golden\",\"default\":false,\"card\":{\"file\":\"card.gif\",\"type\":\"animation\"}}");
        check(a.isDefault && !b.isDefault && b.cardFile.equals("card.gif") && b.cardType.equals("animation"), "info.json");
        check(GiftJson.parseSkinInfo(GiftJson.toJson(b)).cardFile.equals("card.gif"), "info.json round trip");

        // ---- broken files
        try { GiftJson.parseGift("{\"id\":\"x\"}"); check(false, "missing name must throw"); } catch (GiftFormatException ex) { check(true, ""); }
        try { GiftJson.parseGift("not json"); check(false, "garbage must throw"); } catch (GiftFormatException ex) { check(true, ""); }

        // ---- validator
        Gift bad = GiftJson.parseGift(GIFT_JSON);
        bad.name = "Gift 2";
        check(GiftValidator.validate(bad, null, false).contains("gift_name_invalid"), "digits in name rejected");
        bad.name = "  x"; check(!GiftText.isValidName(bad.name), "leading space rejected");
        check(!GiftText.isValidName("a  b") && !GiftText.isValidName("...") && !GiftText.isValidName("Привет") && GiftText.isValidName("Mr. Gift, Gold"), "name rules");
        bad = GiftJson.parseGift(GIFT_JSON);
        bad.patterns.set(1, new Gift.PatternEntry("stars", "Stars", "patterns/../x.png"));
        check(GiftValidator.validate(bad, null, false).contains("pattern_file_invalid: stars"), "path traversal rejected");
        bad.patterns.set(1, new Gift.PatternEntry("stars", "Stars", "/etc/passwd"));
        check(GiftValidator.validate(bad, null, false).contains("pattern_file_invalid: stars"), "absolute path rejected");
        bad = GiftJson.parseGift(GIFT_JSON);
        bad.colors.add(new Gift.ColorEntry("red", "Red 2", 1, 2, 3));
        check(GiftValidator.validate(bad, null, false).contains("color_id_duplicate: red"), "duplicate color id");
        bad = GiftJson.parseGift(GIFT_JSON);
        bad.colors.set(0, new Gift.ColorEntry("default", "Default", 300, 0, 0));
        check(GiftValidator.validate(bad, null, false).contains("color_rgb_invalid: default"), "rgb out of range");
        bad = GiftJson.parseGift(GIFT_JSON);
        Map<String, SkinInfo> inf = infosFor(bad);
        inf.put("broken", new SkinInfo("broken", "Broken", true, "card.png", "image")); // two defaults
        check(GiftValidator.validate(bad, inf, false).contains("skin_default_must_be_exactly_one"), "two default skins");
        inf = infosFor(bad);
        inf.put("golden", new SkinInfo("golden", "Golden", false, "card.gif", "image"));
        check(GiftValidator.validate(bad, inf, false).contains("skin_card_type_mismatch: golden"), "gif with type image");
        inf = infosFor(bad); inf.remove("broken");
        check(GiftValidator.validate(bad, inf, false).contains("skin_info_missing: broken"), "missing info.json");

        // skin limit: 10 for regular users, unlimited for supporters
        Gift ten = bigGift(10, 1, 1), eleven = bigGift(11, 1, 1);
        check(GiftValidator.validate(ten, null, false).isEmpty(), "10 skins ok for regular");
        check(GiftValidator.validate(eleven, null, false).contains("skins_limit_for_regular_users"), "11 skins rejected for regular");
        check(GiftValidator.validate(eleven, null, true).isEmpty(), "11 skins ok for supporter");
        check(GiftValidator.validate(bigGift(1000, 1000, 6), null, true).contains("combinations_too_many"), "technical combination cap");

        // ---- slugs
        check(GiftSlug.fromName("My Gift").equals("my-gift"), "slug basic");
        check(GiftSlug.fromName("Mr. Gift, Gold").equals("mr-gift-gold"), "slug dots and commas");
        check(GiftSlug.fromName("...").equals("gift") && GiftSlug.fromName("New").equals("gift"), "slug empty / reserved");
        check(GiftSlug.part("Default").equals("default") && GiftSlug.part("...").equals("item") && GiftSlug.part("Golden Age").equals("golden-age"), "slug part: default allowed");
        Set<String> taken = new HashSet<>(Arrays.asList("my-gift", "my-gift-2"));
        check(GiftSlug.unique("my-gift", taken).equals("my-gift-3") && GiftSlug.unique("other", taken).equals("other"), "slug unique");
        check(GiftText.isValidId(GiftSlug.fromName("A very long name that goes on and on, and on")), "slug is a valid id");

        // ---- links
        GiftLink l = GiftLink.parse("https://sofnt.gram/gift/nazvanie-podarka/0017");
        check(l != null && l.kind == GiftLink.Kind.SOFNT && l.slug.equals("nazvanie-podarka") && l.number == 17, "sofnt link");
        check(GiftLink.parse("sofnt.gram/gift/My-Gift/5/").slug.equals("my-gift"), "sofnt link: no scheme, upper case, trailing slash");
        check(GiftLink.parse("https://sofnt.gram/gift/nazvanie-podarka/0000") == null, "number 0 is not valid");
        check(GiftLink.parse("https://sofnt.gram/gift/x/99999999999") == null, "number too long");
        check(GiftLink.parse("https://evil.com/sofnt.gram/gift/x/1") == null && GiftLink.parse("https://sofnt.gram.evil.com/gift/x/1") == null, "other domains rejected");
        GiftLink t = GiftLink.parse("https://t.me/nft/PlushPepe-1234");
        check(t != null && t.kind == GiftLink.Kind.TELEGRAM && t.slug.equals("PlushPepe") && t.number == 1234, "telegram link");
        check(GiftLink.parse("tg://nft?slug=PlushPepe-1234").number == 1234, "telegram app link");
        check(GiftLink.parse("hello") == null && GiftLink.parse(null) == null, "not a link");
        check(GiftLink.sofntUrl("my-gift", 7).equals("https://sofnt.gram/gift/my-gift/7"), "sofntUrl");
        GiftLink nonum = GiftLink.parse("https://sofnt.gram/gift/my-gift");
        check(nonum != null && nonum.kind == GiftLink.Kind.SOFNT && nonum.slug.equals("my-gift") && nonum.number == 0, "link without a number is the gift itself");
        check(GiftLink.parse("sofnt.gram/gift/My-Gift/").number == 0 && GiftLink.parse("sofnt.gram/gift/my-gift/12").number == 12, "gift link variants");
        check(GiftLink.parse("https://sofnt.gram/gift/my-gift/0") == null && GiftLink.parse("https://sofnt.gram/gift/") == null, "explicit zero and empty id refused");
        check(GiftLink.sofntGiftUrl("my-gift").equals("https://sofnt.gram/gift/my-gift"), "sofntGiftUrl");
        check(GiftRarity.percent(1).equals("100%") && GiftRarity.percent(3).equals("33%") && GiftRarity.percent(36).equals("2.8%")
                && GiftRarity.percent(200).equals("0.5%") && GiftRarity.percent(2).equals("50%") && GiftRarity.percent(1000).equals("0.1%")
                && GiftRarity.percent(5000).equals("<0.1%") && GiftRarity.percent(0).equals("0%") && GiftRarity.percent(10).equals("10%"), "rarity percents");

        // ---- animation rhythm: a random pause of 3 to 6 seconds
        Random rnd = new Random(1);
        int lo = Integer.MAX_VALUE, hi = 0; long sum = 0; final int rounds = 20000;
        for (int i = 0; i < rounds; i++) { int d = GiftAnimationTiming.nextDelay(rnd); lo = Math.min(lo, d); hi = Math.max(hi, d); sum += d; }
        check(lo >= 3000 && hi <= 6000, "pause stays inside 3000..6000 ms (" + lo + ".." + hi + ")");
        check(lo < 3050 && hi > 5950, "pause really uses the whole range");
        check(Math.abs(sum / (double) rounds - 4500) < 60, "average pause is about 4.5 s");
        check(GiftAnimationTiming.MAX_ACTIVE >= 1, "a limit of simultaneous animations exists");

        // ---- numbering: create
        NumberTable t1 = GiftNumbering.create(g, 42);
        check(t1.size() == 27 && permutation(t1, g), "create: every combination exactly once, numbers 1..N");
        NumberTable t1b = GiftNumbering.create(g, 42), t2 = GiftNumbering.create(g, 43);
        boolean same = true, differs = false;
        for (int i = 1; i <= 27; i++) { same &= t1.comboFor(i).equals(t1b.comboFor(i)); differs |= !t1.comboFor(i).equals(t2.comboFor(i)); }
        check(same, "same seed gives the same numbering");
        check(differs, "different seed shuffles differently");
        boolean notInOrder = false;
        List<Combo> canon = GiftNumbering.allCombos(g);
        for (int i = 0; i < 27; i++) notInOrder |= !canon.get(i).equals(t1.comboFor(i + 1));
        check(notInOrder, "numbers are shuffled, not in listing order");

        // ---- numbering: numbers.json round trip
        NumberTable back = GiftJson.parseNumbers(GiftJson.toJson(t1));
        boolean eq = back.size() == 27 && back.seed == 42;
        for (int i = 1; i <= 27; i++) eq &= back.comboFor(i).equals(t1.comboFor(i));
        check(eq, "numbers.json round trip");
        try { GiftJson.parseNumbers("{\"count\":2,\"combos\":[[\"a\",\"b\",\"c\"],[\"a\",\"b\",\"c\"]]}"); check(false, "duplicate must throw"); } catch (GiftFormatException ex) { check(true, ""); }
        try { GiftJson.parseNumbers("{\"count\":5,\"combos\":[[\"a\",\"b\",\"c\"]]}"); check(false, "count mismatch must throw"); } catch (GiftFormatException ex) { check(true, ""); }

        // ---- numbering: update, a color is removed (27 -> 18)
        Gift edited = GiftJson.parseGift(GIFT_JSON);
        edited.colors.remove(1); // "red"
        NumberTable t3 = GiftNumbering.update(edited, t1, 7);
        check(t3.size() == 18 && permutation(t3, edited), "update after removing a color: numbers 1..18, each combination once");
        boolean kept = true;
        for (int i = 1; i <= 18; i++) {
            Combo c = t1.comboFor(i);
            if (edited.colors.stream().anyMatch(x -> x.id.equals(c.color))) kept &= t3.numberOf(c) == i;
        }
        check(kept, "survivors keep their number when it is still inside 1..N");

        // ---- numbering: update, a color is added (27 -> 36): nobody changes number
        Gift grown = GiftJson.parseGift(GIFT_JSON);
        grown.colors.add(new Gift.ColorEntry("blue", "Blue", 0, 0, 255));
        NumberTable t4 = GiftNumbering.update(grown, t1, 9);
        boolean stable = t4.size() == 36 && permutation(t4, grown);
        for (int i = 1; i <= 27; i++) stable &= t4.comboFor(i).equals(t1.comboFor(i));
        check(stable, "adding a color keeps all old numbers, new ones get 28..36");

        // ---- numbering: update, a skin and a pattern are removed at once, a color is added
        Gift mixed = GiftJson.parseGift(GIFT_JSON);
        mixed.skins.remove(2); mixed.patterns.remove(0); mixed.colors.add(new Gift.ColorEntry("blue", "Blue", 0, 0, 255));
        NumberTable t5 = GiftNumbering.update(mixed, t1, 11);
        check(t5.size() == 2 * 4 * 2 && permutation(t5, mixed), "mixed edit: still a permutation of 1..N");

        // ---- migration, the example from the spec: 8539 with N = 7200 becomes 1339
        Gift big = bigGift(10, 24, 30); // 7200 combinations
        check(big.combinationCount() == 7200, "7200 combinations");
        NumberTable bt = GiftNumbering.create(big, 5);
        GiftInstance gone = new GiftInstance("big", new Combo("s0", "removed-color", "p0"), 8539, 1);
        GiftInstance moved = GiftNumbering.migrate(gone, bt);
        check(moved.number == 1339 && moved.combo.equals(bt.comboFor(1339)) && GiftNumbering.isConsistent(moved, bt), "8539 mod 7200 = 1339, instance gets that variant");
        GiftInstance exact = GiftNumbering.migrate(new GiftInstance("big", new Combo("s0", "removed", "p0"), 7200, 1), bt);
        check(exact.number == 7200, "number equal to N stays N (not 0)");
        GiftInstance alive = new GiftInstance("big", new Combo("s1", "c2", "p3"), 99999, 1);
        GiftInstance alive2 = GiftNumbering.migrate(alive, bt);
        check(alive2.combo.equals(alive.combo) && alive2.number == bt.numberOf(alive.combo), "existing combination stays, only the number is refreshed");

        // ---- migration after a real edit: removed color
        Combo victim = null;
        for (int i = 1; i <= 27 && victim == null; i++) if (t1.comboFor(i).color.equals("red")) victim = t1.comboFor(i);
        GiftInstance mine = new GiftInstance("nazvanie-podarka", victim, t1.numberOf(victim), 1);
        GiftInstance mine2 = GiftNumbering.migrate(mine, t3);
        check(!mine2.combo.color.equals("red") && GiftNumbering.isConsistent(mine2, t3) && mine2.number <= 18, "instance of a removed color moves to an existing variant");

        // ---- collection file
        List<GiftInstance> col = Arrays.asList(mine, alive);
        List<GiftInstance> col2 = GiftJson.parseInstances(GiftJson.instancesToJson(col));
        check(col2.size() == 2 && col2.get(1).number == 99999 && col2.get(0).combo.equals(victim), "gifts.json round trip");
        try { GiftJson.parseInstances("{\"gifts\":[{\"gift\":\"x\",\"skin\":\"a\",\"color\":\"b\",\"pattern\":\"c\",\"number\":0}]}"); check(false, "number 0 must throw"); } catch (GiftFormatException ex) { check(true, ""); }

        // ---- size: 200 000 combinations
        long t0 = System.currentTimeMillis();
        Gift huge = bigGift(20, 100, 100);
        NumberTable ht = GiftNumbering.create(huge, 1);
        String json = GiftJson.toJson(ht);
        NumberTable ht2 = GiftJson.parseNumbers(json);
        long ms = System.currentTimeMillis() - t0;
        check(ht.size() == 200000 && ht2.size() == 200000 && ms < 15000, "200k combinations: create + save + load in " + ms + " ms, file " + json.length() / 1024 + " KB");
        System.out.println("200k combinations: " + ms + " ms, numbers.json " + json.length() / 1024 + " KB");

        System.out.println("passed " + passed + ", failed " + failed);
        System.exit(failed == 0 ? 0 : 1);
    }
}
