package com.sofnt.messenger.gifts;

import java.util.Locale;

/**
 * "How rare" figures for the gift sheet, like the percents next to model, pattern and backdrop in Telegram.
 * Every combination of a gift is equally likely, so an option that is one of N has a share of 100 / N percent.
 */
public final class GiftRarity {
    private GiftRarity() {}

    /** Share of one option among {@code options} options, as text: "33%", "2.8%", "0.5%". */
    public static String percent(int options) {
        if (options <= 0) {
            return "0%";
        }
        double p = 100.0 / options;
        if (p >= 10) {
            return Math.round(p) + "%";
        }
        String t = String.format(Locale.US, "%.1f", p);
        if (t.endsWith(".0")) {
            t = t.substring(0, t.length() - 2);
        }
        if (t.equals("0")) {
            return "<0.1%";
        }
        return t + "%";
    }
}
