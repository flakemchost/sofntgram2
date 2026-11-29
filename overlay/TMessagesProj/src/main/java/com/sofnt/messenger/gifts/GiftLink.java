package com.sofnt.messenger.gifts;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Gift links. Two kinds are accepted in the "add gift" field and by the link patch:
 *  - SoFntGram: https://sofnt.gram/gift/&lt;id&gt;/&lt;number&gt; (one variant), or https://sofnt.gram/gift/&lt;id&gt; (the gift itself, number is 0)
 *  - Telegram collectible gift: https://t.me/nft/&lt;Name&gt;-&lt;number&gt; (and tg://nft?slug=&lt;Name&gt;-&lt;number&gt;)
 */
public final class GiftLink {
    public enum Kind {SOFNT, TELEGRAM}

    public final Kind kind;
    public final String slug;   // SoFntGram: gift id (lower case); Telegram: name part, case kept
    public final int number;    // 0 when the link has no number (the gift itself)

    private GiftLink(Kind kind, String slug, int number) {
        this.kind = kind;
        this.slug = slug;
        this.number = number;
    }

    private static final Pattern SOFNT = Pattern.compile("^(?:https?://)?sofnt\\.gram/gift/([A-Za-z0-9-]{1,48})(?:/(\\d{1,9}))?/?$", Pattern.CASE_INSENSITIVE);
    private static final Pattern TG_WEB = Pattern.compile("^(?:https?://)?(?:t|telegram)\\.me/nft/([A-Za-z][A-Za-z0-9]*)-(\\d{1,9})/?$", Pattern.CASE_INSENSITIVE);
    private static final Pattern TG_APP = Pattern.compile("^tg://nft\\?slug=([A-Za-z][A-Za-z0-9]*)-(\\d{1,9})$", Pattern.CASE_INSENSITIVE);

    /** @return the parsed link, or null when the text is not a gift link or the number is not valid (numbers start at 1) */
    public static GiftLink parse(String text) {
        if (text == null) {
            return null;
        }
        String t = text.trim();
        Matcher m = SOFNT.matcher(t);
        if (m.matches()) {
            String slug = m.group(1).toLowerCase(Locale.ROOT);
            int n = m.group(2) == null ? 0 : number(m.group(2));
            boolean fine = (m.group(2) == null || n >= 1) && GiftText.isValidId(slug); // an explicit number starts at 1
            return fine ? new GiftLink(Kind.SOFNT, slug, n) : null;
        }
        m = TG_WEB.matcher(t);
        if (!m.matches()) {
            m = TG_APP.matcher(t);
            if (!m.matches()) {
                return null;
            }
        }
        int n = number(m.group(2));
        return n >= 1 ? new GiftLink(Kind.TELEGRAM, m.group(1), n) : null;
    }

    private static int number(String digits) {
        try {
            return Integer.parseInt(digits);
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    /** The link of the gift itself, without a number. */
    public static String sofntGiftUrl(String giftId) {
        return "https://sofnt.gram/gift/" + giftId;
    }

    public static String sofntUrl(String giftId, int number) {
        return "https://sofnt.gram/gift/" + giftId + "/" + number;
    }
}
