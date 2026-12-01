package com.sofnt.messenger.gifts.app;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;

/** The small picture of the gift shown next to the name. A GIF or a WebP shows its first frame; a TGS or RIV shows a dot in the color of the gift. */
public final class GiftStatusDrawable extends Drawable {
    private final int size;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Rect dst = new Rect();
    private Bitmap bitmap;
    private int dotColor = 0xFF8E8E93;

    public GiftStatusDrawable(int sizePx) {
        this.size = sizePx;
    }

    public void bind(GiftCardData data) {
        if (data.backdrop) {
            dotColor = 0xFF000000 | data.rgb;
        }
        if (data.image == null) {
            return;
        }
        Bitmap cached = GiftBitmaps.cached(data.image, 96);
        if (cached != null) {
            bitmap = cached;
        } else {
            GiftBitmaps.load(data.image, 96, b -> {
                bitmap = b;
                invalidateSelf();
            });
        }
    }

    @Override
    public void draw(Canvas canvas) {
        Rect b = getBounds();
        if (b.isEmpty()) {
            return;
        }
        if (bitmap != null) {
            float scale = Math.min((float) b.width() / bitmap.getWidth(), (float) b.height() / bitmap.getHeight());
            int w = Math.round(bitmap.getWidth() * scale);
            int h = Math.round(bitmap.getHeight() * scale);
            dst.set(b.centerX() - w / 2, b.centerY() - h / 2, b.centerX() + w / 2, b.centerY() + h / 2);
            canvas.drawBitmap(bitmap, null, dst, paint);
        } else {
            int old = paint.getColor();
            paint.setColor(dotColor);
            canvas.drawCircle(b.exactCenterX(), b.exactCenterY(), Math.min(b.width(), b.height()) * 0.32f, paint);
            paint.setColor(old);
        }
    }

    @Override
    public int getIntrinsicWidth() {
        return size;
    }

    @Override
    public int getIntrinsicHeight() {
        return size;
    }

    @Override
    public void setAlpha(int alpha) {
        paint.setAlpha(alpha);
    }

    @Override
    public void setColorFilter(ColorFilter colorFilter) {
        paint.setColorFilter(colorFilter);
    }

    @Override
    public int getOpacity() {
        return PixelFormat.TRANSLUCENT;
    }
}
