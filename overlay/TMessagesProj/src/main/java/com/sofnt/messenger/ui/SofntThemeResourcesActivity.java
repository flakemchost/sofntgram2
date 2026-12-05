package com.sofnt.messenger.ui;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.widget.ImageView;
import android.widget.Toast;

import com.sofnt.messenger.theme.SofntFTheme;
import com.sofnt.messenger.theme.SofntThemeEdit;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.R;

import java.util.Locale;

/**
 * FR-50: what else a theme carries. Wallpapers (one per variant, applied) and pictures of the theme (png, jpg, webp; stored in the .ftheme; a picture can
 * be made a wallpaper). Icons, fonts, sounds and patterns are shown as unavailable with the reason: Telegram has no place where a theme could replace
 * them, and a file that is stored but never used would only look like a feature.
 */
public class SofntThemeResourcesActivity extends SofntRowsActivity {

    private String replaceId;

    @Override
    protected String screenTitle() {
        return str(R.string.SofntThResources);
    }

    @Override
    protected void build() {
        final SofntFTheme.Theme theme = SofntThemeSession.theme();
        header(str(R.string.SofntThWallpaper));
        for (SofntFTheme.Variant v : theme.variants) {
            final SofntFTheme.Variant vv = v;
            String value = v.wallpaper != null ? v.wallpaperExt + " · " + kb(v.wallpaper.length) : SofntThemeEdit.gradientOf(v, "chat_wallpaper") != null ? str(R.string.SofntThWpSourceGradient) : str(R.string.SofntThStandard);
            row(v.name, value, () -> {
                SofntThemeSession.select(vv.id);
                presentFragment(new SofntThemeWallpaperActivity());
            });
        }
        shadow();
        header(str(R.string.SofntThPictures));
        for (SofntFTheme.Image im : theme.images) {
            final SofntFTheme.Image image = im;
            row(im.id, im.ext + " · " + kb(im.data.length), () -> menu(theme, image));
        }
        if (theme.images.size() < SofntFTheme.MAX_IMAGES) {
            row(str(R.string.SofntThPictureAdd), theme.images.size() + " / " + SofntFTheme.MAX_IMAGES, () -> SofntImagePicker.pick(this, SofntThemeFiles.REQ_RESOURCE_IMAGE));
        }
        info(str(R.string.SofntThPicturesInfo));
        shadow();
        header(str(R.string.SofntThUnavailableHeader));
        unavailable(R.string.SofntThIcons, R.string.SofntThIconsWhy);
        unavailable(R.string.SofntThFonts, R.string.SofntThFontsWhy);
        unavailable(R.string.SofntThSounds, R.string.SofntThSoundsWhy);
        unavailable(R.string.SofntThPatterns, R.string.SofntThPatternsWhy);
    }

    private void unavailable(int title, int why) {
        row(str(title), str(R.string.SofntThUnavailable), () -> {
            Context c = getParentActivity();
            if (c != null) {
                showDialog(new org.telegram.ui.ActionBar.AlertDialog.Builder(c, getResourceProvider()).setTitle(str(title)).setMessage(str(why))
                        .setPositiveButton(str(R.string.OK), null).create());
            }
        });
    }

    private String kb(int bytes) {
        return bytes >= 1024 * 1024 ? String.format(Locale.US, "%.1f MB", bytes / 1048576f) : Math.max(1, bytes / 1024) + " KB";
    }

    private void menu(SofntFTheme.Theme theme, SofntFTheme.Image im) {
        CharSequence[] items = {str(R.string.SofntThPictureView), str(R.string.SofntThPictureReplace), str(R.string.SofntThPictureAsWallpaper), str(R.string.SofntThDelete)};
        SofntThemeDialogs.list(this, im.id, items, which -> {
            if (which == 0) {
                show(im.data);
            } else if (which == 1) {
                replaceId = im.id;
                SofntImagePicker.pick(this, SofntThemeFiles.REQ_RESOURCE_REPLACE);
            } else if (which == 2) {
                if (SofntThemeEdit.setWallpaper(SofntThemeSession.variant(), im.data)) {
                    SofntThemeSession.markDirty();
                    Context c = getParentActivity();
                    if (c != null) {
                        Toast.makeText(c, str(R.string.SofntThPictureSetWallpaper), Toast.LENGTH_SHORT).show();
                    }
                }
            } else {
                SofntThemeDialogs.confirm(this, im.id, str(R.string.SofntThPictureDeleteAsk), str(R.string.SofntThDelete), () -> {
                    SofntThemeEdit.removeImage(theme, im.id);
                    SofntThemeSession.markDirty();
                    refresh();
                });
            }
        });
    }

    private void show(byte[] data) {
        Context c = getParentActivity();
        if (c == null) {
            return;
        }
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inSampleSize = 2;
        Bitmap bmp = BitmapFactory.decodeByteArray(data, 0, data.length, o);
        if (bmp == null) {
            Toast.makeText(c, str(R.string.SofntThBadPicture), Toast.LENGTH_LONG).show();
            return;
        }
        ImageView iv = new ImageView(c);
        iv.setImageBitmap(bmp);
        iv.setAdjustViewBounds(true);
        iv.setPadding(AndroidUtilities.dp(8), AndroidUtilities.dp(8), AndroidUtilities.dp(8), AndroidUtilities.dp(8));
        showDialog(new org.telegram.ui.ActionBar.AlertDialog.Builder(c, getResourceProvider()).setView(iv).setPositiveButton(str(R.string.OK), null).create());
    }

    @Override
    public void onActivityResultFragment(int requestCode, int resultCode, Intent data) {
        if (resultCode != Activity.RESULT_OK || data == null || data.getData() == null) {
            return;
        }
        final Context context = getParentActivity();
        if (context == null) {
            return;
        }
        final boolean replace = requestCode == SofntThemeFiles.REQ_RESOURCE_REPLACE;
        if (!replace && requestCode != SofntThemeFiles.REQ_RESOURCE_IMAGE) {
            return;
        }
        SofntImagePicker.read(context, data.getData(), bytes -> {
            SofntFTheme.Theme theme = SofntThemeSession.theme();
            boolean ok = bytes != null && (replace ? SofntThemeEdit.replaceImage(theme, replaceId, bytes) : SofntThemeEdit.addImage(theme, bytes) != null);
            if (ok) {
                SofntThemeSession.markDirty();
                refresh();
            } else {
                Toast.makeText(context, str(R.string.SofntThBadPicture), Toast.LENGTH_LONG).show();
            }
        });
    }
}
