package com.sofnt.messenger.ui;

import android.content.Context;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;

import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.sofnt.messenger.SofntConfig;
import com.sofnt.messenger.SofntKeys;

import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Cells.HeaderCell;
import org.telegram.ui.Cells.ShadowSectionCell;
import org.telegram.ui.Cells.SlideIntChooseView;
import org.telegram.ui.Cells.TextCheckCell;
import org.telegram.ui.Cells.TextInfoPrivacyCell;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.RecyclerListView;

/** Design -> Chat background parallax (FR-24): the background of a chat moves a little while the messages scroll. */
public class SofntParallaxActivity extends BaseFragment {

    private static final int TYPE_CHECK = 0;
    private static final int TYPE_HEADER = 1;
    private static final int TYPE_SLIDER = 2;
    private static final int TYPE_INFO = 3;
    private static final int TYPE_SHADOW = 4;

    private RecyclerListView listView;
    private ListAdapter adapter;

    private int rowCount;
    private int enabledRow;
    private int enabledInfoRow;
    private int strengthHeaderRow;
    private int strengthRow;
    private int strengthInfoRow;

    @Override
    public boolean onFragmentCreate() {
        rowCount = 0;
        enabledRow = rowCount++;
        enabledInfoRow = rowCount++;
        strengthHeaderRow = rowCount++;
        strengthRow = rowCount++;
        strengthInfoRow = rowCount++;
        return super.onFragmentCreate();
    }

    @Override
    public View createView(Context context) {
        actionBar.setBackButtonImage(R.drawable.ic_ab_back);
        actionBar.setAllowOverlayTitle(true);
        actionBar.setTitle(LocaleController.getString(R.string.sofnt_menu_design_parallax_title));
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
            if (position == enabledRow) {
                boolean enabled = !SofntConfig.getBoolean(SofntKeys.PARALLAX_ENABLED);
                SofntConfig.put(SofntKeys.PARALLAX_ENABLED, enabled);
                if (view instanceof TextCheckCell) {
                    ((TextCheckCell) view).setChecked(enabled);
                }
            }
        });
        frameLayout.addView(listView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));
        return fragmentView;
    }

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
            return holder.getAdapterPosition() == enabledRow;
        }

        @Override
        public int getItemViewType(int position) {
            if (position == enabledRow) {
                return TYPE_CHECK;
            } else if (position == strengthHeaderRow) {
                return TYPE_HEADER;
            } else if (position == strengthRow) {
                return TYPE_SLIDER;
            } else if (position == enabledInfoRow || position == strengthInfoRow) {
                return TYPE_INFO;
            }
            return TYPE_SHADOW;
        }

        @Override
        public RecyclerView.ViewHolder onCreateViewHolder(ViewGroup parent, int viewType) {
            View view;
            switch (viewType) {
                case TYPE_CHECK:
                    view = new TextCheckCell(context);
                    view.setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundWhite));
                    break;
                case TYPE_HEADER:
                    view = new HeaderCell(context);
                    view.setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundWhite));
                    break;
                case TYPE_SLIDER:
                    view = new SlideIntChooseView(context, getResourceProvider());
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

        @Override
        public void onBindViewHolder(RecyclerView.ViewHolder holder, int position) {
            switch (holder.getItemViewType()) {
                case TYPE_CHECK: {
                    TextCheckCell cell = (TextCheckCell) holder.itemView;
                    cell.setTextAndCheck(LocaleController.getString(R.string.SofntParallax), SofntConfig.getBoolean(SofntKeys.PARALLAX_ENABLED), false);
                    break;
                }
                case TYPE_HEADER: {
                    ((HeaderCell) holder.itemView).setText(LocaleController.getString(R.string.SofntParallaxStrength));
                    break;
                }
                case TYPE_SLIDER: {
                    SlideIntChooseView cell = (SlideIntChooseView) holder.itemView;
                    cell.set(SofntConfig.getInt(SofntKeys.PARALLAX_STRENGTH),
                            SlideIntChooseView.Options.make(0, 10, 100,
                                    v -> LocaleController.formatString("SofntPingPercent", R.string.SofntPingPercent, v)),
                            value -> SofntConfig.put(SofntKeys.PARALLAX_STRENGTH, value));
                    break;
                }
                case TYPE_INFO: {
                    TextInfoPrivacyCell cell = (TextInfoPrivacyCell) holder.itemView;
                    cell.setBackgroundDrawable(Theme.getThemedDrawableByKey(context, R.drawable.greydivider, Theme.key_windowBackgroundGrayShadow));
                    cell.setText(position == enabledInfoRow ? LocaleController.getString(R.string.SofntParallaxInfo) : LocaleController.getString(R.string.SofntParallaxStrengthInfo));
                    break;
                }
                case TYPE_SHADOW:
                default:
                    break;
            }
        }
    }
}
