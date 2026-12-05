package com.sofnt.messenger.theme;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeSet;

/**
 * FR-50: the color keys the editor shows, sorted into the nine groups of the screen. The key list is the one that Telegram's own dark
 * theme defines (SofntDarkBase, 519 keys) plus the keys of the palette, so every key that can be edited really exists in the theme loader.
 * Pure Java.
 */
public final class SofntColorKeys {
    private SofntColorKeys() {}

    public static final String MAIN = "main";
    public static final String PANELS = "panels";
    public static final String TEXT = "text";
    public static final String BUTTONS = "buttons";
    public static final String CHATS = "chats";
    public static final String MESSAGES = "messages";
    public static final String LINKS = "links";
    public static final String DIVIDERS = "dividers";
    public static final String HELPERS = "helpers";

    public static final String[] GROUPS = {MAIN, PANELS, TEXT, BUTTONS, CHATS, MESSAGES, LINKS, DIVIDERS, HELPERS};

    private static List<String> all;

    /** All editable keys, sorted by name. */
    public static synchronized List<String> all() {
        if (all == null) {
            TreeSet<String> set = new TreeSet<>(SofntDarkBase.colors().keySet());
            set.addAll(SofntPalette.derive(SofntFTheme.DARK, 0xFF3390EC, null, null).keySet());
            List<String> out = new ArrayList<>();
            for (String k : set) {
                if (SofntFTheme.validKey(k) && !k.startsWith("key_")) {
                    out.add(k);
                }
            }
            all = out;
        }
        return all;
    }

    /** The group of a key. Order of the tests matters: the more specific word wins. */
    public static String groupOf(String key) {
        String k = key.toLowerCase(Locale.ROOT);
        if (k.contains("link") || k.contains("url") || k.contains("mention") || k.contains("hashtag")) return LINKS;
        if (k.contains("divider") || k.contains("shadow") || k.contains("separator") || k.contains("border") || k.contains("line") && !k.contains("online") && !k.contains("outline")) return DIVIDERS;
        if (k.startsWith("chat_in") || k.startsWith("chat_out") || k.startsWith("chat_message") && !k.contains("panel")
                || k.startsWith("chat_reply") || k.startsWith("chat_forward") || k.startsWith("chat_service") || k.contains("bubble")) return MESSAGES;
        if (k.startsWith("chats_")) return CHATS;
        if (k.contains("button") || k.contains("switch") || k.contains("checkbox") || k.contains("radio") || k.contains("slider") || k.contains("fab")
                || k.startsWith("featuredstickers") || k.contains("actionbackground") || k.contains("send") && !k.contains("sender")) return BUTTONS;
        if (k.startsWith("actionbar") || k.contains("panel") || k.startsWith("dialogbackground") || k.startsWith("dialog") && k.contains("background")
                || k.startsWith("avatar_background") || k.contains("toolbar") || k.startsWith("player_background") || k.startsWith("undo_background")) return PANELS;
        if (k.contains("text") || k.contains("title") || k.contains("name") || k.contains("hint") || k.contains("header") || k.contains("subtitle")) return TEXT;
        if (k.startsWith("windowbackground") || k.equals("chat_wallpaper") || k.contains("accent") || k.startsWith("chat_wallpaper") || k.contains("background")) return MAIN;
        return HELPERS;
    }

    /** Keys of one group, optionally filtered by a part of the name (case, spaces and underscores do not matter: "chat in bubble" finds chat_inBubble). */
    public static List<String> keys(String group, String query) {
        String q = flat(query);
        List<String> out = new ArrayList<>();
        for (String k : all()) {
            if ((group == null || groupOf(k).equals(group)) && (q.isEmpty() || flat(k).contains(q))) {
                out.add(k);
            }
        }
        return out;
    }

    private static String flat(String s) {
        return s == null ? "" : s.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
    }

    public static Map<String, Integer> counts() {
        Map<String, Integer> m = new LinkedHashMap<>();
        for (String g : GROUPS) {
            m.put(g, 0);
        }
        for (String k : all()) {
            String g = groupOf(k);
            m.put(g, m.get(g) + 1);
        }
        return m;
    }
}
