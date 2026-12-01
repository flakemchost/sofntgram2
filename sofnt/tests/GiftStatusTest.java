import com.sofnt.messenger.gifts.*;

import java.nio.file.Files;
import java.util.*;

/** Tests of the gift shown next to the name. */
public class GiftStatusTest {
    static int passed = 0, failed = 0;

    static void check(boolean ok, String what) {
        if (ok) { passed++; } else { failed++; System.out.println("FAIL: " + what); }
    }

    public static void main(String[] args) throws Exception {
        List<GiftInstance> col = new ArrayList<>();
        col.add(new GiftInstance("gift-a", new Combo("s", "c", "p"), 3, 1));
        col.add(new GiftInstance("gift-a", new Combo("s", "c2", "p"), 8, 2));
        col.add(new GiftInstance("gift-b", new Combo("s", "c", "p"), 3, 3));

        // resolving
        check(GiftStatus.resolve(new GiftStatus.Ref("gift-a", 8), col) == col.get(1), "reference points at the copy with that gift and number");
        check(GiftStatus.resolve(new GiftStatus.Ref("gift-b", 3), col) == col.get(2), "same number of another gift is another copy");
        check(GiftStatus.resolve(new GiftStatus.Ref("gift-a", 99), col) == null && GiftStatus.resolve(null, col) == null, "no such copy, no status");
        check(GiftStatus.resolve(new GiftStatus.Ref("gift-a", 3), new ArrayList<>()) == null, "empty collection, no status");

        // file
        GiftStatus.Ref back = GiftStatus.parse(GiftStatus.toJson(new GiftStatus.Ref("gift-a", 8)));
        check(back.giftId.equals("gift-a") && back.number == 8, "json round trip");
        for (String bad : new String[]{"{}", "nonsense", "{\"gift\":\"Bad Id\",\"number\":1}", "{\"gift\":\"gift-a\",\"number\":0}"}) {
            try { GiftStatus.parse(bad); check(false, "must throw: " + bad); } catch (GiftFormatException e) { check(true, ""); }
        }

        // storage: one status per user, replaced when set again
        LocalGiftRepository repo = new LocalGiftRepository(Files.createTempDirectory("sofnt-s").toFile());
        check(repo.readStatus(1) == null, "no status yet");
        repo.writeStatus(1, new GiftStatus.Ref("gift-a", 3));
        repo.writeStatus(1, new GiftStatus.Ref("gift-b", 3));
        check(repo.readStatus(1).giftId.equals("gift-b") && repo.readStatus(2) == null, "setting a gift replaces the previous one, per user");
        repo.clearStatus(1);
        check(repo.readStatus(1) == null, "status cleared");
        repo.clearStatus(1);
        check(repo.readStatus(1) == null, "clearing twice is fine");

        // an edit renumbers the copy: the status follows it
        Gift g = new Gift();
        g.id = "gift-a"; g.name = "Gift A"; g.authorId = 5; g.createdAt = 1; g.updatedAt = 1;
        for (String s : new String[]{"s"}) g.skins.add(new Gift.SkinEntry(s, "S", s));
        for (String c : new String[]{"c1", "c2", "c3", "c4"}) g.colors.add(new Gift.ColorEntry(c, "C " , 1, 2, 3));
        g.patterns.add(new Gift.PatternEntry("p", "P", null));
        NumberTable old = GiftNumbering.create(g, 9);                       // 4 variants
        Gift edited = new Gift();
        edited.id = g.id; edited.name = g.name; edited.authorId = 5; edited.createdAt = 1; edited.updatedAt = 2;
        edited.skins.addAll(g.skins); edited.patterns.addAll(g.patterns);
        edited.colors.add(g.colors.get(0));                                // only 1 color left: 1 variant
        NumberTable now = GiftNumbering.update(edited, old, 4);
        Combo survivor = old.comboFor(1);
        GiftInstance mine = new GiftInstance("gift-a", old.comboFor(4), 4, 1); // number 4 will not exist any more
        GiftInstance other = new GiftInstance("gift-a", survivor, 1, 2);
        repo.writeCollection(7, Arrays.asList(mine, other));
        repo.writeStatus(7, new GiftStatus.Ref("gift-a", 4));
        GiftEditing.migrateCollections(repo, "gift-a", now);
        GiftStatus.Ref after = repo.readStatus(7);
        GiftInstance resolved = GiftStatus.resolve(after, repo.readCollection(7));
        check(now.size() == 1 && resolved != null && GiftNumbering.isConsistent(resolved, now), "status still points at its copy after the numbers changed (now #" + (after == null ? "?" : after.number) + ")");
        check(after.number == 1, "number 4 became number 1 (4 mod 1 wraps to 1)");

        // a copy that did not change does not touch the status
        repo.writeCollection(8, Arrays.asList(new GiftInstance("gift-a", now.comboFor(1), 1, 1)));
        repo.writeStatus(8, new GiftStatus.Ref("gift-a", 1));
        GiftEditing.migrateCollections(repo, "gift-a", now);
        check(repo.readStatus(8).number == 1, "unchanged copy keeps its status");

        // status of another gift is not touched
        repo.writeCollection(9, Arrays.asList(new GiftInstance("gift-b", new Combo("s", "c", "p"), 3, 1), new GiftInstance("gift-a", old.comboFor(4), 4, 1)));
        repo.writeStatus(9, new GiftStatus.Ref("gift-b", 3));
        GiftEditing.migrateCollections(repo, "gift-a", now);
        check(repo.readStatus(9).giftId.equals("gift-b") && repo.readStatus(9).number == 3, "status of another gift stays");

        // a removed copy ends the status
        List<GiftInstance> afterRemoval = new ArrayList<>(repo.readCollection(7));
        afterRemoval.removeIf(i -> i.giftId.equals("gift-a") && i.number == 1);
        check(GiftStatus.resolve(repo.readStatus(7), afterRemoval) == null, "removing the copy leaves the reference without a copy");

        System.out.println("status tests: passed " + passed + ", failed " + failed);
        System.exit(failed == 0 ? 0 : 1);
    }
}
