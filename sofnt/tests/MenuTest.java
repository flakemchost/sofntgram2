import com.sofnt.messenger.filter.SofntBwMatrix;
import com.sofnt.messenger.menu.SofntMenuNode;
import com.sofnt.messenger.menu.SofntMenuTree;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.*;
import java.util.regex.*;

/** Checks of the settings structure and of the black and white matrix. Run with sofnt/tests/run_menu.sh <repo root> */
public class MenuTest {
    static int failed = 0;

    static void check(boolean ok, String what) {
        if (!ok) {
            failed++;
            System.out.println("FAIL: " + what);
        }
    }

    static String read(String path) throws Exception {
        return new String(Files.readAllBytes(new File(path).toPath()), StandardCharsets.UTF_8);
    }

    public static void main(String[] args) throws Exception {
        String root = args[0];
        String en = read(root + "/sofnt/strings_en.xml");
        String ru = read(root + "/sofnt/strings_ru.xml");
        String res = root + "/overlay/TMessagesProj/src/main/res/drawable-nodpi/";
        String section = read(root + "/overlay/TMessagesProj/src/main/java/com/sofnt/messenger/ui/SofntSectionActivity.java");

        List<SofntMenuNode> cats = SofntMenuTree.categories();
        check(cats.size() == 11, "11 main categories, got " + cats.size());
        String[] expected = {"profile", "protect", "design", "chats", "network", "plugins", "notify", "accounts", "data", "integrations", "about"};
        for (int i = 0; i < expected.length; i++) {
            check(cats.get(i).key.equals(expected[i]), "category order " + i);
        }

        Set<String> keys = new HashSet<>();
        Set<String> icons = new HashSet<>();
        Set<String> sections = new HashSet<>();
        int subs = 0;
        List<SofntMenuNode> all = new ArrayList<>();
        for (SofntMenuNode c : cats) {
            all.add(c);
            all.addAll(c.children());
            check(!c.children().isEmpty(), "category " + c.key + " has subcategories");
            check(c.iconName() != null && !icons.contains(c.iconName()), "category " + c.key + " has its own icon");
            icons.add(c.iconName());
        }
        for (SofntMenuNode n : all) {
            check(keys.add(n.key), "unique key " + n.key);
            check(n.iconName() != null && new File(res + n.iconName() + ".png").isFile(), "icon file for " + n.key);
            for (String name : new String[]{n.titleResName(), n.descResName()}) {
                check(en.contains("name=\"" + name + "\">") && ru.contains("name=\"" + name + "\">"), "string " + name + " in en and ru");
            }
            if (n.section != null) {
                check(sections.add(n.section), "unique section " + n.section);
                check(section.contains("case \"" + n.section + "\":"), "SofntSectionActivity handles " + n.section);
                check(n.children().isEmpty(), "a section is a leaf: " + n.key);
            }
            if (n.parent() != null) {
                subs++;
            }
        }
        check(subs >= 56, "all subcategories of the TZ are there: " + subs);

        // existing settings are reachable: every section case of the old screen is in the tree
        Matcher m = Pattern.compile("case \"([a-z_]+)\":").matcher(section);
        while (m.find()) {
            check(sections.contains(m.group(1)), "section " + m.group(1) + " is in the menu tree");
        }
        check(sections.size() == 11, "11 screens with working settings: " + sections.size());

        // Spotify / AI keys live only under Integrations (no duplicates anywhere else)
        for (SofntMenuNode n : all) {
            if (n.key.contains("spotify") || n.key.endsWith(".ai") && !n.key.startsWith("integrations")) {
                check(false, "integration outside Integrations: " + n.key);
            }
        }

        // filter matrix
        for (boolean dark : new boolean[]{true, false}) {
            float[] mx = SofntBwMatrix.build(dark);
            float[] black = SofntBwMatrix.apply(mx, 0, 0, 0);
            float[] white = SofntBwMatrix.apply(mx, 1, 1, 1);
            check(black[0] == 0f && white[0] == 1f, "black and white stay " + (dark ? "dark" : "light"));
            float[] c = SofntBwMatrix.apply(mx, 0.14f, 0.5f, 0.8f); // a blue accent
            check(Math.abs(c[0] - c[1]) < 1e-6 && Math.abs(c[1] - c[2]) < 1e-6, "result is gray");
        }
        float[] accent = {0.14f, 0.5f, 0.8f};
        float plain = 0.2126f * accent[0] + 0.7152f * accent[1] + 0.0722f * accent[2];
        float dark = SofntBwMatrix.apply(SofntBwMatrix.build(true), accent[0], accent[1], accent[2])[0];
        float light = SofntBwMatrix.apply(SofntBwMatrix.build(false), accent[0], accent[1], accent[2])[0];
        check(dark > plain, "dark theme lifts an accent: " + plain + " -> " + dark);
        check(light < plain, "light theme darkens an accent: " + plain + " -> " + light);

        if (failed == 0) {
            System.out.println("MenuTest: all passed (" + all.size() + " nodes, " + sections.size() + " working screens)");
        } else {
            System.out.println("MenuTest: " + failed + " failed");
            System.exit(1);
        }
    }
}
