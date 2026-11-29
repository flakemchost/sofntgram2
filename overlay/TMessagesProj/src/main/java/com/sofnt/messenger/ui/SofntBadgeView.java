package com.sofnt.messenger.ui;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.R;

/** The SoFNTgram mark: an orange rounded square with the letters. It says that a gift is made in SoFNTgram, not in Telegram. */
public class SofntBadgeView extends View {
    private final Paint bg = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint img = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final RectF rect = new RectF();
    private final int size;
    private Bitmap letters;

    public SofntBadgeView(Context context, int sizeDp) {
        super(context);
        this.size = AndroidUtilities.dp(sizeDp);
        bg.setColor(0xFFFC6302);
        try {
            letters = BitmapFactory.decodeResource(context.getResources(), R.drawable.sofnt_settings_letters);
        } catch (Throwable ignore) {
        }
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        setMeasuredDimension(size, size);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        rect.set(0, 0, size, size);
        canvas.drawRoundRect(rect, size * 0.28f, size * 0.28f, bg);
        if (letters != null) {
            rect.inset(size * 0.14f, size * 0.14f);
            canvas.drawBitmap(letters, null, rect, img);
        }
    }
}
