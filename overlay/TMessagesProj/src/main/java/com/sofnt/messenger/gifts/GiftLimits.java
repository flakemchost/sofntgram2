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

    /** Files (checked when a file is imported, not by the JSON validator). */
    public static final int PATTERN_SIDE_MAX_PX = 128;
    public static final long PATTERN_MAX_BYTES = 256L * 1024;
    public static final int CARD_SIDE_MAX_PX = 1024;
    public static final long CARD_PNG_MAX_BYTES = 3L * 1024 * 1024;
    public static final long CARD_GIF_MAX_BYTES = 8L * 1024 * 1024;
}
