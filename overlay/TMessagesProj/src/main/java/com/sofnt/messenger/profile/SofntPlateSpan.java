package com.sofnt.messenger.profile;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.text.style.ReplacementSpan;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.R;

/**
 * NFR-1 plate: a small orange rounded square with the SoFntGram letters, put right after a value
 * that was changed in SoFntGram (Stars, Gram/TON, number of gifts). Drawn by code, so it needs no extra art.
 */
public class SofntPlateSpan extends ReplacementSpan {

    private static Bitmap letters;
    private final int sizeDp;
    private final Paint bg = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint img = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final RectF rect = new RectF();

    public SofntPlateSpan(int sizeDp) {
        this.sizeDp = sizeDp;
        bg.setColor(0xFFFC6302);
    }

    private static Bitmap letters() {
        if (letters == null) {
            try {
                letters = BitmapFactory.decodeResource(ApplicationLoader.applicationContext.getResources(), R.drawable.sofnt_settings_letters);
            } catch (Throwable ignore) {
            }
        }
        return letters;
    }

    @Override
    public int getSize(Paint paint, CharSequence text, int start, int end, Paint.FontMetricsInt fm) {
        return AndroidUtilities.dp(sizeDp + 4); // 4dp gap before the plate
    }

    @Override
    public void draw(Canvas canvas, CharSequence text, int start, int end, float x, int top, int y, int bottom, Paint paint) {
        final float size = AndroidUtilities.dp(sizeDp);
        final float left = x + AndroidUtilities.dp(4);
        final float cy = (top + bottom) / 2f;
        rect.set(left, cy - size / 2f, left + size, cy + size / 2f);
        canvas.drawRoundRect(rect, size * 0.28f, size * 0.28f, bg);
        Bitmap b = letters();
        if (b != null) {
            final float pad = size * 0.14f;
            rect.inset(pad, pad);
            canvas.drawBitmap(b, null, rect, img);
        }
    }
}
