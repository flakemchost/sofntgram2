package com.sofnt.messenger.gifts;

/** A gift file (gift.json, info.json, numbers.json, gifts.json) is broken or has the wrong shape. */
public class GiftFormatException extends Exception {
    public GiftFormatException(String message) {
        super(message);
    }
}
