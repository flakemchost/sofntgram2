package com.sofnt.messenger.ui;

import android.content.Context;
import android.view.View;
import android.widget.FrameLayout;

import com.sofnt.messenger.gifts.app.GiftCardData;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.UserConfig;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.RecyclerListView;
import org.telegram.ui.Components.UItem;
import org.telegram.ui.Components.UniversalAdapter;
import org.telegram.ui.Components.UniversalRecyclerView;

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
