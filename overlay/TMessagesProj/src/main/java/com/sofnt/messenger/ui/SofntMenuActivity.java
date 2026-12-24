package com.sofnt.messenger.ui;

import android.content.Context;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.sofnt.messenger.menu.SofntMenuNode;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.CubicBezierInterpolator;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.RecyclerListView;

/**
 * One level of the SoFntGram settings structure (SofntMenuTree): a list of the children of a node.
 * A node without children is a screen without settings yet: it shows an empty state (the node is not hidden, so the navigation is ready for the feature).
 * Screens with working settings are SofntSectionActivity.
 */
public class SofntMenuActivity extends BaseFragment implements NotificationCenter.NotificationCenterDelegate {

    private final SofntMenuNode node;
    private RecyclerListView listView;
    private RecyclerView.Adapter<?> listAdapter;
    private boolean animated;

    public SofntMenuActivity(SofntMenuNode node) {
        this.node = node;
    }

    @Override
    public View createView(Context context) {
        actionBar.setBackButtonImage(R.drawable.ic_ab_back);
        actionBar.setAllowOverlayTitle(true);
        actionBar.setTitle(SofntMenuRes.title(context, "root".equals(node.key) ? null : node));
        actionBar.setActionBarMenuOnItemClick(new ActionBar.ActionBarMenuOnItemClick() {
            @Override
            public void onItemClick(int id) {
                if (id == -1) {
                    finishFragment();
                }
            }
        });

        FrameLayout frame = new FrameLayout(context);
        fragmentView = frame;
        frame.setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundGray));

        if (node.children().isEmpty()) {
            frame.addView(createEmptyState(context), LayoutHelper.createFrame(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER, 32, 0, 32, 60));
            return fragmentView;
        }

        listView = new RecyclerListView(context);
        listView.setVerticalScrollBarEnabled(false);
        listView.setLayoutManager(new LinearLayoutManager(context, LinearLayoutManager.VERTICAL, false));
        Adapter adapter = new Adapter(context);
        listAdapter = adapter;
        listView.setAdapter(adapter);
        listView.setOnItemClickListener((view, position) -> open(node.children().get(position)));
        frame.addView(listView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));
        return fragmentView;
    }

    @Override
    public boolean onFragmentCreate() {
        NotificationCenter.getGlobalInstance().addObserver(this, NotificationCenter.didSetNewTheme);
        NotificationCenter.getGlobalInstance().addObserver(this, NotificationCenter.sofntConfigChanged);
        return super.onFragmentCreate();
    }

    @Override
    public void onFragmentDestroy() {
        NotificationCenter.getGlobalInstance().removeObserver(this, NotificationCenter.didSetNewTheme);
        NotificationCenter.getGlobalInstance().removeObserver(this, NotificationCenter.sofntConfigChanged);
        super.onFragmentDestroy();
    }

    /** The icons follow the black and white setting and the theme. */
    @Override
    public void didReceivedNotification(int id, int account, Object... args) {
        if (listAdapter != null) {
            listAdapter.notifyDataSetChanged();
        }
    }

    private void open(SofntMenuNode child) {
        if ("profile_look".equals(child.section)) {
            presentFragment(new LookActivity(0));
            return;
        }
        if ("profile_gifts".equals(child.section)) {
            // the gifts screen has all the gift settings itself: no extra step
            presentFragment(new SofntGiftsActivity(SofntGiftsActivity.MODE_HUB));
            return;
        }
        if ("integrations_music".equals(child.section)) {
            presentFragment(new SofntMusicActivity());
            return;
        }
        // FR-50: the theme screens are their own screens (SofntThemesActivity and what it opens)
        if ("design_themes".equals(child.section)) {
            presentFragment(new SofntThemesActivity());
            return;
        }
        if ("design_statusbar".equals(child.section)) {
            presentFragment(new SofntAppearanceActivity());
            return;
        }
        if ("design_wallpapers".equals(child.section)) {
            presentFragment(new SofntThemeWallpaperActivity());
            return;
        }
        if ("design_bubbles".equals(child.section)) {
            presentFragment(new SofntBubblesActivity());
            return;
        }
        if ("design_fonts".equals(child.section)) {
            presentFragment(new SofntFontsActivity());
            return;
        }
        if ("design_animations".equals(child.section)) {
            presentFragment(new SofntAnimationsActivity());
            return;
        }
        if ("design_parallax".equals(child.section)) {
            presentFragment(new SofntParallaxActivity());
            return;
        }
        if ("design_reactive".equals(child.section)) {
            presentFragment(new SofntReactiveActivity());
            return;
        }
        if (child.children().isEmpty() && child.section != null) {
            presentFragment(new SofntSectionActivity(child.section));
        } else {
            presentFragment(new SofntMenuActivity(child));
        }
    }

    private View createEmptyState(Context context) {
        LinearLayout box = new LinearLayout(context);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER_HORIZONTAL);

        int iconRes = SofntMenuRes.icon(context, node);
        if (iconRes != 0) {
            ImageView icon = new ImageView(context);
            icon.setImageResource(iconRes);
            icon.setAlpha(0.9f);
            com.sofnt.messenger.filter.SofntColorFilter.applyToIcon(icon);
            box.addView(icon, LayoutHelper.createLinear(84, 84, Gravity.CENTER_HORIZONTAL, 0, 0, 0, 16));
        }
        TextView desc = new TextView(context);
        desc.setText(SofntMenuRes.desc(context, node));
        desc.setTextSize(14);
        desc.setGravity(Gravity.CENTER);
        desc.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText2));
        box.addView(desc, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_HORIZONTAL, 0, 0, 0, 8));

        TextView empty = new TextView(context);
        empty.setText(LocaleController.getString(R.string.sofnt_menu_empty));
        empty.setTextSize(15);
        empty.setGravity(Gravity.CENTER);
        empty.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText));
        box.addView(empty, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_HORIZONTAL));

        box.setAlpha(0f);
        box.setTranslationY(AndroidUtilities.dp(14));
        box.animate().alpha(1f).translationY(0).setDuration(240).setStartDelay(60).setInterpolator(CubicBezierInterpolator.DEFAULT).start();
        return box;
    }

    /** Rows come in one after another (fade + a small shift) the first time the screen is shown. Going back keeps the screen and its scroll position. */
    private void animateIn() {
        if (animated || listView == null) {
            return;
        }
        animated = true;
        listView.getViewTreeObserver().addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() {
            @Override
            public boolean onPreDraw() {
                listView.getViewTreeObserver().removeOnPreDrawListener(this);
                for (int i = 0; i < listView.getChildCount(); i++) {
                    View child = listView.getChildAt(i);
                    child.setAlpha(0f);
                    child.setTranslationY(AndroidUtilities.dp(14));
                    child.animate().alpha(1f).translationY(0).setStartDelay(Math.min(i, 10) * 22L).setDuration(220)
                            .setInterpolator(CubicBezierInterpolator.DEFAULT).start();
                }
                return true;
            }
        });
    }

    @Override
    public void onResume() {
        super.onResume();
        animateIn();
    }

    private class Adapter extends RecyclerListView.SelectionAdapter {
        private final Context context;

        Adapter(Context context) {
            this.context = context;
        }

        @Override
        public int getItemCount() {
            return node.children().size();
        }

        @Override
        public boolean isEnabled(RecyclerView.ViewHolder holder) {
            return true;
        }

        @Override
        public RecyclerView.ViewHolder onCreateViewHolder(ViewGroup parent, int viewType) {
            SofntMenuCell cell = new SofntMenuCell(context);
            cell.setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundWhite));
            cell.setLayoutParams(new RecyclerView.LayoutParams(RecyclerView.LayoutParams.MATCH_PARENT, RecyclerView.LayoutParams.WRAP_CONTENT));
            return new RecyclerListView.Holder(cell);
        }

        @Override
        public void onBindViewHolder(RecyclerView.ViewHolder holder, int position) {
            SofntMenuNode child = node.children().get(position);
            ((SofntMenuCell) holder.itemView).set(SofntMenuRes.title(context, child), SofntMenuRes.desc(context, child),
                    SofntMenuRes.icon(context, child), position != node.children().size() - 1);
        }
    }
}
