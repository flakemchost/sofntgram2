package com.sofnt.messenger.gifts;

import java.util.ArrayList;
import java.util.List;

/** What the user has put together in the "create gift" screen, before it becomes a real gift. */
public final class GiftDraft {
    public String name = "";
    public long authorId;
    /** The author has the SoFNTgram support badge: no limit on skins. */
    public boolean supporter;

    /** The first skin is the standard one (the original picture of the gift), the others are additional. */
    public final List<Skin> skins = new ArrayList<>();
    public final List<ColorOption> colors = new ArrayList<>();
    public final List<PatternOption> patterns = new ArrayList<>();

    /** A skin is a complete picture or animation of the gift, not a layer over another one. */
    public static final class Skin {
        public String name;
        public byte[] data;   // PNG or GIF file
        public boolean gif;

        public Skin(String name, byte[] data) {
            this.name = name;
            this.data = data;
            this.gif = GiftImages.isGif(data);
        }
    }

    public static final class ColorOption {
        public final String name;
        public final int r, g, b;

        public ColorOption(String name, int r, int g, int b) {
            this.name = name;
            this.r = r;
            this.g = g;
            this.b = b;
        }
    }

    /** data == null means "no pattern". */
    public static final class PatternOption {
        public final String name;
        public final byte[] data;

        public PatternOption(String name, byte[] data) {
            this.name = name;
            this.data = data;
        }
    }

    public long combinationCount() {
        return (long) skins.size() * colors.size() * patterns.size();
    }
}
