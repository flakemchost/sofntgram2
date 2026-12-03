package com.sofnt.messenger.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.TextView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LocaleController;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.LayoutHelper;

/** A row of the settings structure: colored icon, title, short description, arrow (like the main Telegram settings). */
public class SofntMenuCell extends FrameLayout {

    private final ImageView iconView;
    private final TextView titleView;
    private final TextView descView;
    private final Paint arrowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path arrowPath = new Path();
    private boolean needDivider;

    public SofntMenuCell(Context context) {
        super(context);
        setWillNotDraw(false);
        final boolean rtl = LocaleController.isRTL;
        final int side = rtl ? Gravity.RIGHT : Gravity.LEFT;

        iconView = new ImageView(context);
        iconView.setScaleType(ImageView.ScaleType.FIT_CENTER);
        addView(iconView, LayoutHelper.createFrame(36, 36, side | Gravity.CENTER_VERTICAL, 16, 0, 16, 0));

        titleView = new TextView(context);
        titleView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16);
        titleView.setSingleLine(true);
        titleView.setEllipsize(TextUtils.TruncateAt.END);
        titleView.setGravity(rtl ? Gravity.RIGHT : Gravity.LEFT);
        addView(titleView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, side | Gravity.TOP, rtl ? 40 : 68, 11, rtl ? 68 : 40, 0));

        descView = new TextView(context);
        descView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
        descView.setSingleLine(true);
        descView.setEllipsize(TextUtils.TruncateAt.END);
        descView.setGravity(rtl ? Gravity.RIGHT : Gravity.LEFT);
        addView(descView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, side | Gravity.TOP, rtl ? 40 : 68, 35, rtl ? 68 : 40, 0));

        arrowPaint.setStyle(Paint.Style.STROKE);
        arrowPaint.setStrokeCap(Paint.Cap.ROUND);
        arrowPaint.setStrokeJoin(Paint.Join.ROUND);
        arrowPaint.setStrokeWidth(AndroidUtilities.dp(1.8f));
        setBackground(Theme.getSelectorDrawable(false));
    }

    public void set(String title, String description, int iconRes, boolean divider) {
        titleView.setText(title);
        descView.setText(description);
        descView.setVisibility(TextUtils.isEmpty(description) ? View.GONE : View.VISIBLE);
        if (iconRes != 0) {
            iconView.setImageResource(iconRes);
            iconView.setVisibility(View.VISIBLE);
        } else {
            iconView.setVisibility(View.INVISIBLE);
        }
        titleView.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText));
        descView.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText2));
        arrowPaint.setColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText2));
        com.sofnt.messenger.filter.SofntColorFilter.applyToIcon(iconView);
        needDivider = divider;
        invalidate();
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(AndroidUtilities.dp(64) + (needDivider ? 1 : 0), MeasureSpec.EXACTLY));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        final boolean rtl = LocaleController.isRTL;
        final float cy = (getMeasuredHeight() - (needDivider ? 1 : 0)) / 2f;
        final float size = AndroidUtilities.dp(5);
        final float x = rtl ? AndroidUtilities.dp(20) : getMeasuredWidth() - AndroidUtilities.dp(20);
        arrowPath.reset();
        if (rtl) {
            arrowPath.moveTo(x + size, cy - size * 1.5f);
            arrowPath.lineTo(x, cy);
            arrowPath.lineTo(x + size, cy + size * 1.5f);
        } else {
            arrowPath.moveTo(x - size, cy - size * 1.5f);
            arrowPath.lineTo(x, cy);
            arrowPath.lineTo(x - size, cy + size * 1.5f);
        }
        canvas.drawPath(arrowPath, arrowPaint);
        if (needDivider) {
            final float y = getMeasuredHeight() - 1;
            if (rtl) {
                canvas.drawLine(0, y, getMeasuredWidth() - AndroidUtilities.dp(68), y, Theme.dividerPaint);
            } else {
                canvas.drawLine(AndroidUtilities.dp(68), y, getMeasuredWidth(), y, Theme.dividerPaint);
            }
        }
    }
}
