package com.sofnt.messenger.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.sofnt.messenger.theme.SofntContrast;
import com.sofnt.messenger.theme.SofntFTheme;
import com.sofnt.messenger.theme.SofntThemeEdit;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;

import java.util.List;
import java.util.Locale;

/** FR-50: the small dialogs of the theme screens: a line of text, a question, a list, and the color dialog with the 4.5:1 warning. */
public final class SofntThemeDialogs {
    private SofntThemeDialogs() {}

    public interface TextCallback {
        void done(String text);
    }

    public interface IntCallback {
        void done(int value);
    }

    public interface ColorCallback {
        void done(int argb);
    }

    public static void askText(BaseFragment f, String title, String current, TextCallback cb) {
        final Context context = f.getParentActivity();
        if (context == null) {
            return;
        }
        final EditText edit = new EditText(context);
        edit.setSingleLine(true);
        edit.setInputType(InputType.TYPE_CLASS_TEXT);
        edit.setText(current == null ? "" : current);
        edit.setSelection(edit.getText().length());
        edit.setTextColor(Theme.getColor(Theme.key_dialogTextBlack));
        LinearLayout box = new LinearLayout(context);
        box.setPadding(AndroidUtilities.dp(20), AndroidUtilities.dp(8), AndroidUtilities.dp(20), 0);
        box.addView(edit, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        AlertDialog.Builder b = new AlertDialog.Builder(context, f.getResourceProvider());
        b.setTitle(title);
        b.setView(box);
        b.setPositiveButton(LocaleController.getString(R.string.OK), (d, w) -> cb.done(edit.getText().toString().trim()));
        b.setNegativeButton(LocaleController.getString(R.string.Cancel), null);
        f.showDialog(b.create());
    }

    public static void confirm(BaseFragment f, String title, String message, String yes, Runnable onYes) {
        final Context context = f.getParentActivity();
        if (context == null) {
            return;
        }
        AlertDialog.Builder b = new AlertDialog.Builder(context, f.getResourceProvider());
        b.setTitle(title);
        b.setMessage(message);
        b.setPositiveButton(yes, (d, w) -> onYes.run());
        b.setNegativeButton(LocaleController.getString(R.string.Cancel), null);
        f.showDialog(b.create());
    }

    public static void list(BaseFragment f, String title, CharSequence[] items, IntCallback cb) {
        final Context context = f.getParentActivity();
        if (context == null) {
            return;
        }
        AlertDialog.Builder b = new AlertDialog.Builder(context, f.getResourceProvider());
        b.setTitle(title);
        b.setItems(items, (d, which) -> cb.done(which));
        b.setNegativeButton(LocaleController.getString(R.string.Cancel), null);
        f.showDialog(b.create());
    }

    public static String hex(int argb) {
        return (argb >>> 24) == 0xFF ? String.format(Locale.US, "#%06X", argb & 0xFFFFFF) : String.format(Locale.US, "#%08X", argb);
    }

    /** #RRGGBB or #AARRGGBB (the # is optional). Null when it is not a color. */
    public static Integer parseHex(String text) {
        String t = text == null ? "" : text.trim();
        if (t.startsWith("#")) {
            t = t.substring(1);
        }
        if (t.length() != 6 && t.length() != 8) {
            return null;
        }
        try {
            long v = Long.parseLong(t, 16);
            return t.length() == 6 ? (int) (0xFF000000L | v) : (int) v;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** Two squares side by side: the value before and the value now. */
    private static final class Swatch extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        int color;

        Swatch(Context context) {
            super(context);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float r = AndroidUtilities.dp(10);
            paint.setColor(0xFF808080);
            canvas.drawRoundRect(0, 0, getWidth(), getHeight(), r, r, paint);
            paint.setColor(color);
            canvas.drawRoundRect(0, 0, getWidth(), getHeight(), r, r, paint);
        }
    }

    /** Asks what to do with a color key: picker, hex, rgb, the value before and the value now, live preview of the variant, contrast warning. */
    public static void editColor(BaseFragment f, String key, SofntFTheme.Variant variant, ColorCallback onSet, Runnable onReset) {
        final Context context = f.getParentActivity();
        if (context == null) {
            return;
        }
        final SofntFTheme.Variant work = SofntThemeEdit.copyVariant(variant);
        final Integer originalColor = originalOf(key);
        Integer now = SofntThemeEdit.effective(variant, key);
        final int start = now == null ? 0xFF808080 : now;
        final int[] current = {start};

        final int pad = AndroidUtilities.dp(20);
        LinearLayout root = new LinearLayout(context);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(pad, AndroidUtilities.dp(4), pad, 0);

        final SofntThemePreviewView preview = new SofntThemePreviewView(context);
        preview.setVariant(work);
        LinearLayout.LayoutParams pp = new LinearLayout.LayoutParams(AndroidUtilities.dp(150), LinearLayout.LayoutParams.WRAP_CONTENT);
        pp.gravity = Gravity.CENTER_HORIZONTAL;
        root.addView(preview, pp);

        LinearLayout pair = new LinearLayout(context);
        pair.setOrientation(LinearLayout.HORIZONTAL);
        final Swatch before = new Swatch(context);
        before.color = originalColor == null ? start : originalColor;
        final Swatch after = new Swatch(context);
        after.color = start;
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(0, AndroidUtilities.dp(36), 1f);
        sp.setMargins(0, AndroidUtilities.dp(8), AndroidUtilities.dp(6), 0);
        pair.addView(before, sp);
        LinearLayout.LayoutParams sp2 = new LinearLayout.LayoutParams(0, AndroidUtilities.dp(36), 1f);
        sp2.setMargins(AndroidUtilities.dp(6), AndroidUtilities.dp(8), 0, 0);
        pair.addView(after, sp2);
        root.addView(pair);

        LinearLayout labels = new LinearLayout(context);
        final TextView beforeText = small(context, LocaleController.getString(R.string.SofntThColorBefore) + " " + hex(before.color));
        final TextView afterText = small(context, LocaleController.getString(R.string.SofntThColorAfter) + " " + hex(start));
        labels.addView(beforeText, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        labels.addView(afterText, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        root.addView(labels);

        final SofntColorPickerView picker = new SofntColorPickerView(context);
        picker.setColor(start & 0xFFFFFF);
        root.addView(picker, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, AndroidUtilities.dp(190)));

        final EditText hex = new EditText(context);
        hex.setSingleLine(true);
        hex.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS);
        hex.setText(hex(start));
        hex.setTextColor(Theme.getColor(Theme.key_dialogTextBlack));
        root.addView(hex, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        final TextView rgb = small(context, rgbText(start));
        root.addView(rgb);
        final TextView warn = small(context, "");
        warn.setTextColor(0xFFE53935);
        root.addView(warn);
        final TextView fix = small(context, LocaleController.getString(R.string.SofntThContrastFix));
        fix.setTextColor(Theme.getColor(Theme.key_dialogTextBlue));
        fix.setTextSize(15);
        fix.setPadding(0, AndroidUtilities.dp(6), 0, AndroidUtilities.dp(6));
        fix.setVisibility(View.GONE);
        root.addView(fix);

        final boolean[] updating = {false};
        final Runnable[] refresh = new Runnable[1];
        refresh[0] = () -> {
            work.colors.put(key, current[0]);
            preview.setVariant(work);
            after.color = current[0];
            after.invalidate();
            afterText.setText(LocaleController.getString(R.string.SofntThColorAfter) + " " + hex(current[0]));
            rgb.setText(rgbText(current[0]));
            List<SofntContrast.Issue> issues = SofntThemeEdit.contrastIssues(work, key);
            if (issues.isEmpty()) {
                warn.setText("");
                fix.setVisibility(View.GONE);
            } else {
                SofntContrast.Issue i = issues.get(0);
                warn.setText(String.format(Locale.US, LocaleController.getString(R.string.SofntThContrastWarn), i.textKey, i.ratio, i.limit));
                fix.setVisibility(View.VISIBLE);
                fix.setOnClickListener(v -> {
                    SofntContrast.fix(work.colors, issues);
                    // the fix may change this key (the text) or the other key of the pair: the one that was edited is shown again
                    Integer shown = work.colors.get(key);
                    if (shown != null && i.textKey.equals(key)) {
                        current[0] = shown;
                        updating[0] = true;
                        hex.setText(hex(shown));
                        picker.setColor(shown & 0xFFFFFF);
                        updating[0] = false;
                    }
                    fixed = issues;
                    refresh[0].run();
                });
            }
        };
        picker.setListener(c -> {
            current[0] = (current[0] & 0xFF000000) | (c & 0xFFFFFF);
            updating[0] = true;
            hex.setText(hex(current[0]));
            updating[0] = false;
            refresh[0].run();
        });
        hex.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {
            }

            @Override
            public void onTextChanged(CharSequence s, int a, int b, int c) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                if (updating[0]) {
                    return;
                }
                Integer v = parseHex(s.toString());
                if (v != null) {
                    current[0] = v;
                    picker.setColor(v & 0xFFFFFF);
                    refresh[0].run();
                }
            }
        });
        fixed = null;
        refresh[0].run();

        AlertDialog.Builder b = new AlertDialog.Builder(context, f.getResourceProvider());
        b.setTitle(key);
        b.setView(root);
        b.setPositiveButton(LocaleController.getString(R.string.OK), (d, w) -> {
            onSet.done(current[0]);
            if (fixed != null) { // "fix it" was pressed: the other colors it changed are kept too
                for (String k : work.colors.keySet()) {
                    if (!k.equals(key) && !work.colors.get(k).equals(variant.colors.get(k)) && anyIssueKey(fixed, k)) {
                        variant.colors.put(k, work.colors.get(k));
                    }
                }
            }
        });
        if (onReset != null) {
            b.setNeutralButton(LocaleController.getString(R.string.SofntReset), (d, w) -> onReset.run());
        }
        b.setNegativeButton(LocaleController.getString(R.string.Cancel), null);
        f.showDialog(b.create());
    }

    private static List<SofntContrast.Issue> fixed;

    private static boolean anyIssueKey(List<SofntContrast.Issue> issues, String k) {
        for (SofntContrast.Issue i : issues) {
            if (i.textKey.equals(k)) {
                return true;
            }
        }
        return false;
    }

    /** The color of the key when the session started (before the edits of now). */
    private static Integer originalOf(String key) {
        SofntFTheme.Variant o = SofntThemeSession.original();
        return o == null ? null : SofntThemeEdit.effective(o, key);
    }

    private static String rgbText(int argb) {
        return String.format(Locale.US, "RGB %d, %d, %d  A %d", Color.red(argb), Color.green(argb), Color.blue(argb), argb >>> 24);
    }

    private static TextView small(Context context, String text) {
        TextView t = new TextView(context);
        t.setText(text);
        t.setTextSize(13);
        t.setTextColor(Theme.getColor(Theme.key_dialogTextGray2));
        t.setPadding(0, AndroidUtilities.dp(4), 0, 0);
        return t;
    }

    /** A simple color dialog (no variant preview) for a stop of a gradient or the accent of a variant. */
    public static void pickColor(BaseFragment f, String title, int startArgb, ColorCallback cb) {
        final Context context = f.getParentActivity();
        if (context == null) {
            return;
        }
        final int[] current = {startArgb};
        LinearLayout root = new LinearLayout(context);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(AndroidUtilities.dp(20), AndroidUtilities.dp(8), AndroidUtilities.dp(20), 0);
        final SofntColorPickerView picker = new SofntColorPickerView(context);
        picker.setColor(startArgb & 0xFFFFFF);
        root.addView(picker, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, AndroidUtilities.dp(190)));
        final EditText hex = new EditText(context);
        hex.setSingleLine(true);
        hex.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS);
        hex.setText(hex(startArgb));
        hex.setTextColor(Theme.getColor(Theme.key_dialogTextBlack));
        root.addView(hex, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        final TextView rgb = small(context, rgbText(startArgb));
        root.addView(rgb);
        final boolean[] updating = {false};
        picker.setListener(c -> {
            current[0] = (current[0] & 0xFF000000) | (c & 0xFFFFFF);
            updating[0] = true;
            hex.setText(hex(current[0]));
            updating[0] = false;
            rgb.setText(rgbText(current[0]));
        });
        hex.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {
            }

            @Override
            public void onTextChanged(CharSequence s, int a, int b, int c) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                Integer v = updating[0] ? null : parseHex(s.toString());
                if (v != null) {
                    current[0] = v;
                    picker.setColor(v & 0xFFFFFF);
                    rgb.setText(rgbText(v));
                }
            }
        });
        AlertDialog.Builder b = new AlertDialog.Builder(context, f.getResourceProvider());
        b.setTitle(title);
        b.setView(root);
        b.setPositiveButton(LocaleController.getString(R.string.OK), (d, w) -> cb.done(current[0]));
        b.setNegativeButton(LocaleController.getString(R.string.Cancel), null);
        f.showDialog(b.create());
    }
}
