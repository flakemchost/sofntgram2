package com.sofnt.messenger.gifts;

import java.util.regex.Pattern;

/** Rules for names and ids. Names are English only: letters, dots, commas and single spaces. */
public final class GiftText {
    private GiftText() {}

    private static final Pattern NAME = Pattern.compile("[A-Za-z.,]+( [A-Za-z.,]+)*");
    private static final Pattern ID = Pattern.compile("[a-z0-9]+(-[a-z0-9]+)*");

    /** Gift, color, pattern and skin names. */
    public static boolean isValidName(String s) {
        if (s == null || s.length() > GiftLimits.NAME_MAX || !NAME.matcher(s).matches()) {
            return false;
        }
        for (int i = 0; i < s.length(); i++) {
            if (Character.isLetter(s.charAt(i))) {
                return true; // at least one letter, not only dots and commas
            }
        }
        return false;
    }

    /** Ids and folder names: lower case letters, digits and single dashes. */
    public static boolean isValidId(String s) {
        return s != null && s.length() <= GiftLimits.ID_MAX && ID.matcher(s).matches();
    }
}
