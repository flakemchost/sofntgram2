package com.sofnt.messenger.profile;

/**
 * Phone numbers typed by the user. Accepts the usual ways of writing a number
 * ("+7 (777) 123-45-67", "8-777-123-45-67", "77771234567") and stores only the digits.
 * The plus sign is added when the number is shown, so it can never be doubled.
 */
public final class SofntPhone {

    public static final int MIN_DIGITS = 5;
    public static final int MAX_DIGITS = 15; // E.164

    private SofntPhone() {}

    /**
     * @return the digits of a valid number, or null if the text is empty or is not a phone number:
     * a letter or another character, a plus anywhere but the very start, unbalanced brackets, a wrong number of digits.
     */
    public static String normalize(String input) {
        if (input == null) {
            return null;
        }
        String s = input.trim();
        if (s.isEmpty()) {
            return null;
        }
        StringBuilder digits = new StringBuilder();
        int depth = 0;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c >= '0' && c <= '9') {
                digits.append(c);
            } else if (c == '+') {
                if (i != 0) {
                    return null; // the plus is only allowed first
                }
            } else if (c == '(') {
                depth++;
                if (depth > 1) {
                    return null; // no nested brackets
                }
            } else if (c == ')') {
                depth--;
                if (depth < 0) {
                    return null;
                }
            } else if (c == '-' || c == ' ' || c == '\u00A0') {
                // separators are dropped
            } else {
                return null; // letters and any other symbol
            }
        }
        if (depth != 0) {
            return null;
        }
        String d = digits.toString();
        if (d.startsWith("00")) {
            d = d.substring(2); // 0049... is the same as +49...
        }
        return d.length() >= MIN_DIGITS && d.length() <= MAX_DIGITS ? d : null;
    }

    /** Numbers saved by earlier versions (digits only, maybe with a plus): returns clean digits or null when unusable. */
    public static String fromStored(String stored) {
        if (stored == null) {
            return null;
        }
        StringBuilder d = new StringBuilder();
        for (int i = 0; i < stored.length(); i++) {
            char c = stored.charAt(i);
            if (c >= '0' && c <= '9') {
                d.append(c);
            }
        }
        return d.length() >= MIN_DIGITS && d.length() <= MAX_DIGITS ? d.toString() : null;
    }

    /** The number as text: always exactly one plus. */
    public static String display(String digits) {
        if (digits == null || digits.isEmpty()) {
            return "";
        }
        String d = digits.startsWith("+") ? digits.substring(1) : digits;
        return "+" + d;
    }
}
