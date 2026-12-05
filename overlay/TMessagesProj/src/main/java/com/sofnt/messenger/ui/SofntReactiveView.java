package com.sofnt.messenger.ui;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.text.TextPaint;
import android.text.TextUtils;
import android.view.View;

import com.sofnt.messenger.music.SofntTrack;
import com.sofnt.messenger.theme.SofntReactiveEngine;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.ui.ActionBar.Theme;

/**
 * FR-50: what the reactive theme sees: the cover, the title, the main colors of the cover, and a bar that shows the real position in the track
 * (the visualizer). Nothing here is made up from sound: the app gets no audio of other apps, only the cover, the title and the position of the track.
 */
public class SofntReactiveView extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint text = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();

    private Bitmap cover;
    private int[] palette = new int[0];
    private SofntTrack track;
    private long sampleAt;
    private String empty = "";
    private String moodLabel = "";
    private boolean sweep;

    public SofntReactiveView(Context context) {
        super(context);
    }

    public void setData(SofntTrack track, Bitmap cover, int[] palette, String moodLabel, String emptyText, boolean sweep) {
        this.track = track;
        this.cover = cover != null && !cover.isRecycled() ? cover : null;
        this.palette = palette == null ? new int[0] : palette;
        this.moodLabel = moodLabel == null ? "" : moodLabel;
        this.empty = emptyText == null ? "" : emptyText;
        this.sweep = sweep;
        this.sampleAt = System.currentTimeMillis();
        invalidate();
    }

    @Override
    protected void onMeasure(int w, int h) {
        setMeasuredDimension(MeasureSpec.getSize(w), AndroidUtilities.dp(150));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        int pad = AndroidUtilities.dp(16);
        int size = AndroidUtilities.dp(84);
        canvas.drawColor(Theme.getColor(Theme.key_windowBackgroundWhite));
        rect.set(pad, pad, pad + size, pad + size);
        if (cover != null) {
            canvas.save();
            android.graphics.Path clip = new android.graphics.Path();
            clip.addRoundRect(rect, AndroidUtilities.dp(10), AndroidUtilities.dp(10), android.graphics.Path.Direction.CW);
            canvas.clipPath(clip);
            canvas.drawBitmap(cover, null, rect, paint);
            canvas.restore();
        } else {
            paint.setColor(Theme.getColor(Theme.key_windowBackgroundGray));
            canvas.drawRoundRect(rect, AndroidUtilities.dp(10), AndroidUtilities.dp(10), paint);
        }
        float x = pad + size + AndroidUtilities.dp(14);
        float maxW = getWidth() - x - pad;
        text.setTextSize(AndroidUtilities.dp(16));
        text.setColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText));
        String title = track == null ? empty : track.title;
        CharSequence t = TextUtils.ellipsize(title, text, maxW, TextUtils.TruncateAt.END);
        canvas.drawText(t, 0, t.length(), x, pad + AndroidUtilities.dp(18), text);
        text.setTextSize(AndroidUtilities.dp(13));
        text.setColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText));
        if (track != null) {
            CharSequence a = TextUtils.ellipsize(track.artist + (moodLabel.isEmpty() ? "" : " · " + moodLabel), text, maxW, TextUtils.TruncateAt.END);
            canvas.drawText(a, 0, a.length(), x, pad + AndroidUtilities.dp(38), text);
        }
        // main colors of the cover
        float sw = AndroidUtilities.dp(26);
        for (int i = 0; i < palette.length && i < 5; i++) {
            paint.setColor(0xFF000000 | palette[i]);
            canvas.drawCircle(x + sw / 2f + i * (sw + AndroidUtilities.dp(6)), pad + AndroidUtilities.dp(64), sw / 2f, paint);
        }
        // the real position in the track
        float barY = pad + size + AndroidUtilities.dp(22);
        float left = pad, right = getWidth() - pad;
        rect.set(left, barY - AndroidUtilities.dp(3), right, barY + AndroidUtilities.dp(3));
        paint.setShader(null);
        paint.setColor(Theme.getColor(Theme.key_windowBackgroundGray));
        canvas.drawRoundRect(rect, AndroidUtilities.dp(3), AndroidUtilities.dp(3), paint);
        if (track != null) {
            float p = SofntReactiveEngine.progress(track.positionMs, track.durationMs, track.playing, sampleAt, System.currentTimeMillis());
            rect.set(left, barY - AndroidUtilities.dp(3), left + (right - left) * p, barY + AndroidUtilities.dp(3));
            if (sweep && palette.length > 1) {
                int[] cs = new int[palette.length];
                for (int i = 0; i < cs.length; i++) {
                    cs[i] = 0xFF000000 | palette[i];
                }
                paint.setShader(new LinearGradient(left, 0, right, 0, cs, null, Shader.TileMode.CLAMP));
            } else {
                paint.setColor(palette.length > 0 ? 0xFF000000 | palette[0] : Theme.getColor(Theme.key_windowBackgroundWhiteBlueText));
            }
            canvas.drawRoundRect(rect, AndroidUtilities.dp(3), AndroidUtilities.dp(3), paint);
            paint.setShader(null);
            if (track.playing && sweep) {
                postInvalidateDelayed(500); // the bar moves with the real position while the track plays
            }
        }
    }
}
