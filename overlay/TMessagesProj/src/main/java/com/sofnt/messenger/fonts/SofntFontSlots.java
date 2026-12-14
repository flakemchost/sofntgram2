package com.sofnt.messenger.fonts;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * FR-21, pure logic (no Android): which Telegram font belongs to which of our four slots, the check of a font file header,
 * and the text form in which the chosen fonts are kept in the setting SofntKeys.CUSTOM_FONT ("slot<TAB>name" per line).
 */
public final class SofntFontSlots {
    private SofntFontSlots() {}

    public static final String REGULAR = "regular";
    public static final String BOLD = "bold";
    public static final String ITALIC = "italic";
    public static final String MONO = "mono";
    public static final String[] ALL = {REGULAR, BOLD, ITALIC, MONO};

    /** Biggest font file we accept. */
    public static final long MAX_BYTES = 16L * 1024 * 1024;

    /** Slot that replaces the font Telegram loads from the given asset path, null when the asset is not replaced. */
    public static String slotForAsset(String assetPath) {
        if (assetPath == null) {
            return null;
        }
        switch (assetPath) {
            case "fonts/rregular.ttf":
                return REGULAR;
            case "fonts/rmedium.ttf":
            case "fonts/rextrabold.ttf":
                return BOLD;
            case "fonts/ritalic.ttf":
            case "fonts/rmediumitalic.ttf":
                return ITALIC;
            case "fonts/rmono.ttf":
                return MONO;
            default:
                return null;
        }
    }

    public static boolean isSlot(String slot) {
        for (String s : ALL) {
            if (s.equals(slot)) {
                return true;
            }
        }
        return false;
    }

    /** Name of the file in which our copy of the font of a slot is kept. */
    public static String fileName(String slot) {
        return "font_" + slot + ".bin";
    }

    /** True when the first bytes look like TrueType / OpenType / TrueType collection (WOFF is not supported by Android). */
    public static boolean isFontHeader(byte[] head, int length) {
        if (head == null || length < 4) {
            return false;
        }
        int a = head[0] & 0xFF, b = head[1] & 0xFF, c = head[2] & 0xFF, d = head[3] & 0xFF;
        if (a == 0 && b == 1 && c == 0 && d == 0) {
            return true; // TrueType
        }
        String tag = "" + (char) a + (char) b + (char) c + (char) d;
        return tag.equals("OTTO") || tag.equals("true") || tag.equals("ttcf");
    }

    /** Name for the list: no control characters, no tabs or line breaks, at most 60 characters, never empty. */
    public static String cleanName(String name) {
        if (name == null) {
            return "font";
        }
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < name.length() && sb.length() < 60; i++) {
            char ch = name.charAt(i);
            sb.append(Character.isISOControl(ch) ? ' ' : ch);
        }
        String s = sb.toString().trim();
        return s.isEmpty() ? "font" : s;
    }

    public static String encode(Map<String, String> names) {
        StringBuilder sb = new StringBuilder();
        for (String slot : ALL) {
            String n = names.get(slot);
            if (n != null) {
                sb.append(slot).append('\t').append(cleanName(n)).append('\n');
            }
        }
        return sb.toString();
    }

    public static Map<String, String> decode(String text) {
        Map<String, String> out = new LinkedHashMap<>();
        if (text == null || text.isEmpty()) {
            return out;
        }
        for (String line : text.split("\n")) {
            int tab = line.indexOf('\t');
            if (tab > 0) {
                String slot = line.substring(0, tab);
                if (isSlot(slot)) {
                    out.put(slot, cleanName(line.substring(tab + 1)));
                }
            }
        }
        return out;
    }
}
