import com.sofnt.messenger.gifts.*;

import java.io.IOException;
import java.nio.file.Files;
import java.util.*;

/** Tests of editing an existing gift. */
public class GiftEditTest {
    static int passed = 0, failed = 0;

    static void check(boolean ok, String what) {
        if (ok) { passed++; } else { failed++; System.out.println("FAIL: " + what); }
    }

    static byte[] img(int w) throws IOException {
        return GiftStorageTest.image("png", w, w);
    }

    /** A saved gift with 2 skins, 3 colors, 2 patterns = 12 variants. Returns its repository. */
    static LocalGiftRepository makeGift() throws IOException {
        LocalGiftRepository repo = new LocalGiftRepository(Files.createTempDirectory("sofnt-e").toFile());
        GiftDraft d = new GiftDraft();
        d.name = "Edit Me";
        d.authorId = 42;
        d.skins.add(new GiftDraft.Skin("Default", img(100)));
        d.skins.add(new GiftDraft.Skin("Golden", GiftStorageTest.image("gif", 90, 90)));
        d.colors.add(new GiftDraft.ColorOption("Snow White", 240, 242, 246));
        d.colors.add(new GiftDraft.ColorOption("Cherry Red", 214, 40, 57));
        d.colors.add(new GiftDraft.ColorOption("Sky Blue", 100, 180, 240));
        d.patterns.add(new GiftDraft.PatternOption("No Pattern", null));
        d.patterns.add(new GiftDraft.PatternOption("Stars", img(64)));
        GiftBuilder.Built b = GiftBuilder.build(d, new HashSet<>(), GiftStorageTest.PROBE, 1000, 5);
        if (!b.ok()) throw new IOException(b.errors.toString());
        repo.writeGift(b.gift, b.infos, b.numbers, b.files);
        return repo;
    }

    public static void main(String[] args) throws Exception {
        // ---- permissions
        Gift g0 = new Gift(); g0.authorId = 42; g0.status = Gift.STATUS_PUBLISHED;
        check(GiftEditing.canEdit(g0, 42, false), "author may edit");
        check(!GiftEditing.canEdit(g0, 43, false), "someone else may not");
        check(GiftEditing.canEdit(g0, 43, true), "administration may");
        check(!GiftEditing.canEdit(g0, 0, false) && !GiftEditing.canEdit(null, 42, true), "no user / no gift");
        g0.status = Gift.STATUS_DELETED;
        check(!GiftEditing.canEdit(g0, 42, true), "a deleted gift cannot be edited");

        // ---- load into a draft
        LocalGiftRepository repo = makeGift();
        Gift g = repo.readGift("edit-me");
        NumberTable old = repo.readNumbers("edit-me");
        check(old.size() == 12, "12 variants at the start");
        GiftDraft d = GiftEditing.draftFrom(repo, g);
        check(d.editingGiftId.equals("edit-me") && d.name.equals("Edit Me") && d.authorId == 42, "draft fields");
        check(d.skins.size() == 2 && d.skins.get(0).id.equals("default") && d.skins.get(1).id.equals("golden") && d.skins.get(1).format.equals("GIF"), "skins with ids, standard first, gif kept");
        check(d.colors.size() == 3 && d.colors.get(1).id.equals("cherry-red") && d.patterns.size() == 2 && d.patterns.get(0).data == null && d.patterns.get(1).data != null, "colors and patterns with ids");

        // ---- an edit that changes nothing keeps everything, numbers too
        GiftBuilder.Built same = GiftBuilder.rebuild(g, old, d, GiftStorageTest.PROBE, 2000, 77);
        check(same.ok() && same.gift.id.equals("edit-me") && same.gift.createdAt == 1000 && same.gift.updatedAt == 2000, "no-change edit: ok, created kept, updated moved");
        boolean unchanged = same.numbers.size() == 12;
        for (int i = 1; i <= 12; i++) unchanged &= same.numbers.comboFor(i).equals(old.comboFor(i));
        check(unchanged, "no-change edit keeps every number");

        // copies in two collections
        List<GiftInstance> mine = new ArrayList<>();
        for (int n : new int[]{1, 5, 9, 12}) mine.add(new GiftInstance("edit-me", old.comboFor(n), n, 10));
        mine.add(new GiftInstance("other-gift", new Combo("a", "b", "c"), 3, 10));
        repo.writeCollection(42, mine);
        repo.writeCollection(99, Arrays.asList(new GiftInstance("edit-me", old.comboFor(7), 7, 10)));

        // ---- a real edit: rename, drop "Cherry Red", add "Lime Green", drop the pattern "Stars", new skin, new picture for the standard skin
        GiftDraft e = GiftEditing.draftFrom(repo, g);
        e.name = "Edited Gift";
        e.colors.remove(1);
        e.colors.add(new GiftDraft.ColorOption("Lime Green", 150, 210, 50));
        e.patterns.remove(1);
        e.skins.add(new GiftDraft.Skin("Silver", img(80)));
        byte[] newPicture = img(120);
        e.skins.set(0, e.skins.get(0).withData(newPicture));
        GiftBuilder.Built b = GiftBuilder.rebuild(g, old, e, GiftStorageTest.PROBE, 3000, 11);
        check(b.ok(), "real edit builds: " + b.errors);
        check(b.gift.id.equals("edit-me") && b.gift.name.equals("Edited Gift"), "id stays, name changes");
        check(b.gift.skins.size() == 3 && b.gift.skins.get(0).id.equals("default") && b.gift.skins.get(1).id.equals("golden") && b.gift.skins.get(2).id.equals("silver"), "skin ids: old kept, new made");
        check(b.gift.colors.size() == 3 && b.gift.colors.get(0).id.equals("snow-white") && b.gift.colors.get(1).id.equals("sky-blue") && b.gift.colors.get(2).id.equals("lime-green"), "color ids");
        check(b.gift.patterns.size() == 1 && b.gift.patterns.get(0).file == null, "pattern removed");
        check(b.numbers.size() == 3 * 3 * 1, "9 variants now");
        check(java.util.Arrays.equals(b.files.get("default/card.png"), newPicture), "new picture of the standard skin is what gets saved");
        check(b.infos.get("default").isDefault && !b.infos.get("silver").isDefault, "standard skin is still the default one");

        // survivors keep their number when it is still inside 1..N
        boolean kept = true;
        for (int i = 1; i <= 9; i++) {
            Combo c = old.comboFor(i);
            boolean alive = c.color.equals("snow-white") || c.color.equals("sky-blue");
            boolean skinAlive = !c.skin.equals("silver");
            boolean patternAlive = c.pattern.equals("no-pattern");
            if (alive && skinAlive && patternAlive) kept &= b.numbers.numberOf(c) == i;
        }
        check(kept, "variants that survive keep their number if it is still within N");

        // ---- save and move the copies
        repo.writeGift(b.gift, b.infos, b.numbers, b.files);
        int changed = GiftEditing.migrateCollections(repo, "edit-me", b.numbers);
        List<GiftInstance> after = repo.readCollection(42);
        List<GiftInstance> after99 = repo.readCollection(99);
        boolean allFine = after.size() == 5 && after99.size() == 1;
        for (GiftInstance i : after) if (i.giftId.equals("edit-me")) allFine &= GiftNumbering.isConsistent(i, b.numbers) && i.number <= 9;
        allFine &= GiftNumbering.isConsistent(after99.get(0), b.numbers);
        check(allFine && changed > 0, "every copy in every collection is consistent with the new numbering (" + changed + " moved)");
        check(after.get(4).giftId.equals("other-gift") && after.get(4).number == 3 && after.get(4).combo.skin.equals("a"), "copies of other gifts are not touched");
        for (GiftInstance i : after) {
            if (!i.giftId.equals("edit-me")) continue;
            boolean existing = b.gift.colors.stream().anyMatch(c -> c.id.equals(i.combo.color));
            check(existing, "no copy points at a removed color: " + i.combo);
        }
        // a copy whose variant survived did not change its characteristics
        GiftInstance survivor = null;
        for (int n = 1; n <= 12 && survivor == null; n++) {
            Combo c = old.comboFor(n);
            if (c.color.equals("snow-white") && c.skin.equals("default") && c.pattern.equals("no-pattern")) survivor = new GiftInstance("edit-me", c, n, 1);
        }
        GiftInstance moved = GiftNumbering.migrate(survivor, b.numbers);
        check(moved.combo.equals(survivor.combo), "a surviving variant keeps its characteristics");

        // ---- files on disk after saving
        Gift saved = repo.readGift("edit-me");
        check(saved != null && saved.name.equals("Edited Gift") && saved.skins.size() == 3, "saved gift reads back");
        check(repo.readNumbers("edit-me").size() == 9, "numbers.json has 9");
        check(repo.readFile("edit-me", "silver/card.png") != null && repo.readFile("edit-me", "patterns/stars.png") == null, "new skin file there, removed pattern file gone");
        check(GiftValidator.validate(saved, repo.readSkinInfos(saved), false).isEmpty(), "saved gift validates");

        // ---- an invalid edit changes nothing
        GiftDraft bad = GiftEditing.draftFrom(repo, saved);
        bad.colors.clear();
        GiftBuilder.Built nb = GiftBuilder.rebuild(saved, repo.readNumbers("edit-me"), bad, GiftStorageTest.PROBE, 4000, 1);
        check(!nb.ok() && nb.errors.contains("colors_empty") && repo.readGift("edit-me").colors.size() == 3, "invalid edit is refused and nothing is saved");
        bad = GiftEditing.draftFrom(repo, saved);
        bad.name = "Name 2";
        check(GiftBuilder.rebuild(saved, repo.readNumbers("edit-me"), bad, GiftStorageTest.PROBE, 4000, 1).errors.contains("gift_name_invalid"), "bad name refused when editing");

        // ---- the first color (an original one) can be removed and brought back
        GiftDraft back = GiftEditing.draftFrom(repo, saved);
        back.colors.remove(0);
        check(GiftBuilder.rebuild(saved, repo.readNumbers("edit-me"), back, GiftStorageTest.PROBE, 5000, 1).ok(), "original color can be removed");
        back.colors.add(new GiftDraft.ColorOption("Snow White", 240, 242, 246));
        GiftBuilder.Built reAdded = GiftBuilder.rebuild(saved, repo.readNumbers("edit-me"), back, GiftStorageTest.PROBE, 5000, 1);
        check(reAdded.ok() && reAdded.gift.colors.get(2).id.equals("snow-white"), "the same color added again gets its old id back");

        // ---- skin limit for regular users while editing
        GiftDraft many = GiftEditing.draftFrom(repo, saved);
        for (int i = 0; i < 9; i++) many.skins.add(new GiftDraft.Skin("More " + (char) ('A' + i), img(40)));
        check(many.skins.size() == 12, "12 skins in the draft");
        check(GiftBuilder.rebuild(saved, repo.readNumbers("edit-me"), many, GiftStorageTest.PROBE, 6000, 1).errors.contains("skins_limit_for_regular_users"), "regular user cannot go over 10 skins");
        many.supporter = true;
        check(GiftBuilder.rebuild(saved, repo.readNumbers("edit-me"), many, GiftStorageTest.PROBE, 6000, 1).ok(), "supporter can");

        // ---- wrong ids in a draft
        GiftDraft dup = GiftEditing.draftFrom(repo, saved);
        dup.colors.add(new GiftDraft.ColorOption("snow-white", "Another", 1, 2, 3));
        dup.colors.add(new GiftDraft.ColorOption("snow-white", "Again", 1, 2, 3));
        check(!GiftBuilder.rebuild(saved, repo.readNumbers("edit-me"), dup, GiftStorageTest.PROBE, 6000, 1).ok(), "two colors with the same id refused");

        // ---- readFile is safe
        check(repo.readFile("edit-me", "../gift.json") == null && repo.readFile("edit-me", "gift.json") == null && repo.readFile("../x", "default/card.png") == null, "readFile refuses odd names");
        check(new HashSet<>(repo.listCollectionUsers()).equals(new HashSet<>(Arrays.asList(42L, 99L))), "collection owners are listed");

        System.out.println("edit tests: passed " + passed + ", failed " + failed);
        System.exit(failed == 0 ? 0 : 1);
    }
}
