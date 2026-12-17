package com.sofnt.messenger.gifts;

/** info.json inside a skin folder. */
public final class SkinInfo {
    public static final String TYPE_IMAGE = "image";          // card.png
    public static final String TYPE_ANIMATION = "animation";  // card.gif, an animated card.webp, card.tgs
    public static final String TYPE_RIVE = "rive";            // card.riv

    public final String id;
    public final String name;
    public final boolean isDefault;
    public final String cardFile;
    public final String cardType;

    /** The optional "scene", "runtime", "colors" and "params" of info.json as a JSON object, null for an old skin. See GiftScript. */
    public final String extras;

    public SkinInfo(String id, String name, boolean isDefault, String cardFile, String cardType) {
        this(id, name, isDefault, cardFile, cardType, null);
    }

    public SkinInfo(String id, String name, boolean isDefault, String cardFile, String cardType, String extras) {
        this.extras = extras;
        this.id = id;
        this.name = name;
        this.isDefault = isDefault;
        this.cardFile = cardFile;
        this.cardType = cardType;
    }
}
