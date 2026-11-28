package com.sofnt.messenger.gifts;

import java.util.ArrayList;
import java.util.List;

/** gift.json: what a gift is. Models are skins, a skin is a complete image or animation. */
public final class Gift {
    public static final String STATUS_PUBLISHED = "published";
    public static final String STATUS_HIDDEN = "hidden";                      // hidden by moderators
    public static final String STATUS_PENDING_DELETION = "pending_deletion";  // author asked to delete
    public static final String STATUS_DELETED = "deleted";

    public String id;
    public String name;
    public long authorId;
    public long createdAt;
    public long updatedAt;
    public String status = STATUS_PUBLISHED;
    public final List<ColorEntry> colors = new ArrayList<>();
    public final List<SkinEntry> skins = new ArrayList<>();
    public final List<PatternEntry> patterns = new ArrayList<>();

    public long combinationCount() {
        return (long) skins.size() * colors.size() * patterns.size();
    }

    public static final class ColorEntry {
        public final String id;
        public final String name;
        public final int r, g, b;

        public ColorEntry(String id, String name, int r, int g, int b) {
            this.id = id;
            this.name = name;
            this.r = r;
            this.g = g;
            this.b = b;
        }
    }

    /** A line of the skin list; the card file and the "default" flag live in the skin's own info.json. */
    public static final class SkinEntry {
        public final String id;
        public final String name;
        public final String directory;

        public SkinEntry(String id, String name, String directory) {
            this.id = id;
            this.name = name;
            this.directory = directory;
        }
    }

    /** file is null for "no pattern", otherwise patterns/&lt;name&gt;.png */
    public static final class PatternEntry {
        public final String id;
        public final String name;
        public final String file;

        public PatternEntry(String id, String name, String file) {
            this.id = id;
            this.name = name;
            this.file = file;
        }
    }
}
