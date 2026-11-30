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

    public SkinInfo(String id, String name, boolean isDefault, String cardFile, String cardType) {
        this.id = id;
        this.name = name;
        this.isDefault = isDefault;
        this.cardFile = cardFile;
        this.cardType = cardType;
    }
}
