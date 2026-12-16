package com.sofnt.messenger.ui;

import android.content.Context;
import android.graphics.Bitmap;
import android.os.Handler;
import android.os.Looper;

import com.sofnt.messenger.SofntConfig;
import com.sofnt.messenger.SofntKeys;
import com.sofnt.messenger.music.SofntTrack;
import com.sofnt.messenger.music.app.SofntMusicHub;
import com.sofnt.messenger.theme.SofntFTheme;
import com.sofnt.messenger.theme.SofntReactiveEngine;
import com.sofnt.messenger.theme.SofntThemeEdit;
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
 *  - reactive modes (SofntReactiveEngine): cover, mood and visualizer follow the track that plays now, as a temporary layer on top of the theme.
 * It works while the app is open (checked on return to the app, then every minute, and at once when the track changes): that is when the
 * change can be seen, and no background service or wake-up is needed.
 *
 * "Ours" means: the name of the current Telegram theme equals the name that was remembered when a variant went to the preview
 * (remember()). If the user picks any other theme, nothing here touches it. Not active while Telegram's own auto-night is on.
 */
public final class SofntThemeRuntime {
    private SofntThemeRuntime() {}

    private static final long TICK_MS = 60_000L;

    private static final Handler main = new Handler(Looper.getMainLooper());
    private static boolean resumed;
    private static boolean applying;
    private static int transitionToken;

    /** What the music has put on the interface now (the stored theme is never changed: see SofntReactiveEngine.overlay). */
    private static final SofntReactiveEngine.Applied applied = new SofntReactiveEngine.Applied();
    private static SofntReactiveEngine.Layer appliedLayer;
    private static String lastReason = "nothing";
    private static String lastMood = "";
    private static long lastPositionSeen = -1;
    private static long lastPositionAt;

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

    private static final Runnable retry = () -> {
        if (resumed) {
            tick();
        }
    };

    private static final SofntMusicHub.Listener trackListener = (track, cover) -> {
        if (resumed) {
            tick();
        }
    };

    // ------------------------------------------------------------------ lifecycle (LaunchActivity.onResume / onPause)

    public static void onResume(Context context) {
        resumed = true;
        SofntMusicHub.addListener(trackListener);
        if (SofntConfig.getInt(SofntKeys.ACTIVE_FTHEME_ACCENT) != 0 && !applied.active) {
            applied.active = true; // the process was restarted while the music colors were on: the next check restores them if the music is gone
            applied.accent = SofntConfig.getInt(SofntKeys.ACTIVE_FTHEME_ACCENT);
        }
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

    /** The cover as 24 x 24 pixels for the color code; null when there is none. */
    public static int[] coverPixels(Bitmap cover) {
        if (cover == null || cover.isRecycled()) {
            return null;
        }
        try {
            Bitmap small = Bitmap.createScaledBitmap(cover, 24, 24, true);
            int[] px = new int[24 * 24];
            small.getPixels(px, 0, 24, 0, 0, 24, 24);
            return px;
        } catch (Throwable e) {
            return null;
        }
    }

    /** Called by the screens after a setting changed: look again now (not only at the next minute). */
    public static void refreshNow() {
        cachedPath = "";
        if (resumed) {
            main.post(SofntThemeRuntime::tick);
        }
    }

    /** For the reactive screen: why the last check did what it did (see SofntReactiveEngine.Decision.reason), the mood and whether music colors are on. */
    public static String lastReason() {
        return lastReason;
    }

    public static String lastMood() {
        return lastMood;
    }

    public static boolean musicColorsOn() {
        return applied.active;
    }

    public static int musicAccent() {
        return applied.active ? applied.accent : 0;
    }

    private static SofntReactiveEngine.Playback playbackOf(SofntTrack track) {
        if (track == null) {
            return SofntReactiveEngine.Playback.NONE;
        }
        return track.playing ? SofntReactiveEngine.Playback.PLAYING : SofntReactiveEngine.Playback.PAUSED;
    }

    private static void tick() {
        if (applying || !isOursActive() || Theme.getPreviousTheme() != null || Theme.selectedAutoNightType != Theme.AUTO_NIGHT_TYPE_NONE) {
            return;
        }
        applying = true;
        final Context context = ApplicationLoader.applicationContext;
        final SofntTrack track = SofntMusicHub.isEnabled() ? SofntMusicHub.current() : null;
        final Bitmap coverBitmap = track == null ? null : SofntMusicHub.currentCover();
        final long now = System.currentTimeMillis();
        if (track != null && track.positionMs != lastPositionSeen) {
            lastPositionSeen = track.positionMs;
            lastPositionAt = now;
        }
        final long positionAt = lastPositionAt;
        Utilities.globalQueue.postRunnable(() -> {
            SofntFTheme.Theme theme = null;
            SofntFTheme.Variant variant = null;
            SofntReactiveEngine.Decision decision = null;
            boolean variantChanged = false;
            try {
                theme = load();
                if (theme != null) {
                    String stored = SofntConfig.getString(SofntKeys.ACTIVE_FTHEME_VARIANT);
                    if (SofntConfig.getBoolean(SofntKeys.THEME_AUTO_SWITCH)) {
                        SofntThemeLogic.Pick pick = SofntThemeLogic.pickWithRule(theme, SofntThemeUi.currentContext(context));
                        variant = pick.variant;
                        if (variant != null) {
                            rememberRule(pick.ruleIndex, variant.id, now);
                        }
                    } else {
                        variant = theme.variant(stored);
                    }
                    if (variant == null) {
                        variant = theme.variants.get(0);
                    }
                    variantChanged = !variant.id.equals(stored);
                    SofntReactiveEngine.Input in = new SofntReactiveEngine.Input();
                    in.reactive = theme.reactive;
                    in.musicEnabled = SofntMusicHub.isEnabled();
                    in.playback = playbackOf(track);
                    in.trackKey = track == null ? "" : track.source + "|" + track.title + "|" + track.artist + "|" + track.album;
                    in.cover = coverPixels(coverBitmap);
                    in.positionMs = track == null ? 0 : track.positionMs;
                    in.durationMs = track == null ? 0 : track.durationMs;
                    in.sampleAt = positionAt;
                    in.now = now;
                    in.baseAccent = SofntThemeEdit.accentOf(variant);
                    decision = SofntReactiveEngine.decide(in, applied);
                }
            } catch (Throwable e) {
                FileLog.e(e);
            }
            final SofntFTheme.Theme t = theme;
            final SofntFTheme.Variant v = variant;
            final SofntReactiveEngine.Decision d = decision;
            final boolean changed = variantChanged;
            AndroidUtilities.runOnUIThread(() -> {
                try {
                    if (t == null || v == null || d == null || !isOursActive() || Theme.getPreviousTheme() != null) {
                        applying = false;
                        return;
                    }
                    lastReason = d.reason;
                    if (d.layer != null) {
                        lastMood = d.layer.mood;
                    }
                    if (d.retryAfterMs > 0) {
                        main.removeCallbacks(retry);
                        main.postDelayed(retry, d.retryAfterMs + 200);
                    }
                    SofntReactiveEngine.Layer layer = d.action == SofntReactiveEngine.Action.APPLY ? d.layer
                            : d.action == SofntReactiveEngine.Action.KEEP ? appliedLayer : null;
                    if (!changed && d.action == SofntReactiveEngine.Action.KEEP) {
                        applying = false;
                        return;
                    }
                    push(t, v, layer, d.action == SofntReactiveEngine.Action.APPLY, now);
                } catch (Throwable e) {
                    FileLog.e(e);
                    applying = false;
                }
            });
        });
    }

    private static void rememberRule(int index, String variantId, long now) {
        if (SofntConfig.getInt(SofntKeys.THEME_LAST_RULE) != index || !variantId.equals(SofntConfig.getString(SofntKeys.THEME_LAST_RULE_VARIANT))) {
            SofntConfig.put(SofntKeys.THEME_LAST_RULE, index);
            SofntConfig.put(SofntKeys.THEME_LAST_RULE_VARIANT, variantId);
            SofntConfig.put(SofntKeys.THEME_LAST_RULE_AT, now);
        }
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

    /**
     * Puts the variant on, with the music layer if there is one (UI thread; the file is made off the UI thread). When a smooth change was asked
     * for and only the accent moves, the colors go through a few steps (SofntReactiveEngine.transition). Sets applying = false at the end.
     */
    private static void push(SofntFTheme.Theme theme, SofntFTheme.Variant variant, SofntReactiveEngine.Layer layer, boolean newMusicLayer, long now) {
        final int token = ++transitionToken;
        int seconds = theme.reactive == null ? 0 : theme.reactive.transitionSec;
        boolean smooth = newMusicLayer && layer != null && seconds > 0 && variant.id.equals(SofntConfig.getString(SofntKeys.ACTIVE_FTHEME_VARIANT));
        if (!smooth) {
            pushStep(theme, variant, layer, token, () -> finish(variant, layer, newMusicLayer, now));
            return;
        }
        int from = applied.active ? applied.accent : SofntThemeEdit.accentOf(variant);
        java.util.List<Integer> steps = SofntReactiveEngine.transition(from, layer.accent, seconds);
        runSteps(theme, variant, layer, steps, 0, seconds * 1000L / steps.size(), token, now);
    }

    private static void runSteps(SofntFTheme.Theme theme, SofntFTheme.Variant variant, SofntReactiveEngine.Layer layer, java.util.List<Integer> steps,
                                 int i, long gap, int token, long now) {
        if (token != transitionToken) {
            applying = false;
            return;
        }
        boolean last = i == steps.size() - 1;
        SofntReactiveEngine.Layer step = layer;
        if (!last) {
            step = new SofntReactiveEngine.Layer();
            step.accent = steps.get(i); // on the way only the accent moves, the wallpaper gradient comes with the last step
            step.mood = layer.mood;
        }
        pushStep(theme, variant, step, token, () -> {
            if (last) {
                finish(variant, layer, true, now);
            } else {
                main.postDelayed(() -> runSteps(theme, variant, layer, steps, i + 1, gap, token, now), gap);
            }
        });
    }

    private static void finish(SofntFTheme.Variant variant, SofntReactiveEngine.Layer layer, boolean newMusicLayer, long now) {
        if (layer == null) {
            applied.active = false;
            appliedLayer = null;
            SofntConfig.put(SofntKeys.ACTIVE_FTHEME_ACCENT, 0);
        } else if (newMusicLayer) {
            applied.active = true;
            applied.accent = 0xFF000000 | layer.accent;
            applied.angle = layer.wallpaper == null ? -1 : layer.wallpaper.angle;
            applied.mood = layer.mood;
            applied.at = now;
            SofntTrack t = SofntMusicHub.current();
            applied.trackKey = t == null ? "" : t.source + "|" + t.title + "|" + t.artist + "|" + t.album;
            appliedLayer = layer;
            SofntConfig.put(SofntKeys.ACTIVE_FTHEME_ACCENT, applied.accent);
        }
        applying = false;
    }

    private static void pushStep(SofntFTheme.Theme theme, SofntFTheme.Variant variant, SofntReactiveEngine.Layer layer, int token, Runnable after) {
        final SofntFTheme.Variant use = SofntReactiveEngine.overlay(variant, layer);
        Utilities.globalQueue.postRunnable(() -> {
            File file = null;
            try {
                byte[] baked = SofntWallpaper.bake(use);
                file = new File(dir(), "runtime.attheme");
                try (OutputStream out = new FileOutputStream(file)) {
                    out.write(SofntFTheme.toAttheme(use, true, baked));
                }
            } catch (Throwable e) {
                FileLog.e(e);
                file = null;
            }
            final File f = file;
            AndroidUtilities.runOnUIThread(() -> {
                try {
                    if (f != null && token == transitionToken && isOursActive() && Theme.getPreviousTheme() == null) {
                        Theme.ThemeInfo info = Theme.applyThemeFile(f, SofntConfig.getString(SofntKeys.ACTIVE_FTHEME_NAME), null, false);
                        if (info != null) {
                            SofntConfig.put(SofntKeys.ACTIVE_FTHEME_VARIANT, variant.id);
                        }
                    }
                } catch (Throwable e) {
                    FileLog.e(e);
                }
                after.run();
            });
        });
    }

    /**
     * The editor's "Apply": the whole theme is stored as the active one and the variant goes on as the current theme, with the wallpaper rendered
     * from its options. The music layer is dropped and, if music plays, put on again by the next check. done runs on the UI thread, ok = false on a failure.
     */
    public static void applyNow(SofntFTheme.Theme theme, SofntFTheme.Variant variant, DoneListener done) {
        final SofntFTheme.Theme copy = SofntThemeEdit.copyTheme(theme);
        com.sofnt.messenger.scene3d.SofntSceneStore.applyFromTheme(copy.scene3d); // the 3D background of the theme, when it has one
        com.sofnt.messenger.anim.SofntAnimStore.applyFromTheme(copy.typingAnim); // the typing animation of the theme, when it has one
        final SofntFTheme.Variant v = copy.variant(variant.id) != null ? copy.variant(variant.id) : copy.variants.get(0);
        String shown = SofntConfig.getString(SofntKeys.ACTIVE_FTHEME_NAME);
        if (shown.isEmpty() || !isOursActive()) {
            shown = copy.name == null || copy.name.trim().isEmpty() ? "SoFntGram" : copy.name.trim();
        }
        final String name = shown;
        applying = true;
        transitionToken++;
        applied.active = false;
        appliedLayer = null;
        remember(copy, v, name);
        cachedPath = "";
        Utilities.globalQueue.postRunnable(() -> {
            File file = null;
            try {
                byte[] baked = SofntWallpaper.bake(v);
                file = new File(dir(), "runtime.attheme");
                try (OutputStream out = new FileOutputStream(file)) {
                    out.write(SofntFTheme.toAttheme(v, true, baked));
                }
            } catch (Throwable e) {
                FileLog.e(e);
                file = null;
            }
            final File f = file;
            AndroidUtilities.runOnUIThread(() -> {
                boolean ok = false;
                try {
                    if (f != null) {
                        Theme.ThemeInfo info = Theme.applyThemeFile(f, name, null, false);
                        ok = info != null;
                        if (ok) {
                            SofntConfig.put(SofntKeys.ACTIVE_FTHEME_VARIANT, v.id);
                        }
                    }
                } catch (Throwable e) {
                    FileLog.e(e);
                }
                applying = false;
                if (done != null) {
                    done.done(ok);
                }
                refreshNow();
            });
        });
    }

    /**
     * Saves only the rules and the reactive settings of the working theme into the stored active theme and makes the runtime look again.
     * Colors and the rest that were not applied stay as they are, so "cancel" of the other editors is not broken. False when no theme of ours is active.
     */
    public static boolean persistRulesAndReactive(SofntFTheme.Theme working) {
        if (!isOursActive()) {
            return false;
        }
        try {
            SofntFTheme.Theme stored = load();
            if (stored == null) {
                return false;
            }
            SofntFTheme.Theme copy = SofntThemeEdit.copyTheme(stored);
            copy.rules.clear();
            for (SofntFTheme.Rule r : working.rules) {
                if (copy.variant(r.use) != null) {
                    copy.rules.add(SofntThemeEdit.copyRule(r));
                }
            }
            copy.reactive = working.reactive == null ? null : SofntThemeEdit.copyReactive(working.reactive);
            File file = new File(dir(), "active.ftheme");
            try (OutputStream out = new FileOutputStream(file)) {
                SofntFTheme.write(copy, out, System.currentTimeMillis(), BuildVars.BUILD_VERSION_STRING);
            }
            cachedPath = "";
            refreshNow();
            return true;
        } catch (Exception e) {
            FileLog.e(e);
            return false;
        }
    }

    public interface DoneListener {
        void done(boolean ok);
    }

    /** The stored active theme (a copy for editing), or null when no theme of ours is active. */
    public static SofntFTheme.Theme loadActiveCopy() {
        try {
            SofntFTheme.Theme t = load();
            return t == null ? null : SofntThemeEdit.copyTheme(t);
        } catch (Throwable e) {
            FileLog.e(e);
            return null;
        }
    }

    public static String activeVariantId() {
        return SofntConfig.getString(SofntKeys.ACTIVE_FTHEME_VARIANT);
    }
}
