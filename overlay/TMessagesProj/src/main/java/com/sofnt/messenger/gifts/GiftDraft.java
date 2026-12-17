package com.sofnt.messenger.gifts;

import java.util.ArrayList;
import java.util.List;

/** What the user has put together in the "create gift" screen, before it becomes a real gift. */
public final class GiftDraft {
    public String name = "";
    public long authorId;
    /** The author has the SoFNTgram support badge: no limit on skins. */
    public boolean supporter;
    /** Set when an existing gift is being edited: its id. Null when a new gift is made. */
    public String editingGiftId;

    /** The first skin is the standard one (the original picture of the gift), the others are additional. */
    public final List<Skin> skins = new ArrayList<>();
    public final List<ColorOption> colors = new ArrayList<>();
    public final List<PatternOption> patterns = new ArrayList<>();

    /** A skin is a complete picture or animation of the gift, not a layer over another one. */
    public static final class Skin {
        public String id;     // null for a new skin; an existing skin keeps its id when the gift is edited
        public String name;
        public byte[] data;   // PNG, GIF, WebP, TGS or RIV file
        public String format; // "PNG", "GIF", "WEBP", "TGS", "RIV", or "?" when the file is not recognised
        public boolean animated;
        /** The programmable part of an existing skin: kept as it is when the gift is edited. */
        public String extras;
        public final java.util.Map<String, byte[]> extraFiles = new java.util.LinkedHashMap<>();

        public Skin(String name, byte[] data) {
            this(null, name, data);
        }

        public Skin(String id, String name, byte[] data) {
            this.id = id;
            this.name = name;
            this.data = data;
            GiftMedia.Info info = GiftMedia.analyze(data);
            this.format = info == null ? "?" : info.type.ext.toUpperCase(java.util.Locale.ROOT);
            this.animated = info != null && info.animated;
        }

        /** The same skin (same id and name) with another picture. */
        public Skin withData(byte[] newData) {
            Skin s = new Skin(id, name, newData);
            s.extras = extras;
            s.extraFiles.putAll(extraFiles);
            return s;
        }
    }

    public static final class ColorOption {
        public final String id;   // null for a new color
        public final String name;
        public final int r, g, b;

        public ColorOption(String name, int r, int g, int b) {
            this(null, name, r, g, b);
        }

        public ColorOption(String id, String name, int r, int g, int b) {
            this.id = id;
            this.name = name;
            this.r = r;
            this.g = g;
            this.b = b;
        }
    }

    /** data == null means "no pattern". */
    public static final class PatternOption {
        public final String id;   // null for a new pattern
        public final String name;
        public final byte[] data;

        public PatternOption(String name, byte[] data) {
            this(null, name, data);
        }

        public PatternOption(String id, String name, byte[] data) {
            this.id = id;
            this.name = name;
            this.data = data;
        }
    }

    public long combinationCount() {
        return (long) skins.size() * colors.size() * patterns.size();
    }
}
