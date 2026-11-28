package com.sofnt.messenger.profile;

import com.sofnt.messenger.profile.localdata.ProfileData;
import com.sofnt.messenger.profile.localdata.ProfileDataStore;

import org.telegram.messenger.UserConfig;
import org.telegram.messenger.utils.tlutils.AmountUtils;
import org.telegram.tgnet.tl.TL_stars;

import android.text.SpannableStringBuilder;
import android.text.Spanned;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * FR-3, FR-4, FR-5: what the screens SHOW for Stars, Gram/TON and the number of gifts.
 * Display only: payments, gift sending and every "is there enough" check keep using Telegram's real balance.
 * Stars and TON never leave the device (see ProfileData). A null / unset value means "show the real one".
 */
public final class SofntBalances {

    private SofntBalances() {}

    private static ProfileData own(int account) {
        return ProfileDataStore.getOwn(UserConfig.getInstance(account).getClientUserId());
    }

    /** True when the screen must draw a value even though Telegram's own balance is empty or not loaded yet. */
    public static boolean hasStars(int account) {
        return own(account).stars != null;
    }

    public static boolean hasTon(int account) {
        return parseTon(own(account).tonBalance) != null;
    }

    public static TL_stars.StarsAmount stars(int account, TL_stars.StarsAmount real) {
        Long fake = own(account).stars;
        if (fake == null) {
            return real;
        }
        TL_stars.TL_starsAmount a = new TL_stars.TL_starsAmount();
        a.amount = Math.max(0, fake);
        a.nanos = 0;
        return a;
    }

    public static TL_stars.StarsAmount ton(int account, TL_stars.StarsAmount real) {
        Long nano = parseTon(own(account).tonBalance);
        if (nano == null) {
            return real;
        }
        TL_stars.TL_starsTonAmount a = new TL_stars.TL_starsTonAmount();
        a.amount = nano;
        return a;
    }

    /** Same as ton() for the places that work with AmountUtils.Amount. */
    public static AmountUtils.Amount tonAmount(int account, AmountUtils.Amount real) {
        Long nano = parseTon(own(account).tonBalance);
        return nano == null ? real : AmountUtils.Amount.fromNano(nano, AmountUtils.Currency.TON);
    }

    // ---- NFR-1 plate: added after a value only when that value was changed in SoFntGram

    private static CharSequence withPlate(CharSequence value, int sizeDp) {
        SpannableStringBuilder sb = new SpannableStringBuilder(value == null ? "" : value);
        int at = sb.length();
        sb.append(" ");
        sb.setSpan(new SofntPlateSpan(sizeDp), at, at + 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        return sb;
    }

    /** Gifts tab counter on a profile: plate when the number was changed in SoFntGram. */
    public static CharSequence giftsPlate(long dialogId, int account, CharSequence value) {
        return giftsCount(dialogId, account) != null ? withPlate(value, 14) : value;
    }

    /** Plain Stars number for places that use a long. */
    public static long starsLong(int account, long real) {
        Long fake = own(account).stars;
        return fake == null ? real : Math.max(0, fake);
    }

    /** Number of gifts shown on a profile, or null when the real number must be used. */
    public static Integer giftsCount(long dialogId, int account) {
        if (dialogId <= 0) {
            return null; // channels and groups keep their real number
        }
        boolean isOwn = dialogId == UserConfig.getInstance(account).getClientUserId();
        ProfileData d = isOwn ? ProfileDataStore.getOwn(dialogId) : ProfileDataStore.getRemote(dialogId);
        return d.giftsCount;
    }

    // ---- TON amounts are decimal strings ("12.5"), stored exactly, Telegram counts in 1e-9

    /** Decimal text to nano-TON, or null when the text is empty or not a non-negative number. */
    public static Long parseTon(String text) {
        if (text == null) {
            return null;
        }
        String t = text.trim().replace(',', '.');
        if (t.isEmpty()) {
            return null;
        }
        try {
            BigDecimal v = new BigDecimal(t);
            if (v.signum() < 0 || v.compareTo(new BigDecimal("9000000000")) > 0) {
                return null;
            }
            return v.setScale(9, RoundingMode.DOWN).movePointRight(9).longValueExact();
        } catch (ArithmeticException | NumberFormatException e) {
            return null;
        }
    }

    /** Normalised text for storing, or null when it is not valid. */
    public static String normalizeTon(String text) {
        Long nano = parseTon(text);
        if (nano == null) {
            return null;
        }
        return new BigDecimal(nano).movePointLeft(9).stripTrailingZeros().toPlainString();
    }
}
