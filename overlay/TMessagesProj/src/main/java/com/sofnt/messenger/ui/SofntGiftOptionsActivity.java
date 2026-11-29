package com.sofnt.messenger.ui;

import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.widget.Toast;

import com.sofnt.messenger.gifts.BuiltinOptions;
import com.sofnt.messenger.gifts.GiftDraft;
import com.sofnt.messenger.gifts.GiftImages;
import com.sofnt.messenger.gifts.GiftLimits;
import com.sofnt.messenger.gifts.app.SofntBuiltinPatterns;
import com.sofnt.messenger.gifts.app.SofntGifts;

import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;

/** The list of colors or patterns of a gift: tap to choose or unchoose, and "+" to make your own. */
public class SofntGiftOptionsActivity extends SofntListActivity {

    private static final int REQUEST_PATTERN = 7321;

    private final boolean colors;
    private final SofntGiftEditorState state = SofntGiftEditorState.get();
    private byte[] pendingPattern;

    public SofntGiftOptionsActivity(boolean colors) {
        super();
        this.colors = colors;
    }

    private static String str(int res) {
        return LocaleController.getString(res);
    }

    @Override
    protected String screenTitle() {
        return str(colors ? R.string.SofntColorsTitle : R.string.SofntPatternsTitle);
    }

    @Override
    protected void buildRows() {
        rows.add(new Row(TYPE_ROW, "+  " + str(colors ? R.string.SofntColorAdd : R.string.SofntPatternAdd), "", "add"));
        rows.add(new Row(TYPE_SHADOW, null, null, null));
        if (colors) {
            for (GiftDraft.ColorOption c : state.customColors) {
                rows.add(colorRow(c));
            }
            for (BuiltinOptions.NamedColor n : BuiltinOptions.COLORS) {
                rows.add(colorRow(new GiftDraft.ColorOption(n.name, n.r, n.g, n.b)));
            }
        } else {
            for (GiftDraft.PatternOption p : state.customPatterns) {
                rows.add(patternRow(p, state.thumb("custom:" + p.name, p.data)));
            }
            for (int i = 0; i < BuiltinOptions.PATTERN_NAMES.length; i++) {
                final String shape = BuiltinOptions.PATTERN_SHAPES[i];
                Bitmap b = state.thumb("builtin:" + shape, null);
                if (b == null && !"none".equals(shape)) {
                    b = SofntBuiltinPatterns.render(shape);
                    if (b != null) {
                        state.putThumb("builtin:" + shape, b);
                    }
                }
                Row r = new Row(TYPE_OPTION, BuiltinOptions.PATTERN_NAMES[i], null, Integer.valueOf(i));
                r.bitmap = b;
                r.checked = state.hasPattern(BuiltinOptions.PATTERN_NAMES[i]);
                if (b == null) {
                    r.swatchColor = 0x3A3A44; // "no pattern": an empty dark circle
                }
                rows.add(r);
            }
        }
        rows.add(new Row(TYPE_INFO, str(colors ? R.string.SofntColorsInfo : R.string.SofntPatternsInfo), null, null));
    }

    private Row colorRow(GiftDraft.ColorOption c) {
        Row r = new Row(TYPE_OPTION, c.name, null, c);
        r.swatchColor = Color.rgb(c.r, c.g, c.b);
        r.checked = state.hasColor(c.name);
        return r;
    }

    private Row patternRow(GiftDraft.PatternOption p, Bitmap bitmap) {
        Row r = new Row(TYPE_OPTION, p.name, null, p);
        r.bitmap = bitmap;
        r.checked = state.hasPattern(p.name);
        return r;
    }

    @Override
    protected void onRowClick(Row row) {
        if ("add".equals(row.tag)) {
            if (colors) {
                SofntGiftInputs.askColor(this, Color.rgb(255, 80, 80), "", state::colorNameTaken, color -> {
                    state.customColors.add(0, color);
                    state.toggleColor(color); // a color you just made is chosen at once
                    refresh();
                });
            } else {
                SofntImagePicker.pick(this, REQUEST_PATTERN);
            }
            return;
        }
        if (row.tag instanceof GiftDraft.ColorOption) {
            state.toggleColor((GiftDraft.ColorOption) row.tag);
        } else if (row.tag instanceof GiftDraft.PatternOption) {
            state.togglePattern((GiftDraft.PatternOption) row.tag);
        } else if (row.tag instanceof Integer) {
            state.togglePattern(state.builtinPatternOption((Integer) row.tag));
        }
        refresh();
    }

    @Override
    public void onActivityResultFragment(int requestCode, int resultCode, Intent data) {
        if (requestCode != REQUEST_PATTERN || resultCode != android.app.Activity.RESULT_OK || data == null || data.getData() == null) {
            return;
        }
        final Context context = getParentActivity();
        if (context == null) {
            return;
        }
        SofntImagePicker.read(context, data.getData(), bytes -> {
            String problem = bytes == null ? "image_unreadable"
                    : GiftImages.check(bytes, false, GiftLimits.PATTERN_SIDE_MAX_PX, true, GiftLimits.PATTERN_MAX_BYTES, SofntGifts.PROBE);
            if (problem != null) {
                Toast.makeText(context, SofntGiftErrors.text(problem), Toast.LENGTH_LONG).show();
                return;
            }
            pendingPattern = bytes;
            SofntGiftInputs.askName(this, R.string.SofntPatternName, "", state::patternNameTaken, text -> {
                if (pendingPattern == null) {
                    return;
                }
                GiftDraft.PatternOption option = new GiftDraft.PatternOption(text, pendingPattern);
                pendingPattern = null;
                state.customPatterns.add(0, option);
                state.togglePattern(option);
                refresh();
            });
        });
    }
}
