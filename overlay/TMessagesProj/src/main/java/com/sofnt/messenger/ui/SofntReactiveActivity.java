package com.sofnt.messenger.ui;

import android.content.Context;
import android.graphics.Bitmap;
import android.widget.Toast;

import com.sofnt.messenger.SofntConfig;
import com.sofnt.messenger.SofntKeys;
import com.sofnt.messenger.music.SofntTrack;
import com.sofnt.messenger.music.app.SofntMusicHub;
import com.sofnt.messenger.theme.SofntCoverColor;
import com.sofnt.messenger.theme.SofntFTheme;
import com.sofnt.messenger.theme.SofntMood;
import com.sofnt.messenger.theme.SofntReactiveEngine;
import com.sofnt.messenger.theme.SofntThemeEdit;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.R;

/**
 * FR-50: Reactive, the music adaptation of the theme. Modes: Cover (the accent of the theme becomes the main color of the cover), Mood (the accent is
 * shaped by the look of the cover and a gradient of its two main colors goes on the chat wallpaper) and Visualizer (the cover colors on the wallpaper, the
 * angle follows the real position in the track; the app gets no audio of other apps, so nothing is drawn from sound). Spotify and Yandex Music.
 * The music colors are a temporary layer: the stored theme is not changed, colors set by hand win, and a stop, a missing cover or switching off brings
 * the colors of the theme back.
 */
public class SofntReactiveActivity extends SofntRowsActivity implements SofntMusicHub.Listener {

    private SofntReactiveView state;
    private SofntThemePreviewView preview;

    @Override
    protected String screenTitle() {
        return str(R.string.SofntThReactive);
    }

    @Override
    public boolean onFragmentCreate() {
        SofntMusicHub.addListener(this);
        return super.onFragmentCreate();
    }

    @Override
    public void onFragmentDestroy() {
        SofntMusicHub.removeListener(this);
        super.onFragmentDestroy();
    }

    @Override
    public void onTrack(SofntTrack track, Bitmap cover) {
        AndroidUtilities.runOnUIThread(this::refresh);
    }

    private void save(SofntFTheme.Theme theme) {
        if (!SofntThemeRuntime.persistRulesAndReactive(theme)) {
            SofntThemeSession.markDirty(); // the theme is not applied yet: the settings go with it when it is
        }
    }

    @Override
    protected void build() {
        final SofntFTheme.Theme theme = SofntThemeSession.theme();
        final SofntFTheme.Variant variant = SofntThemeSession.variant();
        final SofntFTheme.Reactive r = SofntThemeEdit.ensureReactive(theme);
        final boolean on = SofntConfig.getBoolean(SofntKeys.NOW_PLAYING_ENABLED);
        Context context = getParentActivity();

        final SofntTrack track = on ? SofntMusicHub.current() : null;
        final Bitmap cover = track == null ? null : SofntMusicHub.currentCover();
        final int[] pixels = SofntThemeRuntime.coverPixels(cover);
        int[] palette = pixels == null ? new int[0] : SofntCoverColor.palette(pixels, 4);
        String mood = "";
        if (pixels != null && SofntFTheme.Reactive.MOOD.equals(r.mode)) {
            mood = moodName(SofntMood.analyze(pixels).mood);
        }

        if (context != null) {
            if (state == null) {
                state = new SofntReactiveView(context);
            }
            state.setData(track, cover, palette, mood, on ? str(R.string.SofntThNoTrack) : str(R.string.SofntThMusicOff), SofntFTheme.Reactive.VISUALIZER.equals(r.mode));
            view(state);
        }
        shadow();

        header(str(R.string.SofntThMusicSource));
        check(str(R.string.SofntThMusicOn), on, v -> {
            SofntConfig.put(SofntKeys.NOW_PLAYING_ENABLED, v);
            SofntMusicHub.refresh();
            SofntThemeRuntime.refreshNow();
        });
        int src = SofntConfig.getInt(SofntKeys.NOW_PLAYING_SOURCE);
        row(str(R.string.SofntThMusicService), src == SofntMusicHub.SOURCE_SPOTIFY ? "Spotify" : src == SofntMusicHub.SOURCE_YANDEX ? str(R.string.SofntThYandex) : str(R.string.SofntThAnyService), () ->
                SofntThemeDialogs.list(this, str(R.string.SofntThMusicService), new CharSequence[]{"Spotify", str(R.string.SofntThYandex), str(R.string.SofntThAnyService)}, which -> {
                    SofntConfig.put(SofntKeys.NOW_PLAYING_SOURCE, which == 0 ? SofntMusicHub.SOURCE_SPOTIFY : which == 1 ? SofntMusicHub.SOURCE_YANDEX : SofntMusicHub.SOURCE_AUTO);
                    SofntMusicHub.refresh();
                    SofntThemeRuntime.refreshNow();
                    refresh();
                }));
        row(str(R.string.SofntThMusicConnect), "", () -> presentFragment(new SofntMusicActivity()));
        shadow();

        header(str(R.string.SofntThMode));
        row(str(R.string.SofntThMode), modeName(r), () ->
                SofntThemeDialogs.list(this, str(R.string.SofntThMode), new CharSequence[]{str(R.string.SofntThOff), str(R.string.SofntThModeCover), str(R.string.SofntThModeMood), str(R.string.SofntThModeVisualizer)}, which -> {
                    r.mode = which == 0 ? SofntFTheme.Reactive.STATIC : which == 1 ? SofntFTheme.Reactive.COVER : which == 2 ? SofntFTheme.Reactive.MOOD : SofntFTheme.Reactive.VISUALIZER;
                    save(theme);
                    refresh();
                }));
        info(modeInfo(r));

        if (r.active()) {
            slider(str(R.string.SofntThIntensity), 10, 100, r.intensity, "%", p -> {
                r.intensity = p;
                save(theme);
                updatePreview(variant, r, pixels, track);
            });
            slider(str(R.string.SofntThTransition), 0, 10, r.transitionSec, " " + str(R.string.SofntThSecShort), p -> {
                r.transitionSec = p;
                save(theme);
            });
            slider(str(R.string.SofntThMinInterval), 5, 300, r.minIntervalSec, " " + str(R.string.SofntThSecShort), p -> {
                r.minIntervalSec = p;
                save(theme);
            });
            check(str(R.string.SofntThRestoreOnPause), r.restoreOnPause(), v -> {
                r.pause = v ? "restore" : "hold";
                save(theme);
            });
            info(str(R.string.SofntThReactiveSettingsInfo));
            shadow();

            header(str(R.string.SofntThPreview));
            if (context != null) {
                if (preview == null) {
                    preview = new SofntThemePreviewView(context);
                }
                updatePreview(variant, r, pixels, track);
                view(preview);
            }
            info(pixels == null ? str(R.string.SofntThPreviewNeedsTrack) : str(R.string.SofntThPreviewReactiveInfo));
            shadow();

            header(str(R.string.SofntThReactiveState));
            row(str(R.string.SofntThLastCheck), reasonName(SofntThemeRuntime.lastReason()), null);
            row(str(R.string.SofntThMusicColors), SofntThemeRuntime.musicColorsOn() ? str(R.string.SofntThOn) : str(R.string.SofntThOff), null);
            int blocked = SofntReactiveEngine.blockedByManual(variant);
            if (blocked > 0) {
                row(str(R.string.SofntThManualBlocks), String.valueOf(blocked), () -> presentFragment(new SofntThemeColorsActivity(null)));
            }
            row(str(R.string.SofntThRestoreNow), "", () -> {
                if (SofntThemeRuntime.isOursActive()) {
                    SofntThemeRuntime.applyNow(SofntThemeSession.theme(), SofntThemeSession.variant(), ok -> refresh());
                }
            });
            if (!SofntThemeRuntime.isOursActive()) {
                info(str(R.string.SofntThReactiveNeedsApply));
            }
        }
    }

    private void updatePreview(SofntFTheme.Variant variant, SofntFTheme.Reactive r, int[] pixels, SofntTrack track) {
        if (preview == null) {
            return;
        }
        if (pixels == null) {
            preview.setVariant(variant);
            return;
        }
        SofntReactiveEngine.Input in = new SofntReactiveEngine.Input();
        in.reactive = r;
        in.cover = pixels;
        in.baseAccent = SofntThemeEdit.accentOf(variant);
        in.positionMs = track == null ? 0 : track.positionMs;
        in.durationMs = track == null ? 0 : track.durationMs;
        in.sampleAt = System.currentTimeMillis();
        in.now = in.sampleAt;
        in.playback = SofntReactiveEngine.Playback.PLAYING;
        preview.setVariant(SofntReactiveEngine.overlay(variant, SofntReactiveEngine.layerFor(in)));
    }

    private String modeName(SofntFTheme.Reactive r) {
        if (!r.active()) {
            return str(R.string.SofntThOff);
        }
        return SofntFTheme.Reactive.MOOD.equals(r.mode) ? str(R.string.SofntThModeMood)
                : SofntFTheme.Reactive.VISUALIZER.equals(r.mode) ? str(R.string.SofntThModeVisualizer) : str(R.string.SofntThModeCover);
    }

    private String modeInfo(SofntFTheme.Reactive r) {
        if (SofntFTheme.Reactive.MOOD.equals(r.mode)) {
            return str(R.string.SofntThModeMoodInfo);
        }
        if (SofntFTheme.Reactive.VISUALIZER.equals(r.mode)) {
            return str(R.string.SofntThModeVisualizerInfo);
        }
        if (SofntFTheme.Reactive.COVER.equals(r.mode)) {
            return str(R.string.SofntThModeCoverInfo);
        }
        return str(R.string.SofntThModeOffInfo);
    }

    private String moodName(String m) {
        switch (m) {
            case SofntMood.DARK: return str(R.string.SofntThMoodDark);
            case SofntMood.ENERGETIC: return str(R.string.SofntThMoodEnergetic);
            case SofntMood.WARM: return str(R.string.SofntThMoodWarm);
            case SofntMood.COOL: return str(R.string.SofntThMoodCool);
            case SofntMood.BRIGHT: return str(R.string.SofntThMoodBright);
            default: return str(R.string.SofntThMoodCalm);
        }
    }

    private String reasonName(String reason) {
        switch (reason) {
            case "off": return str(R.string.SofntThReasonOff);
            case "stopped": return str(R.string.SofntThReasonStopped);
            case "paused_hold": return str(R.string.SofntThReasonPausedHold);
            case "paused_restore": return str(R.string.SofntThReasonPausedRestore);
            case "no_cover": return str(R.string.SofntThReasonNoCover);
            case "no_color": return str(R.string.SofntThReasonNoColor);
            case "same": return str(R.string.SofntThReasonSame);
            case "too_soon": return str(R.string.SofntThReasonTooSoon);
            case "apply": return str(R.string.SofntThReasonApply);
            default: return "—";
        }
    }
}
