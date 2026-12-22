import com.sofnt.messenger.appearance.BarStyle;

public final class BarStyleTest {
    static void check(boolean ok) {
        if (!ok) throw new AssertionError();
    }
    public static void main(String[] args) {
        for (String raw : new String[]{null, "", "{}", "not JSON", "{\"mode\":1,\"tone\":0}",
                "{\"mode\":3,\"tone\":0,\"first\":1,\"second\":0}",
                "{\"mode\":1,\"tone\":-1,\"first\":1,\"second\":0}"}) {
            BarStyle s = BarStyle.parse(raw);
            check(s.mode == BarStyle.STOCK && s.dark(true) && !s.dark(false));
        }
        BarStyle s = new BarStyle();
        s.mode = BarStyle.SOLID;
        s.first = 0xffffff;
        s.second = 0;
        s = BarStyle.parse(s.encode());
        check(s.dark(false) && s.first == -1 && s.second == 0xff000000);
        s.first = s.second;
        check(!s.dark(true));
        s.mode = BarStyle.GRADIENT;
        s.second = 0xff123456;
        check(!s.dark(true));
        s.first = s.second = 0xffeeeeee;
        check(s.dark(false));
        s.tone = BarStyle.LIGHT;
        check(!BarStyle.parse(s.encode()).dark(true));
        s.tone = BarStyle.DARK;
        s.first = s.second = 0xff000000;
        check(BarStyle.parse(s.encode()).dark(false));
        check(BarStyle.parse(s.encode() + new String(new char[256])).mode == BarStyle.STOCK);
        System.out.println("BarStyleTest passed");
    }
}
