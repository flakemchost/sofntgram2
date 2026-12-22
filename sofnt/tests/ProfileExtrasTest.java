import com.sofnt.messenger.profile.ProfileExtras;
public class ProfileExtrasTest {
    static void invalid(String text, boolean links) {
        try { ProfileExtras.parse(text, links); throw new AssertionError(text); }
        catch (IllegalArgumentException expected) {}
    }
    public static void main(String[] args) {
        var list = ProfileExtras.parse("https://example.org/a\r\n\n Git | https://github.com/name ", true);
        assert list.size() == 2 && list.get(0).label.equals("example.org");
        assert list.get(1).line().equals("Git | https://github.com/name");
        assert ProfileExtras.parse(list.get(0).line(), true).get(0).url.equals("https://example.org/a");
        assert ProfileExtras.parse(" 🎨 Художник\nDev", false).get(0).line().equals("🎨 Художник");
        assert ProfileExtras.parse("", false).isEmpty();
        for (String bad : new String[]{"javascript:alert(1)", "http://example.org", "https://x.com@evil.org",
                "https://", "https://a.com\\evil", "https://a.com\nB | https://a.com", "| https://a.com"})
            invalid(bad, true);
        invalid("Dev\nDev", false);
        invalid("a\u202eb", false);
        invalid("🎨".repeat(33), false);
        invalid("1\n2\n3\n4\n5\n6\n7\n8\n9", false);
        System.out.println("ProfileExtras OK");
    }
}
