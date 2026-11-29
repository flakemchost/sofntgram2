package com.sofnt.messenger.ui;

import android.content.Context;
import android.content.Intent;
import android.widget.Toast;

import com.sofnt.messenger.SofntConfig;
import com.sofnt.messenger.SofntKeys;
import com.sofnt.messenger.gifts.GiftDraft;
import com.sofnt.messenger.gifts.GiftLimits;

import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.AlertDialog;

/**
 * The page "Add skins" of the gift editor: a "+" at the top, then the skins. A skin is a complete picture or animation
 * that replaces the picture of the gift (it is not a layer over it). The standard skin is the one set in the editor.
 */
public class SofntGiftSkinsActivity extends SofntListActivity {

    private static final int REQUEST_ADD = 7311;
    private static final int REQUEST_REPLACE = 7312;
    private static final int ROW_ADD = -1;

    private final SofntGiftEditorState state = SofntGiftEditorState.get();
    private byte[] pendingData;    // a picked picture that waits for its name
    private int replaceIndex = -1; // the skin whose picture is being replaced

    private static String str(int res) {
        return LocaleController.getString(res);
    }

    private boolean supporter() {
        return SofntConfig.getBoolean(SofntKeys.GIFTS_SUPPORTER);
    }

    @Override
    protected String screenTitle() {
        return str(R.string.SofntSkinsTitle);
    }

    @Override
    protected void buildRows() {
        rows.add(new Row(TYPE_ROW, "+  " + str(R.string.SofntSkinAdd), "", ROW_ADD));
        rows.add(new Row(TYPE_SHADOW, null, null, null));
        for (int i = 0; i < state.draft.skins.size(); i++) {
            GiftDraft.Skin s = state.draft.skins.get(i);
            String value = (i == 0 ? str(R.string.SofntSkinStandard) + ", " : "") + (s.gif ? "GIF" : "PNG");
            rows.add(new Row(TYPE_ROW, s.name, value, i));
        }
        String info = supporter() ? str(R.string.SofntSkinsUnlimited)
                : String.format(str(R.string.SofntSkinsLimit), Math.max(0, GiftLimits.MAX_SKINS_REGULAR - Math.max(1, state.draft.skins.size())));
        rows.add(new Row(TYPE_INFO, info, null, null));
    }

    @Override
    protected void onRowClick(Row row) {
        if (!(row.tag instanceof Integer)) {
            return;
        }
        int tag = (Integer) row.tag;
        if (tag == ROW_ADD) {
            if (state.draft.skins.isEmpty()) {
                Toast.makeText(getParentActivity(), str(R.string.SofntEditorNeedImage), Toast.LENGTH_LONG).show();
            } else if (!supporter() && state.draft.skins.size() >= GiftLimits.MAX_SKINS_REGULAR) {
                Toast.makeText(getParentActivity(), str(R.string.SofntSkinsLimitReached), Toast.LENGTH_LONG).show();
            } else {
                SofntImagePicker.pick(this, REQUEST_ADD);
            }
            return;
        }
        showSkinMenu(tag);
    }

    private void showSkinMenu(int index) {
        Context context = getParentActivity();
        if (context == null) {
            return;
        }
        final boolean standard = index == 0;
        CharSequence[] items = standard
                ? new CharSequence[]{str(R.string.SofntSkinRename)}
                : new CharSequence[]{str(R.string.SofntSkinRename), str(R.string.SofntSkinReplace), str(R.string.SofntSkinDelete)};
        AlertDialog.Builder b = new AlertDialog.Builder(context, getResourceProvider());
        b.setTitle(state.draft.skins.get(index).name);
        b.setItems(items, (dialog, which) -> {
            if (which == 0) {
                rename(index);
            } else if (which == 1) {
                replaceIndex = index;
                SofntImagePicker.pick(this, REQUEST_REPLACE);
            } else {
                state.draft.skins.remove(index);
                state.dirty = true;
                refresh();
            }
        });
        showDialog(b.create());
    }

    private void rename(int index) {
        SofntGiftInputs.askName(this, R.string.SofntSkinNameTitle, state.draft.skins.get(index).name,
                name -> nameUsedByAnotherSkin(name, index), text -> {
                    state.draft.skins.get(index).name = text;
                    state.dirty = true;
                    refresh();
                });
    }

    private boolean nameUsedByAnotherSkin(String name, int except) {
        for (int i = 0; i < state.draft.skins.size(); i++) {
            if (i != except && state.draft.skins.get(i).name.equalsIgnoreCase(name)) {
                return true;
            }
        }
        return false;
    }

    @Override
    public void onActivityResultFragment(int requestCode, int resultCode, Intent data) {
        if ((requestCode != REQUEST_ADD && requestCode != REQUEST_REPLACE) || resultCode != android.app.Activity.RESULT_OK || data == null || data.getData() == null) {
            return;
        }
        final Context context = getParentActivity();
        if (context == null) {
            return;
        }
        SofntImagePicker.read(context, data.getData(), bytes -> {
            String problem = SofntGiftEditorActivity.checkCard(bytes);
            if (problem != null) {
                Toast.makeText(context, SofntGiftErrors.text(problem), Toast.LENGTH_LONG).show();
                return;
            }
            if (requestCode == REQUEST_REPLACE) {
                if (replaceIndex > 0 && replaceIndex < state.draft.skins.size()) {
                    state.draft.skins.set(replaceIndex, new GiftDraft.Skin(state.draft.skins.get(replaceIndex).name, bytes));
                    state.dirty = true;
                    refresh();
                }
                return;
            }
            pendingData = bytes;
            SofntGiftInputs.askName(this, R.string.SofntSkinNameTitle, "", name -> nameUsedByAnotherSkin(name, -1), text -> {
                if (pendingData != null) {
                    state.draft.skins.add(new GiftDraft.Skin(text, pendingData));
                    pendingData = null;
                    state.dirty = true;
                    refresh();
                }
            });
        });
    }
}
