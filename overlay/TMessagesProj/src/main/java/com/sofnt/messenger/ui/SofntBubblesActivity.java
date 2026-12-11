package com.sofnt.messenger.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.text.InputType;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Toast;

import com.sofnt.messenger.SofntConfig;
import com.sofnt.messenger.bubbles.BubbleStyle;
import com.sofnt.messenger.bubbles.SofntBubbleStyles;
import com.sofnt.messenger.bubbles.SofntResvg;
import com.sofnt.messenger.theme.SofntPalette;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.Theme;

/** FR-22: message bubble styles (SVG), the colors of incoming and outgoing bubbles, and the size of the style. */
public class SofntBubblesActivity extends SofntRowsActivity {

    private PreviewView preview;

    @Override
    protected String screenTitle() {
        return str(R.string.sofnt_menu_design_bubbles_title);
    }

    @Override
    protected void build() {
        Context ctx = getParentActivity();
        if (preview == null && ctx != null) {
            preview = new PreviewView(ctx);
        }
        if (preview != null) {
            view(preview);
        }
        shadow();
        if (!SofntResvg.available()) {
            info(str(R.string.SofntBubbleNoNative));
        }
        final String cur = SofntConfig.getString(SofntBubbleStyles.K_STYLE) == null ? "" : SofntConfig.getString(SofntBubbleStyles.K_STYLE);
        header(str(R.string.SofntBubbleStyle));
        row(str(R.string.SofntBubbleDefault), cur.isEmpty() ? "✓" : "", () -> pick(""));
        for (final BubbleStyle s : SofntBubbleStyles.all()) {
            row(s.name, s.id.equals(cur) ? "✓" : "", () -> pick(s.id));
        }
        shadow();
        header(str(R.string.SofntBubbleColors));
        colorRow(str(R.string.SofntBubbleIn), colorText(false), themeOr(false), SofntBubbleStyles.hasCustomColor(false), () -> chooseColor(false));
        colorRow(str(R.string.SofntBubbleOut), colorText(true), themeOr(true), SofntBubbleStyles.hasCustomColor(true), () -> chooseColor(true));
        if (lowContrast(false) || lowContrast(true)) {
            info(str(R.string.SofntBubbleContrast));
        } else {
            info(str(R.string.SofntBubbleColorsInfo));
        }
        header(str(R.string.SofntBubbleSize));
        slider(str(R.string.SofntBubbleSize), 30, 100, SofntBubbleStyles.scalePercent(), "%", v -> {
            SofntConfig.put(SofntBubbleStyles.K_SCALE, v);
            changed();
        });
        info(str(R.string.SofntBubbleSizeInfo));
        shadow();
    }

    @Override
    protected void onModelChanged() {
        if (preview != null) {
            preview.invalidate();
        }
    }

    private void pick(String id) {
        SofntConfig.put(SofntBubbleStyles.K_STYLE, id);
        changed();
        refresh();
    }

    private void changed() {
        if (preview != null) {
            preview.invalidate();
        }
        NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.emojiLoaded);
    }

    private static int themeColor(boolean out) {
        return Theme.getColor(out ? Theme.key_chat_outBubble : Theme.key_chat_inBubble) | 0xFF000000;
    }

    private int themeOr(boolean out) {
        return SofntBubbleStyles.colorFor(out, themeColor(out)) | 0xFF000000;
    }

    private String colorText(boolean out) {
        return SofntBubbleStyles.hasCustomColor(out)
                ? String.format("#%06X", SofntConfig.getInt(out ? SofntBubbleStyles.K_OUT : SofntBubbleStyles.K_IN) & 0xFFFFFF)
                : str(R.string.SofntBubbleFromTheme);
    }

    /** The text color comes from the theme, so a custom bubble color can make it unreadable. */
    private static boolean lowContrast(boolean out) {
        if (!SofntBubbleStyles.hasCustomColor(out)) {
            return false;
        }
        int bubble = SofntBubbleStyles.colorFor(out, 0) | 0xFF000000;
        int text = Theme.getColor(out ? Theme.key_chat_messageTextOut : Theme.key_chat_messageTextIn) | 0xFF000000;
        return SofntPalette.contrast(text, bubble) < 3.0;
    }

    private void chooseColor(final boolean out) {
        final Context context = getParentActivity();
        if (context == null) {
            return;
        }
        final int pad = AndroidUtilities.dp(20);
        LinearLayout root = new LinearLayout(context);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(pad, AndroidUtilities.dp(8), pad, 0);

        final SofntColorPickerView picker = new SofntColorPickerView(context);
        picker.setColor(themeOr(out) & 0xFFFFFF);
        root.addView(picker, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        final EditText hex = new EditText(context);
        hex.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS);
        hex.setSingleLine(true);
        hex.setHint(LocaleController.getString(R.string.SofntPingColorHint));
        hex.setText(String.format("#%06X", picker.getColor()));
        root.addView(hex, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        picker.setListener(c -> hex.setText(String.format("#%06X", c)));

        AlertDialog.Builder builder = new AlertDialog.Builder(context, getResourceProvider());
        builder.setTitle(str(out ? R.string.SofntBubbleOut : R.string.SofntBubbleIn));
        builder.setView(root);
        builder.setPositiveButton(LocaleController.getString(R.string.Save), (dialog, which) -> {
            String text = hex.getText().toString().trim();
            int rgb;
            try {
                rgb = Color.parseColor(text.startsWith("#") ? text : "#" + text) & 0xFFFFFF;
            } catch (IllegalArgumentException e) {
                Toast.makeText(context, LocaleController.getString(R.string.SofntPingColorBad), Toast.LENGTH_LONG).show();
                return;
            }
            SofntConfig.put(out ? SofntBubbleStyles.K_OUT : SofntBubbleStyles.K_IN, rgb);
            SofntConfig.put(out ? SofntBubbleStyles.K_OUT_ON : SofntBubbleStyles.K_IN_ON, true);
            changed();
            refresh();
        });
        builder.setNeutralButton(str(R.string.SofntBubbleFromTheme), (dialog, which) -> {
            SofntConfig.put(out ? SofntBubbleStyles.K_OUT_ON : SofntBubbleStyles.K_IN_ON, false);
            changed();
            refresh();
        });
        builder.setNegativeButton(LocaleController.getString(R.string.Cancel), null);
        showDialog(builder.create());
    }

    // ------------------------------------------------------------------ preview

    /** An incoming and an outgoing sample in the chosen style. */
    private static final class PreviewView extends View {
        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);

        PreviewView(Context context) {
            super(context);
            text.setTextSize(AndroidUtilities.dp(16));
        }

        @Override
        protected void onMeasure(int w, int h) {
            setMeasuredDimension(MeasureSpec.getSize(w), AndroidUtilities.dp(190));
        }

        @Override
        protected void onDraw(Canvas canvas) {
            canvas.drawColor(Theme.getColor(Theme.key_windowBackgroundWhite));
            sample(canvas, false, AndroidUtilities.dp(14), AndroidUtilities.dp(22), getResources().getString(R.string.SofntBubbleSampleIn));
            sample(canvas, true, getWidth() - AndroidUtilities.dp(14), AndroidUtilities.dp(100), getResources().getString(R.string.SofntBubbleSampleOut));
        }

        private void sample(Canvas c, boolean out, int edgeX, int top, String msg) {
            final int themeBubble = themeColor(out);
            final int rgb = SofntBubbleStyles.colorFor(out, themeBubble) & 0xFFFFFF;
            text.setColor(Theme.getColor(out ? Theme.key_chat_messageTextOut : Theme.key_chat_messageTextIn));
            float tw = text.measureText(msg);
            float bw = tw + AndroidUtilities.dp(22), bh = AndroidUtilities.dp(34);
            RectF r = out ? new RectF(edgeX - bw, top, edgeX, top + bh) : new RectF(edgeX, top, edgeX + bw, top + bh);
            BubbleStyle s = SofntBubbleStyles.current();
            boolean drawn = false;
            if (s != null) {
                android.graphics.Bitmap t = SofntBubbleStyles.template(s, rgb, SofntBubbleStyles.mirrored(s, out), SofntBubbleStyles.ppu(), this::invalidate);
                if (t != null) {
                    SofntBubbleStyles.drawTemplate(c, s, t, r, true, false, SofntBubbleStyles.mirrored(s, out), SofntBubbleStyles.scalePercent() / 100f, 255);
                    drawn = true;
                }
            }
            if (!drawn) {
                fill.setColor(0xFF000000 | rgb);
                float rad = AndroidUtilities.dp(14);
                c.drawRoundRect(r, rad, rad, fill);
            }
            c.drawText(msg, r.left + AndroidUtilities.dp(11), r.top + AndroidUtilities.dp(22), text);
        }
    }
}
