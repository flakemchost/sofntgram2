package com.sofnt.messenger.ui;

import android.content.Context;
import android.text.InputType;
import android.widget.EditText;
import android.widget.Toast;

import com.sofnt.messenger.gifts.Combo;
import com.sofnt.messenger.gifts.Gift;
import com.sofnt.messenger.gifts.GiftInstance;
import com.sofnt.messenger.gifts.GiftLink;
import com.sofnt.messenger.gifts.LocalGiftRepository;
import com.sofnt.messenger.gifts.app.SofntCollectibles;
import com.sofnt.messenger.gifts.app.SofntGifts;
import com.sofnt.messenger.gifts.app.SofntProfileGifts;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.R;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.UserObject;
import org.telegram.messenger.Utilities;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;

import java.io.IOException;
import java.util.List;

/** Small dialogs and actions of the gifts section. The gift pages themselves are SofntGiftSheet. */
public final class SofntGiftDialogs {
    private SofntGiftDialogs() {}

    private static String s(int res) {
        return LocaleController.getString(res);
    }

    private static long ownId(BaseFragment f) {
        return UserConfig.getInstance(f.getCurrentAccount()).getClientUserId();
    }

    private static void toast(BaseFragment f, int res) {
        Context context = f.getParentActivity();
        if (context != null) {
            Toast.makeText(context, s(res), Toast.LENGTH_SHORT).show();
        }
    }

    // ------------------------------------------------------------------ the "add gift" field

    /** One field for both kinds of links: SoFntGram (sofnt.gram/gift/...) and Telegram (t.me/nft/...). */
    public static void askLink(BaseFragment f) {
        Context context = f.getParentActivity();
        if (context == null) {
            return;
        }
        final EditText input = new EditText(context);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        input.setSingleLine(true);
        input.setHint(s(R.string.SofntGiftLinkHint));
        AlertDialog.Builder b = new AlertDialog.Builder(context, f.getResourceProvider());
        b.setTitle(s(R.string.SofntGiftsAddLink));
        b.setMessage(s(R.string.SofntGiftLinkInfo));
        b.setView(input);
        b.setPositiveButton(s(R.string.OK), (dialog, which) -> {
            String text = input.getText().toString().trim();
            GiftLink link = GiftLink.parse(text);
            if (link == null) {
                toast(f, R.string.SofntGiftLinkInvalid);
            } else if (link.kind == GiftLink.Kind.TELEGRAM) {
                SofntNftSheet.open(f, link.slug + "-" + link.number); // preview with "add to profile", nothing is bought
            } else {
                showLink(f, link);
            }
        });
        b.setNegativeButton(s(R.string.Cancel), null);
        f.showDialog(b.create());
    }

    /** A SoFntGram link: with a number it is one variant (with "Add to profile"), without a number it is the gift itself. */
    public static void showLink(BaseFragment f, GiftLink link) {
        if (link.number == 0) {
            SofntGiftSheet.showCatalog(f, link.slug);
        } else {
            SofntGiftSheet.showVariant(f, link.slug, link.number);
        }
    }

    // ------------------------------------------------------------------ the collection

    static void addToCollection(BaseFragment f, Gift g, Combo combo, int number) {
        final long own = ownId(f);
        Utilities.globalQueue.postRunnable(() -> {
            LocalGiftRepository repo = SofntGifts.repo();
            List<GiftInstance> list = repo.readCollection(own);
            boolean already = false;
            for (GiftInstance i : list) {
                already |= i.giftId.equals(g.id) && i.number == number;
            }
            int result = R.string.SofntGiftAdded;
            if (already) {
                result = R.string.SofntGiftAlreadyAdded;
            } else {
                list.add(new GiftInstance(g.id, combo, number, System.currentTimeMillis() / 1000));
                try {
                    repo.writeCollection(own, list);
                } catch (IOException e) {
                    result = R.string.SofntGiftSaveFailed;
                }
            }
            final int message = result;
            AndroidUtilities.runOnUIThread(() -> {
                SofntProfileGifts.invalidate(own);
                toast(f, message);
            });
        });
    }

    static void confirmRemove(BaseFragment f, GiftInstance inst, Runnable onChanged) {
        Context context = f.getParentActivity();
        if (context == null) {
            return;
        }
        AlertDialog.Builder b = new AlertDialog.Builder(context, f.getResourceProvider());
        b.setTitle(s(R.string.SofntGiftRemoveFromCollection));
        b.setMessage(s(R.string.SofntGiftRemoveConfirm));
        b.setPositiveButton(s(R.string.SofntGiftRemove), (dialog, which) -> {
            final long own = ownId(f);
            Utilities.globalQueue.postRunnable(() -> {
                LocalGiftRepository repo = SofntGifts.repo();
                List<GiftInstance> list = repo.readCollection(own);
                for (int i = list.size() - 1; i >= 0; i--) {
                    if (list.get(i).giftId.equals(inst.giftId) && list.get(i).number == inst.number) {
                        list.remove(i);
                    }
                }
                int result = R.string.SofntGiftRemoved;
                try {
                    repo.writeCollection(own, list);
                } catch (IOException e) {
                    result = R.string.SofntGiftSaveFailed;
                }
                final int message = result;
                AndroidUtilities.runOnUIThread(() -> {
                    SofntProfileGifts.invalidate(own);
                    if (message == R.string.SofntGiftRemoved) {
                        SofntCollectibles.removed(f.getCurrentAccount(), own,
                                SofntCollectibles.key(inst));
                    }
                    toast(f, message);
                    if (onChanged != null) {
                        onChanged.run();
                    }
                });
            });
        });
        b.setNegativeButton(s(R.string.Cancel), null);
        f.showDialog(b.create());
    }

    // ------------------------------------------------------------------ names

    /** "You" for your own gift, otherwise @username or the name when Telegram knows that user, otherwise the id. */
    public static String author(long authorId, long own) {
        if (authorId == own) {
            return s(R.string.SofntGiftAuthorYou);
        }
        TLRPC.User user = MessagesController.getInstance(UserConfig.selectedAccount).getUser(authorId);
        if (user != null) {
            String username = UserObject.getPublicUsername(user);
            if (username != null && !username.isEmpty()) {
                return "@" + username;
            }
            String name = UserObject.getUserName(user);
            if (name != null && !name.isEmpty()) {
                return name;
            }
        }
        return "ID " + authorId;
    }
}
