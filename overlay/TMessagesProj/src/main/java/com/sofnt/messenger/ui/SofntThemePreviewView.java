package com.sofnt.messenger.ui;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.text.TextPaint;
import android.view.View;

import com.sofnt.messenger.theme.SofntFTheme;
import com.sofnt.messenger.theme.SofntThemeEdit;

import org.telegram.messenger.AndroidUtilities;

import java.util.Map;

/**
 * FR-50: a drawing of a variant: bars, text, a button, incoming and outgoing messages, a link, the wallpaper (picture, linear or radial gradient),
 * the outgoing gradient, and two rows of the chat list. It draws from SofntFTheme.resolveFull, the same map that is handed to Telegram, so what
 * is shown is what is applied. It does not touch the theme of the app. The view is 320 x 470 units, scaled to its width.
 */
public class SofntThemePreviewView extends View {
    private static final float UW = 320f;
    private static final float UH = 470f;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final TextPaint text = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final Path path = new Path();

    private SofntFTheme.Variant variant;
    private Map<String, Integer> colors;
    private Bitmap wallpaper;

    public SofntThemePreviewView(Context context) {
        super(context);
    }

    /** The variant to draw. The view takes the resolved colors now; call again after every change. */
    public void setVariant(SofntFTheme.Variant v) {
        variant = v;
        colors = v == null ? null : SofntFTheme.resolveFull(v, true);
        invalidate();
    }

    /** A wallpaper already rendered (SofntWallpaper.render), or null to draw the color and gradients of the variant. */
    public void setWallpaperBitmap(Bitmap bitmap) {
        wallpaper = bitmap;
        invalidate();
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int w = MeasureSpec.getSize(widthMeasureSpec);
        setMeasuredDimension(w, Math.round(w * UH / UW));
    }

    private int c(String key, int fallback) {
        Integer v = colors == null ? null : colors.get(key);
        return v == null ? fallback : v;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (colors == null || variant == null) {
            return;
        }
        float k = getWidth() / UW;
        canvas.save();
        canvas.scale(k, k);
        canvas.clipRect(0, 0, UW, UH);

        // action bar
        fill(canvas, 0, 0, UW, 52, c("actionBarDefault", 0xFFFFFFFF));
        label(canvas, "Анна Мельник", 16, 24, 16, c("actionBarDefaultTitle", 0xFF000000), true);
        label(canvas, "в сети", 16, 41, 12, c("actionBarDefaultSubtitle", 0xFF888888), false);

        // wallpaper
        float chatTop = 52, chatBottom = 352;
        if (wallpaper != null) {
            float cover = Math.max(UW / wallpaper.getWidth(), (chatBottom - chatTop) / wallpaper.getHeight());
            float w = wallpaper.getWidth() * cover, h = wallpaper.getHeight() * cover;
            canvas.save();
            canvas.clipRect(0, chatTop, UW, chatBottom);
            rect.set((UW - w) / 2f, chatTop + (chatBottom - chatTop - h) / 2f, (UW + w) / 2f, chatTop + (chatBottom - chatTop + h) / 2f);
            canvas.drawBitmap(wallpaper, null, rect, paint);
            canvas.restore();
        } else {
            SofntFTheme.Gradient wg = SofntThemeEdit.gradientOf(variant, "chat_wallpaper");
            if (wg != null) {
                paint.setShader(SofntGradientPaint.shader(wg, UW, chatBottom - chatTop));
                canvas.save();
                canvas.translate(0, chatTop);
                canvas.drawRect(0, 0, UW, chatBottom - chatTop, paint);
                canvas.restore();
                paint.setShader(null);
            } else {
                fill(canvas, 0, chatTop, UW, chatBottom, c("chat_wallpaper", 0xFFDDDDDD));
            }
        }

        // incoming message with a link
        int inBubble = c("chat_inBubble", 0xFFFFFFFF);
        bubble(canvas, 12, 66, 214, 64, inBubble, null, false);
        label(canvas, "Привет! Как тебе тема?", 22, 88, 14, c("chat_messageTextIn", 0xFF000000), false);
        label(canvas, "sofntgram.example", 22, 108, 14, c("chat_messageLinkIn", 0xFF3390EC), false);
        labelRight(canvas, "12:41", 218, 124, 11, c("chat_inTimeText", 0xFF888888));

        // outgoing message, with its gradient when the variant has one
        SofntFTheme.Gradient og = SofntThemeEdit.gradientOf(variant, "chat_outBubble");
        bubble(canvas, 96, 144, 212, 52, c("chat_outBubble", 0xFFEFFDDE), og, true);
        label(canvas, "Выглядит отлично", 108, 166, 14, c("chat_messageTextOut", 0xFF000000), false);
        labelRight(canvas, "12:42 ✓✓", 300, 186, 11, c("chat_outTimeText", 0xFF888888));

        // a second incoming message, a reply to the first
        bubble(canvas, 12, 210, 168, 44, inBubble, null, false);
        label(canvas, "Сейчас примерю", 22, 237, 14, c("chat_messageTextIn", 0xFF000000), false);

        // a service message
        float sw = 120;
        rect.set((UW - sw) / 2f, 268, (UW + sw) / 2f, 290);
        paint.setColor(c("chat_serviceBackground", 0x66000000));
        canvas.drawRoundRect(rect, 11, 11, paint);
        text.setTextAlign(Paint.Align.CENTER);
        label(canvas, "Сегодня", UW / 2f, 283, 12, c("chat_serviceText", 0xFFFFFFFF), false);
        text.setTextAlign(Paint.Align.LEFT);

        // round button
        paint.setColor(c("chats_actionBackground", 0xFF3390EC));
        canvas.drawCircle(UW - 38, chatBottom - 36, 22, paint);
        paint.setColor(c("chats_actionIcon", 0xFFFFFFFF));
        canvas.drawRect(UW - 38 - 8, chatBottom - 36 - 1.5f, UW - 38 + 8, chatBottom - 36 + 1.5f, paint);
        canvas.drawRect(UW - 38 - 1.5f, chatBottom - 36 - 8, UW - 38 + 1.5f, chatBottom - 36 + 8, paint);

        // input panel
        fill(canvas, 0, chatBottom, UW, chatBottom + 48, c("chat_messagePanelBackground", 0xFFFFFFFF));
        label(canvas, "Сообщение", 16, chatBottom + 29, 14, c("chat_messagePanelHint", 0xFF999999), false);
        paint.setColor(c("chat_messagePanelSend", 0xFF3390EC));
        path.reset();
        path.moveTo(UW - 40, chatBottom + 14);
        path.lineTo(UW - 16, chatBottom + 24);
        path.lineTo(UW - 40, chatBottom + 34);
        path.lineTo(UW - 36, chatBottom + 24);
        path.close();
        canvas.drawPath(path, paint);

        // two rows of the chat list
        float top = chatBottom + 48;
        fill(canvas, 0, top, UW, UH, c("windowBackgroundWhite", 0xFFFFFFFF));
        row(canvas, top + 4, "Команда SoFntGram", "Новая тема уже в сборке", "12:30", "3");
        paint.setColor(c("divider", 0xFFDDDDDD));
        canvas.drawRect(64, top + 35, UW, top + 36, paint);
        row(canvas, top + 38, "Мама", "Не забудь позвонить", "11:02", null);
        canvas.restore();
    }

    private void row(Canvas canvas, float y, String name, String message, String time, String unread) {
        paint.setColor(c("chats_actionBackground", 0xFF3390EC));
        canvas.drawCircle(32, y + 16, 14, paint);
        label(canvas, name, 56, y + 14, 14, c("chats_name", 0xFF000000), true);
        label(canvas, message, 56, y + 29, 12, c("chats_message", 0xFF888888), false);
        labelRight(canvas, time, UW - 12, y + 14, 11, c("chats_date", 0xFF888888));
        if (unread != null) {
            paint.setColor(c("chats_unreadCounter", 0xFF3390EC));
            rect.set(UW - 32, y + 20, UW - 12, y + 36);
            canvas.drawRoundRect(rect, 8, 8, paint);
            text.setTextAlign(Paint.Align.CENTER);
            label(canvas, unread, UW - 22, y + 32, 11, c("chats_unreadCounterText", 0xFFFFFFFF), true);
            text.setTextAlign(Paint.Align.LEFT);
        }
    }

    private void bubble(Canvas canvas, float x, float y, float w, float h, int color, SofntFTheme.Gradient g, boolean out) {
        rect.set(x, y, x + w, y + h);
        if (g != null && "linear".equals(g.type)) {
            SofntFTheme.Gradient solid = SofntThemeEdit.copyGradient(g);
            for (SofntFTheme.Stop s : solid.stops) {
                s.color = 0xFF000000 | s.color; // Telegram draws bubble gradients opaque
            }
            canvas.save();
            canvas.translate(x, y);
            paint.setShader(SofntGradientPaint.shader(solid, w, h));
            rect.set(0, 0, w, h);
            canvas.drawRoundRect(rect, 14, 14, paint);
            paint.setShader(null);
            canvas.restore();
        } else {
            paint.setColor(color);
            canvas.drawRoundRect(rect, 14, 14, paint);
        }
    }

    private void fill(Canvas canvas, float l, float t, float r, float b, int color) {
        paint.setColor(color);
        canvas.drawRect(l, t, r, b, paint);
    }

    private void label(Canvas canvas, String s, float x, float y, float size, int color, boolean bold) {
        text.setColor(color);
        text.setTextSize(size);
        text.setTypeface(bold ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
        canvas.drawText(s, x, y, text);
    }

    private void labelRight(Canvas canvas, String s, float right, float y, float size, int color) {
        text.setColor(color);
        text.setTextSize(size);
        text.setTypeface(Typeface.DEFAULT);
        text.setTextAlign(Paint.Align.RIGHT);
        canvas.drawText(s, right, y, text);
        text.setTextAlign(Paint.Align.LEFT);
    }
}
