package com.sofnt.messenger.gifts.wasm;

import java.nio.charset.StandardCharsets;
import java.util.regex.Pattern;

/** Refuses SVG that could reach outside itself: the renderer must never open a file or expand entities for a stranger's picture. */
public final class SvgCheck {
    private SvgCheck() {}

    public static final int MAX_BYTES = 128 * 1024;
    private static final Pattern FORBIDDEN = Pattern.compile(
            "<!doctype|<!entity|<\\?xml-stylesheet|@import|<\\s*([a-z0-9_.-]+:)?(image|feimage|script|foreignobject)\\b");
    // every href and url() must point inside the same file
    private static final Pattern OUTSIDE = Pattern.compile("href\\s*=\\s*(?![\"']#)|url\\s*\\(\\s*(?![\"']?#)");

    public static boolean ok(byte[] data) {
        if (data == null || data.length == 0 || data.length > MAX_BYTES) return false;
        for (byte b : data) {
            if (b == 0) return false; // UTF-16 and other encodings would hide words from this check
        }
        String s = new String(data, StandardCharsets.UTF_8).toLowerCase(java.util.Locale.ROOT);
        if (s.startsWith("\uFEFF")) s = s.substring(1);
        if (!s.trim().startsWith("<") || s.contains("\\")) return false; // backslash: CSS escapes
        int enc = s.indexOf("encoding=");
        if (enc >= 0 && !s.startsWith("utf-8", enc + 10)) return false;
        return s.contains("<svg") && !FORBIDDEN.matcher(s).find() && !OUTSIDE.matcher(s).find();
    }
}
