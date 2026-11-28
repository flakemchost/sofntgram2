package com.sofnt.messenger.gifts;

/** One gift in somebody's collection: a gift plus the combination and the number it has. */
public final class GiftInstance {
    public final String giftId;
    public final Combo combo;
    public final int number;
    public final long addedAt;

    public GiftInstance(String giftId, Combo combo, int number, long addedAt) {
        this.giftId = giftId;
        this.combo = combo;
        this.number = number;
        this.addedAt = addedAt;
    }

    public GiftInstance with(Combo newCombo, int newNumber) {
        return new GiftInstance(giftId, newCombo, newNumber, addedAt);
    }
}
