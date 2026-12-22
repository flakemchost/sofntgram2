package com.sofnt.messenger.ui;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.text.TextPaint;
import android.text.TextUtils;
import android.widget.FrameLayout;
import com.sofnt.messenger.gifts.SkinInfo;

import com.sofnt.messenger.gifts.app.GiftMediaPlayer;
import com.sofnt.messenger.gifts.app.GiftBitmaps;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.ui.ActionBar.Theme;

import java.io.File;

/**
 * A gift card like in the Telegram gift shop: a rounded card with the picture, and under the picture
 * the name and the author. A gift of a collection also has its backdrop color, its pattern and its number.
 */
public class GiftCardView extends FrameLayout {
    private SofntSceneView live;
    boolean pinned;

    /** Where the pattern pictures sit on the card: x, y and size as a part of the card width. */
    private static final float[][] PATTERN_SPOTS = {
            {0.17f, 0.17f, 0.13f}, {0.50f, 0.07f, 0.10f}, {0.83f, 0.17f, 0.12f},
            {0.09f, 0.50f, 0.11f}, {0.91f, 0.50f, 0.12f},
            {0.17f, 0.83f, 0.12f}, {0.50f, 0.93f, 0.10f}, {0.83f, 0.83f, 0.13f},
    };

    private final Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint imagePaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint patternPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final TextPaint namePaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint authorPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint numberPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final GiftMediaPlayer anim = new GiftMediaPlayer(this);

    private String name = "";
    private String author = "";
    private int number;
    private boolean backdrop;
    private int backdropColor;
    private File imageFile;
    private File patternFile;
    private Bitmap image;
    private Bitmap pattern;
    private RadialGradient gradient;
    private int gradientW, gradientH;

    public GiftCardView(Context context) {
        super(context);
        setWillNotDraw(false);
        namePaint.setTypeface(Typeface.DEFAULT_BOLD);
        namePaint.setTextSize(AndroidUtilities.dp(13));
        authorPaint.setTextSize(AndroidUtilities.dp(11));
        numberPaint.setTypeface(Typeface.DEFAULT_BOLD);
        numberPaint.setTextSize(AndroidUtilities.dp(11));
        patternPaint.setColorFilter(new PorterDuffColorFilter(0x4DFFFFFF, PorterDuff.Mode.SRC_IN));
    }

    /**
     * @param number        0 for a gift of the catalog (no number), otherwise the number of the variant
     * @param backdropColor RGB of the backdrop, used when {@code backdrop} is true
     */
    public void bind(String name, String author, int number, boolean backdrop, int backdropColor, File imageFile, File patternFile) {
        clearScene();
        pinned = false;
        this.name = name == null ? "" : name;
        this.author = author == null ? "" : author;
        this.number = number;
        this.backdrop = backdrop;
        this.backdropColor = 0xFF000000 | backdropColor;
        this.gradient = null;
        this.imageFile = imageFile;
        this.patternFile = backdrop ? patternFile : null;
        this.image = GiftBitmaps.cached(imageFile, 400);
        this.pattern = GiftBitmaps.cached(this.patternFile, 128);
        anim.setSource(imageFile, null, 400); // a GIF plays, with a pause of 3-6 s between rounds
        if (image == null && imageFile != null) {
            GiftBitmaps.load(imageFile, 400, b -> {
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

    private void clearScene() {
        if (live != null) removeView(live);
        live = null;
    }

    void scene(String giftId, String directory, SkinInfo info) {
        live = SofntSceneView.thumbnail(getContext(), giftId, directory, info, imageFile);
        if (live != null) {
            anim.setSource(null, null, 400);
            live.setStatusListener(this::invalidate);
            addView(live);
        }
    }

    /** Preview of a gift that is being made: the picture is already in memory. */
    public void bindPreview(String name, String author, Bitmap picture, byte[] gifBytes, boolean backdrop, int backdropColor) {
        clearScene();
        pinned = false;
        this.name = name == null ? "" : name;
        this.author = author == null ? "" : author;
        this.number = 0;
        this.backdrop = backdrop;
        this.backdropColor = 0xFF000000 | backdropColor;
        this.gradient = null;
        this.imageFile = null;
        this.patternFile = null;
        this.image = picture;
        this.pattern = null;
        anim.setSource(null, gifBytes, 400);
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
        int width = MeasureSpec.getSize(widthMeasureSpec);
        setMeasuredDimension(width, width + AndroidUtilities.dp(42));
        if (live != null) {
            int spec = MeasureSpec.makeMeasureSpec(Math.round(width * .72f), MeasureSpec.EXACTLY);
            live.measure(spec, spec);
        }
    }

    @Override
    protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
        if (live != null) {
            int size = live.getMeasuredWidth(), inset = (getWidth() - size) / 2;
            live.layout(inset, inset, inset + size, inset + size);
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        final int w = getWidth();
        final int h = getHeight();
        final float radius = AndroidUtilities.dp(12);
        rect.set(0, 0, w, h);

        if (backdrop) {
            if (gradient == null || gradientW != w || gradientH != h) {
                gradientW = w;
                gradientH = h;
                gradient = new RadialGradient(w / 2f, w * 0.45f, Math.max(w, h) * 0.75f,
                        blend(backdropColor, Color.WHITE, 0.28f), blend(backdropColor, Color.BLACK, 0.22f), Shader.TileMode.CLAMP);
            }
            bgPaint.setShader(gradient);
        } else {
            bgPaint.setShader(null);
            bgPaint.setColor(Theme.getColor(Theme.key_windowBackgroundWhite));
        }
        canvas.drawRoundRect(rect, radius, radius, bgPaint);

        if (backdrop && pattern != null) {
            for (float[] spot : PATTERN_SPOTS) {
                float size = spot[2] * w;
                float cx = spot[0] * w;
                float cy = spot[1] * w;
                rect.set(cx - size / 2, cy - size / 2, cx + size / 2, cy + size / 2);
                canvas.drawBitmap(pattern, null, rect, patternPaint);
            }
        }

        final float inset = w * 0.16f;
        rect.set(inset, inset, w - inset, w - inset);
        if ((live == null || !live.ready()) && !anim.draw(canvas, rect) && image != null) {
            float iw = image.getWidth(), ih = image.getHeight();
            float scale = Math.min(rect.width() / iw, rect.height() / ih);
            float dw = iw * scale, dh = ih * scale;
            float left = rect.centerX() - dw / 2, top = rect.centerY() - dh / 2;
            rect.set(left, top, left + dw, top + dh);
            canvas.drawBitmap(image, null, rect, imagePaint);
        }

        final int nameColor = backdrop ? Color.WHITE : Theme.getColor(Theme.key_windowBackgroundWhiteBlackText);
        final int subColor = backdrop ? 0xB3FFFFFF : Theme.getColor(Theme.key_windowBackgroundWhiteGrayText2);
        namePaint.setColor(nameColor);
        authorPaint.setColor(subColor);
        final float pad = AndroidUtilities.dp(8);
        final float avail = w - pad * 2;
        canvas.drawText(TextUtils.ellipsize(name, namePaint, avail, TextUtils.TruncateAt.END).toString(), pad, w + AndroidUtilities.dp(15), namePaint);
        canvas.drawText(TextUtils.ellipsize(author, authorPaint, avail, TextUtils.TruncateAt.END).toString(), pad, w + AndroidUtilities.dp(31), authorPaint);

        if (number > 0) {
            numberPaint.setColor(backdrop ? 0xCCFFFFFF : subColor);
            canvas.drawText("#" + number, pad, AndroidUtilities.dp(18), numberPaint);
            if (pinned) {
                float x = w - AndroidUtilities.dp(13), y = AndroidUtilities.dp(12);
                float d = AndroidUtilities.dp(1);
                canvas.save();
                canvas.rotate(38, x, y);
                canvas.drawRect(x - 3*d, y - 5*d, x + 3*d, y - 3*d, numberPaint);
                canvas.drawRect(x - 2*d, y - 3*d, x + 2*d, y + d, numberPaint);
                canvas.drawRect(x - 4*d, y + d, x + 4*d, y + 3*d, numberPaint);
                canvas.drawRect(x - .6f*d, y + 3*d, x + .6f*d, y + 7*d, numberPaint);
                canvas.restore();
            }
        }
    }

    private static int blend(int from, int to, float amount) {
        int r = (int) (Color.red(from) + (Color.red(to) - Color.red(from)) * amount);
        int g = (int) (Color.green(from) + (Color.green(to) - Color.green(from)) * amount);
        int b = (int) (Color.blue(from) + (Color.blue(to) - Color.blue(from)) * amount);
        return Color.rgb(r, g, b);
    }
}
