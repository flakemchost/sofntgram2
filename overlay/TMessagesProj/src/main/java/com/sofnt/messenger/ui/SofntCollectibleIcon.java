package com.sofnt.messenger.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.widget.FrameLayout;
import android.widget.ImageView;

import com.sofnt.messenger.gifts.app.GiftCardData;
import com.sofnt.messenger.gifts.app.GiftStatusDrawable;
import com.sofnt.messenger.gifts.app.SofntCollectibles;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.UserConfig;

/** Non-interactive thumbnail. The picker and the profile handle taps themselves. */
public final class SofntCollectibleIcon extends FrameLayout {
    private final ImageView fallback;
    private final com.sofnt.messenger.gifts.app.GiftMediaPlayer media =
            new com.sofnt.messenger.gifts.app.GiftMediaPlayer(this);
    private final android.graphics.RectF area = new android.graphics.RectF();
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private SofntSceneView scene;
    private SofntCollectibles.Entry entry;
    private boolean selected;

    public SofntCollectibleIcon(Context context) {
        super(context);
        setWillNotDraw(false);
        fallback = new ImageView(context);
        fallback.setScaleType(ImageView.ScaleType.FIT_CENTER);
        addView(fallback, new LayoutParams(-1, -1));
    }

    public void bind(int account, SofntCollectibles.Entry e, boolean floating) {
        entry = e;
        setContentDescription(e.label());
        selected = !floating && e.selected(UserConfig.getInstance(account).getClientUserId());
        int pad = floating ? 0 : AndroidUtilities.dp(4);
        setPadding(pad, pad, pad, pad);
        if (scene != null) removeView(scene);
        scene = null;
        SofntCollectibles.release(fallback);
        fallback.setVisibility(VISIBLE);
        GiftCardData c = e.card;
        media.setSource(c == null ? null : c.image, null, AndroidUtilities.dp(42));
        if (c != null) {
            GiftStatusDrawable icon = new GiftStatusDrawable(AndroidUtilities.dp(36));
            icon.bind(c);
            fallback.setImageDrawable(icon);
            scene = SofntSceneView.thumbnail(getContext(), c.giftId, c.directory, c.info, c.image);
            if (scene != null) {
                scene.setStatusListener(() -> fallback.setVisibility(scene.ready() ? INVISIBLE : VISIBLE));
                addView(scene, new LayoutParams(-1, -1));
            }
        } else {
            fallback.setImageDrawable(SofntCollectibles.linkedIcon(account, e.linked, fallback, floating));
        }
        invalidate();
    }

    public void choose(int account) {
        if (entry != null) entry.wear(account);
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        media.onAttached();
    }

    @Override protected void onDetachedFromWindow() {
        media.onDetached();
        super.onDetachedFromWindow();
    }

    @Override protected void dispatchDraw(Canvas canvas) {
        area.set(getPaddingLeft(), getPaddingTop(), getWidth() - getPaddingRight(), getHeight() - getPaddingBottom());
        if (scene == null && media.draw(canvas, area)) return;
        super.dispatchDraw(canvas);
    }

    @Override protected void onMeasure(int w, int h) {
        super.onMeasure(w, MeasureSpec.makeMeasureSpec(MeasureSpec.getSize(w), MeasureSpec.EXACTLY));
    }

    @Override protected void onDraw(Canvas canvas) {
        if (selected) {
            paint.setColor(0x55499af0);
            canvas.drawRoundRect(0, 0, getWidth(), getHeight(), AndroidUtilities.dp(8), AndroidUtilities.dp(8), paint);
        }
    }
}
