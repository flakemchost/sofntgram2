package com.sofnt.messenger.gifts.app;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.drawable.Drawable;
import android.view.View;
import java.util.WeakHashMap;
import android.widget.Toast;

import com.sofnt.messenger.gifts.GiftInstance;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.R;
import org.telegram.messenger.UserConfig;
import org.telegram.tgnet.tl.TL_stars;
import org.telegram.ui.Components.AnimatedEmojiDrawable;
import org.telegram.ui.Stars.StarsController;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Local picker entries stay separate from SavedStarGift and never enter Telegram requests. */
public final class SofntCollectibles {
    private SofntCollectibles() {}

    public static final class Entry {
        public final GiftCardData card;
        public final TL_stars.TL_starGiftUnique linked;
        public final String key;

        Entry(GiftCardData card, TL_stars.TL_starGiftUnique linked) {
            this.card = card;
            this.linked = linked;
            key = card != null ? key(card.instance) : linkedKey(linked);
        }

        public String label() {
            return card != null ? card.name + " #" + card.number : linked.title + " #" + linked.num;
        }

        public boolean selected(long uid) {
            return card != null ? SofntGiftStatus.is(uid, card.instance) : key.equals(prefs(uid).getString("wear", ""));
        }

        public void wear(int account) {
            long uid = UserConfig.getInstance(account).getClientUserId();
            if (card != null) SofntGiftStatus.set(account, uid, card.instance, null);
            else SofntGiftStatus.setLinked(account, uid, linked);
        }
    }

    public static String key(GiftInstance i) {
        return "gift/" + i.giftId + "/" + i.number;
    }

    public static String linkedKey(TL_stars.TL_starGiftUnique gift) {
        return "link/" + gift.id;
    }

    static SharedPreferences prefs(long uid) {
        return ApplicationLoader.applicationContext.getSharedPreferences("sofnt_profile_" + uid, Context.MODE_PRIVATE);
    }

    public static List<Entry> entries(int account, long uid, Runnable loaded) {
        if (uid <= 0 || uid != UserConfig.getInstance(account).getClientUserId()) return Collections.emptyList();
        List<Entry> result = new ArrayList<>();
        List<GiftCardData> cards = SofntProfileGifts.cards(uid, loaded);
        if (cards != null) for (GiftCardData c : cards) result.add(new Entry(c, null));
        for (SofntNftGifts.Entry n : SofntNftGifts.list(uid)) result.add(new Entry(null, n.gift));
        return result;
    }

    public static TL_stars.TL_starGiftUnique linked(long uid) {
        if (uid <= 0) return null;
        String key = prefs(uid).getString("wear", "");
        if (key.isEmpty()) return null;
        for (SofntNftGifts.Entry n : SofntNftGifts.list(uid)) {
            if (key.equals(linkedKey(n.gift))) return n.gift;
        }
        return null;
    }

    public static boolean pinned(long uid, String key) {
        return prefs(uid).getBoolean(key, false);
    }

    public static void toggle(int account, String key, Runnable done) {
        long uid = UserConfig.getInstance(account).getClientUserId();
        if (uid <= 0) return;
        SharedPreferences p = prefs(uid);
        if (pinned(uid, key)) {
            p.edit().remove(key).apply();
        } else {
            int used = 0;
            StarsController.GiftsList list = StarsController.getInstance(account).getProfileGiftsList(uid);
            if (list != null) for (TL_stars.SavedStarGift g : list.gifts) {
                if (g.pinned_to_top && !g.unsaved) used++;
            }
            for (GiftInstance i : SofntProfileGifts.instances(uid)) if (pinned(uid, key(i))) used++;
            for (SofntNftGifts.Entry n : SofntNftGifts.list(uid)) if (pinned(uid, linkedKey(n.gift))) used++;
            if (used >= MessagesController.getInstance(account).stargiftsPinnedToTopLimit) {
                Toast.makeText(ApplicationLoader.applicationContext, LocaleController.getString(R.string.SofntPinLimit), Toast.LENGTH_SHORT).show();
                return;
            }
            p.edit().putBoolean(key, true).apply();
        }
        SofntGiftStatus.refreshUi(account);
        if (done != null) done.run();
    }

    public static void removed(int account, long uid, String key) {
        SharedPreferences p = prefs(uid);
        SharedPreferences.Editor edit = p.edit().remove(key);
        if (key.equals(p.getString("wear", ""))) edit.remove("wear");
        edit.apply();
        SofntGiftStatus.invalidate(uid);
        SofntGiftStatus.refreshUi(account);
    }

    public static Drawable icon(int account, long uid, View host) {
        TL_stars.TL_starGiftUnique gift = linked(uid);
        if (gift == null) {
            release(host);
            return SofntGiftStatus.drawable(uid);
        }
        return linkedIcon(account, gift, host, false);
    }

    private static final WeakHashMap<View, AnimatedEmojiDrawable> bound = new WeakHashMap<>();
    private static final View.OnAttachStateChangeListener listener = new View.OnAttachStateChangeListener() {
        @Override public void onViewAttachedToWindow(View view) {
            AnimatedEmojiDrawable d = bound.get(view);
            if (d != null) d.addView(view);
        }
        @Override public void onViewDetachedFromWindow(View view) {
            AnimatedEmojiDrawable d = bound.get(view);
            if (d != null) d.removeView(view);
        }
    };

    public static void release(View host) {
        AnimatedEmojiDrawable old = bound.remove(host);
        if (old != null) {
            host.removeOnAttachStateChangeListener(listener);
            old.removeView(host);
        }
    }

    public static Drawable linkedIcon(int account, TL_stars.TL_starGiftUnique gift, View host, boolean animate) {
        release(host);
        if (gift.getDocument() == null) return null;
        AnimatedEmojiDrawable emoji = AnimatedEmojiDrawable.make(account,
                animate ? AnimatedEmojiDrawable.CACHE_TYPE_MESSAGES : AnimatedEmojiDrawable.CACHE_TYPE_ALERT_PREVIEW_STATIC, gift.getDocument());
        bound.put(host, emoji);
        host.addOnAttachStateChangeListener(listener);
        if (host.isAttachedToWindow()) emoji.addView(host);
        return new AnimatedEmojiDrawable.WrapSizeDrawable(emoji, AndroidUtilities.dp(22), AndroidUtilities.dp(22));
    }
}
