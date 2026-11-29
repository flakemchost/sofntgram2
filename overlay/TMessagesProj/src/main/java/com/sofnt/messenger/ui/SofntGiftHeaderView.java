package com.sofnt.messenger.ui;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.text.TextPaint;
import android.text.TextUtils;
import android.view.View;

import com.sofnt.messenger.gifts.app.GiftAnimatedImage;
import com.sofnt.messenger.gifts.app.GiftBitmaps;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.ui.ActionBar.Theme;

import java.io.File;

/**
 * The top of the gift sheet, like the top of Telegram's gift page: the backdrop color with the pattern scattered over it,
 * the big picture, the name with the number, and a line under it. Without a backdrop it is plain (the color of the sheet), no pattern.
 */
public class SofntGiftHeaderView extends View {

    /** x and y as a part of the width and of the height, size in dp. */
    private static final float[][] SPOTS = {
            {0.08f, 0.10f, 26}, {0.30f, 0.07f, 20}, {0.70f, 0.07f, 20}, {0.92f, 0.10f, 26},
            {0.16f, 0.30f, 30}, {0.84f, 0.30f, 30}, {0.04f, 0.50f, 22}, {0.96f, 0.50f, 22},
            {0.22f, 0.56f, 24}, {0.78f, 0.56f, 24}, {0.36f, 0.16f, 16}, {0.64f, 0.16f, 16},
            {0.10f, 0.78f, 26}, {0.90f, 0.78f, 26}, {0.30f, 0.90f, 20}, {0.70f, 0.90f, 20},
            {0.50f, 0.93f, 16}, {0.20f, 0.92f, 14}, {0.80f, 0.92f, 14},
    };

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint imagePaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint patternPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final TextPaint titlePaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint numberPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint subtitlePaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final Path clip = new Path();
    private final GiftAnimatedImage anim = new GiftAnimatedImage(this);

    private String title = "";
    private int number;
    private String subtitle = "";
    private boolean backdrop;
    private int backdropColor;
    private File imageFile;
    private File patternFile;
    private Bitmap image;
    private Bitmap pattern;
    private RadialGradient gradient;
    private int gradientW, gradientH;

    public SofntGiftHeaderView(Context context) {
        super(context);
        titlePaint.setTypeface(Typeface.DEFAULT_BOLD);
        titlePaint.setTextSize(AndroidUtilities.dp(22));
        numberPaint.setTypeface(Typeface.DEFAULT_BOLD);
        numberPaint.setTextSize(AndroidUtilities.dp(22));
        subtitlePaint.setTextSize(AndroidUtilities.dp(15));
        patternPaint.setColorFilter(new PorterDuffColorFilter(0x40FFFFFF, PorterDuff.Mode.SRC_IN));
    }

    /**
     * @param number 0 for a gift without a number (the catalog)
     */
    public void bind(String title, int number, String subtitle, boolean backdrop, int backdropColor, File imageFile, File patternFile) {
        this.title = title == null ? "" : title;
        this.number = number;
        this.subtitle = subtitle == null ? "" : subtitle;
        this.backdrop = backdrop;
        this.backdropColor = 0xFF000000 | backdropColor;
        this.gradient = null;
        this.imageFile = imageFile;
        this.patternFile = backdrop ? patternFile : null;
        this.image = GiftBitmaps.cached(imageFile, 700);
        this.pattern = GiftBitmaps.cached(this.patternFile, 128);
        anim.setSource(imageFile, null, 700); // a GIF plays, with a pause of 3-6 s between rounds
        if (image == null && imageFile != null) {
            GiftBitmaps.load(imageFile, 700, b -> {
                if (imageFile.equals(this.imageFile)) {
                    image = b;
                    invalidate();
                }
            });
        }
        if (pattern == null && this.patternFile != null) {
            final File wanted = this.patternFile;
            GiftBitmaps.load(wanted, 128, b -> {
                if (wanted.equals(this.patternFile)) {
                    pattern = b;
                    invalidate();
                }
            });
        }
        invalidate();
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        anim.onAttached();
    }

    @Override
    protected void onDetachedFromWindow() {
        anim.onDetached();
        super.onDetachedFromWindow();
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), AndroidUtilities.dp(318));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        final int w = getWidth();
        final int h = getHeight();

        // round the top corners like the sheet does
        final float corner = AndroidUtilities.dp(14);
        rect.set(0, 0, w, h);
        clip.reset();
        clip.addRoundRect(rect, new float[]{corner, corner, corner, corner, 0, 0, 0, 0}, Path.Direction.CW);
        canvas.save();
        canvas.clipPath(clip);

        final float picSize = Math.min(w * 0.52f, AndroidUtilities.dp(190));
        final float picTop = AndroidUtilities.dp(30);
        final float picCx = w / 2f;

        if (backdrop) {
            if (gradient == null || gradientW != w || gradientH != h) {
                gradientW = w;
                gradientH = h;
                gradient = new RadialGradient(picCx, picTop + picSize / 2f, Math.max(w, h) * 0.8f,
                        blend(backdropColor, Color.WHITE, 0.28f), blend(backdropColor, Color.BLACK, 0.24f), Shader.TileMode.CLAMP);
            }
            paint.setShader(gradient);
            canvas.drawRect(rect, paint);
            paint.setShader(null);
            if (pattern != null) {
                for (float[] spot : SPOTS) {
                    float size = AndroidUtilities.dp(spot[2]);
                    float cx = spot[0] * w;
                    float cy = spot[1] * h;
                    rect.set(cx - size / 2, cy - size / 2, cx + size / 2, cy + size / 2);
                    canvas.drawBitmap(pattern, null, rect, patternPaint);
                }
            }
        }
        canvas.restore();

        rect.set(picCx - picSize / 2f, picTop, picCx + picSize / 2f, picTop + picSize);
        if (!anim.draw(canvas, rect) && image != null) {
            float iw = image.getWidth(), ih = image.getHeight();
            float scale = Math.min(picSize / iw, picSize / ih);
            float dw = iw * scale, dh = ih * scale;
            float left = picCx - dw / 2f, top = picTop + (picSize - dh) / 2f;
            rect.set(left, top, left + dw, top + dh);
            canvas.drawBitmap(image, null, rect, imagePaint);
        }

        final int main = backdrop ? Color.WHITE : Theme.getColor(Theme.key_dialogTextBlack);
        final int sub = backdrop ? 0xB3FFFFFF : Theme.getColor(Theme.key_dialogTextGray2);
        titlePaint.setColor(main);
        numberPaint.setColor(backdrop ? 0x99FFFFFF : sub);
        subtitlePaint.setColor(sub);

        final String numberText = number > 0 ? "  #" + number : "";
        final float numberWidth = number > 0 ? numberPaint.measureText(numberText) : 0;
        final float maxTitle = w - AndroidUtilities.dp(48) - numberWidth;
        final String fitted = TextUtils.ellipsize(title, titlePaint, Math.max(maxTitle, AndroidUtilities.dp(60)), TextUtils.TruncateAt.END).toString();
        final float titleWidth = titlePaint.measureText(fitted);
        final float baseY = picTop + picSize + AndroidUtilities.dp(40);
        final float startX = (w - titleWidth - numberWidth) / 2f;
        canvas.drawText(fitted, startX, baseY, titlePaint);
        if (number > 0) {
            canvas.drawText(numberText, startX + titleWidth, baseY, numberPaint);
        }
        final String sub1 = TextUtils.ellipsize(subtitle, subtitlePaint, w - AndroidUtilities.dp(48), TextUtils.TruncateAt.END).toString();
        canvas.drawText(sub1, (w - subtitlePaint.measureText(sub1)) / 2f, baseY + AndroidUtilities.dp(28), subtitlePaint);
    }

    private static int blend(int from, int to, float amount) {
        int r = (int) (Color.red(from) + (Color.red(to) - Color.red(from)) * amount);
        int g = (int) (Color.green(from) + (Color.green(to) - Color.green(from)) * amount);
        int b = (int) (Color.blue(from) + (Color.blue(to) - Color.blue(from)) * amount);
        return Color.rgb(r, g, b);
    }
}
