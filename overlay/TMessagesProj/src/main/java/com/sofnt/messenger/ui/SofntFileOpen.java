package com.sofnt.messenger.ui;

import android.app.Activity;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.provider.OpenableColumns;
import android.widget.Toast;

import com.sofnt.messenger.anim.SofntAnimPack;
import com.sofnt.messenger.anim.SofntAnimStore;
import com.sofnt.messenger.backup.SofntBackup;
import com.sofnt.messenger.backup.SofntBackupHost;
import com.sofnt.messenger.theme.SofntFTheme;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.messenger.Utilities;
import org.telegram.ui.ActionBar.AlertDialog;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.List;

/**
 * A SoFntGram file that is opened from a chat, from a file manager or with "open with": .ftheme, .fntanim, .sofntbackup.
 * Nothing is changed before the person agrees: a window asks "Apply "name"? It will change your settings."
 * Hooks (sofnt/hooks_anim.py): AndroidUtilities.openForView(File ...) and the ACTION_VIEW branch of LaunchActivity.
 */
public final class SofntFileOpen {
    private SofntFileOpen() {}

    public interface Source {
        InputStream open() throws IOException;
    }

    public static final String FTHEME = "ftheme";
    public static final String FNTANIM = "fntanim";
    public static final String BACKUP = "sofntbackup";

    /** ftheme / fntanim / sofntbackup by the end of the file name, or null for any other file */
    public static String kind(String name) {
        if (name == null) {
            return null;
        }
        String n = name.toLowerCase(java.util.Locale.ROOT);
        if (n.endsWith(".ftheme")) {
            return FTHEME;
        } else if (n.endsWith(".fntanim")) {
            return FNTANIM;
        } else if (n.endsWith(".sofntbackup")) {
            return BACKUP;
        }
        return null;
    }

    public static Source fromUri(Context context, Uri uri) {
        return () -> {
            InputStream in = context.getContentResolver().openInputStream(uri);
            if (in == null) {
                throw new IOException("cannot open");
            }
            return in;
        };
    }

    public static Source fromFile(File file) {
        return () -> new FileInputStream(file);
    }

    private static String displayName(Context context, Uri uri) {
        String name = null;
        if ("content".equals(uri.getScheme())) {
            try (Cursor c = context.getContentResolver().query(uri, new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
                if (c != null && c.moveToFirst()) {
                    name = c.getString(0);
                }
            } catch (Throwable e) {
                FileLog.e(e);
            }
        }
        if (name == null) {
            name = uri.getLastPathSegment();
        }
        return name;
    }

    /** A file of a chat. True = it is one of ours and the question is shown (the caller must not open it any other way). */
    public static boolean offer(Activity activity, File file, String name) {
        String kind = kind(name != null ? name : file.getName());
        if (activity == null || kind == null) {
            return false;
        }
        confirm(activity, name != null ? name : file.getName(), kind, fromFile(file));
        return true;
    }

    /** A file that came with an intent (a file manager, "open with"). */
    public static boolean offer(Activity activity, Uri uri) {
        if (activity == null || uri == null) {
            return false;
        }
        String name = displayName(activity, uri);
        String kind = kind(name);
        if (kind == null) {
            kind = kind(uri.getPath());
        }
        if (kind == null) {
            return false;
        }
        confirm(activity, name == null ? "" : name, kind, fromUri(activity, uri));
        return true;
    }

    private static void confirm(Activity activity, String name, String kind, Source source) {
        AlertDialog.Builder b = new AlertDialog.Builder(activity);
        b.setTitle(LocaleController.getString(R.string.AppName));
        b.setMessage(LocaleController.formatString("SofntOpenAsk", R.string.SofntOpenAsk, name));
        b.setPositiveButton(LocaleController.getString(R.string.SofntOpenApply), (d, w) -> {
            if (FNTANIM.equals(kind)) {
                importAnimPack(activity, source, true, null);
            } else if (BACKUP.equals(kind)) {
                restoreBackup(activity, source);
            } else {
                applyTheme(activity, source);
            }
        });
        b.setNegativeButton(LocaleController.getString(R.string.Cancel), null);
        b.create().show();
    }

    private static void toast(Context c, int res) {
        Toast.makeText(c, LocaleController.getString(res), Toast.LENGTH_LONG).show();
    }

    private static byte[] readAll(InputStream in) throws IOException {
        ByteArrayOutputStream bo = new ByteArrayOutputStream();
        byte[] buf = new byte[16 * 1024];
        int n;
        while ((n = in.read(buf)) > 0) {
            bo.write(buf, 0, n);
            if (bo.size() > 64 * 1024 * 1024) {
                throw new IOException("too big");
            }
        }
        return bo.toByteArray();
    }

    // ---------------------------------------------------------------- .fntanim

    /** Reads a .fntanim, adds its animations; with activate the first of them is switched on. after runs on the UI thread when it worked. */
    public static void importAnimPack(Activity activity, Source source, boolean activate, Runnable after) {
        final AlertDialog progress = new AlertDialog(activity, AlertDialog.ALERT_TYPE_SPINNER);
        progress.showDelayed(300);
        Utilities.globalQueue.postRunnable(() -> {
            List<String> ids = null;
            int skipped = 0;
            int errorRes = 0;
            try (InputStream in = source.open()) {
                SofntAnimPack pack = SofntAnimPack.read(new BufferedInputStream(in, 64 * 1024));
                skipped = pack.skipped;
                ids = SofntAnimStore.install(pack);
            } catch (SofntAnimPack.PackException e) {
                switch (e.code) {
                    case "newer":
                        errorRes = R.string.SofntAnimErrTooNew;
                        break;
                    case "too_big":
                        errorRes = R.string.SofntAnimErrTooBig;
                        break;
                    case "not_zip":
                    case "no_manifest":
                    case "wrong_format":
                    case "bad_entry":
                        errorRes = R.string.SofntAnimErrNotPack;
                        break;
                    default:
                        errorRes = R.string.SofntAnimErrBroken;
                        break;
                }
            } catch (Throwable e) {
                FileLog.e(e);
                errorRes = R.string.SofntAnimErrFailed;
            }
            final List<String> done = ids;
            final int error = errorRes, skip = skipped;
            AndroidUtilities.runOnUIThread(() -> {
                progress.dismiss();
                if (done == null || done.isEmpty()) {
                    toast(activity, error != 0 ? error : R.string.SofntAnimErrBroken);
                    return;
                }
                if (activate) {
                    SofntAnimStore.setActive(done.get(0));
                }
                String text = LocaleController.formatString("SofntAnimImported", R.string.SofntAnimImported, done.size());
                if (skip > 0) {
                    text += " " + LocaleController.formatString("SofntAnimSkipped", R.string.SofntAnimSkipped, skip);
                }
                Toast.makeText(activity, text, Toast.LENGTH_LONG).show();
                if (after != null) {
                    after.run();
                }
            });
        });
    }

    // ---------------------------------------------------------------- .sofntbackup

    private static void restoreBackup(Activity activity, Source source) {
        final AlertDialog progress = new AlertDialog(activity, AlertDialog.ALERT_TYPE_SPINNER);
        progress.showDelayed(300);
        Utilities.globalQueue.postRunnable(() -> {
            SofntBackup.Result result = null;
            int errorRes = 0;
            try (InputStream raw = source.open()) {
                result = SofntBackupHost.restore(new BufferedInputStream(raw, 64 * 1024));
            } catch (SofntBackup.BackupException e) {
                errorRes = "not_backup".equals(e.code) ? R.string.SofntBackupErrNotBackup
                        : "too_new".equals(e.code) ? R.string.SofntBackupErrTooNew
                        : "too_big".equals(e.code) ? R.string.SofntBackupErrTooBig
                        : R.string.SofntBackupErrBroken;
            } catch (Throwable e) {
                FileLog.e(e);
                errorRes = R.string.SofntBackupErrFailed;
            }
            final SofntBackup.Result done = result;
            final int error = errorRes;
            AndroidUtilities.runOnUIThread(() -> {
                progress.dismiss();
                if (done != null) {
                    SofntBackupHost.afterRestore(done);
                    SofntAnimStore.refresh(); // the animation setting may have come with the backup
                }
                AlertDialog.Builder b = new AlertDialog.Builder(activity);
                b.setTitle(LocaleController.getString(R.string.SofntBackupImport));
                if (done == null) {
                    b.setMessage(LocaleController.getString(error));
                } else {
                    StringBuilder sb = new StringBuilder(String.format(LocaleController.getString(R.string.SofntBackupDone), done.configApplied, done.profiles, done.files));
                    int skipped = done.configSkipped + done.filesSkipped + done.blocksSkipped;
                    if (skipped > 0) {
                        sb.append("\n").append(String.format(LocaleController.getString(R.string.SofntBackupSkipped), skipped));
                    }
                    if (done.files > 0) {
                        sb.append("\n\n").append(LocaleController.getString(R.string.SofntBackupRestart));
                    }
                    b.setMessage(sb.toString());
                }
                b.setPositiveButton(LocaleController.getString(R.string.OK), null);
                b.create().show();
            });
        });
    }

    // ---------------------------------------------------------------- .ftheme

    private static void applyTheme(Activity activity, Source source) {
        final AlertDialog progress = new AlertDialog(activity, AlertDialog.ALERT_TYPE_SPINNER);
        progress.showDelayed(300);
        Utilities.globalQueue.postRunnable(() -> {
            SofntFTheme.Result result = null;
            int errorRes = 0;
            try (InputStream in = source.open()) {
                byte[] data = readAll(in);
                result = SofntFTheme.looksLikeZip(data) ? SofntFTheme.read(data) : SofntFTheme.fromAttheme(data, "Theme");
            } catch (SofntFTheme.FThemeException e) {
                errorRes = "not_ftheme".equals(e.code) ? R.string.SofntThemeErrNotTheme
                        : "too_new".equals(e.code) ? R.string.SofntThemeErrTooNew
                        : "too_big".equals(e.code) ? R.string.SofntThemeErrTooBig
                        : "empty".equals(e.code) ? R.string.SofntThemeErrEmpty
                        : R.string.SofntThemeErrBroken;
            } catch (Throwable e) {
                FileLog.e(e);
                errorRes = R.string.SofntThemeErrFailed;
            }
            final SofntFTheme.Result finished = result;
            final int error = errorRes;
            AndroidUtilities.runOnUIThread(() -> {
                progress.dismiss();
                if (finished == null) {
                    toast(activity, error);
                    return;
                }
                SofntThemeSession.replace(finished.theme);
                SofntThemeRuntime.applyNow(SofntThemeSession.theme(), SofntThemeSession.variant(), ok -> {
                    if (ok) {
                        SofntThemeSession.committed();
                    }
                    toast(activity, ok ? R.string.SofntThApplied : R.string.SofntThApplyFailed);
                });
            });
        });
    }
}
