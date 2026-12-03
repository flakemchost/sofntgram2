package com.sofnt.messenger.filter;

import android.app.Activity;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.Paint;
import android.view.View;

import com.sofnt.messenger.SofntConfig;
import com.sofnt.messenger.SofntKeys;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.NotificationCenter;
import org.telegram.ui.ActionBar.Theme;

import java.lang.ref.WeakReference;

/**
 * Black and white filter (Design -> Color filter). It draws the whole window of the main activity through a colour matrix.
 * The matrix is different for the dark and the light theme (see SofntBwMatrix) and is switched when the theme changes.
 * Other windows (dialogs, pop-ups, the media viewer) are not touched.
 */
public final class SofntColorFilter implements NotificationCenter.NotificationCenterDelegate {

    private static SofntColorFilter instance;
    private static WeakReference<Activity> activityRef = new WeakReference<>(null);

    private SofntColorFilter() {}

    /** Called from LaunchActivity.onResume. */
    public static void install(Activity activity) {
        activityRef = new WeakReference<>(activity);
        if (instance == null) {
            instance = new SofntColorFilter();
            NotificationCenter.getGlobalInstance().addObserver(instance, NotificationCenter.didSetNewTheme);
            NotificationCenter.getGlobalInstance().addObserver(instance, NotificationCenter.sofntConfigChanged);
        }
        apply();
    }

    public static void refresh() {
        apply();
    }

    private static void apply() {
        Activity activity = activityRef.get();
        if (activity == null || activity.getWindow() == null) {
            return;
        }
        View decor = activity.getWindow().getDecorView();
        if (SofntConfig.getBoolean(SofntKeys.COLOR_FILTER_BW)) {
            Paint paint = new Paint();
            paint.setColorFilter(new ColorMatrixColorFilter(SofntBwMatrix.build(Theme.isCurrentThemeDark())));
            decor.setLayerType(View.LAYER_TYPE_HARDWARE, paint);
        } else if (decor.getLayerType() != View.LAYER_TYPE_NONE) {
            decor.setLayerType(View.LAYER_TYPE_NONE, null);
        }
    }

    @Override
    public void didReceivedNotification(int id, int account, Object... args) {
        if (id == NotificationCenter.didSetNewTheme || id == NotificationCenter.sofntConfigChanged) {
            AndroidUtilities.runOnUIThread(SofntColorFilter::apply);
        }
    }
}
