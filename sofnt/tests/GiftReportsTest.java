import com.sofnt.messenger.gifts.*;

import java.nio.file.Files;
import java.util.*;

/** Tests of the reports (жалобы). */
public class GiftReportsTest {
    static int passed = 0, failed = 0;

    static void check(boolean ok, String what) {
        if (ok) { passed++; } else { failed++; System.out.println("FAIL: " + what); }
    }

    static GiftReports.Report gift(long reporter, String giftId, long author, String reason, long at) {
        return new GiftReports.Report("id-" + at + "-" + giftId, reporter, GiftReports.TARGET_GIFT, giftId, author, 0, reason, "", at, GiftReports.STATUS_QUEUED);
    }

    static GiftReports.Report author(long reporter, String giftId, long author, String reason, long at) {
        return new GiftReports.Report("id-" + at + "-a" + author, reporter, GiftReports.TARGET_AUTHOR, giftId, author, 0, reason, "", at, GiftReports.STATUS_QUEUED);
    }

    public static void main(String[] args) throws Exception {
        final long now = 1_800_000_000L;
        List<GiftReports.Report> none = new ArrayList<>();

        check(GiftReports.validate(gift(1, "my-gift", 2, "spam", now), none, now) == null, "a normal report is fine");
        check(GiftReports.validate(author(1, "my-gift", 2, "scam", now), none, now) == null, "a report on the author is fine");
        check("report_self".equals(GiftReports.validate(gift(5, "my-gift", 5, "spam", now), none, now)), "cannot report your own gift");
        check("report_self".equals(GiftReports.validate(author(5, "my-gift", 5, "spam", now), none, now)), "cannot report yourself");
        check("report_reason_invalid".equals(GiftReports.validate(gift(1, "my-gift", 2, "because", now), none, now)), "unknown reason refused");
        for (String r : GiftReports.REASONS) check(GiftReports.validate(gift(1, "g", 2, r, now), none, now) == null, "reason " + r + " is accepted");
        check("report_target_invalid".equals(GiftReports.validate(gift(0, "g", 2, "spam", now), none, now)) && "report_target_invalid".equals(GiftReports.validate(gift(1, "Bad Id", 2, "spam", now), none, now)), "bad ids refused");
        GiftReports.Report badTarget = new GiftReports.Report("x", 1, "planet", "g", 2, 0, "spam", "", now, "queued");
        check("report_target_invalid".equals(GiftReports.validate(badTarget, none, now)), "unknown target refused");

        // comment
        StringBuilder ok300 = new StringBuilder(), over = new StringBuilder();
        for (int i = 0; i < 300; i++) ok300.append('a');
        over.append(ok300).append('b');
        GiftReports.Report withComment = new GiftReports.Report("c1", 1, "gift", "g", 2, 7, "other", ok300.toString(), now, "queued");
        GiftReports.Report longComment = new GiftReports.Report("c2", 1, "gift", "g", 2, 7, "other", over.toString(), now, "queued");
        check(GiftReports.validate(withComment, none, now) == null, "a comment of 300 characters is fine");
        check("report_comment_too_long".equals(GiftReports.validate(longComment, none, now)), "a comment of 301 characters refused");

        // duplicates: one report per gift, one per author, while the first waits
        List<GiftReports.Report> made = new ArrayList<>(Arrays.asList(gift(1, "my-gift", 2, "spam", now - 100)));
        check("report_duplicate".equals(GiftReports.validate(gift(1, "my-gift", 2, "scam", now), made, now)), "second report on the same gift refused, even with another reason");
        check(GiftReports.validate(gift(1, "other-gift", 2, "spam", now), made, now) == null, "another gift is fine");
        check(GiftReports.validate(author(1, "my-gift", 2, "spam", now), made, now) == null, "the author of a reported gift can still be reported");
        check(GiftReports.validate(gift(3, "my-gift", 2, "spam", now), made, now) == null, "another person can report the same gift");
        made.add(author(1, "my-gift", 2, "spam", now - 50));
        check("report_duplicate".equals(GiftReports.validate(author(1, "other-gift", 2, "scam", now), made, now)), "second report on the same author refused");
        GiftReports.Report handled = new GiftReports.Report("h", 1, "gift", "handled-gift", 2, 0, "spam", "", now - 5000, GiftReports.STATUS_SENT);
        check(GiftReports.validate(gift(1, "handled-gift", 2, "spam", now), new ArrayList<>(Arrays.asList(handled)), now) == null, "a gift whose report was already sent can be reported again");

        // rate: 20 a day
        List<GiftReports.Report> many = new ArrayList<>();
        for (int i = 0; i < 20; i++) many.add(gift(1, "gift-" + i, 100 + i, "spam", now - 3600));
        check("report_rate_limit".equals(GiftReports.validate(gift(1, "fresh", 2, "spam", now), many, now)), "21st report in a day refused");
        check(GiftReports.validate(gift(2, "fresh", 3, "spam", now), many, now) == null, "the limit is per person");
        List<GiftReports.Report> old = new ArrayList<>();
        for (int i = 0; i < 20; i++) old.add(gift(1, "gift-" + i, 100 + i, "spam", now - GiftReports.DAY_SECONDS - 10));
        check(GiftReports.validate(gift(1, "fresh", 2, "spam", now), old, now) == null, "reports older than a day do not count");
        List<GiftReports.Report> nineteen = new ArrayList<>(many.subList(0, 19));
        check(GiftReports.validate(gift(1, "fresh", 2, "spam", now), nineteen, now) == null, "the 20th report is fine");

        // file
        List<GiftReports.Report> list = new ArrayList<>(Arrays.asList(withComment, author(4, "g", 9, "copyright", now)));
        List<GiftReports.Report> back = GiftReports.parse(GiftReports.toJson(list));
        check(back.size() == 2 && back.get(0).comment.length() == 300 && back.get(0).number == 7 && back.get(1).target.equals("author") && back.get(1).authorId == 9 && back.get(1).status.equals("queued"), "json round trip");
        try { GiftReports.parse("{}"); check(false, "must throw"); } catch (GiftFormatException e) { check(true, ""); }
        try { GiftReports.parse("nonsense"); check(false, "must throw"); } catch (GiftFormatException e) { check(true, ""); }

        LocalGiftRepository repo = new LocalGiftRepository(Files.createTempDirectory("sofnt-r").toFile());
        check(repo.readReports(1).isEmpty(), "no reports yet");
        repo.writeReports(1, list);
        check(repo.readReports(1).size() == 2 && repo.readReports(2).isEmpty(), "reports are saved per user");

        System.out.println("report tests: passed " + passed + ", failed " + failed);
        System.exit(failed == 0 ? 0 : 1);
    }
}
