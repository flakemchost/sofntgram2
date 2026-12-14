package com.sofnt.messenger.ui;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.Typeface;
import android.net.Uri;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.sofnt.messenger.fonts.SofntFontSlots;
import com.sofnt.messenger.fonts.SofntFonts;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Cells.HeaderCell;
import org.telegram.ui.Cells.ShadowSectionCell;
import org.telegram.ui.Cells.TextCell;
import org.telegram.ui.Cells.TextInfoPrivacyCell;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.RecyclerListView;

/**
 * Design -> Fonts (FR-21): import your own .ttf / .otf fonts. One font for everything, or a separate file for the main text,
 * bold, italic and monospace. A preview at the top shows the four styles.
 */
public class SofntFontsActivity extends BaseFragment {

    private static final int TYPE_PREVIEW = 0;
    private static final int TYPE_HEADER = 1;
    private static final int TYPE_VALUE = 2;
    private static final int TYPE_INFO = 3;
    private static final int TYPE_SHADOW = 4;

    private static final int REQUEST_FONT = 7401;

    private RecyclerListView listView;
    private ListAdapter adapter;
    private PreviewCell preview;

    private int rowCount;
    private int previewRow;
    private int previewShadowRow;
    private int allHeaderRow;
    private int allRow;
    private int allInfoRow;
    private int slotsHeaderRow;
    private int regularRow;
    private int boldRow;
    private int italicRow;
    private int monoRow;
    private int slotsInfoRow;
    private int resetRow;
    private int endRow;

    /** Slot that the picked file is meant for (a slot name or SofntFonts.ALL). */
    private String pendingSlot;

    @Override
    public boolean onFragmentCreate() {
        updateRows();
        return super.onFragmentCreate();
    }

    private void updateRows() {
        rowCount = 0;
        previewRow = rowCount++;
        previewShadowRow = rowCount++;
        allHeaderRow = rowCount++;
        allRow = rowCount++;
        allInfoRow = rowCount++;
        slotsHeaderRow = rowCount++;
        regularRow = rowCount++;
        boldRow = rowCount++;
        italicRow = rowCount++;
        monoRow = rowCount++;
        slotsInfoRow = rowCount++;
        resetRow = rowCount++;
        endRow = rowCount++;
    }

    @Override
    public View createView(Context context) {
        actionBar.setBackButtonImage(R.drawable.ic_ab_back);
        actionBar.setAllowOverlayTitle(true);
        actionBar.setTitle(LocaleController.getString(R.string.sofnt_menu_design_fonts_title));
        actionBar.setActionBarMenuOnItemClick(new ActionBar.ActionBarMenuOnItemClick() {
            @Override
            public void onItemClick(int id) {
                if (id == -1) {
                    finishFragment();
                }
            }
        });

        fragmentView = new FrameLayout(context);
        fragmentView.setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundGray));
        FrameLayout frameLayout = (FrameLayout) fragmentView;

        adapter = new ListAdapter(context);
        listView = new RecyclerListView(context);
        listView.setVerticalScrollBarEnabled(false);
        listView.setLayoutManager(new LinearLayoutManager(context, LinearLayoutManager.VERTICAL, false));
        listView.setAdapter(adapter);
        listView.setOnItemClickListener((view, position) -> {
            if (position == allRow) {
                chooseFor(SofntFonts.ALL);
            } else if (position == regularRow) {
                chooseFor(SofntFontSlots.REGULAR);
            } else if (position == boldRow) {
                chooseFor(SofntFontSlots.BOLD);
            } else if (position == italicRow) {
                chooseFor(SofntFontSlots.ITALIC);
            } else if (position == monoRow) {
                chooseFor(SofntFontSlots.MONO);
            } else if (position == resetRow) {
                askReset();
            }
        });
        frameLayout.addView(listView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));
        return fragmentView;
    }

    // ---------------------------------------------------------------- choosing

    private static String slotTitle(String slot) {
        switch (slot) {
            case SofntFontSlots.BOLD:
                return LocaleController.getString(R.string.SofntFontBold);
            case SofntFontSlots.ITALIC:
                return LocaleController.getString(R.string.SofntFontItalic);
            case SofntFontSlots.MONO:
                return LocaleController.getString(R.string.SofntFontMono);
            default:
                return LocaleController.getString(R.string.SofntFontRegular);
        }
    }

    private void chooseFor(String slot) {
        if (getParentActivity() == null) {
            return;
        }
        final boolean has = SofntFonts.ALL.equals(slot) ? SofntFonts.hasAny() : SofntFonts.nameOf(slot) != null;
        if (!has) {
            pickFile(slot);
            return;
        }
        AlertDialog.Builder builder = new AlertDialog.Builder(getParentActivity(), getResourceProvider());
        builder.setTitle(SofntFonts.ALL.equals(slot) ? LocaleController.getString(R.string.SofntFontAll) : slotTitle(slot));
        builder.setItems(new CharSequence[]{
                LocaleController.getString(R.string.SofntFontPick),
                LocaleController.getString(R.string.SofntFontDefault)
        }, (dialog, which) -> {
            if (which == 0) {
                pickFile(slot);
            } else {
                SofntFonts.clear(slot);
                refresh();
                Toast.makeText(getParentActivity(), LocaleController.getString(R.string.SofntFontRestart), Toast.LENGTH_SHORT).show();
            }
        });
        builder.setNegativeButton(LocaleController.getString(R.string.Cancel), null);
        showDialog(builder.create());
    }

    private void pickFile(String slot) {
        if (getParentActivity() == null) {
            return;
        }
        pendingSlot = slot;
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("*/*"); // .ttf / .otf have no reliable mime type: the content of the file is checked instead
        startActivityForResult(intent, REQUEST_FONT);
    }

    @Override
    public void onActivityResultFragment(int requestCode, int resultCode, Intent data) {
        if (requestCode != REQUEST_FONT || resultCode != Activity.RESULT_OK || data == null || data.getData() == null || pendingSlot == null) {
            return;
        }
        final Context context = getParentActivity();
        if (context == null) {
            return;
        }
        final Uri uri = data.getData();
        final String slot = pendingSlot;
        pendingSlot = null;
        final AlertDialog progress = new AlertDialog(context, AlertDialog.ALERT_TYPE_SPINNER);
        progress.showDelayed(300);
        SofntFonts.importFont(context, uri, slot, result -> {
            progress.dismiss();
            if (getParentActivity() == null) {
                return;
            }
            String text;
            switch (result) {
                case SofntFonts.OK:
                    text = LocaleController.getString(R.string.SofntFontRestart);
                    break;
                case SofntFonts.ERR_TOO_BIG:
                    text = LocaleController.getString(R.string.SofntFontTooBig);
                    break;
                case SofntFonts.ERR_NOT_A_FONT:
                    text = LocaleController.getString(R.string.SofntFontNotAFont);
                    break;
                default:
                    text = LocaleController.getString(R.string.SofntFontReadError);
                    break;
            }
            Toast.makeText(getParentActivity(), text, Toast.LENGTH_LONG).show();
            refresh();
        });
    }

    private void askReset() {
        if (getParentActivity() == null || !SofntFonts.hasAny()) {
            return;
        }
        AlertDialog.Builder builder = new AlertDialog.Builder(getParentActivity(), getResourceProvider());
        builder.setTitle(LocaleController.getString(R.string.SofntFontResetAll));
        builder.setMessage(LocaleController.getString(R.string.SofntFontResetAsk));
        builder.setPositiveButton(LocaleController.getString(R.string.OK), (dialog, which) -> {
            SofntFonts.clear(SofntFonts.ALL);
            refresh();
            Toast.makeText(getParentActivity(), LocaleController.getString(R.string.SofntFontRestart), Toast.LENGTH_SHORT).show();
        });
        builder.setNegativeButton(LocaleController.getString(R.string.Cancel), null);
        showDialog(builder.create());
    }

    private void refresh() {
        if (adapter != null) {
            adapter.notifyDataSetChanged();
        }
        if (preview != null) {
            preview.update();
        }
    }

    // ---------------------------------------------------------------- preview

    /** Four sample lines: each one is drawn with the font of its slot (or the standard font while the slot is empty). */
    private static class PreviewCell extends LinearLayout {
        private final TextView regular;
        private final TextView bold;
        private final TextView italic;
        private final TextView mono;

        PreviewCell(Context context) {
            super(context);
            setOrientation(VERTICAL);
            setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundWhite));
            setPadding(AndroidUtilities.dp(20), AndroidUtilities.dp(14), AndroidUtilities.dp(20), AndroidUtilities.dp(14));
            regular = line(context, 18);
            bold = line(context, 18);
            italic = line(context, 18);
            mono = line(context, 16);
            update();
        }

        private TextView line(Context context, int size) {
            TextView t = new TextView(context);
            t.setTextSize(size);
            t.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText));
            t.setPadding(0, AndroidUtilities.dp(3), 0, AndroidUtilities.dp(3));
            addView(t, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
            return t;
        }

        void update() {
            regular.setText(LocaleController.getString(R.string.SofntFontSampleRegular));
            bold.setText(LocaleController.getString(R.string.SofntFontSampleBold));
            italic.setText(LocaleController.getString(R.string.SofntFontSampleItalic));
            mono.setText(LocaleController.getString(R.string.SofntFontSampleMono));
            Typeface r = SofntFonts.slot(SofntFontSlots.REGULAR);
            Typeface b = SofntFonts.slot(SofntFontSlots.BOLD);
            Typeface i = SofntFonts.slot(SofntFontSlots.ITALIC);
            Typeface m = SofntFonts.slot(SofntFontSlots.MONO);
            regular.setTypeface(r != null ? r : Typeface.DEFAULT);
            bold.setTypeface(b != null ? b : Typeface.DEFAULT_BOLD);
            italic.setTypeface(i != null ? i : Typeface.defaultFromStyle(Typeface.ITALIC));
            mono.setTypeface(m != null ? m : Typeface.MONOSPACE);
        }
    }

    // ---------------------------------------------------------------- adapter

    private class ListAdapter extends RecyclerListView.SelectionAdapter {
        private final Context context;

        ListAdapter(Context context) {
            this.context = context;
        }

        @Override
        public int getItemCount() {
            return rowCount;
        }

        @Override
        public boolean isEnabled(RecyclerView.ViewHolder holder) {
            int p = holder.getAdapterPosition();
            return p == allRow || p == regularRow || p == boldRow || p == italicRow || p == monoRow || p == resetRow;
        }

        @Override
        public int getItemViewType(int position) {
            if (position == previewRow) {
                return TYPE_PREVIEW;
            } else if (position == allHeaderRow || position == slotsHeaderRow) {
                return TYPE_HEADER;
            } else if (position == allRow || position == regularRow || position == boldRow || position == italicRow || position == monoRow || position == resetRow) {
                return TYPE_VALUE;
            } else if (position == allInfoRow || position == slotsInfoRow) {
                return TYPE_INFO;
            }
            return TYPE_SHADOW;
        }

        @Override
        public RecyclerView.ViewHolder onCreateViewHolder(ViewGroup parent, int viewType) {
            View view;
            switch (viewType) {
                case TYPE_PREVIEW:
                    preview = new PreviewCell(context);
                    view = preview;
                    break;
                case TYPE_HEADER:
                    view = new HeaderCell(context);
                    view.setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundWhite));
                    break;
                case TYPE_VALUE:
                    view = new TextCell(context);
                    view.setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundWhite));
                    break;
                case TYPE_INFO:
                    view = new TextInfoPrivacyCell(context);
                    break;
                default:
                    view = new ShadowSectionCell(context);
                    break;
            }
            view.setLayoutParams(new RecyclerView.LayoutParams(RecyclerView.LayoutParams.MATCH_PARENT, RecyclerView.LayoutParams.WRAP_CONTENT));
            return new RecyclerListView.Holder(view);
        }

        private String valueOf(String slot) {
            String name = SofntFonts.nameOf(slot);
            return name != null ? name : LocaleController.getString(R.string.SofntFontStandard);
        }

        @Override
        public void onBindViewHolder(RecyclerView.ViewHolder holder, int position) {
            switch (holder.getItemViewType()) {
                case TYPE_HEADER: {
                    HeaderCell cell = (HeaderCell) holder.itemView;
                    cell.setText(position == allHeaderRow ? LocaleController.getString(R.string.SofntFontAllHeader) : LocaleController.getString(R.string.SofntFontSlotsHeader));
                    break;
                }
                case TYPE_VALUE: {
                    TextCell cell = (TextCell) holder.itemView;
                    if (position == allRow) {
                        cell.setText(LocaleController.getString(R.string.SofntFontAll), false);
                    } else if (position == regularRow) {
                        cell.setTextAndValue(slotTitle(SofntFontSlots.REGULAR), valueOf(SofntFontSlots.REGULAR), true);
                    } else if (position == boldRow) {
                        cell.setTextAndValue(slotTitle(SofntFontSlots.BOLD), valueOf(SofntFontSlots.BOLD), true);
                    } else if (position == italicRow) {
                        cell.setTextAndValue(slotTitle(SofntFontSlots.ITALIC), valueOf(SofntFontSlots.ITALIC), true);
                    } else if (position == monoRow) {
                        cell.setTextAndValue(slotTitle(SofntFontSlots.MONO), valueOf(SofntFontSlots.MONO), false);
                    } else {
                        cell.setText(LocaleController.getString(R.string.SofntFontResetAll), false);
                    }
                    break;
                }
                case TYPE_INFO: {
                    TextInfoPrivacyCell cell = (TextInfoPrivacyCell) holder.itemView;
                    cell.setBackgroundDrawable(Theme.getThemedDrawableByKey(context, R.drawable.greydivider, Theme.key_windowBackgroundGrayShadow));
                    cell.setText(position == allInfoRow ? LocaleController.getString(R.string.SofntFontAllInfo) : LocaleController.getString(R.string.SofntFontSlotsInfo));
                    break;
                }
                case TYPE_SHADOW: {
                    holder.itemView.setBackgroundDrawable(Theme.getThemedDrawableByKey(context, position == endRow ? R.drawable.greydivider_bottom : R.drawable.greydivider, Theme.key_windowBackgroundGrayShadow));
                    break;
                }
                default:
                    break;
            }
        }
    }
}
