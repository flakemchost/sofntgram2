package com.sofnt.messenger.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;

import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Cells.HeaderCell;
import org.telegram.ui.Cells.ShadowSectionCell;
import org.telegram.ui.Cells.TextCell;
import org.telegram.ui.Cells.TextCheckCell;
import org.telegram.ui.Cells.TextInfoPrivacyCell;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.RecyclerListView;

import java.util.ArrayList;
import java.util.List;

/**
 * FR-50: the base of the theme screens. A list of grouped rows in the look of the other SoFntGram settings (headers, rows with a value,
 * switches, notes, shadows), plus a slider row, a color row and a row that holds any view (a preview). A screen fills rows in build()
 * and calls refresh() after a change.
 */
public abstract class SofntRowsActivity extends BaseFragment {

    protected static final int T_HEADER = 0, T_ROW = 1, T_CHECK = 2, T_INFO = 3, T_SHADOW = 4, T_VIEW = 5, T_SLIDER = 6, T_COLOR = 7;

    public interface IntListener {
        void on(int value);
    }

    public interface BoolListener {
        void on(boolean value);
    }

    protected static final class Row {
        int type;
        String title = "";
        String value = "";
        boolean checked;
        boolean enabled = true;
        int color;
        boolean mark;
        View view;
        Runnable click;
        Runnable longClick;
        int min, max, progress;
        String unit = "";
        IntListener slide;
        BoolListener toggle;
    }

    protected final List<Row> rows = new ArrayList<>();
    private RecyclerListView listView;
    private Adapter adapter;

    protected abstract String screenTitle();

    protected abstract void build();

    /** Called after a slider or a switch changed the model, so the screen can redraw its preview. */
    protected void onModelChanged() {
    }

    protected boolean canLeave() {
        return true;
    }

    // ------------------------------------------------------------------ row builders

    protected final void header(String title) {
        Row r = new Row();
        r.type = T_HEADER;
        r.title = title;
        rows.add(r);
    }

    protected final Row row(String title, String value, Runnable click) {
        Row r = new Row();
        r.type = T_ROW;
        r.title = title;
        r.value = value == null ? "" : value;
        r.click = click;
        rows.add(r);
        return r;
    }

    protected final Row check(String title, boolean checked, BoolListener toggle) {
        Row r = new Row();
        r.type = T_CHECK;
        r.title = title;
        r.checked = checked;
        r.toggle = toggle;
        rows.add(r);
        return r;
    }

    protected final void info(String text) {
        Row r = new Row();
        r.type = T_INFO;
        r.title = text;
        rows.add(r);
    }

    protected final void shadow() {
        Row r = new Row();
        r.type = T_SHADOW;
        rows.add(r);
    }

    protected final void view(View v) {
        Row r = new Row();
        r.type = T_VIEW;
        r.view = v;
        rows.add(r);
    }

    protected final Row slider(String title, int min, int max, int value, String unit, IntListener listener) {
        Row r = new Row();
        r.type = T_SLIDER;
        r.title = title;
        r.min = min;
        r.max = max;
        r.progress = Math.max(min, Math.min(max, value));
        r.unit = unit;
        r.slide = listener;
        rows.add(r);
        return r;
    }

    protected final Row colorRow(String title, String value, int argb, boolean manual, Runnable click) {
        Row r = new Row();
        r.type = T_COLOR;
        r.title = title;
        r.value = value;
        r.color = argb;
        r.mark = manual;
        r.click = click;
        rows.add(r);
        return r;
    }

    // ------------------------------------------------------------------ screen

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
        adapter = new Adapter(context);
        listView = new RecyclerListView(context);
        listView.setVerticalScrollBarEnabled(false);
        listView.setLayoutManager(new LinearLayoutManager(context, LinearLayoutManager.VERTICAL, false));
        listView.setAdapter(adapter);
        listView.setOnItemClickListener((view, position) -> {
            if (position < 0 || position >= rows.size()) {
                return;
            }
            Row r = rows.get(position);
            if (r.type == T_CHECK && r.toggle != null) {
                r.toggle.on(!r.checked);
                refresh();
            } else if ((r.type == T_ROW || r.type == T_COLOR) && r.click != null) {
                r.click.run();
            }
        });
        listView.setOnItemLongClickListener((view, position) -> {
            if (position >= 0 && position < rows.size() && rows.get(position).longClick != null) {
                rows.get(position).longClick.run();
                return true;
            }
            return false;
        });
        frame.addView(listView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT, Gravity.TOP | Gravity.LEFT));
        return fragmentView;
    }

    @Override
    public void onResume() {
        super.onResume();
        refresh();
    }

    @Override
    public boolean onBackPressed(boolean invoked) {
        return canLeave();
    }

    private boolean refreshPosted;

    /** Builds the rows again. While the list is computing a layout or scrolling it is done right after, so the adapter is never changed in the middle of it. */
    protected void refresh() {
        if (listView != null && (listView.isComputingLayout())) {
            if (!refreshPosted) {
                refreshPosted = true;
                listView.post(() -> {
                    refreshPosted = false;
                    refresh();
                });
            }
            return;
        }
        rows.clear();
        build();
        if (adapter != null) {
            adapter.notifyDataSetChanged();
        }
    }

    protected final String str(int res) {
        return org.telegram.messenger.LocaleController.getString(res);
    }

    // ------------------------------------------------------------------ cells

    /** A row with a color circle, the name of the key, its value, and a dot when the color was set by hand. */
    private static final class ColorCell extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private String title = "";
        private String value = "";
        private int color;
        private boolean mark;

        ColorCell(Context context) {
            super(context);
            setBackground(Theme.getSelectorDrawable(true));
        }

        void bind(String title, String value, int color, boolean mark) {
            this.title = title;
            this.value = value;
            this.color = color;
            this.mark = mark;
            invalidate();
        }

        @Override
        protected void onMeasure(int w, int h) {
            setMeasuredDimension(MeasureSpec.getSize(w), AndroidUtilities.dp(56));
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float cy = getHeight() / 2f;
            float r = AndroidUtilities.dp(16);
            float cx = getWidth() - AndroidUtilities.dp(16) - r;
            paint.setColor(0xFF808080);
            canvas.drawCircle(cx, cy, r, paint);
            paint.setColor(color);
            canvas.drawCircle(cx, cy, r - AndroidUtilities.dp(1), paint);
            android.text.TextPaint tp = new android.text.TextPaint(Paint.ANTI_ALIAS_FLAG);
            tp.setTextSize(AndroidUtilities.dp(15));
            tp.setColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText));
            float maxW = cx - r - AndroidUtilities.dp(16) - AndroidUtilities.dp(28);
            CharSequence t = TextUtils.ellipsize(title, tp, maxW, TextUtils.TruncateAt.MIDDLE);
            canvas.drawText(t, 0, t.length(), AndroidUtilities.dp(28), cy - AndroidUtilities.dp(4), tp);
            tp.setTextSize(AndroidUtilities.dp(13));
            tp.setColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText));
            canvas.drawText(value, AndroidUtilities.dp(28), cy + AndroidUtilities.dp(15), tp);
            if (mark) {
                paint.setColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlueText));
                canvas.drawCircle(AndroidUtilities.dp(16), cy, AndroidUtilities.dp(4), paint);
            }
        }
    }

    private static final class SliderCell extends LinearLayout {
        final TextView title;
        final TextView value;
        final SeekBar bar;
        Row row;

        SliderCell(Context context) {
            super(context);
            setOrientation(VERTICAL);
            setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundWhite));
            setPadding(AndroidUtilities.dp(20), AndroidUtilities.dp(10), AndroidUtilities.dp(20), AndroidUtilities.dp(6));
            LinearLayout line = new LinearLayout(context);
            title = new TextView(context);
            title.setTextSize(16);
            title.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText));
            value = new TextView(context);
            value.setTextSize(15);
            value.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText));
            line.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            line.addView(value, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            addView(line);
            bar = new SeekBar(context);
            addView(bar, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                @Override
                public void onProgressChanged(SeekBar s, int progress, boolean fromUser) {
                    if (row == null || !fromUser) {
                        return;
                    }
                    row.progress = row.min + progress;
                    value.setText(row.progress + row.unit);
                    if (row.slide != null) {
                        row.slide.on(row.progress);
                    }
                }

                @Override
                public void onStartTrackingTouch(SeekBar s) {
                    getParent().requestDisallowInterceptTouchEvent(true);
                }

                @Override
                public void onStopTrackingTouch(SeekBar s) {
                }
            });
        }

        void bind(Row r) {
            row = null; // no callback while the bar is set
            title.setText(r.title);
            value.setText(r.progress + r.unit);
            bar.setMax(r.max - r.min);
            bar.setProgress(r.progress - r.min);
            row = r;
        }
    }

    private final class Adapter extends RecyclerListView.SelectionAdapter {
        private final Context context;

        Adapter(Context context) {
            this.context = context;
        }

        @Override
        public int getItemCount() {
            return rows.size();
        }

        @Override
        public boolean isEnabled(RecyclerView.ViewHolder holder) {
            int p = holder.getAdapterPosition();
            if (p < 0 || p >= rows.size()) {
                return false;
            }
            Row r = rows.get(p);
            return (r.type == T_ROW || r.type == T_CHECK || r.type == T_COLOR) && r.enabled;
        }

        @Override
        public int getItemViewType(int position) {
            return rows.get(position).type;
        }

        @Override
        public RecyclerView.ViewHolder onCreateViewHolder(ViewGroup parent, int type) {
            View v;
            switch (type) {
                case T_HEADER:
                    v = new HeaderCell(context);
                    v.setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundWhite));
                    break;
                case T_ROW:
                    v = new TextCell(context);
                    v.setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundWhite));
                    break;
                case T_CHECK:
                    v = new TextCheckCell(context);
                    v.setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundWhite));
                    break;
                case T_INFO:
                    v = new TextInfoPrivacyCell(context);
                    break;
                case T_VIEW:
                    v = new FrameLayout(context);
                    break;
                case T_SLIDER:
                    v = new SliderCell(context);
                    break;
                case T_COLOR:
                    v = new ColorCell(context);
                    v.setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundWhite));
                    break;
                default:
                    v = new ShadowSectionCell(context);
                    break;
            }
            v.setLayoutParams(new RecyclerView.LayoutParams(RecyclerView.LayoutParams.MATCH_PARENT, RecyclerView.LayoutParams.WRAP_CONTENT));
            return new RecyclerListView.Holder(v);
        }

        @Override
        public void onBindViewHolder(RecyclerView.ViewHolder holder, int position) {
            Row r = rows.get(position);
            switch (r.type) {
                case T_HEADER:
                    ((HeaderCell) holder.itemView).setText(r.title);
                    break;
                case T_ROW:
                    ((TextCell) holder.itemView).setTextAndValue(r.title, r.value, false);
                    break;
                case T_CHECK:
                    ((TextCheckCell) holder.itemView).setTextAndCheck(r.title, r.checked, false);
                    break;
                case T_INFO:
                    ((TextInfoPrivacyCell) holder.itemView).setText(r.title);
                    break;
                case T_VIEW:
                    FrameLayout box = (FrameLayout) holder.itemView;
                    if (r.view.getParent() != box) { // the same view stays where it is, so a touch on it is not cut off by a rebuild
                        if (r.view.getParent() != null) {
                            ((ViewGroup) r.view.getParent()).removeView(r.view);
                        }
                        box.removeAllViews();
                        box.addView(r.view);
                    }
                    break;
                case T_SLIDER:
                    ((SliderCell) holder.itemView).bind(r);
                    break;
                case T_COLOR:
                    ((ColorCell) holder.itemView).bind(r.title, r.value, r.color, r.mark);
                    break;
                default:
                    break;
            }
        }
    }
}
