import com.sofnt.messenger.gifts.*;

import java.io.*;
import java.nio.file.Files;
import java.util.*;

/** Tests of building a gift from a draft. */
public class GiftBuilderTest {
    static int passed = 0, failed = 0;

    static void check(boolean ok, String what) {
        if (ok) { passed++; } else { failed++; System.out.println("FAIL: " + what); }
    }

    static GiftDraft draft() throws IOException {
        GiftDraft d = new GiftDraft();
        d.name = "My Gift";
        d.authorId = 777;
        d.skins.add(new GiftDraft.Skin("Default", GiftStorageTest.image("png", 200, 200)));
        d.colors.add(new GiftDraft.ColorOption("Snow White", 240, 242, 246));
        d.colors.add(new GiftDraft.ColorOption("Cherry Red", 214, 40, 57));
        d.patterns.add(new GiftDraft.PatternOption("No Pattern", null));
        d.patterns.add(new GiftDraft.PatternOption("Stars", GiftStorageTest.image("png", 64, 64)));
        return d;
    }

    static GiftBuilder.Built build(GiftDraft d, Set<String> taken) {
        return GiftBuilder.build(d, taken, GiftStorageTest.PROBE, 1795800000L, 99);
    }

    public static void main(String[] args) throws Exception {
        GiftBuilder.Built b = build(draft(), new HashSet<>());
        check(b.ok(), "valid draft builds: " + b.errors);
        check(b.gift.id.equals("my-gift") && b.gift.name.equals("My Gift") && b.gift.authorId == 777 && b.gift.createdAt == 1795800000L, "gift fields");
        check(b.gift.skins.size() == 1 && b.gift.colors.size() == 2 && b.gift.patterns.size() == 2, "lists");
        check(b.numbers.size() == 4, "1 skin x 2 colors x 2 patterns = 4 variants");
        check(b.infos.get("default").isDefault && b.infos.get("default").cardFile.equals("card.png"), "standard skin is the default one");
        check(b.gift.patterns.get(0).file == null && "patterns/stars.png".equals(b.gift.patterns.get(1).file), "pattern files");
        check(b.files.containsKey("default/card.png") && b.files.containsKey("patterns/stars.png") && b.files.size() == 2, "files to save");
        check(GiftValidator.validate(b.gift, b.infos, false).isEmpty(), "result validates");

        // saved and read back
        LocalGiftRepository repo = new LocalGiftRepository(Files.createTempDirectory("sofnt-b").toFile());
        repo.writeGift(b.gift, b.infos, b.numbers, b.files);
        Gift back = repo.readGift("my-gift");
        check(back != null && back.combinationCount() == 4 && repo.readNumbers("my-gift").size() == 4, "saved and read back");

        // id is unique among existing gifts
        check(build(draft(), new HashSet<>(Arrays.asList("my-gift"))).gift.id.equals("my-gift-2"), "id gets -2 when taken");

        // names
        GiftDraft bad = draft(); bad.name = "Gift 2";
        check(build(bad, new HashSet<>()).errors.contains("gift_name_invalid"), "digit in name refused");
        bad = draft(); bad.name = " Gift";
        check(build(bad, new HashSet<>()).errors.contains("gift_name_invalid"), "leading space refused");

        // two skins with the same name get different ids
        GiftDraft two = draft();
        two.skins.add(new GiftDraft.Skin("Golden", GiftStorageTest.image("gif", 100, 100)));
        two.skins.add(new GiftDraft.Skin("Golden", GiftStorageTest.image("png", 100, 100)));
        GiftBuilder.Built tb = build(two, new HashSet<>());
        check(tb.ok() && tb.gift.skins.get(1).id.equals("golden") && tb.gift.skins.get(2).id.equals("golden-2"), "same skin names: golden, golden-2 " + tb.errors);
        check(tb.infos.get("golden").cardFile.equals("card.gif") && tb.infos.get("golden").cardType.equals("animation") && !tb.infos.get("golden").isDefault, "gif skin");
        check(tb.files.containsKey("golden/card.gif") && tb.files.containsKey("golden-2/card.png"), "skin files");
        check(tb.numbers.size() == 3 * 2 * 2, "3 skins -> 12 variants");

        // skin limits
        GiftDraft many = draft();
        for (int i = 0; i < 10; i++) many.skins.add(new GiftDraft.Skin("Skin " + (char) ('A' + i), GiftStorageTest.image("png", 50, 50)));
        check(many.skins.size() == 11, "11 skins in the draft");
        check(build(many, new HashSet<>()).errors.contains("skins_limit_for_regular_users"), "11 skins refused for a regular user");
        many.supporter = true;
        check(build(many, new HashSet<>()).ok(), "11 skins fine for a supporter");
        GiftDraft ten = draft();
        for (int i = 0; i < 9; i++) ten.skins.add(new GiftDraft.Skin("Skin " + (char) ('A' + i), GiftStorageTest.image("png", 50, 50)));
        check(build(ten, new HashSet<>()).ok(), "1 standard + 9 more = 10 is fine for a regular user");

        // missing parts
        GiftDraft none = draft(); none.colors.clear();
        check(build(none, new HashSet<>()).errors.contains("colors_empty"), "no colors refused");
        none = draft(); none.patterns.clear();
        check(build(none, new HashSet<>()).errors.contains("patterns_empty"), "no patterns refused");
        none = draft(); none.skins.clear();
        check(build(none, new HashSet<>()).errors.contains("skins_empty"), "no skins refused");

        // image problems
        GiftDraft img = draft(); img.skins.set(0, new GiftDraft.Skin("Default", "not an image".getBytes()));
        check(build(img, new HashSet<>()).errors.contains("media_unknown_format: Default"), "fake image refused");
        img = draft(); img.patterns.set(1, new GiftDraft.PatternOption("Stars", GiftStorageTest.image("png", 200, 200)));
        check(build(img, new HashSet<>()).errors.contains("image_too_large_px: Stars"), "pattern over 128 refused");
        img = draft(); img.patterns.set(1, new GiftDraft.PatternOption("Stars", GiftStorageTest.image("png", 100, 50)));
        check(build(img, new HashSet<>()).errors.contains("image_not_square: Stars"), "non-square pattern refused");
        img = draft(); img.skins.set(0, new GiftDraft.Skin("Default", GiftStorageTest.image("png", 3000, 20)));
        check(build(img, new HashSet<>()).errors.contains("media_too_large_px: Default"), "card over 2048 refused");

        // colors with the same name stay distinct
        GiftDraft dup = draft(); dup.colors.add(new GiftDraft.ColorOption("Cherry Red", 1, 2, 3));
        GiftBuilder.Built db = build(dup, new HashSet<>());
        check(db.ok() && db.gift.colors.get(2).id.equals("cherry-red-2"), "same color names get different ids");

        // the built-in lists are valid
        boolean namesOk = BuiltinOptions.COLORS.length >= 20;
        for (BuiltinOptions.NamedColor c : BuiltinOptions.COLORS) namesOk &= GiftText.isValidName(c.name) && c.r >= 0 && c.r < 256 && c.g >= 0 && c.g < 256 && c.b >= 0 && c.b < 256;
        for (String n : BuiltinOptions.PATTERN_NAMES) namesOk &= GiftText.isValidName(n);
        check(namesOk && BuiltinOptions.PATTERN_NAMES.length == BuiltinOptions.PATTERN_SHAPES.length, "built-in names are valid");
        Set<String> colorIds = new HashSet<>();
        for (BuiltinOptions.NamedColor c : BuiltinOptions.COLORS) namesOk &= colorIds.add(GiftSlug.fromName(c.name));
        check(namesOk, "built-in color ids are unique");

        // a built gift can be imported again through the zip path (same layout)
        check(b.files.keySet().stream().allMatch(k -> k.matches("[a-z0-9-]+/card\\.(png|gif)|patterns/[a-z0-9._-]+\\.png")), "file keys match the folder layout");

        System.out.println("builder tests: passed " + passed + ", failed " + failed);
        System.exit(failed == 0 ? 0 : 1);
    }
}
