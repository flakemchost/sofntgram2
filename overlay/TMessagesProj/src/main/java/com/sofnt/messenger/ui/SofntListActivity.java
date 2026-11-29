package com.sofnt.messenger.ui;

import android.content.Context;
import android.graphics.Bitmap;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;

import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Cells.ShadowSectionCell;
import org.telegram.ui.Cells.TextCell;
import org.telegram.ui.Cells.TextInfoPrivacyCell;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.RecyclerListView;

import java.util.ArrayList;

/** A simple settings-style screen: a title, a list of rows, and optionally a button fixed at the bottom. */
public abstract class SofntListActivity extends BaseFragment {

    protected static final int TYPE_ROW = 0;
    protected static final int TYPE_INFO = 1;
    protected static final int TYPE_SHADOW = 2;
    protected static final int TYPE_OPTION = 3;
    protected static final int TYPE_PREVIEW = 4;

    protected static final class Row {
        final int type;
        String title;
        String value;
        Object tag;
        boolean checked;      // TYPE_OPTION
        int swatchColor;      // TYPE_OPTION: color circle, or the backdrop of a TYPE_PREVIEW
        Bitmap bitmap;        // TYPE_OPTION: pattern picture; TYPE_PREVIEW: the gift picture
        byte[] gifBytes;      // TYPE_PREVIEW: the GIF itself when the picture is animated
        String author;        // TYPE_PREVIEW
        boolean backdrop;     // TYPE_PREVIEW

        Row(int type, String title, String value, Object tag) {
            this.type = type;
            this.title = title;
            this.value = value;
            this.tag = tag;
        }
    }

    protected final ArrayList<Row> rows = new ArrayList<>();
    protected RecyclerListView listView;
    private ListAdapter adapter;

    protected abstract String screenTitle();

    protected abstract void buildRows();

    protected abstract void onRowClick(Row row);

    /** The back arrow calls this. Return false to stay (the screen then asks its own question). */
    protected boolean canLeave() {
        return true;
    }

    /** A view fixed at the bottom of the screen (a button), or null. */
    protected View createBottomView(Context context) {
        return null;
    }

    @Override
    public View createView(Context context) {
        actionBar.setBackButtonImage(R.drawable.ic_ab_back);
        actionBar.setAllowOverlayTitle(true);
        actionBar.setTitle(screenTitle());
        actionBar.setActionBarMenuOnItemClick(new ActionBar.ActionBarMenuOnItemClick() {
            @Override
            public void onItemClick(int id) {
                if (id == -1 && canLeave()) {
                    finishFragment();
                }
            }
        });

        FrameLayout frame = new FrameLayout(context);
        frame.setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundGray));
        fragmentView = frame;

        adapter = new ListAdapter(context);
        listView = new RecyclerListView(context);
        listView.setVerticalScrollBarEnabled(false);
        listView.setLayoutManager(new LinearLayoutManager(context, LinearLayoutManager.VERTICAL, false));
        listView.setAdapter(adapter);
        listView.setOnItemClickListener((view, position) -> {
            if (position >= 0 && position < rows.size()) {
                onRowClick(rows.get(position));
            }
        });
        frame.addView(listView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT, Gravity.TOP | Gravity.LEFT));

        View bottom = createBottomView(context);
        if (bottom != null) {
            frame.addView(bottom, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, 48, Gravity.BOTTOM, 16, 0, 16, 16));
            listView.setPadding(0, 0, 0, AndroidUtilities.dp(80));
            listView.setClipToPadding(false);
        }
        return fragmentView;
    }

    @Override
    public void onResume() {
        super.onResume();
        refresh();
    }

    public void refresh() {
        rows.clear();
        buildRows();
        if (adapter != null) {
            adapter.notifyDataSetChanged();
        }
    }

    /** Shows a gift card of a fixed width in the middle of the screen. */
    private static final class PreviewCell extends FrameLayout {
        final GiftCardView card;

        PreviewCell(Context context) {
            super(context);
            card = new GiftCardView(context);
            addView(card, LayoutHelper.createFrame(150, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_HORIZONTAL | Gravity.TOP, 0, 14, 0, 14));
            setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundGray));
        }
    }

    private class ListAdapter extends RecyclerListView.SelectionAdapter {
        private final Context context;

        ListAdapter(Context context) {
            this.context = context;
        }

        @Override
        public int getItemCount() {
            return rows.size();
        }

        @Override
        public boolean isEnabled(RecyclerView.ViewHolder holder) {
            int position = holder.getAdapterPosition();
            if (position < 0 || position >= rows.size()) {
                return false;
            }
            int type = rows.get(position).type;
            return type == TYPE_ROW || type == TYPE_OPTION;
        }

        @Override
        public int getItemViewType(int position) {
            return rows.get(position).type;
        }

        @Override
        public RecyclerView.ViewHolder onCreateViewHolder(ViewGroup parent, int viewType) {
            View view;
            switch (viewType) {
                case TYPE_ROW:
                    view = new TextCell(context);
                    view.setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundWhite));
                    break;
                case TYPE_INFO:
                    view = new TextInfoPrivacyCell(context);
                    break;
                case TYPE_OPTION:
                    view = new SofntOptionCell(context);
                    break;
                case TYPE_PREVIEW:
                    view = new PreviewCell(context);
                    break;
                default:
                    view = new ShadowSectionCell(context);
                    break;
            }
            view.setLayoutParams(new RecyclerView.LayoutParams(RecyclerView.LayoutParams.MATCH_PARENT, RecyclerView.LayoutParams.WRAP_CONTENT));
            return new RecyclerListView.Holder(view);
        }

        @Override
        public void onBindViewHolder(RecyclerView.ViewHolder holder, int position) {
            Row row = rows.get(position);
            switch (row.type) {
                case TYPE_ROW:
                    ((TextCell) holder.itemView).setTextAndValue(row.title, row.value == null ? "" : row.value, false);
                    break;
                case TYPE_INFO:
                    ((TextInfoPrivacyCell) holder.itemView).setText(row.title);
                    break;
                case TYPE_OPTION:
                    ((SofntOptionCell) holder.itemView).bind(row.title, row.checked, row.swatchColor, row.bitmap);
                    break;
                case TYPE_PREVIEW:
                    ((PreviewCell) holder.itemView).card.bindPreview(row.title, row.author, row.bitmap, row.gifBytes, row.backdrop, row.swatchColor);
                    break;
            }
        }
    }
}
