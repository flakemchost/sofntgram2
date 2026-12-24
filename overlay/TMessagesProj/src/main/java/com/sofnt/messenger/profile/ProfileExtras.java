package com.sofnt.messenger.profile;

import java.net.URI;
import java.util.ArrayList;
import java.util.List;

/** Ordered lines shared by the editor and the profile. */
public final class ProfileExtras {
    public static final int LIMIT = 8;
    public final String label;
    public final String url;

    public enum Tool { NUMBERS, PRESENCE, TAGS }
    public final Tool tool;
    public final long target;

    public ProfileExtras(Tool tool, long target, String label) {
        this.tool = tool;
        this.target = target;
        this.label = label;
        this.url = null;
    }

    private ProfileExtras(String label, String url) {
        this.tool = null;
        this.target = 0;
        this.label = label;
        this.url = url;
    }

    public String line() {
        return url == null ? label : label + " | " + url;
    }

    public static List<ProfileExtras> parse(String text, boolean links) {
        List<ProfileExtras> rows = new ArrayList<>();
        for (String raw : text.split("\\r?\\n")) {
            String line = raw.trim();
            if (line.isEmpty()) continue;
            if (rows.size() >= LIMIT || line.length() > 1100 ||
                    line.matches(".*[\\p{Cc}\\u202a-\\u202e\\u2066-\\u2069].*")) {
                throw new IllegalArgumentException();
            }
            String name = line;
            String url = null;
            if (links) {
                int split = line.indexOf('|');
                url = line.substring(split + 1).trim();
                URI uri = URI.create(url);
                if (!"https".equalsIgnoreCase(uri.getScheme()) || uri.getHost() == null ||
                        !uri.getHost().contains(".") || uri.getRawUserInfo() != null ||
                        uri.getPort() != -1 || url.length() > 1024) throw new IllegalArgumentException();
                name = split < 0 ? uri.getHost() : line.substring(0, split).trim();
            }
            if (name.isEmpty() || name.codePointCount(0, name.length()) > 32)
                throw new IllegalArgumentException();
            for (ProfileExtras row : rows) {
                if (links ? url.equals(row.url) : name.equals(row.label)) throw new IllegalArgumentException();
            }
            rows.add(new ProfileExtras(name, url));
        }
        return rows;
    }
}
