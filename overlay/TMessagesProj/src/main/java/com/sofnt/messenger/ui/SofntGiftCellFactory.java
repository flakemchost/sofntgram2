package com.sofnt.messenger.ui;

import android.content.Context;
import android.view.View;
import android.widget.FrameLayout;

import com.sofnt.messenger.gifts.app.GiftCardData;
import com.sofnt.messenger.gifts.app.SofntCollectibles;
import com.sofnt.messenger.gifts.app.SofntNftGifts;
import com.sofnt.messenger.gifts.app.SofntProfileGifts;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.UserConfig;
import org.telegram.tgnet.tl.TL_stars;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.RecyclerListView;
import org.telegram.ui.Components.UItem;
import org.telegram.ui.Components.UniversalAdapter;
import org.telegram.ui.Components.UniversalRecyclerView;
import org.telegram.ui.Gifts.GiftSheet;

import java.util.ArrayList;
import java.util.List;

/** A SoFNTgram gift as a cell of the list in the Gifts tab of a profile. The click is handled where the list handles Telegram's own gifts. */
public final class SofntGiftCellFactory extends UItem.UItemFactory<SofntGiftCellFactory.Cell> {
    static {
        UItem.UItemFactory.setup(new SofntGiftCellFactory());
    }

    /** The card with a little room around it, so that neighbors do not touch. */
    public static final class Cell extends FrameLayout {
        final GiftCardView card;

        Cell(Context context) {
            super(context);
            card = new GiftCardView(context);
            final int pad = AndroidUtilities.dp(4);
            setPadding(pad, pad, pad, pad);
            addView(card, new FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT));
        }
    }

    @Override
    public Cell createView(Context context, RecyclerListView listView, int currentAccount, int classGuid, Theme.ResourcesProvider resourcesProvider) {
        return new Cell(context);
    }

    @Override
    public void bindView(View view, UItem item, boolean divider, UniversalAdapter adapter, UniversalRecyclerView listView) {
        if (!(item.object2 instanceof GiftCardData)) {
            return;
        }
        GiftCardData c = (GiftCardData) item.object2;
        long own = UserConfig.getInstance(UserConfig.selectedAccount).getClientUserId();
        ((Cell) view).card.bind(c.name, SofntGiftDialogs.author(c.authorId, own), c.number, c.backdrop, c.rgb, c.image, c.pattern);
        ((Cell) view).card.pinned = SofntCollectibles.pinned(own, SofntCollectibles.key(c.instance));
        ((Cell) view).card.scene(c.giftId, c.directory, c.info);
    }

    /** A Telegram gift added by link, drawn by Telegram's own cell. The class marks it as local. */
    public static final class NftGift extends TL_stars.TL_savedStarGift {}

    private static UItem asNft(SofntNftGifts.Entry entry) {
        NftGift saved = new NftGift();
        saved.gift = entry.gift;
        saved.gift.resell_amount = null; // no "on sale" ribbon and price on a local copy
        saved.name_hidden = true;        // no sender avatar
        saved.date = (int) entry.addedAt;
        saved.saved_id = entry.gift.id;
        return GiftSheet.GiftCell.Factory.asStarGift(0, saved, true, false, false);
    }

    /** Everything SoFNTgram adds to the Gifts tab of a user, newest first. */
    public static List<UItem> profileItems(long userId, int account, Runnable onChanged) {
        SofntNftGifts.refresh(account, userId, onChanged);
        List<GiftCardData> cards = SofntProfileGifts.cards(userId, onChanged); // null while loading
        List<SofntNftGifts.Entry> nfts = SofntNftGifts.list(userId);
        List<UItem> items = new ArrayList<>();
        int c = 0, n = 0;
        final int cardCount = cards == null ? 0 : cards.size();
        while (c < cardCount || n < nfts.size()) {
            if (n >= nfts.size() || c < cardCount && cards.get(c).instance.addedAt >= nfts.get(n).addedAt) {
                items.add(asGift(cards.get(c++)));
            } else {
                items.add(asNft(nfts.get(n++)));
            }
        }
        if (userId == UserConfig.getInstance(account).getClientUserId()) {
            java.util.Collections.sort(items, (x, y) -> Boolean.compare(pinned(userId, y), pinned(userId, x)));
        }
        return items;
    }

    private static boolean pinned(long uid, UItem item) {
        if (item.object2 instanceof GiftCardData) {
            return SofntCollectibles.pinned(uid, SofntCollectibles.key(((GiftCardData) item.object2).instance));
        }
        if (item.object instanceof NftGift) {
            return SofntCollectibles.pinned(uid, SofntCollectibles.linkedKey(
                    (TL_stars.TL_starGiftUnique) ((NftGift) item.object).gift));
        }
        return false;
    }

    /** object is the copy (it is what a click gets), object2 is what the card draws. One cell wide, three in a row. */
    public static UItem asGift(GiftCardData card) {
        UItem item = UItem.ofFactory(SofntGiftCellFactory.class);
        item.object = card.instance;
        item.object2 = card;
        item.setSpanCount(1);
        return item;
    }
}
