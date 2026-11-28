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
import com.sofnt.messenger.gifts.NumberTable;
import com.sofnt.messenger.gifts.app.SofntGifts;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.R;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.UserObject;
import org.telegram.messenger.Utilities;
import org.telegram.messenger.browser.Browser;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;

import java.io.IOException;
import java.util.List;

/**
 * Dialogs of the gifts section. This is the plain first version: the gift cards with pictures,
 * the preview with the choice of model, color and pattern, and the bottom sheet come in the next steps.
 */
public final class SofntGiftDialogs {
    private SofntGiftDialogs() {}

    private static String s(int res) {
        return LocaleController.getString(res);
    }

    private static long ownId(BaseFragment f) {
        return UserConfig.getInstance(f.getCurrentAccount()).getClientUserId();
    }

    private static void info(BaseFragment f, String title, String message) {
        Context context = f.getParentActivity();
        if (context == null) {
            return;
        }
        AlertDialog.Builder b = new AlertDialog.Builder(context, f.getResourceProvider());
        b.setTitle(title);
        b.setMessage(message);
        b.setPositiveButton(s(R.string.SofntGiftClose), null);
        f.showDialog(b.create());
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
                Browser.openUrl(context, text.startsWith("tg://") || text.startsWith("http") ? text : "https://" + text); // Telegram opens its own gift
            } else {
                showLink(f, link);
            }
        });
        b.setNegativeButton(s(R.string.Cancel), null);
        f.showDialog(b.create());
    }

    // ------------------------------------------------------------------ a SoFntGram link

    public static void showLink(BaseFragment f, GiftLink link) {
        Utilities.globalQueue.postRunnable(() -> {
            LocalGiftRepository repo = SofntGifts.repo();
            Gift g = repo.readGift(link.slug);
            NumberTable numbers = g == null ? null : repo.readNumbers(g.id);
            AndroidUtilities.runOnUIThread(() -> presentLink(f, link, g, numbers));
        });
    }

    private static void presentLink(BaseFragment f, GiftLink link, Gift g, NumberTable numbers) {
        Context context = f.getParentActivity();
        if (context == null) {
            return;
        }
        if (g == null || numbers == null) {
            info(f, s(R.string.SofntGifts), s(R.string.SofntGiftNotFound));
            return;
        }
        final long own = ownId(f);
        if (!Gift.STATUS_PUBLISHED.equals(g.status) && g.authorId != own) {
            info(f, g.name, s(R.string.SofntGiftNotAvailable));
            return;
        }
        final Combo combo = numbers.comboFor(link.number);
        if (combo == null) {
            info(f, g.name, String.format(s(R.string.SofntGiftNoSuchNumber), numbers.size()));
            return;
        }
        AlertDialog.Builder b = new AlertDialog.Builder(context, f.getResourceProvider());
        b.setTitle(g.name);
        b.setMessage(details(g, combo, link.number, own));
        b.setPositiveButton(s(R.string.SofntGiftAddToProfile), (dialog, which) -> addToCollection(f, g, combo, link.number));
        b.setNegativeButton(s(R.string.SofntGiftClose), null);
        f.showDialog(b.create());
    }

    private static void addToCollection(BaseFragment f, Gift g, Combo combo, int number) {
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
            AndroidUtilities.runOnUIThread(() -> toast(f, message));
        });
    }

    // ------------------------------------------------------------------ lists

    /** A gift of the catalog: for now its description (the preview with choices is a later step). */
    public static void showCatalogGift(BaseFragment f, Gift g) {
        final long own = ownId(f);
        info(f, g.name, String.format(s(R.string.SofntGiftSummary), author(g.authorId, own), g.combinationCount(),
                g.skins.size(), g.colors.size(), g.patterns.size()));
    }

    /** One gift of the collection: details and removal from the collection. */
    public static void showInstance(BaseFragment f, GiftInstance inst, Runnable onChanged) {
        Utilities.globalQueue.postRunnable(() -> {
            Gift g = SofntGifts.repo().readGift(inst.giftId);
            AndroidUtilities.runOnUIThread(() -> presentInstance(f, g, inst, onChanged));
        });
    }

    private static void presentInstance(BaseFragment f, Gift g, GiftInstance inst, Runnable onChanged) {
        Context context = f.getParentActivity();
        if (context == null) {
            return;
        }
        AlertDialog.Builder b = new AlertDialog.Builder(context, f.getResourceProvider());
        if (g == null) {
            b.setTitle(inst.giftId);
            b.setMessage(s(R.string.SofntGiftNotAvailable));
        } else {
            b.setTitle(g.name);
            b.setMessage(details(g, inst.combo, inst.number, ownId(f)));
        }
        b.setPositiveButton(s(R.string.SofntGiftRemoveFromCollection), (dialog, which) -> confirmRemove(f, inst, onChanged));
        b.setNegativeButton(s(R.string.SofntGiftClose), null);
        f.showDialog(b.create());
    }

    private static void confirmRemove(BaseFragment f, GiftInstance inst, Runnable onChanged) {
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

    // ------------------------------------------------------------------ texts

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

    private static String details(Gift g, Combo c, int number, long own) {
        return String.format(s(R.string.SofntGiftDetails), author(g.authorId, own), number,
                skinName(g, c.skin), colorName(g, c.color), patternName(g, c.pattern));
    }

    private static String skinName(Gift g, String id) {
        for (Gift.SkinEntry e : g.skins) if (e.id.equals(id)) return e.name;
        return id;
    }

    private static String colorName(Gift g, String id) {
        for (Gift.ColorEntry e : g.colors) if (e.id.equals(id)) return e.name;
        return id;
    }

    private static String patternName(Gift g, String id) {
        for (Gift.PatternEntry e : g.patterns) if (e.id.equals(id)) return e.name;
        return id;
    }
}
