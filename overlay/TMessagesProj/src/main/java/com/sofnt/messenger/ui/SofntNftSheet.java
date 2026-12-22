package com.sofnt.messenger.ui;

import android.content.Context;
import android.widget.Toast;

import com.sofnt.messenger.gifts.app.SofntNftGifts;
import com.sofnt.messenger.gifts.app.SofntCollectibles;
import com.sofnt.messenger.gifts.app.SofntGiftStatus;
import com.sofnt.messenger.gifts.app.SofntProfileGifts;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.R;
import org.telegram.messenger.UserConfig;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.TLRPC;
import org.telegram.tgnet.tl.TL_stars;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.Stars.StarGiftSheet;
import org.telegram.ui.Stories.recorder.ButtonWithCounterView;

import java.util.ArrayList;

/** Telegram's own page of a collectible gift, in the SoFNTgram mode: "add to my profile" instead of buying. */
public final class SofntNftSheet {
    private SofntNftSheet() {}

    private static String s(int res) {
        return LocaleController.getString(res);
    }

    /** From the "add gift by link" field: the gift is shown as one of the account owner. */
    public static void open(BaseFragment f, String slug) {
        Context context = f.getParentActivity();
        if (context == null) {
            return;
        }
        final int account = f.getCurrentAccount();
        final AlertDialog progress = new AlertDialog(context, AlertDialog.ALERT_TYPE_SPINNER);
        progress.showDelayed(300);
        TL_stars.getUniqueStarGift req = new TL_stars.getUniqueStarGift();
        req.slug = slug;
        ConnectionsManager.getInstance(account).sendRequest(req, (res, err) -> AndroidUtilities.runOnUIThread(() -> {
            progress.dismiss();
            if (res instanceof TL_stars.TL_payments_uniqueStarGift) {
                TL_stars.TL_payments_uniqueStarGift r = (TL_stars.TL_payments_uniqueStarGift) res;
                MessagesController.getInstance(account).putUsers(r.users, false);
                MessagesController.getInstance(account).putChats(r.chats, false);
                if (r.gift instanceof TL_stars.TL_starGiftUnique) {
                    long own = UserConfig.getInstance(account).getClientUserId();
                    show(f, own, (TL_stars.TL_starGiftUnique) r.gift, r.users, null);
                    return;
                }
            }
            if (f.getParentActivity() != null) {
                Toast.makeText(f.getParentActivity(), s(R.string.SofntNftLoadFailed), Toast.LENGTH_SHORT).show();
            }
        }));
    }

    /** holderId is the user in whose profile the gift is opened: he is shown as the owner. */
    public static void show(BaseFragment f, long holderId, TL_stars.TL_starGiftUnique gift,
                            ArrayList<TLRPC.User> users, Runnable onChanged) {
        Context context = f.getParentActivity();
        if (context == null) {
            return;
        }
        StarGiftSheet sheet = new StarGiftSheet(context, f.getCurrentAccount(), holderId, f.getResourceProvider());
        sheet.sofntHolderId = holderId;
        sheet.sofntUsers = users;
        sheet.sofntOnChanged = onChanged;
        sheet.set(gift.slug, gift, null).show();
    }

    public static void localWear(StarGiftSheet sheet, int account, long uid, TL_stars.TL_starGiftUnique gift) {
        if (gift == null || uid != UserConfig.getInstance(account).getClientUserId()) return;
        for (SofntCollectibles.Entry e : SofntCollectibles.entries(account, uid, null)) {
            if (e.linked == null || e.linked.id != gift.id) continue;
            if (e.selected(uid)) SofntGiftStatus.clear(account, uid, null);
            else e.wear(account);
            sheet.dismiss();
            return;
        }
    }

    public static boolean options(BaseFragment f, long uid, TL_stars.TL_starGiftUnique gift, Runnable changed) {
        int account = f.getCurrentAccount();
        if (uid != UserConfig.getInstance(account).getClientUserId() || f.getParentActivity() == null) return false;
        String key = SofntCollectibles.linkedKey(gift);
        for (SofntCollectibles.Entry e : SofntCollectibles.entries(account, uid, null)) {
            if (!e.key.equals(key)) continue;
            boolean worn = e.selected(uid);
            AlertDialog.Builder b = new AlertDialog.Builder(f.getParentActivity(), f.getResourceProvider());
            b.setTitle(e.label());
            b.setItems(new CharSequence[] {
                    s(SofntCollectibles.pinned(uid, key) ? R.string.SofntUnpin : R.string.SofntPin),
                    s(worn ? R.string.SofntStatusClear : R.string.SofntStatusSet)
            }, (dialog, which) -> {
                if (which == 0) SofntCollectibles.toggle(account, key, changed);
                else if (worn) SofntGiftStatus.clear(account, uid, changed);
                else e.wear(account);
            });
            f.showDialog(b.create());
            return true;
        }
        return false;
    }

    /** The main button of the page: add or remove. Only in the own profile, elsewhere it just closes. */
    public static void bindButton(StarGiftSheet sheet, ButtonWithCounterView button, int account, long holderId,
                                  TL_stars.TL_starGiftUnique gift, ArrayList<TLRPC.User> users, Runnable onChanged) {
        button.setSubText(null, false);
        if (holderId != UserConfig.getInstance(account).getClientUserId()) {
            button.setText(s(R.string.OK), false);
            button.setOnClickListener(v -> sheet.dismiss());
            return;
        }
        final boolean added = SofntNftGifts.contains(holderId, gift.slug);
        button.setText(s(added ? R.string.SofntNftRemove : R.string.SofntNftAdd), false);
        button.setOnClickListener(v -> {
            boolean ok = added ? SofntNftGifts.remove(holderId, gift.slug) : SofntNftGifts.add(holderId, gift, users);
            int message = !ok ? R.string.SofntGiftSaveFailed : added ? R.string.SofntGiftRemoved : R.string.SofntGiftAdded;
            Toast.makeText(sheet.getContext(), s(message), Toast.LENGTH_SHORT).show();
            if (ok) {
                SofntProfileGifts.invalidate(holderId);
                if (added) SofntCollectibles.removed(account, holderId, SofntCollectibles.linkedKey(gift));
                if (onChanged != null) {
                    onChanged.run();
                }
                sheet.dismiss();
            }
        });
    }
}
