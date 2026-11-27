package com.sofnt.messenger.profile;

/**
 * Phone numbers typed by the user. The number is saved and shown exactly as it was typed,
 * for example "+7 (777) 123-45-67": spaces, dashes, brackets, dots, slashes and other signs are kept.
 * Only a few things are checked: no letters, a plus only at the very start, balanced brackets,
 * and 5 to 15 digits. A number typed with digits only gets one plus in front.
 */
public final class SofntPhone {

    public static final int MIN_DIGITS = 5;
    public static final int MAX_DIGITS = 15; // E.164
    public static final int MAX_LENGTH = 40;

    private SofntPhone() {}

    /**
     * @return the number as it will be shown, or null if the text is empty or is not a phone number.
     */
    public static String normalize(String input) {
        if (input == null) {
            return null;
        }
        String s = input.replace('\u00A0', ' ').trim();
        if (s.isEmpty() || s.length() > MAX_LENGTH) {
            return null;
        }
        int digits = 0;
        int depth = 0;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c >= '0' && c <= '9') {
                digits++;
            } else if (c == '+') {
                if (i != 0) {
                    return null; // the plus is only allowed first
                }
            } else if (c == '(') {
                depth++;
            } else if (c == ')') {
                depth--;
                if (depth < 0) {
                    return null;
                }
            } else if (Character.isLetter(c) || Character.isISOControl(c) || Character.isSurrogate(c)) {
                return null; // letters, control characters, emoji
            }
            // any other sign (space, - . / , * # and so on) is kept as typed
        }
        if (depth != 0 || digits < MIN_DIGITS || digits > MAX_DIGITS) {
            return null;
        }
        return display(s);
    }

    /** Only the digits of a number, for comparing and for dialing. */
    public static String digits(String text) {
        if (text == null) {
            return "";
        }
        StringBuilder d = new StringBuilder();
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c >= '0' && c <= '9') {
                d.append(c);
            }
        }
        return d.toString();
    }

    /** What is saved (also numbers saved by earlier versions, digits only): the text to show, or null when unusable. */
    public static String fromStored(String stored) {
        return normalize(stored);
    }

    /** The text as shown: as typed; a number written with digits only gets exactly one plus. */
    public static String display(String text) {
        if (text == null || text.isEmpty()) {
            return "";
        }
        boolean onlyDigits = true;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c < '0' || c > '9') {
                onlyDigits = false;
                break;
            }
        }
        return onlyDigits ? "+" + text : text;
    }
}
