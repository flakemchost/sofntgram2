package com.sofnt.messenger.gifts;

/** Limits of the gift system. Checked by the validator and, later, by the editor and the server. */
public final class GiftLimits {
    private GiftLimits() {}

    public static final int NAME_MAX = 40;
    public static final int ID_MAX = 48;

    /** Regular users: 1 default skin + up to 9 more. Supporters have no limit. */
    public static final int MAX_SKINS_REGULAR = 10;

    /** Technical limits (the number N of combinations is not limited by the design, these only protect the phone and the server). */
    public static final int MAX_COLORS = 1000;
    public static final int MAX_PATTERNS = 1000;
    public static final int MAX_SKINS_TECHNICAL = 1000;
    public static final long MAX_COMBINATIONS = 5_000_000L;

    /**
     * Whole gift: all pictures together. A regular user can have up to 10 skins of 16 MB, so the total is capped well below that;
     * supporters have no limit on skins and get more room.
     */
    public static final long MAX_GIFT_BYTES_REGULAR = 96L * 1024 * 1024;
    public static final long MAX_GIFT_BYTES_SUPPORTER = 384L * 1024 * 1024;

    /** Largest file that is read when somebody picks one (the sizes per format are in GiftMedia). */
    public static final long MEDIA_READ_MAX_BYTES = GiftMedia.MAX_BYTES_IMAGE;

    /** Patterns (small PNG pictures). The pictures of skins are checked by GiftMedia. */
    public static final int PATTERN_SIDE_MAX_PX = 128;
    public static final long PATTERN_MAX_BYTES = 256L * 1024;
}
