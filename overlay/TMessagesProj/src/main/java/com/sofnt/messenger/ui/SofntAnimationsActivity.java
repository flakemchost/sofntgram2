package com.sofnt.messenger.ui;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.net.Uri;
import android.os.SystemClock;
import android.text.TextPaint;
import android.text.TextUtils;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.Toast;

import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.sofnt.messenger.anim.SofntAnim;
import com.sofnt.messenger.anim.SofntAnimRender;
import com.sofnt.messenger.anim.SofntAnimStore;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.messenger.Utilities;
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
import org.telegram.ui.Components.TypingDotsDrawable;

import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;

/**
 * Design -> Interface animations (FR-23): the animation of the "typing" indicator. A list with a live preview of the stock dots, the 15
 * built-in animations and the ones imported from .fntanim files; speed and size of the chosen one; import and export of .fntanim.
 * New sections (particles...) will be added to this screen and to the same .fntanim file.
 */
public class SofntAnimationsActivity extends BaseFragment {

    private static final int TYPE_HEADER = 0;
    private static final int TYPE_ANIM = 1;
    private static final int TYPE_SLIDER = 2;
    private static final int TYPE_VALUE = 3;
    private static final int TYPE_INFO = 4;
    private static final int TYPE_SHADOW = 5;

    private static final int REQUEST_IMPORT = 7421;
    private static final int REQUEST_EXPORT = 7422;

    private RecyclerListView listView;
    private ListAdapter adapter;

    private final List<SofntAnim> builtIn = new ArrayList<>();
    private final List<SofntAnim> mine = new ArrayList<>();
    private String activeId = "";

    private int rowCount;
    private int headerRow;
    private int stockRow;
    private int builtInStart;
    private int mineStart;
    private int listInfoRow;
    private int speedHeaderRow;
    private int speedRow;
    private int sizeHeaderRow;
    private int sizeRow;
    private int tuneInfoRow;
    private int filesHeaderRow;
    private int importRow;
    private int exportRow;
    private int filesInfoRow;

    @Override
    public boolean onFragmentCreate() {
        updateRows();
        return super.onFragmentCreate();
    }

    private void updateRows() {
        builtIn.clear();
        builtIn.addAll(SofntAnimStore.builtIn());
        mine.clear();
        mine.addAll(SofntAnimStore.mine());
        activeId = SofntAnimStore.activeId();
        rowCount = 0;
        headerRow = rowCount++;
        stockRow = rowCount++;
        builtInStart = rowCount;
        rowCount += builtIn.size();
        mineStart = rowCount;
        rowCount += mine.size();
        listInfoRow = rowCount++;
        if (!activeId.isEmpty()) {
            speedHeaderRow = rowCount++;
            speedRow = rowCount++;
            sizeHeaderRow = rowCount++;
            sizeRow = rowCount++;
            tuneInfoRow = rowCount++;
        } else {
            speedHeaderRow = speedRow = sizeHeaderRow = sizeRow = tuneInfoRow = -1;
        }
        filesHeaderRow = rowCount++;
        importRow = rowCount++;
        exportRow = rowCount++;
        filesInfoRow = rowCount++;
    }

    @Override
    public View createView(Context context) {
        actionBar.setBackButtonImage(R.drawable.ic_ab_back);
        actionBar.setAllowOverlayTitle(true);
        actionBar.setTitle(LocaleController.getString(R.string.sofnt_menu_design_animations_title));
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
            if (position == stockRow) {
                choose("");
            } else if (position >= builtInStart && position < builtInStart + builtIn.size()) {
                choose(builtIn.get(position - builtInStart).id);
            } else if (position >= mineStart && position < mineStart + mine.size()) {
                choose(mine.get(position - mineStart).id);
            } else if (position == importRow) {
                pickFile();
            } else if (position == exportRow) {
                exportMine();
            }
        });
        listView.setOnItemLongClickListener((view, position) -> {
            if (position >= mineStart && position < mineStart + mine.size()) {
                askDelete(mine.get(position - mineStart));
                return true;
            }
            return false;
        });
        frameLayout.addView(listView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));
        return fragmentView;
    }

    private void choose(String id) {
        SofntAnimStore.setActive(id);
        refresh();
    }

    private void refresh() {
        updateRows();
        if (adapter != null) {
            adapter.notifyDataSetChanged();
        }
    }

    private void toast(int res) {
        if (getParentActivity() != null) {
            Toast.makeText(getParentActivity(), LocaleController.getString(res), Toast.LENGTH_LONG).show();
        }
    }

    // ---------------------------------------------------------------- files

    private void pickFile() {
        if (getParentActivity() == null) {
            return;
        }
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("*/*"); // .fntanim has no mime type of its own: the content of the file is checked instead
        startActivityForResult(intent, REQUEST_IMPORT);
    }

    private void exportMine() {
        if (getParentActivity() == null) {
            return;
        }
        if (mine.isEmpty()) {
            toast(R.string.SofntAnimNoMine);
            return;
        }
        Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("application/octet-stream");
        intent.putExtra(Intent.EXTRA_TITLE, "SoFntGram-animations.fntanim");
        startActivityForResult(intent, REQUEST_EXPORT);
    }

    @Override
    public void onActivityResultFragment(int requestCode, int resultCode, Intent data) {
        if (resultCode != Activity.RESULT_OK || data == null || data.getData() == null) {
            return;
        }
        final Activity activity = getParentActivity();
        if (activity == null) {
            return;
        }
        final Uri uri = data.getData();
        if (requestCode == REQUEST_IMPORT) {
            SofntFileOpen.importAnimPack(activity, SofntFileOpen.fromUri(activity, uri), false, this::refresh);
        } else if (requestCode == REQUEST_EXPORT) {
            final List<SofntAnim> list = new ArrayList<>(mine);
            Utilities.globalQueue.postRunnable(() -> {
                boolean ok = false;
                try {
                    byte[] bytes = SofntAnimStore.export(list, "SoFntGram");
                    try (OutputStream out = activity.getContentResolver().openOutputStream(uri)) {
                        if (out != null) {
                            out.write(bytes);
                            ok = true;
                        }
                    }
                } catch (Throwable e) {
                    org.telegram.messenger.FileLog.e(e);
                }
                final boolean done = ok;
                AndroidUtilities.runOnUIThread(() -> toast(done ? R.string.SofntAnimExported : R.string.SofntAnimErrFailed));
            });
        }
    }

    private void askDelete(SofntAnim a) {
        if (getParentActivity() == null) {
            return;
        }
        AlertDialog.Builder b = new AlertDialog.Builder(getParentActivity(), getResourceProvider());
        b.setTitle(LocaleController.getString(R.string.SofntAnimDelete));
        b.setMessage(LocaleController.formatString("SofntAnimDeleteAsk", R.string.SofntAnimDeleteAsk, a.name));
        b.setPositiveButton(LocaleController.getString(R.string.SofntAnimDelete), (d, w) -> {
            SofntAnimStore.delete(a.id);
            refresh();
        });
        b.setNegativeButton(LocaleController.getString(R.string.Cancel), null);
        showDialog(b.create());
    }

    // ---------------------------------------------------------------- one row of the list: radio, name and a live preview

    private static class AnimCell extends View {
        private final SofntAnimRender render = new SofntAnimRender();
        private final TextPaint titlePaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        private final TextPaint subPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        private final Paint radioPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint linePaint = new Paint();
        private TypingDotsDrawable stock;
        private SofntAnim anim;
        private String title = "";
        private String sub = "";
        private boolean selected;
        private boolean divider;
        private long start = SystemClock.uptimeMillis();

        AnimCell(Context context) {
            super(context);
            setWillNotDraw(false);
            titlePaint.setTextSize(AndroidUtilities.dp(16));
            subPaint.setTextSize(AndroidUtilities.dp(13));
            radioPaint.setStrokeWidth(AndroidUtilities.dp(2));
            linePaint.setStrokeWidth(1);
        }

        /** anim == null: the stock dots */
        void set(SofntAnim anim, String title, String sub, boolean selected, boolean divider) {
            this.anim = anim;
            this.title = title;
            this.sub = sub == null ? "" : sub;
            this.selected = selected;
            this.divider = divider;
            if (anim == null && stock == null) {
                stock = new TypingDotsDrawable(true);
                stock.setCallback(this);
            }
            if (anim != null && stock != null) {
                stock.stop();
            }
            if (anim == null && isAttachedToWindow()) {
                stock.start();
            }
            invalidate();
        }

        @Override
        protected boolean verifyDrawable(android.graphics.drawable.Drawable who) {
            return who == stock || super.verifyDrawable(who);
        }

        @Override
        protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            start = SystemClock.uptimeMillis();
            if (anim == null && stock != null) {
                stock.start();
            }
        }

        @Override
        protected void onDetachedFromWindow() {
            super.onDetachedFromWindow();
            if (stock != null) {
                stock.stop();
            }
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), AndroidUtilities.dp(56));
        }

        @Override
        protected void onDraw(Canvas canvas) {
            int w = getMeasuredWidth(), h = getMeasuredHeight();
            boolean rtl = LocaleController.isRTL;
            int accent = Theme.getColor(Theme.key_windowBackgroundWhiteBlueText);
            int gray = Theme.getColor(Theme.key_windowBackgroundWhiteGrayText3);
            titlePaint.setColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText));
            subPaint.setColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText2));

            float rx = rtl ? w - AndroidUtilities.dp(21) : AndroidUtilities.dp(21);
            radioPaint.setStyle(Paint.Style.STROKE);
            radioPaint.setColor(selected ? accent : gray);
            canvas.drawCircle(rx, h / 2f, AndroidUtilities.dp(8), radioPaint);
            if (selected) {
                radioPaint.setStyle(Paint.Style.FILL);
                canvas.drawCircle(rx, h / 2f, AndroidUtilities.dp(4), radioPaint);
            }

            float previewH = AndroidUtilities.dp(16);
            float previewW = AndroidUtilities.dp(24);
            if (anim != null) {
                previewW = SofntAnimRender.widthFor(anim, previewH);
            }
            float previewLeft = rtl ? AndroidUtilities.dp(21) : w - AndroidUtilities.dp(21) - previewW;
            int color = Theme.getColor(Theme.key_windowBackgroundWhiteBlackText);

            int textLeft = AndroidUtilities.dp(rtl ? 21 : 52);
            int textRight = rtl ? w - AndroidUtilities.dp(52) : (int) (previewLeft - AndroidUtilities.dp(12));
            if (rtl) {
                textLeft = (int) (previewLeft + previewW + AndroidUtilities.dp(12));
            }
            int avail = Math.max(0, textRight - textLeft);
            CharSequence t = TextUtils.ellipsize(title, titlePaint, avail, TextUtils.TruncateAt.END);
            float ty = sub.isEmpty() ? h / 2f + AndroidUtilities.dp(5.5f) : h / 2f - AndroidUtilities.dp(1.5f);
            canvas.drawText(t, 0, t.length(), textLeft, ty, titlePaint);
            if (!sub.isEmpty()) {
                CharSequence st = TextUtils.ellipsize(sub, subPaint, avail, TextUtils.TruncateAt.END);
                canvas.drawText(st, 0, st.length(), textLeft, h / 2f + AndroidUtilities.dp(16), subPaint);
            }

            if (anim != null) {
                render.draw(canvas, anim, (SystemClock.uptimeMillis() - start) / 1000f, previewLeft, h / 2f, previewH, color);
                postInvalidateOnAnimation();
            } else if (stock != null) {
                stock.setColor(color);
                stock.setBounds((int) previewLeft, (int) (h / 2f - AndroidUtilities.dp(8.5f)), (int) (previewLeft + previewW), h);
                stock.draw(canvas);
            }

            if (divider) {
                linePaint.setColor(Theme.getColor(Theme.key_divider));
                canvas.drawLine(rtl ? 0 : AndroidUtilities.dp(52), h - 1, rtl ? w - AndroidUtilities.dp(52) : w, h - 1, linePaint);
            }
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

        private boolean isAnimRow(int p) {
            return p == stockRow || (p >= builtInStart && p < builtInStart + builtIn.size()) || (p >= mineStart && p < mineStart + mine.size());
        }

        @Override
        public boolean isEnabled(RecyclerView.ViewHolder holder) {
            int p = holder.getAdapterPosition();
            return isAnimRow(p) || p == importRow || p == exportRow;
        }

        @Override
        public int getItemViewType(int position) {
            if (isAnimRow(position)) {
                return TYPE_ANIM;
            } else if (position == headerRow || position == speedHeaderRow || position == sizeHeaderRow || position == filesHeaderRow) {
                return TYPE_HEADER;
            } else if (position == speedRow || position == sizeRow) {
                return TYPE_SLIDER;
            } else if (position == importRow || position == exportRow) {
                return TYPE_VALUE;
            } else if (position == listInfoRow || position == tuneInfoRow || position == filesInfoRow) {
                return TYPE_INFO;
            }
            return TYPE_SHADOW;
        }

        @Override
        public RecyclerView.ViewHolder onCreateViewHolder(ViewGroup parent, int viewType) {
            View view;
            switch (viewType) {
                case TYPE_ANIM:
                    view = new AnimCell(context);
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

        @Override
        public void onBindViewHolder(RecyclerView.ViewHolder holder, int position) {
            switch (holder.getItemViewType()) {
                case TYPE_ANIM: {
                    AnimCell cell = (AnimCell) holder.itemView;
                    if (position == stockRow) {
                        cell.set(null, LocaleController.getString(R.string.SofntAnimStock), "", activeId.isEmpty(), true);
                    } else if (position < mineStart) {
                        SofntAnim a = builtIn.get(position - builtInStart);
                        cell.set(a, a.name, "", a.id.equals(activeId), position < mineStart - 1 || !mine.isEmpty());
                    } else {
                        SofntAnim a = mine.get(position - mineStart);
                        cell.set(a, a.name, a.author, a.id.equals(activeId), position < mineStart + mine.size() - 1);
                    }
                    break;
                }
                case TYPE_HEADER: {
                    HeaderCell cell = (HeaderCell) holder.itemView;
                    if (position == headerRow) {
                        cell.setText(LocaleController.getString(R.string.SofntAnimHeaderTyping));
                    } else if (position == speedHeaderRow) {
                        cell.setText(LocaleController.getString(R.string.SofntAnimSpeed));
                    } else if (position == sizeHeaderRow) {
                        cell.setText(LocaleController.getString(R.string.SofntAnimSize));
                    } else {
                        cell.setText(LocaleController.getString(R.string.SofntAnimFilesHeader));
                    }
                    break;
                }
                case TYPE_SLIDER: {
                    SlideIntChooseView cell = (SlideIntChooseView) holder.itemView;
                    SofntAnim a = SofntAnimStore.active();
                    if (a == null) {
                        break;
                    }
                    if (position == speedRow) {
                        cell.set(Math.round(a.speed * 100), SlideIntChooseView.Options.make(0, 25, 400, v -> v + "%"),
                                value -> SofntAnimStore.tuneActive(value, -1));
                    } else {
                        cell.set(Math.round(a.size * 100), SlideIntChooseView.Options.make(0, 50, 200, v -> v + "%"),
                                value -> SofntAnimStore.tuneActive(-1, value));
                    }
                    break;
                }
                case TYPE_VALUE: {
                    TextCell cell = (TextCell) holder.itemView;
                    if (position == importRow) {
                        cell.setTextAndValue(LocaleController.getString(R.string.SofntAnimImport), ".fntanim", true);
                    } else {
                        cell.setTextAndValue(LocaleController.getString(R.string.SofntAnimExport), ".fntanim", false);
                    }
                    break;
                }
                case TYPE_INFO: {
                    TextInfoPrivacyCell cell = (TextInfoPrivacyCell) holder.itemView;
                    cell.setText(LocaleController.getString(position == listInfoRow ? R.string.SofntAnimListInfo
                            : position == tuneInfoRow ? R.string.SofntAnimTuneInfo : R.string.SofntAnimFilesInfo));
                    break;
                }
                default:
                    break;
            }
        }
    }
}
