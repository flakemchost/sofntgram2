package com.sofnt.messenger.ui;

import android.content.Context;
import android.graphics.Bitmap;
import android.os.Handler;
import android.os.Looper;

import com.sofnt.messenger.SofntConfig;
import com.sofnt.messenger.SofntKeys;
import com.sofnt.messenger.music.SofntTrack;
import com.sofnt.messenger.music.app.SofntMusicHub;
import com.sofnt.messenger.theme.SofntCoverColor;
import com.sofnt.messenger.theme.SofntFTheme;
import com.sofnt.messenger.theme.SofntThemeLogic;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.BuildVars;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.Utilities;
import org.telegram.ui.ActionBar.Theme;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;

/**
 * A theme of ours, while it is the current theme of the app (FR-20, FR-84):
 *  - automatic switch of the variant by the rules of the .ftheme (system theme, battery saver, charge, time window, also over midnight);
 *  - reactive "cover" mode: the accent follows the cover of the track that plays now.
 * It works while the app is open (checked on return to the app, then every minute, and at once when the track changes): that is when the
 * change can be seen, and no background service or wake-up is needed.
 *
 * "Ours" means: the name of the current Telegram theme equals the name that was remembered when a variant went to the preview
 * (remember()). If the user picks any other theme, nothing here touches it. Not active while Telegram's own auto-night is on.
 */
public final class SofntThemeRuntime {
    private SofntThemeRuntime() {}

    private static final long TICK_MS = 60_000L;
    private static final double MIN_ACCENT_STEP = 40.0; // smaller color changes are not worth redrawing the whole interface

    private static final Handler main = new Handler(Looper.getMainLooper());
    private static boolean resumed;
    private static boolean applying;
    private static long lastReactiveApplyAt;
    private static int coverAccent = SofntCoverColor.NONE;

    private static SofntFTheme.Theme cached;
    private static String cachedPath = "";
    private static long cachedStamp;

    private static final Runnable timer = new Runnable() {
        @Override
        public void run() {
            if (resumed) {
                tick();
                main.postDelayed(this, TICK_MS);
            }
        }
    };

    private static final SofntMusicHub.Listener trackListener = (track, cover) -> {
        coverAccent = colorOf(track, cover);
        if (resumed) {
            tick();
        }
    };

    // ------------------------------------------------------------------ lifecycle (LaunchActivity.onResume / onPause)

    public static void onResume(Context context) {
        resumed = true;
        SofntMusicHub.addListener(trackListener);
        coverAccent = colorOf(SofntMusicHub.current(), SofntMusicHub.currentCover());
        main.removeCallbacks(timer);
        main.postDelayed(timer, 3000);
    }

    public static void onPause() {
        resumed = false;
        main.removeCallbacks(timer);
    }

    // ------------------------------------------------------------------ remember

    /** A variant goes to Telegram's preview: keep a copy of the whole theme and the name it will have, so it can be switched later. */
    public static void remember(SofntFTheme.Theme theme, SofntFTheme.Variant variant, String shownName) {
        try {
            File dir = dir();
            File file = new File(dir, "active.ftheme");
            try (OutputStream out = new FileOutputStream(file)) {
                SofntFTheme.write(theme, out, System.currentTimeMillis(), BuildVars.BUILD_VERSION_STRING);
            }
            SofntConfig.put(SofntKeys.ACTIVE_FTHEME, file.getAbsolutePath());
            SofntConfig.put(SofntKeys.ACTIVE_FTHEME_NAME, shownName);
            SofntConfig.put(SofntKeys.ACTIVE_FTHEME_VARIANT, variant.id);
            SofntConfig.put(SofntKeys.ACTIVE_FTHEME_ACCENT, 0);
            cachedPath = "";
        } catch (Exception e) {
            FileLog.e(e);
        }
    }

    private static File dir() {
        File dir = new File(ApplicationLoader.applicationContext.getFilesDir(), "sofnt_themes");
        if (!dir.isDirectory()) {
            dir.mkdirs();
        }
        return dir;
    }

    private static String plain(String name) {
        if (name == null) {
            return "";
        }
        return name.toLowerCase().endsWith(".attheme") ? name.substring(0, name.length() - ".attheme".length()) : name;
    }

    /** true while the current Telegram theme is the one that was remembered */
    static boolean isOursActive() {
        String name = SofntConfig.getString(SofntKeys.ACTIVE_FTHEME_NAME);
        if (name.isEmpty() || SofntConfig.getString(SofntKeys.ACTIVE_FTHEME).isEmpty()) {
            return false;
        }
        Theme.ThemeInfo current = Theme.getCurrentTheme();
        return current != null && plain(current.name).equals(name);
    }

    // ------------------------------------------------------------------ the check

    private static int colorOf(SofntTrack track, Bitmap cover) {
        if (track == null || !track.playing || cover == null || cover.isRecycled()) {
            return SofntCoverColor.NONE;
        }
        try {
            Bitmap small = Bitmap.createScaledBitmap(cover, 24, 24, true);
            int[] px = new int[24 * 24];
            small.getPixels(px, 0, 24, 0, 0, 24, 24);
            return SofntCoverColor.dominant(px);
        } catch (Throwable e) {
            return SofntCoverColor.NONE;
        }
    }

    private static void tick() {
        if (applying || !isOursActive() || Theme.getPreviousTheme() != null || Theme.selectedAutoNightType != Theme.AUTO_NIGHT_TYPE_NONE) {
            return;
        }
        applying = true;
        final Context context = ApplicationLoader.applicationContext;
        final int cover = coverAccent;
        Utilities.globalQueue.postRunnable(() -> {
            SofntFTheme.Theme theme = null;
            SofntFTheme.Variant variant = null;
            Integer accent = null;
            boolean go = false;
            try {
                theme = load();
                if (theme != null) {
                    String stored = SofntConfig.getString(SofntKeys.ACTIVE_FTHEME_VARIANT);
                    variant = SofntConfig.getBoolean(SofntKeys.THEME_AUTO_SWITCH)
                            ? SofntThemeLogic.pick(theme, SofntThemeUi.currentContext(context))
                            : theme.variant(stored);
                    if (variant == null) {
                        variant = theme.variants.get(0);
                    }
                    boolean reactive = theme.reactive != null && theme.reactive.active() && SofntMusicHub.isEnabled();
                    int applied = SofntConfig.getInt(SofntKeys.ACTIVE_FTHEME_ACCENT);
                    boolean variantChanged = !variant.id.equals(stored);
                    if (reactive && cover != SofntCoverColor.NONE) {
                        boolean far = applied == 0 || SofntCoverColor.distance(applied, cover) >= MIN_ACCENT_STEP;
                        boolean due = System.currentTimeMillis() - lastReactiveApplyAt >= theme.reactive.minIntervalSec * 1000L;
                        if (variantChanged || (far && due)) {
                            accent = cover;
                            go = true;
                        }
                    } else if (variantChanged || applied != 0) {
                        go = true; // back to the accent of the theme itself: no music, or the theme is not reactive
                    }
                }
            } catch (Throwable e) {
                FileLog.e(e);
            }
            final boolean doApply = go;
            final SofntFTheme.Theme t = theme;
            final SofntFTheme.Variant v = variant;
            final Integer acc = accent;
            AndroidUtilities.runOnUIThread(() -> {
                try {
                    if (doApply && t != null && v != null && isOursActive() && Theme.getPreviousTheme() == null) {
                        apply(t, v, acc);
                    }
                } catch (Throwable e) {
                    FileLog.e(e);
                } finally {
                    applying = false;
                }
            });
        });
    }

    private static SofntFTheme.Theme load() throws Exception {
        String path = SofntConfig.getString(SofntKeys.ACTIVE_FTHEME);
        File file = new File(path);
        if (!file.isFile()) {
            return null;
        }
        if (path.equals(cachedPath) && file.lastModified() == cachedStamp && cached != null) {
            return cached;
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (InputStream in = new FileInputStream(file)) {
            byte[] buf = new byte[32 * 1024];
            long total = 0;
            int n;
            while ((n = in.read(buf)) > 0) {
                total += n;
                if (total > 24L * 1024 * 1024) {
                    return null;
                }
                out.write(buf, 0, n);
            }
        }
        cached = SofntFTheme.read(out.toByteArray()).theme;
        cachedPath = path;
        cachedStamp = file.lastModified();
        return cached;
    }

    /** Puts the variant on as the current theme (UI thread). With an accent the seed accent of the variant is replaced by it. */
    private static void apply(SofntFTheme.Theme theme, SofntFTheme.Variant variant, Integer accent) throws Exception {
        SofntFTheme.Variant use = variant;
        if (accent != null) {
            use = new SofntFTheme.Variant();
            use.id = variant.id;
            use.name = variant.name;
            use.mode = variant.mode;
            use.seed.putAll(variant.seed);
            use.colors.putAll(variant.colors);
            use.gradients.addAll(variant.gradients);
            use.wallpaper = variant.wallpaper;
            use.wallpaperExt = variant.wallpaperExt;
            use.seed.put("accent", 0xFF000000 | accent);
        }
        File file = new File(dir(), "runtime.attheme");
        try (OutputStream out = new FileOutputStream(file)) {
            out.write(SofntFTheme.toAttheme(use));
        }
        String name = SofntConfig.getString(SofntKeys.ACTIVE_FTHEME_NAME);
        Theme.ThemeInfo info = Theme.applyThemeFile(file, name, null, false);
        if (info != null) {
            SofntConfig.put(SofntKeys.ACTIVE_FTHEME_VARIANT, variant.id);
            SofntConfig.put(SofntKeys.ACTIVE_FTHEME_ACCENT, accent == null ? 0 : (0xFF000000 | accent));
            if (accent != null) {
                lastReactiveApplyAt = System.currentTimeMillis();
            }
        }
    }
}
