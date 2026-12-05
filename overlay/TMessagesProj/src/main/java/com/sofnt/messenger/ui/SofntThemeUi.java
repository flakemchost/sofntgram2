package com.sofnt.messenger.ui;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.res.Configuration;
import android.graphics.Color;
import android.net.Uri;
import android.os.BatteryManager;
import android.os.PowerManager;
import android.text.InputType;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Toast;

import com.sofnt.messenger.theme.SofntFTheme;
import com.sofnt.messenger.theme.SofntThemeLogic;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.messenger.Utilities;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.ActionBar.ThemeColors;
import org.telegram.ui.ThemePreviewActivity;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;

/**
 * The "Design -> Themes" screen actions (FR-20): make a theme from one color, import a .ftheme or .attheme, save the current theme as .ftheme.
 * Everything ends in Telegram's own theme preview screen, so the user sees the theme before it is applied and can leave it with Back.
 * The Android-free work (format, palette, rules) is in com.sofnt.messenger.theme.
 */
public final class SofntThemeUi {
    private SofntThemeUi() {}

    public static final int REQUEST_IMPORT = 7311;
    public static final int REQUEST_EXPORT = 7312;
    private static final long MAX_FILE_BYTES = 24L * 1024 * 1024;

    public static final int REQUEST_LAYER_BASE = 7313;
    public static final int REQUEST_LAYER_TOP = 7314;
    public static final int REQUEST_LAYER_SAVE = 7315;
    private static final int MAX_OVERLAYS = 4;

    public static boolean handles(int requestCode) {
        return requestCode == REQUEST_IMPORT || requestCode == REQUEST_EXPORT
                || requestCode == REQUEST_LAYER_BASE || requestCode == REQUEST_LAYER_TOP || requestCode == REQUEST_LAYER_SAVE;
    }

    public static void onResult(BaseFragment f, int requestCode, Uri uri) {
        if (requestCode == REQUEST_IMPORT) {
            runImport(f, uri);
        } else if (requestCode == REQUEST_EXPORT) {
            runExport(f, uri);
        } else if (requestCode == REQUEST_LAYER_BASE) {
            readTheme(f, uri, theme -> {
                layerBase = theme;
                layerOverlays.clear();
                askLayerNext(f);
            });
        } else if (requestCode == REQUEST_LAYER_TOP) {
            readTheme(f, uri, theme -> {
                if (layerBase != null && layerOverlays.size() < MAX_OVERLAYS) {
                    layerOverlays.add(theme);
                }
                askLayerNext(f);
            });
        } else if (requestCode == REQUEST_LAYER_SAVE) {
            runSaveLayered(f, uri);
        }
    }

    // ------------------------------------------------------------------ import

    public static void startImport(BaseFragment f) {
        Activity a = f.getParentActivity();
        if (a == null) {
            return;
        }
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("*/*"); // .ftheme and .attheme have no mime type of their own
        f.startActivityForResult(intent, REQUEST_IMPORT);
    }

    interface ThemeDone {
        void done(SofntFTheme.Theme theme);
    }

    private static void runImport(BaseFragment f, Uri uri) {
        readTheme(f, uri, theme -> chooseVariantAndPreview(f, theme));
    }

    /** Reads a .ftheme or an .attheme off the UI thread; shows the error as a toast, calls done on the UI thread when it worked. */
    static void readTheme(BaseFragment f, Uri uri, ThemeDone done) {
        final Context context = f.getParentActivity();
        if (context == null) {
            return;
        }
        final AlertDialog progress = new AlertDialog(context, AlertDialog.ALERT_TYPE_SPINNER);
        progress.show();
        Utilities.globalQueue.postRunnable(() -> {
            SofntFTheme.Result result = null;
            int errorRes = 0;
            try (InputStream in = context.getContentResolver().openInputStream(uri)) {
                if (in == null) {
                    errorRes = R.string.SofntThemeErrFailed;
                } else {
                    byte[] data = readAll(in);
                    if (SofntFTheme.looksLikeZip(data)) {
                        result = SofntFTheme.read(data);
                    } else {
                        result = SofntFTheme.fromAttheme(data, "Theme");
                    }
                }
            } catch (SofntFTheme.FThemeException e) {
                errorRes = "not_ftheme".equals(e.code) ? R.string.SofntThemeErrNotTheme
                        : "too_new".equals(e.code) ? R.string.SofntThemeErrTooNew
                        : "too_big".equals(e.code) ? R.string.SofntThemeErrTooBig
                        : "empty".equals(e.code) ? R.string.SofntThemeErrEmpty
                        : R.string.SofntThemeErrBroken;
            } catch (Exception e) {
                errorRes = R.string.SofntThemeErrFailed;
            }
            final SofntFTheme.Result finished = result;
            final int error = errorRes;
            AndroidUtilities.runOnUIThread(() -> {
                progress.dismiss();
                if (finished == null) {
                    Context c = f.getParentActivity();
                    if (c != null) {
                        Toast.makeText(c, LocaleController.getString(error), Toast.LENGTH_LONG).show();
                    }
                } else {
                    done.done(finished.theme);
                }
            });
        });
    }

    static byte[] readAll(InputStream in) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[32 * 1024];
        long total = 0;
        int n;
        while ((n = in.read(buf)) > 0) {
            total += n;
            if (total > MAX_FILE_BYTES) {
                throw new SofntFTheme.FThemeException("too_big");
            }
            out.write(buf, 0, n);
        }
        return out.toByteArray();
    }

    /** One variant: straight to the preview. Several: the one that fits the device now is offered first. */
    private static void chooseVariantAndPreview(BaseFragment f, SofntFTheme.Theme theme) {
        Activity activity = f.getParentActivity();
        if (activity == null) {
            return;
        }
        if (theme.variants.size() == 1) {
            preview(f, theme, theme.variants.get(0));
            return;
        }
        final SofntFTheme.Variant fits = SofntThemeLogic.pick(theme, currentContext(activity));
        final int count = theme.variants.size();
        CharSequence[] items = new CharSequence[count];
        int first = 0;
        // the variant that fits now goes first
        java.util.List<SofntFTheme.Variant> ordered = new java.util.ArrayList<>();
        ordered.add(fits);
        for (SofntFTheme.Variant v : theme.variants) {
            if (v != fits) {
                ordered.add(v);
            }
        }
        for (int i = 0; i < count; i++) {
            SofntFTheme.Variant v = ordered.get(i);
            items[i] = i == first
                    ? String.format(LocaleController.getString(R.string.SofntThemeVariantNow), v.name)
                    : v.name;
        }
        AlertDialog.Builder builder = new AlertDialog.Builder(activity, f.getResourceProvider());
        builder.setTitle(String.format(LocaleController.getString(R.string.SofntThemeVariantTitle), theme.name));
        builder.setItems(items, (d, which) -> preview(f, theme, ordered.get(which)));
        builder.setNegativeButton(LocaleController.getString(R.string.Cancel), null);
        f.showDialog(builder.create());
    }

    /** Writes the variant as an .attheme into the app's own folder and opens Telegram's preview of it. */
    private static void preview(BaseFragment f, SofntFTheme.Theme theme, SofntFTheme.Variant variant) {
        final Context context = f.getParentActivity();
        if (context == null) {
            return;
        }
        Utilities.globalQueue.postRunnable(() -> {
            File file = null;
            try {
                File dir = new File(ApplicationLoader.applicationContext.getFilesDir(), "sofnt_themes");
                if (!dir.isDirectory()) {
                    dir.mkdirs();
                }
                // one stable name for every variant: the app switches variants of the same theme later (SofntThemeRuntime)
                String name = theme.name;
                file = new File(dir, "theme_" + System.currentTimeMillis() + ".attheme");
                try (OutputStream out = new FileOutputStream(file)) {
                    out.write(SofntFTheme.toAttheme(variant));
                }
                final File written = file;
                final String shownName = SofntFTheme.cleanText(name, SofntFTheme.MAX_NAME, "Theme");
                SofntThemeRuntime.remember(theme, variant, shownName);
                AndroidUtilities.runOnUIThread(() -> {
                    Theme.ThemeInfo info = Theme.applyThemeFile(written, shownName, null, true);
                    if (info != null) {
                        f.presentFragment(new ThemePreviewActivity(info));
                    } else {
                        Toast.makeText(context, LocaleController.getString(R.string.SofntThemeErrBroken), Toast.LENGTH_LONG).show();
                    }
                });
            } catch (Exception e) {
                AndroidUtilities.runOnUIThread(() -> Toast.makeText(context, LocaleController.getString(R.string.SofntThemeErrFailed), Toast.LENGTH_LONG).show());
            }
        });
    }

    // ------------------------------------------------------------------ make from one color

    /** Step 1: what kind of theme. Step 2: the color. Then the preview. */
    public static void startCreate(BaseFragment f) {
        final Context context = f.getParentActivity();
        if (context == null) {
            return;
        }
        CharSequence[] items = {
                LocaleController.getString(R.string.SofntThemeModeAll),
                LocaleController.getString(R.string.SofntThemeModeLight),
                LocaleController.getString(R.string.SofntThemeModeDark),
                LocaleController.getString(R.string.SofntThemeModeAmoled)
        };
        AlertDialog.Builder builder = new AlertDialog.Builder(context, f.getResourceProvider());
        builder.setTitle(LocaleController.getString(R.string.SofntThemeModeTitle));
        builder.setItems(items, (d, which) -> chooseColor(f, which));
        builder.setNegativeButton(LocaleController.getString(R.string.Cancel), null);
        f.showDialog(builder.create());
    }

    private static void chooseColor(BaseFragment f, int modeIndex) {
        final Context context = f.getParentActivity();
        if (context == null) {
            return;
        }
        final int pad = AndroidUtilities.dp(20);
        LinearLayout root = new LinearLayout(context);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(pad, AndroidUtilities.dp(8), pad, 0);
        final SofntColorPickerView picker = new SofntColorPickerView(context);
        picker.setColor(0x3390EC);
        root.addView(picker, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        final EditText hex = new EditText(context);
        hex.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS);
        hex.setSingleLine(true);
        hex.setHint(LocaleController.getString(R.string.SofntPingColorHint));
        hex.setText(String.format(Locale.US, "#%06X", picker.getColor()));
        root.addView(hex, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        picker.setListener(c -> hex.setText(String.format(Locale.US, "#%06X", c)));

        AlertDialog.Builder builder = new AlertDialog.Builder(context, f.getResourceProvider());
        builder.setTitle(LocaleController.getString(R.string.SofntThemeColorTitle));
        builder.setView(root);
        builder.setPositiveButton(LocaleController.getString(R.string.SofntThemeCreateButton), (dialog, which) -> {
            String text = hex.getText().toString().trim();
            int rgb;
            try {
                rgb = Color.parseColor(text.startsWith("#") ? text : "#" + text) & 0xFFFFFF;
            } catch (IllegalArgumentException e) {
                Toast.makeText(context, LocaleController.getString(R.string.SofntPingColorBad), Toast.LENGTH_LONG).show();
                return;
            }
            String[] modes = {null, SofntFTheme.LIGHT, SofntFTheme.DARK, SofntFTheme.AMOLED};
            String mode = modes[modeIndex];
            SofntFTheme.Theme theme = SofntThemeLogic.fromAccent(LocaleController.getString(R.string.SofntThemeDefaultName), rgb, mode, mode == null);
            for (SofntFTheme.Variant v : theme.variants) {
                v.name = modeName(v.mode);
            }
            chooseVariantAndPreview(f, theme);
        });
        builder.setNegativeButton(LocaleController.getString(R.string.Cancel), null);
        f.showDialog(builder.create());
    }

    private static String modeName(String mode) {
        return LocaleController.getString(SofntFTheme.DARK.equals(mode) ? R.string.SofntThemeModeDark
                : SofntFTheme.AMOLED.equals(mode) ? R.string.SofntThemeModeAmoled
                : R.string.SofntThemeModeLight);
    }

    // ------------------------------------------------------------------ export of the current theme

    public static void startExport(BaseFragment f) {
        Activity a = f.getParentActivity();
        if (a == null) {
            return;
        }
        Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("application/octet-stream");
        intent.putExtra(Intent.EXTRA_TITLE, "SoFntGram_" + new SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(new Date()) + ".ftheme");
        f.startActivityForResult(intent, REQUEST_EXPORT);
    }

    /** The file of the current theme if it is a theme from a file (an .attheme); the built-in themes have none. */
    private static File currentThemeFile() {
        Theme.ThemeInfo info = Theme.getCurrentTheme();
        if (info == null || info.pathToFile == null) {
            return null;
        }
        File file = new File(info.pathToFile);
        return file.isFile() ? file : null;
    }

    /** The colors of the theme that is on screen now, as .attheme text. Works for the built-in themes (Day, Night...) that have no file. */
    private static byte[] liveColors() {
        StringBuilder sb = new StringBuilder();
        int[] defaults = Theme.getDefaultColors();
        for (int i = 0; i < defaults.length; i++) {
            String key = ThemeColors.getStringName(i);
            if (key == null || key.isEmpty() || key.startsWith("sofnt")) {
                continue;
            }
            sb.append(key).append('=').append(Theme.getColor(i)).append('\n');
        }
        return sb.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8);
    }

    /**
     * FR-50: the theme that is on screen now as a theme of ours, for the editor to start from (UI thread). A theme from a file is read from its
     * file, a built-in one from the colors as they are drawn. Null when that fails.
     */
    static SofntFTheme.Theme currentAsTheme() {
        try {
            File source = currentThemeFile();
            Theme.ThemeInfo info = Theme.getCurrentTheme();
            String name = info != null && info.getName() != null ? info.getName() : "Theme";
            byte[] data;
            if (source != null) {
                try (InputStream in = new FileInputStream(source)) {
                    data = readAll(in);
                }
            } else {
                data = liveColors();
            }
            return SofntFTheme.fromAttheme(data, name).theme;
        } catch (Exception e) {
            return null;
        }
    }

    private static void runExport(BaseFragment f, Uri uri) {
        final Context context = f.getParentActivity();
        if (context == null) {
            return;
        }
        final File source = currentThemeFile();
        final String name = Theme.getCurrentTheme() != null && Theme.getCurrentTheme().getName() != null ? Theme.getCurrentTheme().getName() : "Theme";
        final AlertDialog progress = new AlertDialog(context, AlertDialog.ALERT_TYPE_SPINNER);
        progress.show();
        // a built-in theme has no file: its colors are read from the interface as it is drawn now (Theme.getColor), on the UI thread
        final byte[] live = source == null ? liveColors() : null;
        Utilities.globalQueue.postRunnable(() -> {
            boolean ok = false;
            try {
                byte[] data;
                if (source != null) {
                    try (InputStream in = new FileInputStream(source)) {
                        data = readAll(in);
                    }
                } else {
                    data = live;
                }
                SofntFTheme.Theme theme = SofntFTheme.fromAttheme(data, name).theme;
                try (OutputStream out = context.getContentResolver().openOutputStream(uri, "wt")) {
                    if (out != null) {
                        SofntFTheme.write(theme, out, System.currentTimeMillis(), org.telegram.messenger.BuildVars.BUILD_VERSION_STRING);
                        out.flush();
                        ok = true;
                    }
                }
            } catch (Exception e) {
                ok = false;
            }
            final boolean saved = ok;
            AndroidUtilities.runOnUIThread(() -> {
                progress.dismiss();
                Context c = f.getParentActivity();
                if (c != null) {
                    Toast.makeText(c, LocaleController.getString(saved ? R.string.SofntThemeSaved : R.string.SofntThemeSaveFailed), Toast.LENGTH_LONG).show();
                }
            });
        });
    }

    // ------------------------------------------------------------------ layers: a base theme with other themes on top

    private static SofntFTheme.Theme layerBase;
    private static final java.util.List<SofntFTheme.Theme> layerOverlays = new java.util.ArrayList<>();
    private static SofntFTheme.Theme layerPending;

    /** Step 1 of 3: what layers are, then the file of the base theme. */
    public static void startLayers(BaseFragment f) {
        final Context context = f.getParentActivity();
        if (context == null) {
            return;
        }
        layerBase = null;
        layerOverlays.clear();
        AlertDialog.Builder builder = new AlertDialog.Builder(context, f.getResourceProvider());
        builder.setTitle(LocaleController.getString(R.string.SofntThemeLayersTitle));
        builder.setMessage(LocaleController.getString(R.string.SofntThemeLayersIntro));
        builder.setPositiveButton(LocaleController.getString(R.string.SofntThemeLayersPickBase), (d, w) -> pickFile(f, REQUEST_LAYER_BASE));
        builder.setNegativeButton(LocaleController.getString(R.string.Cancel), null);
        f.showDialog(builder.create());
    }

    private static void pickFile(BaseFragment f, int request) {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("*/*");
        f.startActivityForResult(intent, request);
    }

    /** After the base and after each layer: add another layer, look at the result, or save it. */
    private static void askLayerNext(BaseFragment f) {
        final Context context = f.getParentActivity();
        if (context == null || layerBase == null) {
            return;
        }
        final boolean canAdd = layerOverlays.size() < MAX_OVERLAYS;
        final boolean hasLayers = !layerOverlays.isEmpty();
        java.util.List<CharSequence> items = new java.util.ArrayList<>();
        java.util.List<Integer> ids = new java.util.ArrayList<>();
        if (canAdd) {
            items.add(LocaleController.getString(R.string.SofntThemeLayersAdd));
            ids.add(0);
        }
        if (hasLayers) {
            items.add(LocaleController.getString(R.string.SofntThemeLayersPreview));
            ids.add(1);
            items.add(LocaleController.getString(R.string.SofntThemeLayersSave));
            ids.add(2);
        }
        AlertDialog.Builder builder = new AlertDialog.Builder(context, f.getResourceProvider());
        builder.setTitle(String.format(LocaleController.getString(R.string.SofntThemeLayersState), layerBase.name, layerOverlays.size()));
        builder.setItems(items.toArray(new CharSequence[0]), (d, which) -> {
            int id = ids.get(which);
            if (id == 0) {
                pickFile(f, REQUEST_LAYER_TOP);
                return;
            }
            SofntFTheme.Theme merged = SofntThemeLogic.layer(layerBase, layerOverlays.toArray(new SofntFTheme.Theme[0]));
            if (id == 1) {
                chooseVariantAndPreview(f, merged);
            } else {
                layerPending = merged;
                Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
                intent.addCategory(Intent.CATEGORY_OPENABLE);
                intent.setType("application/octet-stream");
                intent.putExtra(Intent.EXTRA_TITLE, "SoFntGram_layers_" + new SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(new Date()) + ".ftheme");
                f.startActivityForResult(intent, REQUEST_LAYER_SAVE);
            }
        });
        builder.setNegativeButton(LocaleController.getString(R.string.Cancel), null);
        f.showDialog(builder.create());
    }

    private static void runSaveLayered(BaseFragment f, Uri uri) {
        final Context context = f.getParentActivity();
        final SofntFTheme.Theme theme = layerPending;
        if (context == null || theme == null) {
            return;
        }
        Utilities.globalQueue.postRunnable(() -> {
            boolean ok = false;
            try (OutputStream out = context.getContentResolver().openOutputStream(uri, "wt")) {
                if (out != null) {
                    SofntFTheme.write(theme, out, System.currentTimeMillis(), org.telegram.messenger.BuildVars.BUILD_VERSION_STRING);
                    out.flush();
                    ok = true;
                }
            } catch (Exception e) {
                ok = false;
            }
            final boolean saved = ok;
            AndroidUtilities.runOnUIThread(() -> {
                Context c = f.getParentActivity();
                if (c != null) {
                    Toast.makeText(c, LocaleController.getString(saved ? R.string.SofntThemeSaved : R.string.SofntThemeSaveFailed), Toast.LENGTH_LONG).show();
                }
            });
        });
    }

    // ------------------------------------------------------------------ device state for the rules

    static SofntThemeLogic.Context currentContext(Context context) {
        SofntThemeLogic.Context c = new SofntThemeLogic.Context();
        c.systemDark = (context.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        try {
            PowerManager pm = (PowerManager) context.getSystemService(Context.POWER_SERVICE);
            c.batterySaver = pm != null && pm.isPowerSaveMode();
            BatteryManager bm = (BatteryManager) context.getSystemService(Context.BATTERY_SERVICE);
            if (bm != null) {
                int p = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY);
                if (p > 0 && p <= 100) {
                    c.batteryPercent = p;
                }
            }
        } catch (Exception ignore) {
        }
        c.hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        return c;
    }
}
