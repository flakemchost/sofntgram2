package com.sofnt.messenger.gifts.app;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.text.TextPaint;
import android.view.View;

import com.sofnt.messenger.gifts.GiftMedia;

import org.telegram.messenger.AndroidUtilities;

import java.io.File;
import java.util.Locale;

/**
 * Plays whatever a skin is made of. A view gives it the file and calls draw(); the player picks how:
 *  - GIF and animated WebP: by Android's own decoder (needs Android 9);
 *  - TGS: by Telegram's Lottie player;
 *  - RIV: not played yet, a "RIV" mark is drawn in its place;
 *  - PNG and still WebP: nothing here, the view draws its own picture.
 */
public final class GiftMediaPlayer {
    private final GiftAnimatedImage animatedImage;
    private final GiftLottiePlayer lottie;
    private final Paint markBackground = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint markText = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final RectF markRect = new RectF();
    private boolean riv;

    public GiftMediaPlayer(View host) {
        animatedImage = new GiftAnimatedImage(host);
        lottie = new GiftLottiePlayer(host);
        markBackground.setColor(0x44808080);
        markText.setColor(0xCCFFFFFF);
        markText.setTypeface(Typeface.DEFAULT_BOLD);
    }

    /** @param targetPx about how big the picture is shown, in pixels */
    public void setSource(File file, byte[] bytes, int targetPx) {
        GiftMedia.Type type = file != null ? GiftMedia.Type.fromExt(extension(file)) : GiftMedia.detect(bytes);
        riv = type == GiftMedia.Type.RIV;
        if (type == GiftMedia.Type.GIF || type == GiftMedia.Type.WEBP) {
            lottie.clear();
            animatedImage.setSource(file, bytes, targetPx);
        } else if (type == GiftMedia.Type.TGS) {
            animatedImage.clear();
            lottie.setSource(file, bytes, targetPx);
        } else {
            animatedImage.clear();
            lottie.clear();
        }
    }

    public void onAttached() {
        animatedImage.onAttached();
        lottie.onAttached();
    }

    public void onDetached() {
        animatedImage.onDetached();
        lottie.onDetached();
    }

    /** Draws the current frame fitted into dst. @return false when the view should draw its still picture instead */
    public boolean draw(Canvas canvas, RectF dst) {
        if (animatedImage.draw(canvas, dst) || lottie.draw(canvas, dst)) {
            return true;
        }
        if (riv) {
            drawRivMark(canvas, dst);
            return true;
        }
        return false;
    }

    /** A rounded square with "RIV": the file is stored and shown as a gift, its animation is not played yet. */
    private void drawRivMark(Canvas canvas, RectF dst) {
        float side = Math.min(dst.width(), dst.height()) * 0.7f;
        markRect.set(dst.centerX() - side / 2f, dst.centerY() - side / 2f, dst.centerX() + side / 2f, dst.centerY() + side / 2f);
        canvas.drawRoundRect(markRect, side * 0.16f, side * 0.16f, markBackground);
        markText.setTextSize(side * 0.3f);
        String text = "RIV".toUpperCase(Locale.ROOT);
        float width = markText.measureText(text);
        canvas.drawText(text, markRect.centerX() - width / 2f, markRect.centerY() + markText.getTextSize() * 0.35f, markText);
    }

    private static String extension(File f) {
        String n = f.getName();
        int dot = n.lastIndexOf('.');
        return dot < 0 ? "" : n.substring(dot + 1);
    }
}
