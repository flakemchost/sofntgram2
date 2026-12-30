package com.sofnt.messenger.menu;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * The structure of the SoFntGram settings: category -> subcategory. Pure Java (no Android classes), so the structure is checked by sofnt/tests/MenuTest.java.
 *
 * To fill a subcategory with a new feature: give it a section id here (third argument of sub) and add a case for that id in SofntSectionActivity.
 * Without a section the subcategory opens an empty screen. To give a subcategory its own icon, pass the drawable name as a third argument of sub
 * (until then it shows the icon of its category). Strings are sofnt_menu_<key with dots as underscores>_title / _desc in sofnt/strings_*.xml.
 */
public final class SofntMenuTree {
    private SofntMenuTree() {}

    private static final List<SofntMenuNode> CATEGORIES;

    static {
        List<SofntMenuNode> categories = new ArrayList<>();
        categories.add(cat("profile", "sofnt_cat_profile",
                sub("profile.mydata", "profile_mydata"),
                sub("profile.gifts", "profile_gifts", "sofnt_sub_gifts"),
                sub("profile.balances", "profile_balances"),
                sub("profile.look", "profile_look"),
                sub("profile.card", null),
                sub("profile.community", null)));
        categories.add(cat("protect", "sofnt_cat_protect",
                sub("protect.lock", null),
                sub("protect.chats", null),
                sub("protect.folders", null),
                sub("protect.duress", null),
                sub("protect.privacy", "protect_privacy"),
                sub("protect.auto", "protect_auto")));
        categories.add(cat("design", "sofnt_cat_design",
                sub("design.themes", "design_themes"),
                sub("design.fonts", "design_fonts"),
                sub("design.bubbles", "design_bubbles"),
                sub("design.animations", "design_animations"),
                sub("design.wallpapers", "design_wallpapers"),
                sub("design.parallax", "design_parallax"),
                sub("design.sidebar", null),
                sub("design.profiles", null),
                sub("design.statusbar", "design_statusbar"),
                sub("design.editor", null),
                sub("design.generator", null),
                sub("design.reactive", "design_reactive"),
                sub("design.colorfilter", "design_filter")));
        categories.add(cat("chats", "sofnt_cat_chats",
                sub("chats.organize", null),
                sub("chats.messages", null),
                sub("chats.translate", null),
                sub("chats.reactions", "chats_reactions"),
                sub("chats.archive", null),
                sub("chats.coder", null),
                sub("chats.smart", null)));
        categories.add(cat("network", "sofnt_cat_network",
                sub("network.online", null),
                sub("network.history", null),
                sub("network.connection", "net_connection")));
        categories.add(cat("plugins", "sofnt_cat_plugins",
                sub("plugins.manager", null),
                sub("plugins.etg", null),
                sub("plugins.macros", null),
                sub("plugins.automation", null),
                sub("plugins.assistant", null),
                sub("plugins.counters", null)));
        categories.add(cat("notify", "sofnt_cat_notify",
                sub("notify.notifications", null),
                sub("notify.sounds", null),
                sub("notify.uisounds", null),
                sub("notify.music", null)));
        categories.add(cat("accounts", "sofnt_cat_accounts",
                sub("accounts.manage", null),
                sub("accounts.info", null)));
        categories.add(cat("data", "sofnt_cat_data",
                sub("data.backup", "data_backup"),
                sub("data.server", null),
                sub("data.profilesync", null),
                sub("data.devices", null)));
        categories.add(cat("integrations", "sofnt_cat_integrations",
                sub("integrations.music", "integrations_music"),
                sub("integrations.ai", null),
                sub("integrations.heroku", null),
                sub("integrations.channelbot", null)));
        categories.add(cat("about", "sofnt_cat_about",
                sub("about.info", "about_info"),
                sub("about.updates", null),
                sub("about.dev", null)));
        CATEGORIES = Collections.unmodifiableList(categories);
    }

    private static SofntMenuNode cat(String key, String icon, SofntMenuNode... subs) {
        SofntMenuNode node = new SofntMenuNode(key, icon, null);
        for (SofntMenuNode s : subs) {
            node.add(s);
        }
        return node;
    }

    private static SofntMenuNode sub(String key, String section) {
        return new SofntMenuNode(key, null, section);
    }

    /** A subcategory with an icon of its own. */
    @SuppressWarnings("unused")
    private static SofntMenuNode sub(String key, String section, String icon) {
        return new SofntMenuNode(key, icon, section);
    }

    public static List<SofntMenuNode> categories() {
        return CATEGORIES;
    }

    /** The invisible root: its children are the main categories. */
    public static SofntMenuNode root() {
        SofntMenuNode root = new SofntMenuNode("root", null, null);
        for (SofntMenuNode c : CATEGORIES) {
            root.add(c);
        }
        return root;
    }

    public static SofntMenuNode findByKey(String key) {
        for (SofntMenuNode c : CATEGORIES) {
            if (c.key.equals(key)) {
                return c;
            }
            for (SofntMenuNode s : c.children()) {
                if (s.key.equals(key)) {
                    return s;
                }
            }
        }
        return null;
    }

    public static SofntMenuNode findBySection(String section) {
        for (SofntMenuNode c : CATEGORIES) {
            for (SofntMenuNode s : c.children()) {
                if (section.equals(s.section)) {
                    return s;
                }
            }
        }
        return null;
    }
}
