package com.sofnt.messenger.gifts.app;

import android.graphics.drawable.Drawable;
import android.graphics.Color;
import org.telegram.tgnet.TLRPC;
import org.telegram.tgnet.tl.TL_stars;

import com.sofnt.messenger.gifts.GiftInstance;
import com.sofnt.messenger.gifts.GiftStatus;
import com.sofnt.messenger.gifts.LocalGiftRepository;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.Utilities;

import java.io.IOException;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * The gift next to the name, like Telegram's collectible gift status. It replaces the status icon in the profile header and in the
 * header of Settings. One gift at a time, taken from your own collection, and it exists only in SoFNTgram (nothing goes to Telegram).
 * Until the server exists only the account owner has one. Main thread only for reading; the writing is done off it.
 */
public final class SofntGiftStatus {
    private SofntGiftStatus() {}

    private static final Map<Long, GiftInstance> CURRENT = new HashMap<>();
    private static final Map<Long, GiftCardData> DATA = new HashMap<>();
    private static final Set<Long> LOADED = new HashSet<>();

    /** The copy shown next to the name of this user, or null. A status whose copy was removed from the collection is dropped here. */
    public static GiftInstance get(long userId) {
        if (userId == 0) {
            return null;
        }
        if (!LOADED.contains(userId)) {
            LocalGiftRepository repo = SofntGifts.repo();
            GiftStatus.Ref ref = repo.readStatus(userId);
            GiftInstance inst = ref == null ? null : GiftStatus.resolve(ref, repo.readCollection(userId));
            if (ref != null && inst == null) {
                repo.clearStatus(userId);
            }
            CURRENT.put(userId, inst);
            if (inst != null) {
                DATA.put(userId, GiftCardData.forInstance(repo, inst));
            }
            LOADED.add(userId);
        }
        return CURRENT.get(userId);
    }

    public static boolean has(long userId) {
        return get(userId) != null || SofntCollectibles.linked(userId) != null;
    }

    public static boolean is(long userId, GiftInstance inst) {
        GiftInstance cur = get(userId);
        return cur != null && cur.giftId.equals(inst.giftId) && cur.number == inst.number;
    }

    /** A new small picture for the name, or null when the user has no gift status. */
    public static Drawable drawable(long userId) {
        GiftInstance inst = get(userId);
        GiftCardData data = DATA.get(userId);
        if (inst == null || data == null) {
            return null;
        }
        GiftStatusDrawable d = new GiftStatusDrawable(AndroidUtilities.dp(22));
        d.bind(data);
        return d;
    }

    /** Makes this copy the status (the previous one, if any, is replaced). */
    public static void set(int account, long userId, GiftInstance inst, Runnable done) {
        Utilities.globalQueue.postRunnable(() -> {
            try {
                SofntGifts.repo().writeStatus(userId, new GiftStatus.Ref(inst.giftId, inst.number));
                SofntCollectibles.prefs(userId).edit().remove("wear").apply();
            } catch (IOException ignore) {
            }
            AndroidUtilities.runOnUIThread(() -> changed(account, userId, done));
        });
    }

    static void setLinked(int account, long uid, TL_stars.TL_starGiftUnique gift) {
        Utilities.globalQueue.postRunnable(() -> {
            SofntGifts.repo().clearStatus(uid);
            SofntCollectibles.prefs(uid).edit().putString("wear", SofntCollectibles.linkedKey(gift)).apply();
            AndroidUtilities.runOnUIThread(() -> changed(account, uid, null));
        });
    }

    public static GiftCardData card(long uid) {
        get(uid);
        return DATA.get(uid);
    }

    private static int shade(int rgb, float factor, int offset) {
        return Color.rgb(Math.round(Color.red(rgb) * factor + offset),
                Math.round(Color.green(rgb) * factor + offset), Math.round(Color.blue(rgb) * factor + offset));
    }

    /** A palette for PeerColor only. Never write a synthetic status into a Telegram user. */
    public static TLRPC.TL_emojiStatusCollectible palette(long uid) {
        TL_stars.TL_starGiftUnique linked = SofntCollectibles.linked(uid);
        if (linked != null) return MessagesController.emojiStatusCollectibleFromGift(linked);
        GiftCardData c = card(uid);
        if (c == null || !c.backdrop) return null;
        TLRPC.TL_emojiStatusCollectible s = new TLRPC.TL_emojiStatusCollectible();
        s.center_color = shade(c.rgb, .72f, 71);
        s.edge_color = shade(c.rgb, .78f, 0);
        s.pattern_color = shade(c.rgb, .55f, 0);
        s.text_color = Color.WHITE;
        return s;
    }

    public static void clear(int account, long userId, Runnable done) {
        Utilities.globalQueue.postRunnable(() -> {
            SofntGifts.repo().clearStatus(userId);
            SofntCollectibles.prefs(userId).edit().remove("wear").apply();
            AndroidUtilities.runOnUIThread(() -> changed(account, userId, done));
        });
    }

    private static void changed(int account, long userId, Runnable done) {
        invalidate(userId);
        refreshUi(account);
        if (done != null) {
            done.run();
        }
    }

    /** Read it again next time (the collection or the status changed). */
    public static void invalidate(long userId) {
        CURRENT.remove(userId);
        DATA.remove(userId);
        LOADED.remove(userId);
    }

    /** Tells the profile and the settings header to draw the name again. It is the same event Telegram sends when an emoji status changes. */
    public static void refreshUi(int account) {
        NotificationCenter.getInstance(account).postNotificationName(NotificationCenter.updateInterfaces, MessagesController.UPDATE_MASK_EMOJI_STATUS);
    }
}
