package com.sofnt.messenger.fonts;

import android.content.Context;
import android.database.Cursor;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.net.Uri;
import android.provider.OpenableColumns;
import android.widget.TextView;

import com.sofnt.messenger.SofntConfig;
import com.sofnt.messenger.SofntKeys;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.Utilities;
import org.telegram.ui.ActionBar.Theme;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * FR-21: the user's own fonts. Four slots (regular, bold, italic, monospace); a slot holds our copy of the picked .ttf/.otf file.
 * Telegram asks for its fonts in AndroidUtilities.getTypeface() / bold(); sofnt/prepare.py makes those two ask us first
 * (forAsset / slot), and the paints of message text, chat list and input field use applyBody().
 */
public final class SofntFonts {
    private SofntFonts() {}

    /** Pass to importFont() to put one file into all four slots. */
    public static final String ALL = "all";

    public static final int OK = 0;
    public static final int ERR_READ = 1;
    public static final int ERR_TOO_BIG = 2;
    public static final int ERR_NOT_A_FONT = 3;

    public interface Callback {
        void done(int result); // main thread
    }

    private static final ConcurrentHashMap<String, Typeface> faces = new ConcurrentHashMap<>();
    private static final Object lock = new Object();
    private static final byte[] TOO_BIG = new byte[0]; // answer of read() for a file over the limit
    private static volatile boolean loaded;
    private static Map<String, String> names = new LinkedHashMap<>();

    private static File dir() {
        File d = new File(ApplicationLoader.applicationContext.getFilesDir(), "sofnt_fonts");
        if (!d.isDirectory()) {
            d.mkdirs();
        }
        return d;
    }

    private static void ensureLoaded() {
        synchronized (lock) {
            if (loaded) {
                return;
            }
            try {
                SofntConfig.loadConfig();
                Map<String, String> saved = SofntFontSlots.decode(SofntConfig.getString(SofntKeys.CUSTOM_FONT));
                Map<String, String> ok = new LinkedHashMap<>();
                for (Map.Entry<String, String> e : saved.entrySet()) {
                    File f = new File(dir(), SofntFontSlots.fileName(e.getKey()));
                    Typeface tf = load(f);
                    if (tf != null) {
                        faces.put(e.getKey(), tf);
                        ok.put(e.getKey(), e.getValue());
                    }
                }
                names = ok;
            } catch (Throwable ignore) {
                names = new LinkedHashMap<>();
            }
            loaded = true;
        }
    }

    private static Typeface load(File f) {
        if (f == null || !f.isFile()) {
            return null;
        }
        try {
            Typeface tf = Typeface.createFromFile(f);
            return tf == null || tf == Typeface.DEFAULT ? null : tf;
        } catch (Throwable e) {
            return null;
        }
    }

    // ---------------------------------------------------------------- what the hooks ask for

    /** Our typeface for a slot, null when the user did not pick one. */
    public static Typeface slot(String slot) {
        if (!loaded) {
            ensureLoaded();
        }
        return faces.get(slot);
    }

    /** Our typeface instead of the Telegram font loaded from this asset path, null when nothing replaces it. */
    public static Typeface forAsset(String assetPath) {
        String slot = SofntFontSlots.slotForAsset(assetPath);
        return slot == null ? null : slot(slot);
    }

    /** At creation of a paint: only sets the typeface when the user picked a main font, so the stock look is untouched. */
    public static void applyBody(Paint paint) {
        Typeface tf = slot(SofntFontSlots.REGULAR);
        if (tf != null && paint != null) {
            paint.setTypeface(tf);
        }
    }

    public static void applyBody(TextView view) {
        Typeface tf = slot(SofntFontSlots.REGULAR);
        if (tf != null && view != null) {
            view.setTypeface(tf);
        }
    }

    public static Typeface mono(Typeface fallback) {
        Typeface tf = slot(SofntFontSlots.MONO);
        return tf != null ? tf : fallback;
    }

    /** File name that the user picked for a slot, null when the slot has the standard font. */
    public static String nameOf(String slot) {
        if (!loaded) {
            ensureLoaded();
        }
        synchronized (lock) {
            return names.get(slot);
        }
    }

    public static boolean hasAny() {
        if (!loaded) {
            ensureLoaded();
        }
        synchronized (lock) {
            return !names.isEmpty();
        }
    }

    // ---------------------------------------------------------------- changing

    /** Reads the file on a background thread, checks it, keeps our copy and switches the slot (or all slots) to it. */
    public static void importFont(Context context, Uri uri, String slot, Callback callback) {
        final boolean all = ALL.equals(slot);
        if (!all && !SofntFontSlots.isSlot(slot)) {
            callback.done(ERR_READ);
            return;
        }
        Utilities.globalQueue.postRunnable(() -> {
            int result = ERR_READ;
            try {
                ensureLoaded();
                byte[] data = read(context, uri);
                if (data == null) {
                    result = ERR_READ;
                } else if (data == TOO_BIG) {
                    result = ERR_TOO_BIG;
                } else if (!SofntFontSlots.isFontHeader(data, data.length)) {
                    result = ERR_NOT_A_FONT;
                } else {
                    String name = SofntFontSlots.cleanName(displayName(context, uri));
                    String[] targets = all ? SofntFontSlots.ALL : new String[]{slot};
                    Map<String, Typeface> fresh = new LinkedHashMap<>();
                    for (String target : targets) {
                        File f = new File(dir(), SofntFontSlots.fileName(target));
                        File tmp = new File(dir(), SofntFontSlots.fileName(target) + ".tmp");
                        try (FileOutputStream out = new FileOutputStream(tmp)) {
                            out.write(data);
                        }
                        Typeface tf = load(tmp);
                        if (tf == null) {
                            tmp.delete();
                            fresh = null;
                            result = ERR_NOT_A_FONT;
                            break;
                        }
                        if (f.exists()) {
                            f.delete();
                        }
                        if (!tmp.renameTo(f)) {
                            tmp.delete();
                            fresh = null;
                            result = ERR_READ;
                            break;
                        }
                        Typeface kept = load(f);
                        fresh.put(target, kept != null ? kept : tf);
                    }
                    if (fresh != null) {
                        synchronized (lock) {
                            for (Map.Entry<String, Typeface> e : fresh.entrySet()) {
                                faces.put(e.getKey(), e.getValue());
                                names.put(e.getKey(), name);
                            }
                            save();
                        }
                        result = OK;
                    }
                }
            } catch (Throwable e) {
                result = ERR_READ;
            }
            final int r = result;
            AndroidUtilities.runOnUIThread(() -> {
                if (r == OK) {
                    changed();
                }
                callback.done(r);
            });
        });
    }

    /** Back to the standard font: one slot, or ALL. */
    public static void clear(String slot) {
        ensureLoaded();
        String[] targets = ALL.equals(slot) ? SofntFontSlots.ALL : new String[]{slot};
        synchronized (lock) {
            for (String target : targets) {
                if (!SofntFontSlots.isSlot(target)) {
                    continue;
                }
                faces.remove(target);
                names.remove(target);
                new File(dir(), SofntFontSlots.fileName(target)).delete();
            }
            save();
        }
        changed();
    }

    private static void save() {
        SofntConfig.put(SofntKeys.CUSTOM_FONT, SofntFontSlots.encode(names));
    }

    /** Telegram forgets the fonts it holds and paints that exist already get the new typeface (the rest follows after a restart). */
    private static void changed() {
        try {
            AndroidUtilities.clearTypefaceCache();
            Typeface body = faces.get(SofntFontSlots.REGULAR);
            if (Theme.chat_msgTextPaint != null) {
                Theme.chat_msgTextPaint.setTypeface(body);
            }
            if (Theme.dialogs_messagePaint != null) {
                for (int i = 0; i < Theme.dialogs_messagePaint.length; i++) {
                    if (Theme.dialogs_messagePaint[i] != null) {
                        Theme.dialogs_messagePaint[i].setTypeface(body);
                    }
                }
            }
            Typeface mono = mono(Typeface.MONOSPACE);
            if (Theme.chat_msgTextCodePaint != null) {
                Theme.chat_msgTextCodePaint.setTypeface(mono);
            }
            if (Theme.chat_msgTextCode2Paint != null) {
                Theme.chat_msgTextCode2Paint.setTypeface(mono);
            }
            if (Theme.chat_msgTextCode3Paint != null) {
                Theme.chat_msgTextCode3Paint.setTypeface(mono);
            }
        } catch (Throwable ignore) {
            // the new font is kept anyway and is used after a restart
        }
    }

    // ---------------------------------------------------------------- reading the picked file

    private static byte[] read(Context context, Uri uri) {
        try (InputStream in = context.getContentResolver().openInputStream(uri)) {
            if (in == null) {
                return null;
            }
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[64 * 1024];
            long total = 0;
            int n;
            while ((n = in.read(buf)) > 0) {
                total += n;
                if (total > SofntFontSlots.MAX_BYTES) {
                    return TOO_BIG;
                }
                out.write(buf, 0, n);
            }
            return out.toByteArray();
        } catch (Throwable e) {
            return null;
        }
    }

    private static String displayName(Context context, Uri uri) {
        try (Cursor c = context.getContentResolver().query(uri, new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (c != null && c.moveToFirst()) {
                String n = c.getString(0);
                if (n != null && !n.isEmpty()) {
                    return n;
                }
            }
        } catch (Throwable ignore) {
            // fall through
        }
        String last = uri.getLastPathSegment();
        return last == null ? "font" : last;
    }
}
