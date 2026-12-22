package com.sofnt.messenger.ui;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.core.graphics.ColorUtils;

import com.sofnt.messenger.gifts.Combo;
import com.sofnt.messenger.gifts.Gift;
import com.sofnt.messenger.gifts.GiftEditing;
import com.sofnt.messenger.gifts.GiftFormatException;
import com.sofnt.messenger.gifts.wasm.GiftScript;
import com.sofnt.messenger.gifts.GiftInstance;
import com.sofnt.messenger.gifts.GiftLink;
import com.sofnt.messenger.gifts.GiftRarity;
import com.sofnt.messenger.gifts.LocalGiftRepository;
import com.sofnt.messenger.gifts.NumberTable;
import com.sofnt.messenger.gifts.SkinInfo;
import com.sofnt.messenger.gifts.app.SofntGiftStatus;
import com.sofnt.messenger.gifts.app.SofntCollectibles;
import com.sofnt.messenger.gifts.app.SofntGifts;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.Utilities;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.BottomSheet;
import org.telegram.ui.ActionBar.Theme;

import java.io.File;
import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * The gift sheet, built like Telegram's page of a collectible gift.
 *  - a variant (from "My gifts" or from a link with a number): picture on the color and pattern of the variant, name and number,
 *    the model's name under it, then author, model, pattern, backdrop, count, and the SoFNTgram mark;
 *  - a gift itself (from the catalog or from a link without a number): plain header, author, count, the link of the gift, the mark.
 */
public final class SofntGiftSheet {
    private SofntGiftSheet() {}

    private static String s(int res) {
        return LocaleController.getString(res);
    }

    /** Everything the sheet shows, read off the main thread. */
    private static final class Data {
        Gift gift;
        int number;             // 0 for the gift itself
        Combo combo;            // null for the gift itself
        Gift.SkinEntry skin;
        Gift.ColorEntry color;
        Gift.PatternEntry pattern;
        File image;
        File patternFile;
        long variants;
        int issued;             // copies in the collections on this device
        long ownId;
        String problem;         // a text to show instead of the sheet
        SkinInfo info;
        GiftScript script;      // null unless the skin has a scene
    }

    // ------------------------------------------------------------------ entry points

    /** A gift of the collection. */
    public static void showInstance(BaseFragment f, GiftInstance inst, Runnable onChanged) {
        load(f, inst.giftId, inst.number, inst.combo, inst, false, onChanged);
    }

    /** One variant from a link: shows it and offers to add it to the profile. */
    public static void showVariant(BaseFragment f, String giftId, int number) {
        load(f, giftId, number, null, null, true, null);
    }

    /** The gift itself, without a number: from the catalog or from a link without a number. */
    public static void showCatalog(BaseFragment f, String giftId) {
        load(f, giftId, 0, null, null, false, null);
    }

    // ------------------------------------------------------------------ loading

    private static void load(BaseFragment f, String giftId, int number, Combo knownCombo, GiftInstance inst, boolean addMode, Runnable onChanged) {
        final long own = UserConfig.getInstance(f.getCurrentAccount()).getClientUserId();
        Utilities.globalQueue.postRunnable(() -> {
            Data d = new Data();
            d.ownId = own;
            d.number = number;
            LocalGiftRepository repo = SofntGifts.repo();
            Gift g = repo.readGift(giftId);
            NumberTable numbers = g == null ? null : repo.readNumbers(g.id);
            if (g == null || numbers == null) {
                d.problem = s(R.string.SofntGiftNotFound);
            } else if (!Gift.STATUS_PUBLISHED.equals(g.status) && g.authorId != own) {
                d.problem = s(R.string.SofntGiftNotAvailable);
            } else {
                d.gift = g;
                d.variants = numbers.size();
                Map<String, SkinInfo> infos = repo.readSkinInfos(g);
                if (number > 0) {
                    d.combo = knownCombo != null ? knownCombo : numbers.comboFor(number);
                    if (d.combo == null) {
                        d.problem = String.format(s(R.string.SofntGiftNoSuchNumber), numbers.size());
                    }
                }
                if (d.problem == null) {
                    pickParts(repo, g, infos, d);
                    for (GiftInstance i : repo.readCollection(own)) {
                        if (i.giftId.equals(g.id)) {
                            d.issued++;
                        }
                    }
                }
            }
            AndroidUtilities.runOnUIThread(() -> {
                if (d.problem != null) {
                    toastOrInfo(f, d);
                } else {
                    present(f, d, inst, addMode, onChanged);
                }
            });
        });
    }

    /** Finds the skin, color and pattern entries of the variant and the files to draw. */
    private static void pickParts(LocalGiftRepository repo, Gift g, Map<String, SkinInfo> infos, Data d) {
        Gift.SkinEntry skin = null;
        if (d.combo != null) {
            for (Gift.SkinEntry e : g.skins) if (e.id.equals(d.combo.skin)) skin = e;
            for (Gift.ColorEntry e : g.colors) if (e.id.equals(d.combo.color)) d.color = e;
            for (Gift.PatternEntry e : g.patterns) if (e.id.equals(d.combo.pattern)) d.pattern = e;
        } else {
            for (Gift.SkinEntry e : g.skins) {
                SkinInfo i = infos.get(e.id);
                if (i != null && i.isDefault) skin = e;
            }
            if (skin == null && !g.skins.isEmpty()) skin = g.skins.get(0);
        }
        d.skin = skin;
        if (skin != null && infos.get(skin.id) != null) {
            d.image = repo.skinCardFile(g.id, skin, infos.get(skin.id));
            d.info = infos.get(skin.id);
            try {
                GiftScript script = GiftScript.parse(d.info.extras);
                d.script = script != null && script.scene != null ? script : null;
            } catch (GiftFormatException ignore) {
                // the card is shown
            }
        }
        if (d.pattern != null) {
            d.patternFile = repo.patternFile(g.id, d.pattern);
        }
    }

    private static void toastOrInfo(BaseFragment f, Data d) {
        Context context = f.getParentActivity();
        if (context == null) {
            return;
        }
        AlertDialog.Builder b = new AlertDialog.Builder(context, f.getResourceProvider());
        b.setTitle(s(R.string.SofntGifts));
        b.setMessage(d.problem);
        b.setPositiveButton(s(R.string.SofntGiftClose), null);
        f.showDialog(b.create());
    }

    // ------------------------------------------------------------------ the sheet

    private static void present(BaseFragment f, Data d, GiftInstance inst, boolean addMode, Runnable onChanged) {
        final Context context = f.getParentActivity();
        if (context == null) {
            return;
        }
        final boolean variant = d.number > 0;
        final Gift g = d.gift;
        final BottomSheet sheet = new BottomSheet(context, false, f.getResourceProvider());

        LinearLayout content = new LinearLayout(context);
        content.setOrientation(LinearLayout.VERTICAL);

        // header
        FrameLayout headerFrame = new FrameLayout(context);
        SofntGiftHeaderView header = new SofntGiftHeaderView(context);
        if (variant) {
            int rgb = d.color == null ? 0 : Color.rgb(d.color.r, d.color.g, d.color.b);
            header.bind(g.name, d.number, d.skin == null ? "" : d.skin.name, d.color != null, rgb, d.script == null ? d.image : null, d.patternFile);
        } else {
            header.bind(g.name, 0, SofntGiftDialogs.author(g.authorId, d.ownId), false, 0, d.script == null ? d.image : null, null);
        }
        headerFrame.addView(header, new FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT));
        if (d.script != null) {
            // same place and size as the picture of the header
            SofntSceneView sceneView = new SofntSceneView(context);
            sceneView.bind(g.id, d.skin.directory, d.info, d.image);
            int side = Math.min(Math.round(AndroidUtilities.displaySize.x * 0.52f), AndroidUtilities.dp(190));
            FrameLayout.LayoutParams slp = new FrameLayout.LayoutParams(side, side, Gravity.TOP | Gravity.CENTER_HORIZONTAL);
            slp.topMargin = AndroidUtilities.dp(30);
            headerFrame.addView(sceneView, slp);
        }
        if (variant && inst != null || !variant) {
            ImageView menu = new ImageView(context);
            menu.setScaleType(ImageView.ScaleType.CENTER);
            menu.setImageResource(R.drawable.ic_ab_other);
            menu.setColorFilter(variant && d.color != null ? Color.WHITE : Theme.getColor(Theme.key_dialogTextBlack));
            if (variant) {
                menu.setOnClickListener(v -> showMenu(f, sheet, d, inst, onChanged));
            } else {
                menu.setOnClickListener(v -> showGiftMenu(f, sheet, d));
            }
            headerFrame.addView(menu, new FrameLayout.LayoutParams(AndroidUtilities.dp(48), AndroidUtilities.dp(48), Gravity.TOP | Gravity.RIGHT));
        }
        content.addView(headerFrame, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        // facts
        LinearLayout facts = new LinearLayout(context);
        facts.setOrientation(LinearLayout.VERTICAL);
        facts.setPadding(0, AndroidUtilities.dp(10), 0, AndroidUtilities.dp(4));
        NumberFormat nf = NumberFormat.getIntegerInstance();
        facts.addView(row(context, s(R.string.SofntSheetAuthor), SofntGiftDialogs.author(g.authorId, d.ownId), null));
        if (variant) {
            facts.addView(row(context, s(R.string.SofntSheetModel), d.skin == null ? "" : d.skin.name, GiftRarity.percent(g.skins.size())));
            facts.addView(row(context, s(R.string.SofntSheetPattern), d.pattern == null ? "" : d.pattern.name, GiftRarity.percent(g.patterns.size())));
            facts.addView(row(context, s(R.string.SofntSheetBackdrop), d.color == null ? "" : d.color.name, GiftRarity.percent(g.colors.size())));
        }
        facts.addView(row(context, s(R.string.SofntSheetCount),
                String.format(s(R.string.SofntSheetCountValue), nf.format(d.issued), nf.format(d.variants)), null));
        content.addView(facts);

        // the link of the gift itself
        if (!variant) {
            final String link = GiftLink.sofntGiftUrl(g.id);
            TextView linkView = new TextView(context);
            linkView.setText(link);
            linkView.setTextSize(15);
            linkView.setGravity(Gravity.CENTER);
            linkView.setTextColor(Theme.getColor(Theme.key_dialogTextLink));
            linkView.setPadding(AndroidUtilities.dp(24), AndroidUtilities.dp(14), AndroidUtilities.dp(24), AndroidUtilities.dp(6));
            linkView.setOnClickListener(v -> copyLink(context, link));
            content.addView(linkView, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        }

        // the SoFNTgram mark
        LinearLayout mark = new LinearLayout(context);
        mark.setOrientation(LinearLayout.HORIZONTAL);
        mark.setGravity(Gravity.CENTER);
        mark.setPadding(0, AndroidUtilities.dp(14), 0, AndroidUtilities.dp(10));
        mark.addView(new SofntBadgeView(context, 22));
        TextView markText = new TextView(context);
        markText.setText(s(R.string.SofntSheetMadeIn));
        markText.setTextSize(13);
        markText.setTextColor(Theme.getColor(Theme.key_dialogTextGray2));
        markText.setPadding(AndroidUtilities.dp(8), 0, 0, 0);
        mark.addView(markText);
        content.addView(mark, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        // the button
        TextView button = new TextView(context);
        button.setText(s(addMode ? R.string.SofntGiftAddToProfile : R.string.OK));
        button.setGravity(Gravity.CENTER);
        button.setTypeface(Typeface.DEFAULT_BOLD);
        button.setTextSize(16);
        button.setTextColor(Theme.getColor(Theme.key_featuredStickers_buttonText));
        int base = Theme.getColor(Theme.key_featuredStickers_addButton);
        button.setBackground(Theme.createSimpleSelectorRoundRectDrawable(AndroidUtilities.dp(26), base, ColorUtils.blendARGB(base, Color.BLACK, 0.15f)));
        button.setOnClickListener(v -> {
            sheet.dismiss();
            if (addMode) {
                SofntGiftDialogs.addToCollection(f, g, d.combo, d.number);
            }
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, AndroidUtilities.dp(52));
        lp.setMargins(AndroidUtilities.dp(16), AndroidUtilities.dp(4), AndroidUtilities.dp(16), AndroidUtilities.dp(16));
        content.addView(button, lp);

        ScrollView scroll = new ScrollView(context);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.addView(content);
        sheet.setCustomView(scroll);
        f.showDialog(sheet);
    }

    /** One line of the table: the name of the fact on the left, the value on the right, and a small rarity chip. */
    private static View row(Context context, String label, String value, String chip) {
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(AndroidUtilities.dp(24), AndroidUtilities.dp(10), AndroidUtilities.dp(24), AndroidUtilities.dp(10));

        TextView l = new TextView(context);
        l.setText(label);
        l.setTextSize(15);
        l.setTypeface(Typeface.DEFAULT_BOLD);
        l.setTextColor(Theme.getColor(Theme.key_dialogTextBlack));
        row.addView(l, new LinearLayout.LayoutParams(AndroidUtilities.dp(112), LinearLayout.LayoutParams.WRAP_CONTENT));

        TextView v = new TextView(context);
        v.setText(value);
        v.setTextSize(16);
        v.setTextColor(Theme.getColor(Theme.key_dialogTextBlack));
        row.addView(v, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        if (chip != null) {
            TextView c = new TextView(context);
            c.setText(chip);
            c.setTextSize(13);
            c.setTextColor(Theme.getColor(Theme.key_dialogTextBlack));
            c.setPadding(AndroidUtilities.dp(9), AndroidUtilities.dp(3), AndroidUtilities.dp(9), AndroidUtilities.dp(3));
            c.setBackground(Theme.createRoundRectDrawable(AndroidUtilities.dp(11), ColorUtils.setAlphaComponent(Theme.getColor(Theme.key_dialogTextBlack), 30)));
            LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            cp.setMargins(AndroidUtilities.dp(8), 0, 0, 0);
            row.addView(c, cp);
        }
        return row;
    }

    // ------------------------------------------------------------------ the three dots menu of a gift in the collection

    private static void addSkinSettings(BaseFragment f, BottomSheet sheet, Data d, List<CharSequence> labels, List<Runnable> actions) {
        if (d.script == null) {
            return;
        }
        labels.add(s(R.string.SofntSkinSettingsTitle));
        actions.add(() -> {
            sheet.dismiss();
            SofntSkinDialog.show(f, d.gift.id, d.skin.directory, d.info, d.script, d.image);
        });
    }

    private static void showMenu(BaseFragment f, BottomSheet sheet, Data d, GiftInstance inst, Runnable onChanged) {
        final Gift g = d.gift;
        Context context = f.getParentActivity();
        if (context == null) {
            return;
        }
        List<CharSequence> labels = new ArrayList<>();
        List<Runnable> actions = new ArrayList<>();
        labels.add(s(R.string.SofntSheetCopyLink));
        actions.add(() -> copyLink(context, GiftLink.sofntUrl(g.id, inst.number)));
        final int account = f.getCurrentAccount();
        final long me = UserConfig.getInstance(account).getClientUserId();
        String pinKey = SofntCollectibles.key(inst);
        labels.add(s(SofntCollectibles.pinned(me, pinKey) ? R.string.SofntUnpin : R.string.SofntPin));
        actions.add(() -> SofntCollectibles.toggle(account, pinKey, onChanged));
        if (SofntGiftStatus.is(me, inst)) {
            labels.add(s(R.string.SofntStatusClear));
            actions.add(() -> SofntGiftStatus.clear(account, me, () -> Toast.makeText(context, s(R.string.SofntStatusClearDone), Toast.LENGTH_SHORT).show()));
        } else {
            labels.add(s(R.string.SofntStatusSet));
            actions.add(() -> SofntGiftStatus.set(account, me, inst, () -> Toast.makeText(context, s(R.string.SofntStatusSetDone), Toast.LENGTH_SHORT).show()));
        }
        addSkinSettings(f, sheet, d, labels, actions);
        labels.add(s(R.string.SofntGiftRemoveFromCollection));
        actions.add(() -> {
            sheet.dismiss();
            SofntGiftDialogs.confirmRemove(f, inst, onChanged);
        });
        if (SofntGiftReportFlow.canReport(f, g)) {
            labels.add(s(R.string.SofntReport));
            actions.add(() -> SofntGiftReportFlow.start(f, g, inst.number));
        }
        AlertDialog.Builder b = new AlertDialog.Builder(context, f.getResourceProvider());
        b.setTitle(g.name + " #" + inst.number);
        b.setItems(labels.toArray(new CharSequence[0]), (dialog, which) -> actions.get(which).run());
        f.showDialog(b.create());
    }

    /** The three dots of a gift's page: copy the link, and edit when you are the author. */
    private static void showGiftMenu(BaseFragment f, BottomSheet sheet, Data d) {
        final Gift g = d.gift;
        final long own = d.ownId;
        Context context = f.getParentActivity();
        if (context == null) {
            return;
        }
        List<CharSequence> labels = new ArrayList<>();
        List<Runnable> actions = new ArrayList<>();
        labels.add(s(R.string.SofntSheetCopyLink));
        actions.add(() -> copyLink(context, GiftLink.sofntGiftUrl(g.id)));
        addSkinSettings(f, sheet, d, labels, actions);
        if (GiftEditing.canEdit(g, own, false)) {
            labels.add(s(R.string.SofntSheetEdit));
            actions.add(() -> {
                sheet.dismiss();
                f.presentFragment(new SofntGiftEditorActivity(g.id));
            });
        }
        if (SofntGiftReportFlow.canReport(f, g)) {
            labels.add(s(R.string.SofntReport));
            actions.add(() -> SofntGiftReportFlow.start(f, g, 0));
        }
        AlertDialog.Builder b = new AlertDialog.Builder(context, f.getResourceProvider());
        b.setTitle(g.name);
        b.setItems(labels.toArray(new CharSequence[0]), (dialog, which) -> actions.get(which).run());
        f.showDialog(b.create());
    }

    private static void copyLink(Context context, String link) {
        AndroidUtilities.addToClipboard(link);
        Toast.makeText(context, s(R.string.SofntSheetLinkCopied), Toast.LENGTH_SHORT).show();
    }
}
