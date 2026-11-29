package com.sofnt.messenger.ui;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.text.TextPaint;
import android.text.TextUtils;
import android.view.View;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.ui.ActionBar.Theme;

/** A row of a list of colors or patterns: a swatch, the name, and a check mark when it is chosen. */
public class SofntOptionCell extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint textPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final Paint checkPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final Path checkPath = new Path();

    private String title = "";
    private boolean checked;
    private int swatchColor;
    private Bitmap bitmap;

    public SofntOptionCell(Context context) {
        super(context);
        textPaint.setTextSize(AndroidUtilities.dp(16));
        checkPaint.setStyle(Paint.Style.STROKE);
        checkPaint.setStrokeWidth(AndroidUtilities.dp(2.4f));
        checkPaint.setStrokeCap(Paint.Cap.ROUND);
        checkPaint.setStrokeJoin(Paint.Join.ROUND);
        setBackground(Theme.getSelectorDrawable(true));
    }

    /** @param bitmap a pattern picture (white on transparent) or null to draw a plain color circle */
    public void bind(String title, boolean checked, int swatchColor, Bitmap bitmap) {
        this.title = title == null ? "" : title;
        this.checked = checked;
        this.swatchColor = 0xFF000000 | swatchColor;
        this.bitmap = bitmap;
        invalidate();
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), AndroidUtilities.dp(56));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        final int w = getWidth();
        final int h = getHeight();
        final float size = AndroidUtilities.dp(36);
        final float left = AndroidUtilities.dp(16);
        final float top = (h - size) / 2f;
        rect.set(left, top, left + size, top + size);
        if (bitmap != null) {
            paint.setColor(0xFF3A3A44); // dark square so the white pattern can be seen
            canvas.drawRoundRect(rect, AndroidUtilities.dp(8), AndroidUtilities.dp(8), paint);
            rect.inset(AndroidUtilities.dp(5), AndroidUtilities.dp(5));
            canvas.drawBitmap(bitmap, null, rect, paint);
        } else {
            paint.setColor(swatchColor);
            canvas.drawCircle(rect.centerX(), rect.centerY(), size / 2f, paint);
        }

        textPaint.setColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText));
        textPaint.setTypeface(Typeface.DEFAULT);
        final float textLeft = left + size + AndroidUtilities.dp(16);
        final float avail = w - textLeft - AndroidUtilities.dp(56);
        canvas.drawText(TextUtils.ellipsize(title, textPaint, avail, TextUtils.TruncateAt.END).toString(), textLeft, h / 2f + AndroidUtilities.dp(5.5f), textPaint);

        if (checked) {
            checkPaint.setColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlueText4));
            final float cx = w - AndroidUtilities.dp(32);
            final float cy = h / 2f;
            checkPath.reset();
            checkPath.moveTo(cx - AndroidUtilities.dp(7), cy);
            checkPath.lineTo(cx - AndroidUtilities.dp(2), cy + AndroidUtilities.dp(5));
            checkPath.lineTo(cx + AndroidUtilities.dp(7), cy - AndroidUtilities.dp(5));
            canvas.drawPath(checkPath, checkPaint);
        }
    }
}
