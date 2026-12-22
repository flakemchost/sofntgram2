package com.sofnt.messenger.gifts;

/**
 * org.json parses nested objects by recursion, so a deeply nested file of a stranger ends in a StackOverflowError,
 * which catch (Exception) does not catch. This looks at the nesting without recursion, before the parser does.
 *
 * It follows the lexing of Android's org.json.JSONTokener (libcore, json/src/main/java/org/json/JSONTokener.java):
 *  - white space is only tab, line feed, carriage return and space; every other character is part of a literal
 *    (the tokener of JSON-java also skips the other control characters, so the two disagree on them);
 *  - a quote opens a string only where a value can start, anywhere else it is an ordinary character of a literal;
 *  - comments are  // and # up to the end of the line, and /* up to the first *&#47;  (they do not nest);
 *  - a byte order mark is dropped at the very start only.
 * Input in which the parsers disagree (a control character outside a string) is refused, as it cannot be counted
 * the same way for all of them. Valid JSON never has one.
 * Scanning stops when the first value is closed: the tokener does not read what follows it.
 */
public final class JsonGuard {
    private JsonGuard() {}

    /** The gift files need about 4 levels. */
    public static final int MAX_DEPTH = 32;
    /** Lottie animations (.tgs) nest groups much deeper. */
    public static final int MAX_DEPTH_MEDIA = 128;

    /** @return true when the text nests deeper than maxDepth, or when its nesting is ambiguous */
    public static boolean tooDeep(String json, int maxDepth) {
        if (json == null) return false;
        int depth = 0;
        boolean valueCanStart = true;
        boolean afterEquals = false; // for "=>"
        final int n = json.length();
        int i = n > 0 && json.charAt(0) == '\uFEFF' ? 1 : 0;
        for (; i < n; i++) {
            final char c = json.charAt(i);
            if (c == ' ' || c == '\t' || c == '\n' || c == '\r') continue;
            if (c < ' ') return true; // ambiguous
            final char next = i + 1 < n ? json.charAt(i + 1) : 0;
            if (c == '#' || (c == '/' && next == '/')) {
                while (i + 1 < n && json.charAt(i + 1) != '\n' && json.charAt(i + 1) != '\r') i++;
            } else if (c == '/' && next == '*') {
                int end = json.indexOf("*/", i + 2);
                if (end < 0) return false; // "Unterminated comment": the parser fails here, nothing after it is read
                i = end + 1;
            } else if ((c == '"' || c == '\'') && valueCanStart) {
                for (i++; i < n && json.charAt(i) != c; i++) {
                    if (json.charAt(i) == '\\') i++;
                }
                valueCanStart = false;
                afterEquals = false;
            } else if (c == '{' || c == '[') {
                if (++depth > maxDepth) return true;
                valueCanStart = true;
                afterEquals = false;
            } else if (c == '}' || c == ']') {
                if (depth <= 1) return false; // the first value is closed (or a stray closer: the parser fails)
                depth--;
                valueCanStart = false;
                afterEquals = false;
            } else if (c == ',' || c == ':' || c == ';') {
                valueCanStart = true;
                afterEquals = false;
            } else if (c == '=') {
                valueCanStart = true;
                afterEquals = true;
            } else if (c == '>' && afterEquals) {
                afterEquals = false; // the arrow of "=>", a value can still start
            } else {
                valueCanStart = false; // part of a literal
                afterEquals = false;
            }
        }
        return false;
    }
}
