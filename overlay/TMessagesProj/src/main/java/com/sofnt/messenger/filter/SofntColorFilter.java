package com.sofnt.messenger.filter;

import android.app.Activity;
import android.graphics.ColorMatrixColorFilter;
import android.widget.ImageView;

import com.sofnt.messenger.SofntConfig;
import com.sofnt.messenger.SofntKeys;

import org.telegram.ui.ActionBar.Theme;

/**
 * Black and white icons of the SoFntGram settings (Design -> Color filter).
 * Only the icons of the settings menu are touched: the matrix (SofntBwMatrix) is put on those ImageViews,
 * different for the dark and the light theme. The rest of the app is not filtered.
 */
public final class SofntColorFilter {
    private SofntColorFilter() {}

    /** Kept because LaunchActivity.onResume still calls it (prepare.py); the whole-window filter was removed, nothing to do here. */
    public static void install(Activity activity) {
    }

    public static void refresh() {
    }

    public static void applyToIcon(ImageView icon) {
        if (SofntConfig.getBoolean(SofntKeys.COLOR_FILTER_BW)) {
            icon.setColorFilter(new ColorMatrixColorFilter(SofntBwMatrix.build(Theme.isCurrentThemeDark())));
        } else {
            icon.clearColorFilter();
        }
    }
}
