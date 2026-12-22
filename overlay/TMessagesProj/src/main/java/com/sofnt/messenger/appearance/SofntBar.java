package com.sofnt.messenger.appearance;

import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.view.View;
import android.view.ViewTreeObserver;
import android.view.WindowInsets;

import com.sofnt.messenger.SofntConfig;
import com.sofnt.messenger.SofntKeys;
import org.telegram.messenger.R;
import org.telegram.ui.LaunchActivity;

/** Paint only the status inset. The overlay takes no touches and never changes content layout. */
public final class SofntBar implements ViewTreeObserver.OnPreDrawListener {
    private final View decor;
    private final GradientDrawable strip = new GradientDrawable();
    private String raw;
    private BarStyle style;
    private boolean shown;

    private SofntBar(View view) {
        decor = view;
        strip.setOrientation(GradientDrawable.Orientation.LEFT_RIGHT);
        decor.getViewTreeObserver().addOnPreDrawListener(this);
    }

    private static SofntBar get(LaunchActivity activity) {
        View decor = activity.getWindow().getDecorView();
        SofntBar bar = (SofntBar) decor.getTag(R.id.sofnt_bar_style);
        if (bar == null) {
            bar = new SofntBar(decor);
            decor.setTag(R.id.sofnt_bar_style, bar);
        }
        String value = SofntConfig.getString(SofntKeys.STATUS_BAR_JSON);
        if (!value.equals(bar.raw)) {
            bar.raw = value;
            bar.style = BarStyle.parse(value);
            BarStyle s = bar.style;
            bar.strip.setColors(new int[]{s.first, s.mode == BarStyle.GRADIENT ? s.second : s.first});
            bar.decor.invalidate();
        }
        return bar;
    }

    public static boolean darkIcons(LaunchActivity activity, boolean fallback) {
        return get(activity).style.dark(fallback);
    }

    public static void refresh(LaunchActivity activity) {
        get(activity);
        activity.checkSystemBarColors(true, true, false);
    }

    @Override public boolean onPreDraw() {
        int h = 0;
        if (style.mode != BarStyle.STOCK && decor.getWidth() > 0) {
            WindowInsets insets = decor.getRootWindowInsets();
            if (insets != null) {
                if (Build.VERSION.SDK_INT >= 30) h = insets.getInsets(WindowInsets.Type.statusBars()).top;
                else if ((decor.getSystemUiVisibility() & View.SYSTEM_UI_FLAG_FULLSCREEN) == 0)
                    h = insets.getSystemWindowInsetTop();
            }
        }
        if (h > 0) {
            strip.setBounds(0, 0, decor.getWidth(), h);
            if (!shown) decor.getOverlay().add(strip);
        } else if (shown) decor.getOverlay().remove(strip);
        shown = h > 0;
        return true;
    }
}
