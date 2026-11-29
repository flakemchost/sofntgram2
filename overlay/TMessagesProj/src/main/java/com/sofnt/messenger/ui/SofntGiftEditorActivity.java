package com.sofnt.messenger.ui;

import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;

import androidx.core.graphics.ColorUtils;

import com.sofnt.messenger.SofntConfig;
import com.sofnt.messenger.SofntKeys;
import com.sofnt.messenger.gifts.GiftBuilder;
import com.sofnt.messenger.gifts.GiftDraft;
import com.sofnt.messenger.gifts.GiftImages;
import com.sofnt.messenger.gifts.GiftLimits;
import com.sofnt.messenger.gifts.LocalGiftRepository;
import com.sofnt.messenger.gifts.app.SofntGifts;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.Utilities;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.Theme;

import java.io.IOException;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;

/** Settings SoFNTgram, Gifts, Create gift. */
public class SofntGiftEditorActivity extends SofntListActivity {

    private static final int REQUEST_IMAGE = 7301;

    private static final int ROW_IMAGE = 1;
    private static final int ROW_NAME = 2;
    private static final int ROW_SKINS = 3;
    private static final int ROW_COLORS = 4;
    private static final int ROW_PATTERNS = 5;

    private SofntGiftEditorState state;

    private static String str(int res) {
        return LocaleController.getString(res);
    }

    @Override
    public boolean onFragmentCreate() {
        state = SofntGiftEditorState.begin();
        return super.onFragmentCreate();
    }

    @Override
    public void onFragmentDestroy() {
        SofntGiftEditorState.end();
        super.onFragmentDestroy();
    }

    @Override
    protected String screenTitle() {
        return str(R.string.SofntEditorTitle);
    }

    @Override
    protected void buildRows() {
        GiftDraft d = state.draft;

        Row preview = new Row(TYPE_PREVIEW, d.name.isEmpty() ? str(R.string.SofntEditorNamePlaceholder) : d.name, null, null);
        preview.bitmap = state.preview;
        preview.gifBytes = !d.skins.isEmpty() && d.skins.get(0).gif ? d.skins.get(0).data : null;
        preview.author = str(R.string.SofntGiftAuthorYou);
        if (!d.colors.isEmpty()) {
            GiftDraft.ColorOption c = d.colors.get(0);
            preview.backdrop = true;
            preview.swatchColor = Color.rgb(c.r, c.g, c.b);
        }
        rows.add(preview);

        String imageValue = d.skins.isEmpty() ? str(R.string.SofntGiftNotSet) : (d.skins.get(0).gif ? "GIF" : "PNG");
        rows.add(new Row(TYPE_ROW, str(R.string.SofntEditorImage), imageValue, ROW_IMAGE));
        rows.add(new Row(TYPE_ROW, str(R.string.SofntEditorName), d.name.isEmpty() ? str(R.string.SofntGiftNotSet) : d.name, ROW_NAME));
        rows.add(new Row(TYPE_ROW, str(R.string.SofntEditorSkins), String.valueOf(Math.max(0, d.skins.size() - 1)), ROW_SKINS));
        rows.add(new Row(TYPE_SHADOW, null, null, null));
        rows.add(new Row(TYPE_ROW, str(R.string.SofntEditorColors), String.valueOf(d.colors.size()), ROW_COLORS));
        rows.add(new Row(TYPE_ROW, str(R.string.SofntEditorPatterns), String.valueOf(d.patterns.size()), ROW_PATTERNS));
        int skins = Math.max(1, d.skins.size());
        rows.add(new Row(TYPE_INFO, String.format(str(R.string.SofntEditorVariants), (long) skins * d.colors.size() * d.patterns.size(),
                skins, d.colors.size(), d.patterns.size()), null, null));
    }

    @Override
    protected void onRowClick(Row row) {
        if (!(row.tag instanceof Integer)) {
            return;
        }
        switch ((Integer) row.tag) {
            case ROW_IMAGE:
                SofntImagePicker.pick(this, REQUEST_IMAGE);
                break;
            case ROW_NAME:
                SofntGiftInputs.askName(this, R.string.SofntEditorName, state.draft.name, null, text -> {
                    state.draft.name = text;
                    state.dirty = true;
                    refresh();
                });
                break;
            case ROW_SKINS:
                presentFragment(new SofntGiftSkinsActivity());
                break;
            case ROW_COLORS:
                presentFragment(new SofntGiftOptionsActivity(true));
                break;
            case ROW_PATTERNS:
                presentFragment(new SofntGiftOptionsActivity(false));
                break;
        }
    }

    // ------------------------------------------------------------------ the standard skin

    @Override
    public void onActivityResultFragment(int requestCode, int resultCode, Intent data) {
        if (requestCode != REQUEST_IMAGE || resultCode != android.app.Activity.RESULT_OK || data == null || data.getData() == null) {
            return;
        }
        final Context context = getParentActivity();
        if (context == null) {
            return;
        }
        SofntImagePicker.read(context, data.getData(), bytes -> {
            String problem = checkCard(bytes);
            if (problem != null) {
                Toast.makeText(context, SofntGiftErrors.text(problem), Toast.LENGTH_LONG).show();
                return;
            }
            if (state.draft.skins.isEmpty()) {
                state.draft.skins.add(new GiftDraft.Skin("Default", bytes));
            } else {
                state.draft.skins.set(0, new GiftDraft.Skin(state.draft.skins.get(0).name, bytes));
            }
            state.preview = SofntGiftEditorState.decode(bytes, 400);
            state.dirty = true;
            refresh();
        });
    }

    /** @return null when the file is a fine card picture, otherwise a problem code */
    static String checkCard(byte[] bytes) {
        if (bytes == null) {
            return "image_unreadable";
        }
        boolean gif = GiftImages.isGif(bytes);
        return GiftImages.check(bytes, gif, GiftLimits.CARD_SIDE_MAX_PX, false,
                gif ? GiftLimits.CARD_GIF_MAX_BYTES : GiftLimits.CARD_PNG_MAX_BYTES, SofntGifts.PROBE);
    }

    // ------------------------------------------------------------------ create

    @Override
    protected View createBottomView(Context context) {
        TextView button = new TextView(context);
        button.setText(str(R.string.SofntEditorCreate));
        button.setGravity(Gravity.CENTER);
        button.setTypeface(Typeface.DEFAULT_BOLD);
        button.setTextSize(15);
        button.setTextColor(Theme.getColor(Theme.key_featuredStickers_buttonText));
        int base = Theme.getColor(Theme.key_featuredStickers_addButton);
        button.setBackground(Theme.createSimpleSelectorRoundRectDrawable(AndroidUtilities.dp(8), base, ColorUtils.blendARGB(base, Color.BLACK, 0.15f)));
        button.setOnClickListener(v -> create());
        return button;
    }

    private void create() {
        final Context context = getParentActivity();
        if (context == null) {
            return;
        }
        final GiftDraft d = state.draft;
        d.authorId = UserConfig.getInstance(currentAccount).getClientUserId();
        d.supporter = SofntConfig.getBoolean(SofntKeys.GIFTS_SUPPORTER);
        if (d.skins.isEmpty()) {
            Toast.makeText(context, str(R.string.SofntEditorNeedImage), Toast.LENGTH_LONG).show();
            return;
        }
        final AlertDialog progress = new AlertDialog(context, AlertDialog.ALERT_TYPE_SPINNER);
        progress.show();
        Utilities.globalQueue.postRunnable(() -> {
            LocalGiftRepository repo = SofntGifts.repo();
            GiftBuilder.Built built = GiftBuilder.build(d, new HashSet<>(repo.listGiftIds()), SofntGifts.PROBE,
                    System.currentTimeMillis() / 1000, new SecureRandom().nextLong());
            final List<String> errors = new ArrayList<>(built.errors);
            if (built.ok()) {
                try {
                    repo.writeGift(built.gift, built.infos, built.numbers, built.files);
                } catch (IOException e) {
                    errors.add("save_failed");
                }
            }
            AndroidUtilities.runOnUIThread(() -> {
                progress.dismiss();
                if (errors.isEmpty()) {
                    Toast.makeText(context, str(R.string.SofntEditorCreated), Toast.LENGTH_LONG).show();
                    state.dirty = false;
                    finishFragment();
                } else {
                    showErrors(errors);
                }
            });
        });
    }

    private void showErrors(List<String> errors) {
        Context context = getParentActivity();
        if (context == null) {
            return;
        }
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < errors.size() && i < 6; i++) {
            sb.append("• ").append(SofntGiftErrors.text(errors.get(i))).append('\n');
        }
        AlertDialog.Builder b = new AlertDialog.Builder(context, getResourceProvider());
        b.setTitle(str(R.string.SofntEditorCreate));
        b.setMessage(sb.toString().trim());
        b.setPositiveButton(str(R.string.SofntGiftClose), null);
        showDialog(b.create());
    }

    // ------------------------------------------------------------------ leaving

    @Override
    protected boolean canLeave() {
        if (!state.dirty) {
            return true;
        }
        askLeave();
        return false;
    }

    @Override
    public boolean onBackPressed(boolean invoked) {
        if (state != null && state.dirty) {
            if (invoked) {
                askLeave();
            }
            return false;
        }
        return super.onBackPressed(invoked);
    }

    private void askLeave() {
        Context context = getParentActivity();
        if (context == null) {
            return;
        }
        AlertDialog.Builder b = new AlertDialog.Builder(context, getResourceProvider());
        b.setTitle(str(R.string.SofntEditorLeaveTitle));
        b.setMessage(str(R.string.SofntEditorLeaveText));
        b.setPositiveButton(str(R.string.SofntEditorLeave), (dialog, which) -> {
            state.dirty = false;
            finishFragment();
        });
        b.setNegativeButton(str(R.string.Cancel), null);
        showDialog(b.create());
    }
}
