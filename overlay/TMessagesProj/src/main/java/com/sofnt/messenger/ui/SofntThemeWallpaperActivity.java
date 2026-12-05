package com.sofnt.messenger.ui;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.widget.Toast;

import com.sofnt.messenger.theme.SofntFTheme;
import com.sofnt.messenger.theme.SofntThemeEdit;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.R;
import org.telegram.messenger.Utilities;

/**
 * FR-50: wallpapers. Choose a picture (from the phone or from the pictures of the theme), zoom, shift, dim, opacity, a gradient instead of a picture,
 * back to the standard wallpaper. The picture is rendered with these settings into the wallpaper that Telegram gets. Telegram keeps one wallpaper
 * per theme for all chats (wallpapers of single chats are set in the chats), so the settings are per variant, not per chat type.
 */
public class SofntThemeWallpaperActivity extends SofntRowsActivity {

    private SofntThemePreviewView preview;
    private int generation;

    @Override
    protected String screenTitle() {
        return str(R.string.SofntThWallpaper);
    }

    @Override
    protected void build() {
        final SofntFTheme.Theme theme = SofntThemeSession.theme();
        final SofntFTheme.Variant v = SofntThemeSession.variant();
        Context context = getParentActivity();
        if (context != null) {
            if (preview == null) {
                preview = new SofntThemePreviewView(context);
            }
            preview.setVariant(v);
            renderPreview();
        }
        view(preview);
        shadow();

        final SofntFTheme.WallpaperOptions o = v.wallpaperOptions;
        String mode = o == null ? SofntFTheme.WallpaperOptions.IMAGE : o.mode;
        boolean picture = v.wallpaper != null;

        header(v.name);
        row(str(R.string.SofntThWpPick), picture ? str(R.string.SofntThWpHave) : str(R.string.SofntThStandard), () -> SofntImagePicker.pick(this, SofntThemeFiles.REQ_WALLPAPER));
        if (!theme.images.isEmpty()) {
            row(str(R.string.SofntThWpFromTheme), String.valueOf(theme.images.size()), () -> {
                CharSequence[] names = new CharSequence[theme.images.size()];
                for (int i = 0; i < names.length; i++) {
                    names[i] = theme.images.get(i).id;
                }
                SofntThemeDialogs.list(this, str(R.string.SofntThWpFromTheme), names, which -> {
                    if (SofntThemeEdit.setWallpaper(v, theme.images.get(which).data)) {
                        SofntThemeSession.markDirty();
                    }
                    refresh();
                });
            });
        }
        row(str(R.string.SofntThWpGradient), SofntThemeEdit.gradientOf(v, "chat_wallpaper") != null ? str(R.string.SofntThOwn) : str(R.string.SofntThOff),
                () -> presentFragment(new SofntThemeGradientActivity("chat_wallpaper")));
        if (SofntThemeEdit.gradientOf(v, "chat_wallpaper") != null || picture) {
            row(str(R.string.SofntThWpSource), sourceName(mode), () ->
                    SofntThemeDialogs.list(this, str(R.string.SofntThWpSource), new CharSequence[]{
                            str(R.string.SofntThWpSourceImage), str(R.string.SofntThWpSourceGradient), str(R.string.SofntThWpSourceStandard)}, which -> {
                        String[] modes = {SofntFTheme.WallpaperOptions.IMAGE, SofntFTheme.WallpaperOptions.GRADIENT, SofntFTheme.WallpaperOptions.DEFAULT};
                        if (modes[which].equals(SofntFTheme.WallpaperOptions.GRADIENT) && SofntThemeEdit.gradientOf(v, "chat_wallpaper") == null) {
                            presentFragment(new SofntThemeGradientActivity("chat_wallpaper"));
                            return;
                        }
                        SofntThemeEdit.wallpaperOptions(v).mode = modes[which];
                        SofntThemeSession.markDirty();
                        refresh();
                    }));
        }
        shadow();

        if (picture && SofntFTheme.WallpaperOptions.IMAGE.equals(mode)) {
            final SofntFTheme.WallpaperOptions w = SofntThemeEdit.wallpaperOptions(v);
            header(str(R.string.SofntThWpAdjust));
            slider(str(R.string.SofntThWpScale), 100, 400, w.scale, "%", p -> live(v, () -> w.scale = p));
            slider(str(R.string.SofntThWpOffsetX), -100, 100, w.offsetX, "%", p -> live(v, () -> w.offsetX = p));
            slider(str(R.string.SofntThWpOffsetY), -100, 100, w.offsetY, "%", p -> live(v, () -> w.offsetY = p));
            slider(str(R.string.SofntThWpDim), 0, 80, w.dim, "%", p -> live(v, () -> w.dim = p));
            slider(str(R.string.SofntThWpOpacity), 10, 100, w.opacity, "%", p -> live(v, () -> w.opacity = p));
            shadow();
        }
        if (picture || o != null || SofntThemeEdit.gradientOf(v, "chat_wallpaper") != null) {
            row(str(R.string.SofntThWpReset), str(R.string.SofntThWpResetValue), () ->
                    SofntThemeDialogs.confirm(this, str(R.string.SofntThWpReset), str(R.string.SofntThWpResetAsk), str(R.string.SofntReset), () -> {
                        SofntThemeEdit.resetWallpaper(v);
                        SofntThemeSession.markDirty();
                        refresh();
                    }));
        }
        info(str(R.string.SofntThWpInfo));
    }

    private String sourceName(String mode) {
        if (SofntFTheme.WallpaperOptions.GRADIENT.equals(mode)) {
            return str(R.string.SofntThWpSourceGradient);
        }
        if (SofntFTheme.WallpaperOptions.DEFAULT.equals(mode)) {
            return str(R.string.SofntThWpSourceStandard);
        }
        return str(R.string.SofntThWpSourceImage);
    }

    private void live(SofntFTheme.Variant v, Runnable change) {
        change.run();
        v.wallpaperOptions.clamp();
        SofntThemeSession.markDirty();
        renderPreview();
    }

    /** Renders the wallpaper for the picture off the UI thread; only the newest request is shown. */
    private void renderPreview() {
        final int gen = ++generation;
        final SofntFTheme.Variant copy = SofntThemeEdit.copyVariant(SofntThemeSession.variant());
        Utilities.globalQueue.postRunnable(() -> {
            Bitmap bmp = null;
            try {
                boolean has = copy.wallpaper != null || (copy.wallpaperOptions != null && SofntFTheme.WallpaperOptions.GRADIENT.equals(copy.wallpaperOptions.mode));
                boolean standard = copy.wallpaperOptions != null && SofntFTheme.WallpaperOptions.DEFAULT.equals(copy.wallpaperOptions.mode);
                if (has && !standard) {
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

    @Override
    public void onActivityResultFragment(int requestCode, int resultCode, Intent data) {
        if (resultCode != Activity.RESULT_OK || data == null || data.getData() == null || requestCode != SofntThemeFiles.REQ_WALLPAPER) {
            return;
        }
        final Context context = getParentActivity();
        if (context == null) {
            return;
        }
        SofntImagePicker.read(context, data.getData(), bytes -> {
            SofntFTheme.Variant v = SofntThemeSession.variant();
            if (bytes != null && SofntThemeEdit.setWallpaper(v, bytes)) {
                SofntThemeSession.markDirty();
                refresh();
            } else {
                Toast.makeText(context, str(R.string.SofntThBadPicture), Toast.LENGTH_LONG).show();
            }
        });
    }
}
