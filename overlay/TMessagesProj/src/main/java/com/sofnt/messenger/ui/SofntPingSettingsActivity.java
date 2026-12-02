package com.sofnt.messenger.ui;

import android.content.Context;
import android.graphics.Color;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.sofnt.messenger.SofntConfig;
import com.sofnt.messenger.SofntKeys;
import com.sofnt.messenger.ping.SofntPing;
import com.sofnt.messenger.ping.SofntPingMotion;
import com.sofnt.messenger.ping.SofntPingView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Cells.HeaderCell;
import org.telegram.ui.Cells.ShadowSectionCell;
import org.telegram.ui.Cells.SlideIntChooseView;
import org.telegram.ui.Cells.TextCell;
import org.telegram.ui.Cells.TextInfoPrivacyCell;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.RecyclerListView;

import java.util.Locale;

/**
 * Settings of the ping indicator (FR-49): move animation (style, duration), opacity, and the background
 * (opacity, color, shape). A preview at the top shows the result and plays the animation on a tap.
 */
public class SofntPingSettingsActivity extends BaseFragment {

    private static final int TYPE_PREVIEW = 0;
    private static final int TYPE_HEADER = 1;
    private static final int TYPE_VALUE = 2;
    private static final int TYPE_SLIDER = 3;
    private static final int TYPE_INFO = 4;
    private static final int TYPE_SHADOW = 5;

    private RecyclerListView listView;
    private ListAdapter adapter;
    private PreviewCell preview;

    private int rowCount;
    private int previewRow;
    private int previewShadowRow;
    private int animHeaderRow;
    private int animStyleRow;
    private int durationHeaderRow;
    private int durationRow;
    private int animInfoRow;
    private int opacityHeaderRow;
    private int opacityRow;
    private int bgOpacityHeaderRow;
    private int bgOpacityRow;
    private int bgColorRow;
    private int bgShapeRow;
    private int bgInfoRow;
    private int resetRow;
    private int endRow;

    @Override
    public boolean onFragmentCreate() {
        updateRows();
        return super.onFragmentCreate();
    }

    private void updateRows() {
        rowCount = 0;
        previewRow = rowCount++;
        previewShadowRow = rowCount++;
        animHeaderRow = rowCount++;
        animStyleRow = rowCount++;
        durationHeaderRow = rowCount++;
        durationRow = rowCount++;
        animInfoRow = rowCount++;
        opacityHeaderRow = rowCount++;
        opacityRow = rowCount++;
        bgOpacityHeaderRow = rowCount++;
        bgOpacityRow = rowCount++;
        bgColorRow = rowCount++;
        bgShapeRow = rowCount++;
        bgInfoRow = rowCount++;
        resetRow = rowCount++;
        endRow = rowCount++;
    }

    @Override
    public View createView(Context context) {
        actionBar.setBackButtonImage(R.drawable.ic_ab_back);
        actionBar.setAllowOverlayTitle(true);
        actionBar.setTitle(LocaleController.getString(R.string.SofntPingSettings));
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
            if (position == previewRow) {
                if (preview != null) {
                    preview.play();
                }
            } else if (position == animStyleRow) {
                chooseStyle();
            } else if (position == bgColorRow) {
                chooseColor();
            } else if (position == bgShapeRow) {
                chooseShape();
            } else if (position == resetRow) {
                resetAll();
            }
        });
        frameLayout.addView(listView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));
        return fragmentView;
    }

    // ---------------------------------------------------------------- choices

    private static String styleName(int style) {
        switch (style) {
            case SofntPingMotion.BLOB:
                return LocaleController.getString(R.string.SofntPingAnimBlob);
            case SofntPingMotion.GLITCH:
                return LocaleController.getString(R.string.SofntPingAnimGlitch);
            case SofntPingMotion.FADE:
                return LocaleController.getString(R.string.SofntPingAnimFade);
            case SofntPingMotion.BOUNCE:
                return LocaleController.getString(R.string.SofntPingAnimBounce);
            case SofntPingMotion.NONE:
                return LocaleController.getString(R.string.SofntPingAnimNone);
            default:
                return LocaleController.getString(R.string.SofntPingAnimSlide);
        }
    }

    private static String shapeName(int shape) {
        return shape <= 0 ? LocaleController.getString(R.string.SofntPingShape0)
                : shape >= 100 ? LocaleController.getString(R.string.SofntPingShape100)
                : LocaleController.getString(R.string.SofntPingShape50);
    }

    private static String colorText(int rgb) {
        return String.format(Locale.US, "#%06X", rgb & 0xFFFFFF);
    }

    private void chooseStyle() {
        if (getParentActivity() == null) {
            return;
        }
        final CharSequence[] names = new CharSequence[SofntPingMotion.COUNT];
        for (int i = 0; i < names.length; i++) {
            names[i] = styleName(i);
        }
        AlertDialog.Builder builder = new AlertDialog.Builder(getParentActivity(), getResourceProvider());
        builder.setTitle(LocaleController.getString(R.string.SofntPingAnimStyle));
        builder.setItems(names, (dialog, which) -> {
            SofntConfig.put(SofntKeys.PING_ANIM, which);
            adapter.notifyItemChanged(animStyleRow);
            if (preview != null) {
                preview.play();
            }
        });
        builder.setNegativeButton(LocaleController.getString(R.string.Cancel), null);
        showDialog(builder.create());
    }

    private void chooseShape() {
        if (getParentActivity() == null) {
            return;
        }
        final int[] shapes = {0, 50, 100};
        final CharSequence[] names = {shapeName(0), shapeName(50), shapeName(100)};
        AlertDialog.Builder builder = new AlertDialog.Builder(getParentActivity(), getResourceProvider());
        builder.setTitle(LocaleController.getString(R.string.SofntPingBgShape));
        builder.setItems(names, (dialog, which) -> {
            SofntConfig.put(SofntKeys.PING_BG_SHAPE, shapes[which]);
            restyle();
            adapter.notifyItemChanged(bgShapeRow);
        });
        builder.setNegativeButton(LocaleController.getString(R.string.Cancel), null);
        showDialog(builder.create());
    }

    private void chooseColor() {
        final Context context = getParentActivity();
        if (context == null) {
            return;
        }
        final int pad = AndroidUtilities.dp(20);
        LinearLayout root = new LinearLayout(context);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(pad, AndroidUtilities.dp(8), pad, 0);

        final SofntColorPickerView picker = new SofntColorPickerView(context);
        picker.setColor(SofntConfig.getInt(SofntKeys.PING_BG_COLOR) & 0xFFFFFF);
        root.addView(picker, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        final EditText hex = new EditText(context);
        hex.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS);
        hex.setSingleLine(true);
        hex.setHint(LocaleController.getString(R.string.SofntPingColorHint));
        hex.setText(colorText(picker.getColor()));
        root.addView(hex, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        picker.setListener(c -> hex.setText(colorText(c)));

        AlertDialog.Builder builder = new AlertDialog.Builder(context, getResourceProvider());
        builder.setTitle(LocaleController.getString(R.string.SofntPingBgColor));
        builder.setView(root);
        builder.setPositiveButton(LocaleController.getString(R.string.Save), (dialog, which) -> {
            String text = hex.getText().toString().trim();
            int rgb;
            try {
                rgb = Color.parseColor(text.startsWith("#") ? text : "#" + text) & 0xFFFFFF;
            } catch (IllegalArgumentException e) {
                Toast.makeText(context, LocaleController.getString(R.string.SofntPingColorBad), Toast.LENGTH_LONG).show();
                return;
            }
            SofntConfig.put(SofntKeys.PING_BG_COLOR, rgb);
            restyle();
            adapter.notifyItemChanged(bgColorRow);
        });
        builder.setNegativeButton(LocaleController.getString(R.string.Cancel), null);
        showDialog(builder.create());
    }

    private void resetAll() {
        SofntConfig.reset(SofntKeys.PING_ANIM);
        SofntConfig.reset(SofntKeys.PING_ANIM_MS);
        SofntConfig.reset(SofntKeys.PING_ALPHA);
        SofntConfig.reset(SofntKeys.PING_BG_ALPHA);
        SofntConfig.reset(SofntKeys.PING_BG_COLOR);
        SofntConfig.reset(SofntKeys.PING_BG_SHAPE);
        restyle();
        adapter.notifyDataSetChanged();
    }

    /** The look changed: the real indicator and the preview follow at once. */
    private void restyle() {
        SofntPing.restyle();
        if (preview != null) {
            preview.restyle();
        }
    }

    // ---------------------------------------------------------------- preview

    /** A strip with an indicator in it; a tap moves it to the other end with the chosen animation. */
    private static class PreviewCell extends FrameLayout {
        private final SofntPingView ping;
        private boolean atEnd;
        private boolean positioned;

        PreviewCell(Context context) {
            super(context);
            setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundWhite));
            ping = new SofntPingView(context);
            ping.set(SofntPingView.STATE_PING, 42);
            addView(ping, new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.LEFT));

            TextView hint = new TextView(context);
            hint.setTextSize(13);
            hint.setGravity(Gravity.CENTER);
            hint.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText));
            hint.setText(LocaleController.getString(R.string.SofntPingPreviewHint));
            addView(hint, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.BOTTOM, 16, 0, 16, 10));
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(AndroidUtilities.dp(120), MeasureSpec.EXACTLY));
        }

        @Override
        protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
            super.onLayout(changed, left, top, right, bottom);
            if (!positioned && getWidth() > 0) {
                positioned = true;
                final float[] spot = spot(atEnd);
                ping.setTranslationX(spot[0]);
                ping.setTranslationY(spot[1]);
            }
        }

        private float[] spot(boolean end) {
            ping.measure(MeasureSpec.UNSPECIFIED, MeasureSpec.UNSPECIFIED);
            final int pw = ping.getMeasuredWidth();
            final int ph = ping.getMeasuredHeight();
            final float x = end ? getWidth() - pw - AndroidUtilities.dp(12) : AndroidUtilities.dp(12);
            final float y = end ? getHeight() - ph - AndroidUtilities.dp(34) : AndroidUtilities.dp(8);
            return new float[]{x, y};
        }

        void play() {
            if (getWidth() <= 0) {
                return;
            }
            atEnd = !atEnd;
            final float[] spot = spot(atEnd);
            SofntPingMotion.move(ping, spot[0], spot[1], SofntConfig.getInt(SofntKeys.PING_ANIM), SofntConfig.getInt(SofntKeys.PING_ANIM_MS));
        }

        void restyle() {
            ping.applyStyle(false);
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
            int position = holder.getAdapterPosition();
            return position == previewRow || position == animStyleRow || position == bgColorRow || position == bgShapeRow || position == resetRow;
        }

        @Override
        public int getItemViewType(int position) {
            if (position == previewRow) {
                return TYPE_PREVIEW;
            } else if (position == animHeaderRow || position == durationHeaderRow || position == opacityHeaderRow || position == bgOpacityHeaderRow) {
                return TYPE_HEADER;
            } else if (position == animStyleRow || position == bgColorRow || position == bgShapeRow || position == resetRow) {
                return TYPE_VALUE;
            } else if (position == durationRow || position == opacityRow || position == bgOpacityRow) {
                return TYPE_SLIDER;
            } else if (position == animInfoRow || position == bgInfoRow) {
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
                case TYPE_HEADER: {
                    HeaderCell cell = (HeaderCell) holder.itemView;
                    cell.setText(position == animHeaderRow ? LocaleController.getString(R.string.SofntPingAnimHeader)
                            : position == durationHeaderRow ? LocaleController.getString(R.string.SofntPingDuration)
                            : position == opacityHeaderRow ? LocaleController.getString(R.string.SofntPingOpacity)
                            : LocaleController.getString(R.string.SofntPingBgOpacity));
                    break;
                }
                case TYPE_VALUE: {
                    TextCell cell = (TextCell) holder.itemView;
                    if (position == animStyleRow) {
                        cell.setTextAndValue(LocaleController.getString(R.string.SofntPingAnimStyle), styleName(SofntConfig.getInt(SofntKeys.PING_ANIM)), true);
                    } else if (position == bgColorRow) {
                        cell.setTextAndValue(LocaleController.getString(R.string.SofntPingBgColor), colorText(SofntConfig.getInt(SofntKeys.PING_BG_COLOR)), true);
                    } else if (position == bgShapeRow) {
                        cell.setTextAndValue(LocaleController.getString(R.string.SofntPingBgShape), shapeName(SofntConfig.getInt(SofntKeys.PING_BG_SHAPE)), false);
                    } else {
                        cell.setText(LocaleController.getString(R.string.SofntPingReset), false);
                    }
                    break;
                }
                case TYPE_SLIDER: {
                    SlideIntChooseView cell = (SlideIntChooseView) holder.itemView;
                    if (position == durationRow) {
                        cell.set(SofntConfig.getInt(SofntKeys.PING_ANIM_MS),
                                SlideIntChooseView.Options.make(0, SofntPingMotion.MIN_MS, SofntPingMotion.MAX_MS,
                                        v -> LocaleController.formatString("SofntPingMs", R.string.SofntPingMs, v)),
                                value -> SofntConfig.put(SofntKeys.PING_ANIM_MS, value));
                    } else if (position == opacityRow) {
                        cell.set(SofntConfig.getInt(SofntKeys.PING_ALPHA),
                                SlideIntChooseView.Options.make(0, 10, 100,
                                        v -> LocaleController.formatString("SofntPingPercent", R.string.SofntPingPercent, v)),
                                value -> {
                                    SofntConfig.put(SofntKeys.PING_ALPHA, value);
                                    restyle();
                                });
                    } else {
                        cell.set(SofntConfig.getInt(SofntKeys.PING_BG_ALPHA),
                                SlideIntChooseView.Options.make(0, 0, 100,
                                        v -> LocaleController.formatString("SofntPingPercent", R.string.SofntPingPercent, v)),
                                value -> {
                                    SofntConfig.put(SofntKeys.PING_BG_ALPHA, value);
                                    restyle();
                                });
                    }
                    break;
                }
                case TYPE_INFO: {
                    TextInfoPrivacyCell cell = (TextInfoPrivacyCell) holder.itemView;
                    cell.setBackgroundDrawable(Theme.getThemedDrawableByKey(context, R.drawable.greydivider, Theme.key_windowBackgroundGrayShadow));
                    cell.setText(position == animInfoRow ? LocaleController.getString(R.string.SofntPingAnimInfo) : LocaleController.getString(R.string.SofntPingBgInfo));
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
