package com.sofnt.messenger.gifts;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

/** The id of a gift (it is also the part of the link: sofnt.gram/gift/&lt;id&gt;/&lt;number&gt;). It never changes after creation. */
public final class GiftSlug {
    private GiftSlug() {}

    private static final Set<String> RESERVED = new HashSet<>(Arrays.asList(
            "new", "edit", "catalog", "admin", "api", "list", "my", "gift", "gifts", "default"));

    /** "My Gift." becomes "my-gift". Never empty and never reserved. For the id of a gift. */
    public static String fromName(String name) {
        String s = raw(name);
        return s.isEmpty() || RESERVED.contains(s) ? "gift" : s;
    }

    /** Same, for ids inside a gift (skins, colors, patterns): "default" is allowed, empty becomes "item". */
    public static String part(String name) {
        String s = raw(name);
        return s.isEmpty() ? "item" : s;
    }

    private static String raw(String name) {
        StringBuilder sb = new StringBuilder();
        boolean dash = false;
        for (int i = 0; name != null && i < name.length(); i++) {
            char c = Character.toLowerCase(name.charAt(i));
            if ((c >= 'a' && c <= 'z') || (c >= '0' && c <= '9')) {
                if (dash && sb.length() > 0) {
                    sb.append('-');
                }
                dash = false;
                sb.append(c);
            } else {
                dash = true; // spaces, dots and commas separate words
            }
        }
        return cut(sb.toString(), GiftLimits.ID_MAX);
    }

    /** The first free id: base, base-2, base-3, ... */
    public static String unique(String base, Set<String> taken) {
        if (!taken.contains(base)) {
            return base;
        }
        for (int i = 2; ; i++) {
            String suffix = "-" + i;
            String candidate = cut(base, GiftLimits.ID_MAX - suffix.length()) + suffix;
            if (!taken.contains(candidate)) {
                return candidate;
            }
        }
    }

    private static String cut(String s, int max) {
        if (s.length() <= max) {
            return s;
        }
        s = s.substring(0, max);
        while (s.endsWith("-")) {
            s = s.substring(0, s.length() - 1);
        }
        return s;
    }
}
