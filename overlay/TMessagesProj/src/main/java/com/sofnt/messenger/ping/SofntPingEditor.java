package com.sofnt.messenger.ping;

import android.content.Context;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.LayoutHelper;

/**
 * Screen for moving the ping indicator (FR-49). It lies over the real window (dimmed), so the place can be
 * chosen against what is really there. Touch anywhere or drag: the indicator goes under the finger.
 * Two buttons at the bottom, like the selection bar: cancel and save.
 */
public class SofntPingEditor extends FrameLayout {

    public interface Listener {
        void onDone(boolean saved);
    }

    private final String key;
    private final SofntPingView preview;
    private final Listener listener;
    private final int barHeight;
    private boolean placed;

    public SofntPingEditor(Context context, String key, String windowTitle, Listener listener) {
        super(context);
        this.key = key;
        this.listener = listener;
        setClickable(true); // nothing under the editor gets touches
        setBackgroundColor(0xAA000000);

        TextView hint = new TextView(context);
        hint.setGravity(Gravity.CENTER);
        hint.setTextColor(0xFFFFFFFF);
        hint.setTextSize(16);
        hint.setText(LocaleController.getString(R.string.SofntPingEditHint) + "\n\n" + LocaleController.formatString("SofntPingEditWindow", R.string.SofntPingEditWindow, windowTitle));
        hint.setPadding(AndroidUtilities.dp(32), 0, AndroidUtilities.dp(32), 0);
        addView(hint, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER));

        preview = new SofntPingView(context);
        preview.applyStyle(true);
        preview.set(SofntPingView.STATE_PING, 42);
        addView(preview, new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.LEFT));

        barHeight = AndroidUtilities.dp(56);
        FrameLayout bar = new FrameLayout(context);
        bar.setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundWhite));
        bar.setClickable(true);
        bar.setPadding(0, 0, 0, AndroidUtilities.navigationBarHeight);

        View divider = new View(context);
        divider.setBackgroundColor(Theme.getColor(Theme.key_divider));
        bar.addView(divider, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, 1, Gravity.TOP));

        LinearLayout buttons = new LinearLayout(context);
        buttons.setOrientation(LinearLayout.HORIZONTAL);
        buttons.addView(button(context, R.string.SofntPingCancel, false), new LinearLayout.LayoutParams(0, LayoutParams.MATCH_PARENT, 1f));
        buttons.addView(button(context, R.string.SofntPingSave, true), new LinearLayout.LayoutParams(0, LayoutParams.MATCH_PARENT, 1f));
        bar.addView(buttons, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, 56, Gravity.TOP));

        addView(bar, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.BOTTOM));
        // the bar height is 56dp + the navigation bar; the indicator must not go under it
    }

    private TextView button(Context context, int stringRes, boolean save) {
        TextView tv = new TextView(context);
        tv.setGravity(Gravity.CENTER);
        tv.setTextSize(15);
        tv.setTypeface(save ? Typeface.create("sans-serif-medium", Typeface.NORMAL) : Typeface.DEFAULT);
        tv.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlueText4));
        tv.setText(LocaleController.getString(stringRes));
        tv.setBackground(Theme.createSelectorDrawable(Theme.getColor(Theme.key_listSelector), Theme.RIPPLE_MASK_ALL));
        tv.setOnClickListener(v -> finish(save));
        return tv;
    }

    private void finish(boolean save) {
        if (save && placed) {
            int[] size = {preview.getMeasuredWidth(), preview.getMeasuredHeight()};
            float[] f = SofntPingPositions.fromPx(Math.round(preview.getX()), Math.round(preview.getY()), getWidth(), getHeight(), size[0], size[1]);
            SofntPingPositions.set(key, f[0], f[1]);
        }
        if (listener != null) {
            listener.onDone(save);
        }
    }

    /** Back button or gesture. */
    public void cancel() {
        finish(false);
    }

    @Override
    protected void onLayout(boolean changed, int l, int t, int r, int b) {
        super.onLayout(changed, l, t, r, b);
        if (!placed && getWidth() > 0 && preview.getMeasuredWidth() > 0) {
            float[] f = SofntPingPositions.get(key);
            int[] px = SofntPingPositions.toPx(f[0], f[1], getWidth(), usableHeight(), preview.getMeasuredWidth(), preview.getMeasuredHeight());
            preview.setX(px[0]);
            preview.setY(px[1]);
            placed = true;
        }
    }

    private int usableHeight() {
        // the same height the real indicator uses; the bottom bar is above the navigation bar, so the limit is looser here
        return getHeight();
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        int action = e.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_MOVE) {
            int w = preview.getMeasuredWidth();
            int h = preview.getMeasuredHeight();
            int top0 = AndroidUtilities.statusBarHeight;
            int bottom = Math.max(top0 + h, getHeight() - AndroidUtilities.navigationBarHeight);
            float x = Math.max(0, Math.min(e.getX() - w / 2f, getWidth() - w));
            float y = Math.max(top0, Math.min(e.getY() - h / 2f, bottom - h));
            preview.setX(x);
            preview.setY(y);
            placed = true;
        }
        return true;
    }
}
