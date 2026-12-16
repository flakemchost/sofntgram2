package com.sofnt.messenger.ui;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.widget.Toast;

import com.sofnt.messenger.theme.SofntFTheme;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.BuildVars;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.messenger.Utilities;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;

import java.io.ByteArrayOutputStream;
import java.io.OutputStream;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** FR-50: opening and saving theme files for the theme screens (the reading itself is SofntThemeUi.readTheme, the existing reader). */
public final class SofntThemeFiles {
    private SofntThemeFiles() {}

    public static final int REQ_IMPORT = 7401;
    public static final int REQ_EXPORT = 7402;
    public static final int REQ_LAYER_BASE = 7403;
    public static final int REQ_LAYER_ADD = 7404;
    public static final int REQ_PICTURE = 7405;
    public static final int REQ_WALLPAPER = 7406;
    public static final int REQ_RESOURCE_IMAGE = 7407;
    public static final int REQ_RESOURCE_REPLACE = 7408;

    public static void pickThemeFile(BaseFragment f, int request) {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("*/*"); // .ftheme and .attheme have no mime type of their own
        f.startActivityForResult(intent, request);
    }

    public static void askSave(BaseFragment f, int request, String baseName) {
        Activity a = f.getParentActivity();
        if (a == null) {
            return;
        }
        Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("application/octet-stream");
        intent.putExtra(Intent.EXTRA_TITLE, baseName + "_" + new SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(new Date()) + ".ftheme");
        f.startActivityForResult(intent, request);
    }

    /** Writes a whole theme (all variants, rules, gradients, wallpapers, reactive block, pictures) as .ftheme, off the UI thread. */
    public static void save(BaseFragment f, SofntFTheme.Theme theme, Uri uri) {
        final Context context = f.getParentActivity();
        if (context == null) {
            return;
        }
        final AlertDialog progress = new AlertDialog(context, AlertDialog.ALERT_TYPE_SPINNER);
        progress.show();
        final SofntFTheme.Theme copy = com.sofnt.messenger.theme.SofntThemeEdit.copyTheme(theme);
        Utilities.globalQueue.postRunnable(() -> {
            boolean ok = false;
            try {
                if (copy.typingAnim == null) {
                    copy.typingAnim = com.sofnt.messenger.anim.SofntAnimStore.exportActive(); // the animation that is on goes with the theme
                }
                ByteArrayOutputStream buf = new ByteArrayOutputStream();
                SofntFTheme.write(copy, buf, System.currentTimeMillis(), BuildVars.BUILD_VERSION_STRING);
                try (OutputStream out = context.getContentResolver().openOutputStream(uri, "wt")) {
                    if (out != null) {
                        out.write(buf.toByteArray());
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

    public static String modeName(String mode) {
        if (SofntFTheme.DARK.equals(mode)) {
            return LocaleController.getString(R.string.SofntThemeModeDark);
        }
        if (SofntFTheme.AMOLED.equals(mode)) {
            return LocaleController.getString(R.string.SofntThemeModeAmoled);
        }
        return LocaleController.getString(R.string.SofntThemeModeLight);
    }
}
