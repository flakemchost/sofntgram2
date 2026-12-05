package com.sofnt.messenger.theme;

import java.util.ArrayList;
import java.util.List;

/**
 * FR-50: the decisions of the reactive theme (music adaptation), without Android, so every case has a test.
 *
 * Modes (SofntFTheme.Reactive.mode):
 *  - cover: the accent is the main color of the cover (SofntCoverColor.dominant);
 *  - mood: the accent is shaped by the measured look of the cover (SofntMood) and a gradient of the cover's two main colors is put on the chat wallpaper;
 *  - visualizer: the colors of the cover on the chat wallpaper, and the gradient angle follows the playback position. The app gets no audio of other
 *    apps, so nothing is drawn from sound: the movement comes from the real position, duration and state of the track.
 *
 * The result is a temporary layer (Layer): the stored theme is never changed. Colors that the author set by hand (colors, a wallpaper picture, an own
 * gradient for the same place) are not overwritten, see overlay().
 */
public final class SofntReactiveEngine {
    private SofntReactiveEngine() {}

    /** A change of accent smaller than this (color distance) is not worth redrawing the whole interface. */
    public static final double MIN_ACCENT_STEP = 40.0;
    /** The visualizer turns the gradient in steps of this many degrees. */
    public static final int ANGLE_STEP = 15;
    /** When the length of a track is not known the sweep goes round once in this time. */
    public static final long UNKNOWN_DURATION_MS = 180_000L;

    public enum Playback { NONE, PAUSED, PLAYING }

    public enum Action { KEEP, APPLY, RESTORE }

    public static final class Input {
        public SofntFTheme.Reactive reactive;
        /** the user switched music services on */
        public boolean musicEnabled = true;
        public Playback playback = Playback.NONE;
        /** same for the same track (source + title + artist + album) */
        public String trackKey = "";
        /** small copy of the cover, null when the track has none */
        public int[] cover;
        public long positionMs;
        public long durationMs;
        /** when positionMs was read (same clock as now) */
        public long sampleAt;
        public long now;
        /** the accent of the theme itself (the variant seed) */
        public int baseAccent = SofntThemeEdit.DEFAULT_ACCENT;
    }

    /** What is on the interface now because of the music (null accent = nothing). */
    public static final class Applied {
        public boolean active;
        public int accent;
        public int angle = -1;
        public String trackKey = "";
        public long at;
        public String mood = "";
    }

    public static final class Layer {
        public int accent;
        /** gradient for chat_wallpaper, null for cover mode */
        public SofntFTheme.Gradient wallpaper;
        public String mood = "";
    }

    public static final class Decision {
        public Action action = Action.KEEP;
        public Layer layer;
        /** why: off, stopped, paused_hold, paused_restore, no_cover, no_color, same, too_soon, apply, nothing */
        public String reason = "nothing";
        /** when the decision was "too_soon": call again after this many ms (0 = no need) */
        public long retryAfterMs;
    }

    // ------------------------------------------------------------------ the layer for the music that plays

    /** The layer for the mode of the input, or null when the cover gives no color. */
    public static Layer layerFor(Input in) {
        SofntFTheme.Reactive r = in.reactive;
        if (r == null || in.cover == null || in.cover.length == 0) {
            return null;
        }
        Layer l = new Layer();
        int accent;
        if (SofntFTheme.Reactive.COVER.equals(r.mode)) {
            accent = SofntCoverColor.dominant(in.cover);
        } else if (SofntFTheme.Reactive.MOOD.equals(r.mode)) {
            SofntMood.Result m = SofntMood.analyze(in.cover);
            accent = m.accent;
            l.mood = m.mood;
            if (accent != SofntCoverColor.NONE) {
                l.wallpaper = twoColors(m.accent, m.secondary, 135);
            }
        } else if (SofntFTheme.Reactive.VISUALIZER.equals(r.mode)) {
            int[] pal = SofntCoverColor.palette(in.cover, 3);
            accent = pal.length == 0 ? SofntCoverColor.NONE : pal[0];
            if (pal.length > 0) {
                l.wallpaper = new SofntFTheme.Gradient();
                l.wallpaper.target = "chat_wallpaper";
                for (int i = 0; i < pal.length; i++) {
                    l.wallpaper.stops.add(SofntThemeEdit.stop(pal.length == 1 ? 0f : (float) i / (pal.length - 1), pal[i]));
                }
                if (pal.length == 1) {
                    l.wallpaper.stops.add(SofntThemeEdit.stop(1f, SofntPalette.mix(pal[0], 0xFF000000, 0.5f)));
                }
                l.wallpaper.angle = sweepAngle(progress(in.positionMs, in.durationMs, in.playback == Playback.PLAYING, in.sampleAt, in.now));
            }
        } else {
            return null;
        }
        if (accent == SofntCoverColor.NONE) {
            return null;
        }
        int pct = SofntFTheme.clamp(r.intensity, 10, 100);
        l.accent = pct >= 100 ? (0xFF000000 | accent) : SofntPalette.mix(0xFF000000 | in.baseAccent, 0xFF000000 | accent, pct / 100f);
        return l;
    }

    private static SofntFTheme.Gradient twoColors(int a, int b, int angle) {
        SofntFTheme.Gradient g = new SofntFTheme.Gradient();
        g.target = "chat_wallpaper";
        g.angle = angle;
        g.stops.add(SofntThemeEdit.stop(0f, a));
        g.stops.add(SofntThemeEdit.stop(1f, b));
        return g;
    }

    /** 0..1 position in the track, advanced by the time since the sample while it plays. */
    public static float progress(long positionMs, long durationMs, boolean playing, long sampleAt, long now) {
        long pos = positionMs + (playing ? Math.max(0, now - sampleAt) : 0);
        long len = durationMs > 0 ? durationMs : UNKNOWN_DURATION_MS;
        if (durationMs <= 0) {
            pos = pos % len;
        }
        return Math.max(0f, Math.min(1f, (float) pos / len));
    }

    /** The gradient angle for a progress: one turn over the track, in steps of ANGLE_STEP degrees. */
    public static int sweepAngle(float progress) {
        int a = Math.round(progress * 360f / ANGLE_STEP) * ANGLE_STEP;
        return a % 360;
    }

    // ------------------------------------------------------------------ the decision

    public static Decision decide(Input in, Applied applied) {
        Decision d = new Decision();
        SofntFTheme.Reactive r = in.reactive;
        boolean wasActive = applied != null && applied.active;
        if (r == null || !r.active() || !in.musicEnabled) {
            return restoreOrKeep(d, wasActive, "off");
        }
        if (in.playback == Playback.NONE) {
            return restoreOrKeep(d, wasActive, "stopped");
        }
        if (in.playback == Playback.PAUSED) {
            if (r.restoreOnPause()) {
                return restoreOrKeep(d, wasActive, "paused_restore");
            }
            d.reason = "paused_hold";
            return d; // the colors stay while the track is paused
        }
        if (in.cover == null || in.cover.length == 0) {
            return restoreOrKeep(d, wasActive, "no_cover");
        }
        Layer layer = layerFor(in);
        if (layer == null) {
            return restoreOrKeep(d, wasActive, "no_color");
        }
        if (wasActive) {
            boolean sameTrack = applied.trackKey.equals(in.trackKey);
            boolean accentFar = SofntCoverColor.distance(applied.accent, layer.accent) >= MIN_ACCENT_STEP;
            boolean angleFar = layer.wallpaper != null && SofntFTheme.Reactive.VISUALIZER.equals(r.mode)
                    && angleDistance(applied.angle, layer.wallpaper.angle) >= ANGLE_STEP;
            boolean moodChanged = !layer.mood.equals(applied.mood);
            if (sameTrack && !accentFar && !angleFar && !moodChanged) {
                d.reason = "same";
                return d;
            }
            long wait = r.minIntervalSec * 1000L - (in.now - applied.at);
            if (wait > 0) {
                d.reason = "too_soon";
                d.retryAfterMs = wait;
                return d;
            }
        }
        d.action = Action.APPLY;
        d.layer = layer;
        d.reason = "apply";
        return d;
    }

    private static Decision restoreOrKeep(Decision d, boolean wasActive, String reason) {
        d.reason = reason;
        d.action = wasActive ? Action.RESTORE : Action.KEEP;
        return d;
    }

    public static int angleDistance(int a, int b) {
        if (a < 0 || b < 0) {
            return 360;
        }
        int d = Math.abs(a - b) % 360;
        return Math.min(d, 360 - d);
    }

    // ------------------------------------------------------------------ the temporary layer on a variant

    /**
     * A copy of the variant with the reactive layer on it; the variant itself is not changed.
     * The accent of the seed is replaced (colors set by hand still win, as always). The wallpaper gradient is put only when the author has no
     * wallpaper picture, no gradient for the wallpaper and no manual chat_wallpaper color: then the music does not fight the choice of the author.
     * The gradient is mixed into the surface color of the variant so that text on it stays readable.
     */
    public static SofntFTheme.Variant overlay(SofntFTheme.Variant base, Layer layer) {
        SofntFTheme.Variant v = SofntThemeEdit.copyVariant(base);
        if (layer == null) {
            return v;
        }
        v.seed.put("accent", 0xFF000000 | layer.accent);
        if (layer.wallpaper != null && v.wallpaper == null && SofntThemeEdit.gradientOf(v, "chat_wallpaper") == null && !v.colors.containsKey("chat_wallpaper")) {
            Integer surface = SofntFTheme.resolveFull(base, true).get("chat_wallpaper");
            int s = surface == null ? 0xFF000000 : (0xFF000000 | surface);
            SofntFTheme.Gradient g = SofntThemeEdit.copyGradient(layer.wallpaper);
            for (SofntFTheme.Stop st : g.stops) {
                st.color = SofntPalette.mix(s, 0xFF000000 | st.color, 0.45f);
            }
            v.gradients.add(g);
        }
        return v;
    }

    /** Which manual colors keep the music from changing something: for the reactive screen ("n colors are set by hand and do not react"). */
    public static int blockedByManual(SofntFTheme.Variant v) {
        int n = 0;
        for (String k : v.colors.keySet()) {
            if (ACCENT_KEYS.contains(k)) {
                n++;
            }
        }
        return n;
    }

    private static final java.util.Set<String> ACCENT_KEYS = new java.util.HashSet<>(java.util.Arrays.asList(
            "chats_actionBackground", "windowBackgroundWhiteBlueText", "windowBackgroundWhiteBlueHeader", "windowBackgroundWhiteBlueIcon",
            "windowBackgroundWhiteLinkText", "chats_unreadCounter", "chat_messagePanelSend", "switchTrackChecked", "chat_outBubble", "chat_messageLinkIn",
            "dialogTextBlue"));

    // ------------------------------------------------------------------ smooth change

    /** The colors to go through from one accent to the next, last one = the target. 0 s gives just the target; every step is a full redraw, so at most 5. */
    public static List<Integer> transition(int from, int to, int seconds) {
        int sec = SofntFTheme.clamp(seconds, 0, 10);
        int steps = sec == 0 ? 1 : Math.min(5, Math.max(2, sec / 2));
        List<Integer> out = new ArrayList<>();
        for (int i = 1; i <= steps; i++) {
            out.add(i == steps ? (0xFF000000 | to) : SofntGradientMath.lerp(0xFF000000 | from, 0xFF000000 | to, (float) i / steps));
        }
        return out;
    }
}
