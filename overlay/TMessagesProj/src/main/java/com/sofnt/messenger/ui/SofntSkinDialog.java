package com.sofnt.messenger.ui;

import android.content.Context;
import android.graphics.Color;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;

import com.sofnt.messenger.gifts.SkinInfo;
import com.sofnt.messenger.gifts.wasm.GiftScript;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;

import java.io.File;

/** The settings of a skin, built from what its info.json declares, with a live preview. No code per skin. */
final class SofntSkinDialog {
    private SofntSkinDialog() {}

    private static String s(int res) {
        return LocaleController.getString(res);
    }

    static void show(BaseFragment f, String giftId, String directory, SkinInfo info, GiftScript script, File card) {
        final Context context = f.getParentActivity();
        if (context == null) return;
        final String key = giftId + "/" + info.id;
        final int pad = AndroidUtilities.dp(20);
        LinearLayout root = new LinearLayout(context);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(pad, 0, pad, 0);

        final SofntSceneView preview = new SofntSceneView(context);
        root.addView(preview, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, AndroidUtilities.dp(180)));
        final TextView status = text(context, "");
        status.setGravity(Gravity.CENTER);
        root.addView(status);
        preview.setStatusListener(() -> status.setText(preview.status()));
        preview.bind(giftId, directory, info, card);

        for (GiftScript.Color c : script.colors) {
            if (!c.customizable) continue;
            TextView row = text(context, "");
            Runnable show = () -> {
                int value = SofntSkinSettings.colors(key, script)[script.colorSlot(c.id)];
                row.setText(String.format("● %s  #%06X", c.id, value & 0xFFFFFF));
                row.setTextColor(value | 0xFF000000);
            };
            show.run();
            row.setOnClickListener(v -> {
                SofntColorPickerView picker = new SofntColorPickerView(context);
                picker.setColor(SofntSkinSettings.colors(key, script)[script.colorSlot(c.id)] & 0xFFFFFF);
                new AlertDialog.Builder(context, f.getResourceProvider())
                        .setTitle(c.id)
                        .setView(picker)
                        .setPositiveButton(s(R.string.Save), (d, w) -> {
                            SofntSkinSettings.setColor(key, c.id, Color.BLACK | picker.getColor());
                            show.run();
                            preview.reloadSettings();
                        })
                        .setNegativeButton(s(R.string.Cancel), null)
                        .create().show();
            });
            root.addView(row);
        }
        for (GiftScript.Param p : script.params) {
            root.addView(text(context, p.id));
            SeekBar bar = new SeekBar(context);
            bar.setMax(100);
            float value = SofntSkinSettings.params(key, script)[script.params.indexOf(p)];
            bar.setProgress(Math.round((value - p.min) / (p.max - p.min) * 100));
            bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                @Override
                public void onProgressChanged(SeekBar b, int progress, boolean fromUser) {
                    if (!fromUser) return;
                    SofntSkinSettings.setParam(key, p.id, p.min + (p.max - p.min) * progress / 100f);
                    preview.reloadSettings();
                }

                @Override
                public void onStartTrackingTouch(SeekBar b) {
                }

                @Override
                public void onStopTrackingTouch(SeekBar b) {
                }
            });
            root.addView(bar);
        }

        ScrollView scroll = new ScrollView(context);
        scroll.addView(root);
        AlertDialog.Builder b = new AlertDialog.Builder(context, f.getResourceProvider());
        b.setTitle(s(R.string.SofntSkinSettingsTitle));
        b.setView(scroll);
        b.setPositiveButton(s(R.string.OK), null);
        b.setNeutralButton(s(R.string.SofntSkinReset), (d, w) -> SofntSkinSettings.reset(key, script));
        f.showDialog(b.create());
    }

    private static TextView text(Context context, String value) {
        TextView t = new TextView(context);
        t.setText(value);
        t.setTextSize(15);
        t.setTextColor(Theme.getColor(Theme.key_dialogTextBlack));
        t.setPadding(0, AndroidUtilities.dp(8), 0, AndroidUtilities.dp(8));
        return t;
    }
}
