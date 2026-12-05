package com.sofnt.messenger.theme;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * FR-50: the 4.5:1 check of the editor. After a color is changed, every text key whose background we know is measured against it;
 * a pair below the limit is reported with a color that fixes it (SofntPalette.ensureContrast, the same function the palette uses).
 */
public final class SofntContrast {
    private SofntContrast() {}

    public static final class Issue {
        public String textKey;
        public String backgroundKey;
        public double ratio;
        /** the limit this pair is measured against: 4.5 for text, 3 for the accent marks (links, blue text), like the palette */
        public double limit = SofntPalette.TEXT_CONTRAST;
        public int textColor;
        public int backgroundColor;
        /** the nearest text color of the same hue that passes */
        public int suggested;
    }

    /** text key, background key */
    private static final String[][] PAIRS = {
            {"windowBackgroundWhiteBlackText", "windowBackgroundWhite"},
            {"windowBackgroundWhiteGrayText", "windowBackgroundWhite"},
            {"windowBackgroundWhiteBlueText", "windowBackgroundWhite"},
            {"windowBackgroundWhiteBlueHeader", "windowBackgroundWhite"},
            {"actionBarDefaultTitle", "actionBarDefault"},
            {"actionBarDefaultSubtitle", "actionBarDefault"},
            {"chats_name", "windowBackgroundWhite"},
            {"chats_message", "windowBackgroundWhite"},
            {"chats_date", "windowBackgroundWhite"},
            {"chat_messageTextIn", "chat_inBubble"},
            {"chat_messageTextOut", "chat_outBubble"},
            {"chat_messageLinkIn", "chat_inBubble"},
            {"chat_messageLinkOut", "chat_outBubble"},
            {"chat_inTimeText", "chat_inBubble"},
            {"chat_outTimeText", "chat_outBubble"},
            {"chat_messagePanelText", "chat_messagePanelBackground"},
            {"chat_messagePanelHint", "chat_messagePanelBackground"},
            {"dialogTextBlack", "dialogBackground"},
            {"dialogTextGray", "dialogBackground"},
            {"chats_actionIcon", "chats_actionBackground"},
            {"chats_unreadCounterText", "chats_unreadCounter"},
    };

    /** Every failing pair of the colors (full map as Telegram gets it). Pairs with a missing key are skipped. */
    public static List<Issue> check(Map<String, Integer> colors) {
        List<Issue> out = new ArrayList<>();
        for (String[] p : PAIRS) {
            Issue i = pair(colors, p[0], p[1]);
            if (i != null) {
                out.add(i);
            }
        }
        return out;
    }

    /** Failing pairs that involve the key (as text or as background): for the warning under one edited color. */
    public static List<Issue> checkKey(Map<String, Integer> colors, String key) {
        List<Issue> out = new ArrayList<>();
        for (String[] p : PAIRS) {
            if (p[0].equals(key) || p[1].equals(key)) {
                Issue i = pair(colors, p[0], p[1]);
                if (i != null) {
                    out.add(i);
                }
            }
        }
        return out;
    }

    private static Issue pair(Map<String, Integer> colors, String textKey, String bgKey) {
        Integer t = colors.get(textKey), b = colors.get(bgKey);
        if (t == null || b == null) {
            return null;
        }
        int bg = 0xFF000000 | b;
        int fg = flatten(t, bg);
        double ratio = SofntPalette.contrast(fg, bg);
        double limit = isMark(textKey) ? SofntPalette.MARK_CONTRAST : SofntPalette.TEXT_CONTRAST;
        if (ratio >= limit) {
            return null;
        }
        Issue i = new Issue();
        i.textKey = textKey;
        i.backgroundKey = bgKey;
        i.ratio = ratio;
        i.limit = limit;
        i.textColor = t;
        i.backgroundColor = b;
        i.suggested = SofntPalette.ensureContrast(fg, bg, limit);
        return i;
    }

    /** Accent-colored text (links, blue text) is held to 3:1, as SofntPalette does when it generates it; all other text to 4.5:1. */
    private static boolean isMark(String textKey) {
        return textKey.contains("Blue") || textKey.contains("Link");
    }

    /** A text color with alpha is measured as it looks over its background. */
    private static int flatten(int fg, int bg) {
        int a = (fg >>> 24) & 0xFF;
        return a == 0xFF ? fg : SofntPalette.mix(bg, 0xFF000000 | fg, a / 255f);
    }

    /** Puts the suggested colors into the colors map (the fix of "fix it"). Returns the number of keys changed. */
    public static int fix(Map<String, Integer> target, List<Issue> issues) {
        int n = 0;
        for (Issue i : issues) {
            target.put(i.textKey, i.suggested);
            n++;
        }
        return n;
    }
}
