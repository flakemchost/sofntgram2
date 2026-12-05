package com.sofnt.messenger.ui;

import android.content.Context;
import android.graphics.Bitmap;
import android.widget.Toast;

import com.sofnt.messenger.music.SofntTrack;
import com.sofnt.messenger.music.app.SofntMusicHub;
import com.sofnt.messenger.theme.SofntFTheme;
import com.sofnt.messenger.theme.SofntReactiveEngine;
import com.sofnt.messenger.theme.SofntThemeEdit;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.R;
import org.telegram.messenger.Utilities;

/**
 * FR-50: the preview screen. Draws a variant (bars, text, buttons, messages in and out, link, wallpaper, gradients, and the music colors when asked)
 * without touching the theme of the app: leaving the screen applies nothing. Apply, Cancel, Save as variant.
 * With a theme given (the result of layers) it previews that theme; with null it previews the theme that is being edited.
 */
public class SofntThemePreviewActivity extends SofntRowsActivity {

    private final SofntFTheme.Theme source;
    private String variantId;
    private boolean showReactive;
    private SofntThemePreviewView preview;
    private int generation;

    public SofntThemePreviewActivity(SofntFTheme.Theme source, String variantId) {
        this.source = source;
        this.variantId = variantId;
    }

    private SofntFTheme.Theme theme() {
        return source != null ? source : SofntThemeSession.theme();
    }

    private SofntFTheme.Variant variant() {
        SofntFTheme.Variant v = variantId == null ? null : theme().variant(variantId);
        if (v == null) {
            v = source != null ? source.variants.get(0) : SofntThemeSession.variant();
            variantId = v.id;
        }
        return v;
    }

    @Override
    protected String screenTitle() {
        return str(R.string.SofntThPreview);
    }

    @Override
    protected void build() {
        final SofntFTheme.Theme theme = theme();
        final SofntFTheme.Variant v = variant();
        Context context = getParentActivity();
        SofntFTheme.Variant shown = v;
        boolean music = false;
        if (showReactive && theme.reactive != null && theme.reactive.active() && SofntMusicHub.isEnabled()) {
            SofntTrack track = SofntMusicHub.current();
            int[] px = SofntThemeRuntime.coverPixels(track == null ? null : SofntMusicHub.currentCover());
            if (px != null) {
                SofntReactiveEngine.Input in = new SofntReactiveEngine.Input();
                in.reactive = theme.reactive;
                in.cover = px;
                in.baseAccent = SofntThemeEdit.accentOf(v);
                in.positionMs = track.positionMs;
                in.durationMs = track.durationMs;
                in.sampleAt = System.currentTimeMillis();
                in.now = in.sampleAt;
                in.playback = SofntReactiveEngine.Playback.PLAYING;
                shown = SofntReactiveEngine.overlay(v, SofntReactiveEngine.layerFor(in));
                music = true;
            }
        }
        if (context != null) {
            if (preview == null) {
                preview = new SofntThemePreviewView(context);
            }
            preview.setVariant(shown);
            renderWallpaper(shown);
            view(preview);
        }
        header(v.name + " · " + SofntThemeFiles.modeName(v.mode));
        row(str(R.string.SofntThPreviewVariant), v.name, () -> {
            CharSequence[] names = new CharSequence[theme.variants.size()];
            for (int i = 0; i < names.length; i++) {
                names[i] = theme.variants.get(i).name;
            }
            SofntThemeDialogs.list(this, str(R.string.SofntThVariants), names, which -> {
                variantId = theme.variants.get(which).id;
                refresh();
            });
        });
        if (theme.reactive != null && theme.reactive.active()) {
            check(str(R.string.SofntThPreviewShowReactive), showReactive, on -> showReactive = on);
            if (showReactive && !music) {
                info(str(R.string.SofntThPreviewNeedsTrack));
            }
        }
        int issues = SofntThemeEdit.contrastIssues(v).size();
        if (issues > 0) {
            row(str(R.string.SofntThContrastIssues), String.valueOf(issues), () -> presentFragment(new SofntThemeColorsActivity(null)));
        }
        shadow();
        row(str(R.string.SofntThApply), str(R.string.SofntThApplyValue), this::apply);
        row(str(R.string.SofntThSaveAsVariant), str(R.string.SofntThSaveAsVariantValue), this::saveAsVariant);
        row(str(R.string.Cancel), str(R.string.SofntThCancelValue), this::finishFragment);
    }

    private void renderWallpaper(SofntFTheme.Variant v) {
        final int gen = ++generation;
        final SofntFTheme.Variant copy = SofntThemeEdit.copyVariant(v);
        Utilities.globalQueue.postRunnable(() -> {
            Bitmap bmp = null;
            try {
                boolean gradient = copy.wallpaperOptions != null && SofntFTheme.WallpaperOptions.GRADIENT.equals(copy.wallpaperOptions.mode);
                boolean standard = copy.wallpaperOptions != null && SofntFTheme.WallpaperOptions.DEFAULT.equals(copy.wallpaperOptions.mode);
                if ((copy.wallpaper != null || gradient) && !standard) {
                    bmp = SofntWallpaper.render(copy, 360, 640);
                }
            } catch (Throwable ignore) {
                bmp = null;
            }
            final Bitmap result = bmp;
            AndroidUtilities.runOnUIThread(() -> {
                if (gen == generation && preview != null) {
                    preview.setWallpaperBitmap(result);
                }
            });
        });
    }

    private void apply() {
        if (source != null) {
            SofntThemeSession.replace(SofntThemeEdit.copyTheme(source));
            SofntThemeSession.select(variantId);
        } else {
            SofntThemeSession.select(variantId);
        }
        SofntThemeRuntime.applyNow(SofntThemeSession.theme(), SofntThemeSession.variant(), ok -> {
            if (ok) {
                SofntThemeSession.committed();
            }
            Context c = getParentActivity();
            if (c != null) {
                Toast.makeText(c, str(ok ? R.string.SofntThApplied : R.string.SofntThApplyFailed), Toast.LENGTH_SHORT).show();
            }
            if (ok) {
                finishFragment();
            }
        });
    }

    /** Puts a copy of the shown variant into the theme that is edited, as a new variant. */
    private void saveAsVariant() {
        SofntFTheme.Theme target = SofntThemeSession.theme();
        SofntFTheme.Variant v = variant();
        if (!SofntThemeEdit.canAddVariant(target)) {
            Toast.makeText(getParentActivity(), str(R.string.SofntThVariantLimit), Toast.LENGTH_SHORT).show();
            return;
        }
        SofntFTheme.Variant c = SofntThemeEdit.copyVariant(v);
        c.name = SofntFTheme.cleanText(v.name + " 2", SofntFTheme.MAX_NAME, v.name);
        c.id = SofntThemeEdit.uniqueId(target, c.name);
        target.variants.add(c);
        SofntThemeSession.select(c.id);
        SofntThemeSession.markDirty();
        Toast.makeText(getParentActivity(), str(R.string.SofntThSavedAsVariant), Toast.LENGTH_SHORT).show();
        finishFragment();
    }
}
