package com.sofnt.messenger.ui;

import android.content.Context;
import android.graphics.Color;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Toast;

import com.sofnt.messenger.gifts.GiftDraft;
import com.sofnt.messenger.gifts.GiftText;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;

/** Small input dialogs of the gift editor: a name, a custom color. */
public final class SofntGiftInputs {
    private SofntGiftInputs() {}

    public interface TextCallback {
        void done(String text);
    }

    public interface NameCheck {
        boolean taken(String name);
    }

    public interface ColorCallback {
        void done(GiftDraft.ColorOption color);
    }

    private static String s(int res) {
        return LocaleController.getString(res);
    }

    /**
     * Asks for an English name (letters, dots, commas, single spaces). If the text is not valid the dialog opens again.
     * @param taken says that the name is already used somewhere (may be null)
     */
    public static void askName(BaseFragment f, int titleRes, String current, NameCheck taken, TextCallback callback) {
        Context context = f.getParentActivity();
        if (context == null) {
            return;
        }
        final EditText input = new EditText(context);
        input.setInputType(InputType.TYPE_CLASS_TEXT);
        input.setSingleLine(true);
        input.setText(current == null ? "" : current);
        input.setSelection(input.getText().length());
        AlertDialog.Builder b = new AlertDialog.Builder(context, f.getResourceProvider());
        b.setTitle(s(titleRes));
        b.setMessage(s(R.string.SofntNameRules));
        b.setView(input);
        b.setPositiveButton(s(R.string.Save), (dialog, which) -> {
            String text = input.getText().toString();
            if (!GiftText.isValidName(text)) {
                Toast.makeText(context, s(R.string.SofntErrName), Toast.LENGTH_LONG).show();
                askName(f, titleRes, text, taken, callback);
            } else if (taken != null && taken.taken(text)) {
                Toast.makeText(context, s(R.string.SofntNameTaken), Toast.LENGTH_LONG).show();
                askName(f, titleRes, text, taken, callback);
            } else {
                callback.done(text);
            }
        });
        b.setNegativeButton(s(R.string.Cancel), null);
        f.showDialog(b.create());
    }

    /** A new color: a rectangle to pick it, R G B fields, and a name. */
    public static void askColor(BaseFragment f, int startRgb, String startName, NameCheck taken, ColorCallback callback) {
        Context context = f.getParentActivity();
        if (context == null) {
            return;
        }
        final int pad = AndroidUtilities.dp(20);
        LinearLayout root = new LinearLayout(context);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(pad, AndroidUtilities.dp(8), pad, 0);

        final SofntColorPickerView picker = new SofntColorPickerView(context);
        picker.setColor(startRgb);
        root.addView(picker, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        LinearLayout fields = new LinearLayout(context);
        fields.setOrientation(LinearLayout.HORIZONTAL);
        fields.setGravity(Gravity.CENTER_VERTICAL);
        final EditText[] rgb = new EditText[3];
        final String[] hints = {"R", "G", "B"};
        final boolean[] updating = {false};
        for (int i = 0; i < 3; i++) {
            EditText e = new EditText(context);
            e.setInputType(InputType.TYPE_CLASS_NUMBER);
            e.setSingleLine(true);
            e.setHint(hints[i]);
            e.setGravity(Gravity.CENTER);
            rgb[i] = e;
            fields.addView(e, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        }
        root.addView(fields, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        final EditText name = new EditText(context);
        name.setInputType(InputType.TYPE_CLASS_TEXT);
        name.setSingleLine(true);
        name.setHint(s(R.string.SofntColorName));
        name.setText(startName == null ? "" : startName);
        root.addView(name, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        Runnable showRgb = () -> {
            int c = picker.getColor();
            updating[0] = true;
            rgb[0].setText(String.valueOf(Color.red(c)));
            rgb[1].setText(String.valueOf(Color.green(c)));
            rgb[2].setText(String.valueOf(Color.blue(c)));
            updating[0] = false;
        };
        showRgb.run();
        picker.setListener(c -> showRgb.run());
        TextWatcher watcher = new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                if (updating[0]) {
                    return;
                }
                try {
                    int r = Integer.parseInt(rgb[0].getText().toString().trim());
                    int g = Integer.parseInt(rgb[1].getText().toString().trim());
                    int b = Integer.parseInt(rgb[2].getText().toString().trim());
                    if (r >= 0 && r <= 255 && g >= 0 && g <= 255 && b >= 0 && b <= 255) {
                        picker.setColor(Color.rgb(r, g, b));
                    }
                } catch (NumberFormatException ignore) {
                }
            }
        };
        for (EditText e : rgb) {
            e.addTextChangedListener(watcher);
        }

        AlertDialog.Builder b = new AlertDialog.Builder(context, f.getResourceProvider());
        b.setTitle(s(R.string.SofntColorDialogTitle));
        b.setView(root);
        b.setPositiveButton(s(R.string.Add), (dialog, which) -> {
            int c = picker.getColor();
            String text = name.getText().toString();
            if (!GiftText.isValidName(text)) {
                Toast.makeText(context, s(R.string.SofntErrName), Toast.LENGTH_LONG).show();
                askColor(f, c, text, taken, callback);
            } else if (taken != null && taken.taken(text)) {
                Toast.makeText(context, s(R.string.SofntNameTaken), Toast.LENGTH_LONG).show();
                askColor(f, c, text, taken, callback);
            } else {
                callback.done(new GiftDraft.ColorOption(text, Color.red(c), Color.green(c), Color.blue(c)));
            }
        });
        b.setNegativeButton(s(R.string.Cancel), null);
        f.showDialog(b.create());
    }
}
