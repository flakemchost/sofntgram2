package com.sofnt.messenger.gifts.app;

import android.content.Context;

import com.sofnt.messenger.gifts.GiftLink;
import com.sofnt.messenger.ui.SofntGiftDialogs;

import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.LaunchActivity;

import java.util.regex.Pattern;

/**
 * The link patch. sofnt.gram is not a real domain (links: sofnt.gram/gift/<id>/<number> is one variant, sofnt.gram/gift/<id> is the gift itself), so Telegram does not make such text clickable and cannot open it.
 *  - AndroidUtilities.addLinks finds PATTERN in message text and makes it a link;
 *  - Browser.openUrl calls open() first, so a tap on such a link (or a link from anywhere in the app) opens the gift.
 * Telegram's own gift links (t.me/nft/...) in chats are not touched, Telegram opens them as usual (the "add gift" field has its own preview, SofntNftSheet).
 */
public final class SofntGiftLinks {
    private SofntGiftLinks() {}

    public static final Pattern PATTERN = Pattern.compile(
            "(?<![A-Za-z0-9./@-])(?:https?://)?sofnt\\.gram/gift/[A-Za-z0-9-]{1,48}(?:/\\d{1,9})?(?![A-Za-z0-9-])",
            Pattern.CASE_INSENSITIVE);

    /** @return true when the link is a SoFntGram gift link and was handled here */
    public static boolean open(Context context, String url) {
        GiftLink link = GiftLink.parse(url);
        if (link == null || link.kind != GiftLink.Kind.SOFNT) {
            return false;
        }
        BaseFragment fragment = LaunchActivity.getLastFragment();
        if (fragment == null || fragment.getParentActivity() == null) {
            return false;
        }
        SofntGiftDialogs.showLink(fragment, link);
        return true;
    }
}
