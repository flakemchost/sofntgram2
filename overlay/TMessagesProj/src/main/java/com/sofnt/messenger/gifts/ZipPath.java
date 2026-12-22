package com.sofnt.messenger.gifts;

import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** One reading of the name of a zip entry, used for every entry before anything else is decided about it. */
public final class ZipPath {
    private ZipPath() {}

    public static final int MAX_NAME_BYTES = 255;
    public static final int MAX_SEGMENTS = 8;

    /**
     * Backslashes are separators and "." segments are dropped ("./gift.json" is "gift.json"). A name is refused (null) when it
     * is empty, has a control character, is longer than 255 bytes, is absolute, has an empty or ".." segment, a segment with
     * ':' (a drive letter or a stream name on Windows), or more than 8 segments. A folder keeps its trailing '/'.
     */
    public static String canonical(String raw) {
        if (raw == null || raw.isEmpty() || raw.length() > MAX_NAME_BYTES) return null; // a char is at least one byte
        String name = raw.replace('\\', '/');
        if (name.getBytes(StandardCharsets.UTF_8).length > MAX_NAME_BYTES) return null;
        for (int i = 0; i < name.length(); i++) {
            char c = name.charAt(i);
            if (c < ' ' || c == 0x7F) return null;
        }
        final boolean folder = name.endsWith("/");
        String[] parts = name.split("/", -1);
        List<String> kept = new ArrayList<>();
        for (int i = 0; i < parts.length; i++) {
            String p = parts[i];
            if (p.isEmpty()) {
                if (folder && i == parts.length - 1) continue;
                return null; // a leading or a doubled '/'
            }
            if (p.equals(".")) continue;
            if (p.equals("..") || p.indexOf(':') >= 0) return null;
            kept.add(p);
        }
        if (kept.isEmpty() || kept.size() > MAX_SEGMENTS) return null;
        return String.join("/", kept) + (folder ? "/" : "");
    }

    /** Two names with the same key are one file: Unicode normalization and letter case do not make a new name. */
    public static String key(String canonical) {
        return Normalizer.normalize(canonical, Normalizer.Form.NFC).toLowerCase(Locale.ROOT);
    }
}
