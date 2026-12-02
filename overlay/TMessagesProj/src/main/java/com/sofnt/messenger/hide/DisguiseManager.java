package com.sofnt.messenger.hide;

import android.app.Activity;
import android.app.ActivityManager;
import android.app.Application;
import android.app.Notification;
import android.appwidget.AppWidgetManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.drawable.Drawable;
import android.os.Bundle;

import androidx.core.app.NotificationManagerCompat;

import com.sofnt.messenger.SofntConfig;
import com.sofnt.messenger.SofntKeys;

import com.exteragram.messenger.appicons.AppIcon;
import com.exteragram.messenger.appicons.AppIconController;

import org.telegram.messenger.ApplicationLoader;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Random;

/**
 * "Hide" mode (FR-73): the app pretends to be another application installed on the phone.
 * It changes what other people can see: the name and picture in the list of recent apps, the name,
 * picture and text of notifications, and (optionally) the launcher icon through a pinned shortcut.
 * It does not change anything inside Telegram and sends nothing anywhere.
 */
public final class DisguiseManager {

    public static final class App {
        public final String pkg;
        public final String label;

        App(String pkg, String label) {
            this.pkg = pkg;
            this.label = label;
        }
    }

    private static final String[] FORK_PACKAGE_PREFIXES = {
            "org.telegram", "com.sofnt", "com.exteragram", "com.radolyn", "ir.ilmili", "it.owlgram", "app.nicegram", "org.thunderdog",
            "tw.nekomimi", "nekox", "org.aka", "uz.unnarsx", "com.imessenger", "org.forkclient", "xyz.nextalone", "me.ayu", "com.tgx", "org.plusmessenger"
    };
    private static final String[] FORK_LABEL_PARTS = {"telegram", "nekogram", "exteragram", "ayugram", "owlgram", "nicegram", "sofntgram", "plus messenger", "turrit", "imessenger"};

    private DisguiseManager() {}

    public static boolean isEnabled() {
        return SofntConfig.getBoolean(SofntKeys.HIDE_ENABLED);
    }

    /** Ordinary installed apps with a launcher icon, without system apps and without Telegram and its forks. */
    public static List<App> candidates(Context context) {
        PackageManager pm = context.getPackageManager();
        List<App> out = new ArrayList<>();
        for (ApplicationInfo ai : pm.getInstalledApplications(0)) {
            if ((ai.flags & (ApplicationInfo.FLAG_SYSTEM | ApplicationInfo.FLAG_UPDATED_SYSTEM_APP)) != 0) {
                continue;
            }
            if (ai.packageName.equals(context.getPackageName()) || isFork(ai.packageName) || pm.getLaunchIntentForPackage(ai.packageName) == null) {
                continue;
            }
            CharSequence label = pm.getApplicationLabel(ai);
            if (label == null || isForkLabel(label.toString())) {
                continue;
            }
            out.add(new App(ai.packageName, label.toString()));
        }
        Collections.sort(out, (a, b) -> a.label.compareToIgnoreCase(b.label));
        return out;
    }

    private static boolean isFork(String pkg) {
        String p = pkg.toLowerCase(Locale.ROOT);
        for (String prefix : FORK_PACKAGE_PREFIXES) {
            if (p.startsWith(prefix.toLowerCase(Locale.ROOT))) {
                return true;
            }
        }
        return p.contains("telegram") || p.contains("nekogram");
    }

    private static boolean isForkLabel(String label) {
        String l = label.toLowerCase(Locale.ROOT);
        for (String part : FORK_LABEL_PARTS) {
            if (l.contains(part)) {
                return true;
            }
        }
        return false;
    }

    public static App random(Context context) {
        List<App> list = candidates(context);
        return list.isEmpty() ? null : list.get(new Random().nextInt(list.size()));
    }

    /** The chosen app if it is still installed, otherwise null. */
    public static App current(Context context) {
        String pkg = SofntConfig.getString(SofntKeys.HIDE_PACKAGE);
        if (pkg == null || pkg.isEmpty()) {
            return null;
        }
        try {
            PackageManager pm = context.getPackageManager();
            CharSequence label = pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0));
            return new App(pkg, label.toString());
        } catch (PackageManager.NameNotFoundException e) {
            return null;
        }
    }

    public static void choose(App app) {
        SofntConfig.put(SofntKeys.HIDE_PACKAGE, app == null ? "" : app.pkg);
        SofntConfig.put(SofntKeys.HIDE_LABEL, app == null ? "" : app.label);
        updateWidgets(ApplicationLoader.applicationContext);
    }

    public static Drawable icon(Context context, App app) {
        try {
            return context.getPackageManager().getApplicationIcon(app.pkg);
        } catch (Throwable t) {
            return null;
        }
    }

    public static Bitmap bitmap(Drawable d, int size) {
        if (d == null) {
            return null;
        }
        Bitmap b = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        d.setBounds(0, 0, size, size);
        d.draw(c);
        return b;
    }

    // ------------------------------------------------------------- recent apps list

    public static void install(Application application) {
        application.registerActivityLifecycleCallbacks(new Application.ActivityLifecycleCallbacks() {
            @Override
            public void onActivityResumed(Activity activity) {
                healOnce(activity);
                applyToActivity(activity);
            }

            @Override public void onActivityCreated(Activity a, Bundle b) {}
            @Override public void onActivityStarted(Activity a) {}
            @Override public void onActivityPaused(Activity a) {}
            @Override public void onActivityStopped(Activity a) {}
            @Override public void onActivitySaveInstanceState(Activity a, Bundle b) {}
            @Override public void onActivityDestroyed(Activity a) {}
        });
    }

    /** Name and picture of the app in the list of recent apps. */
    public static void applyToActivity(Activity activity) {
        try {
            if (!isEnabled()) {
                return;
            }
            App app = current(activity);
            if (app == null) {
                return;
            }
            Bitmap icon = bitmap(icon(activity, app), 128);
            activity.setTaskDescription(new ActivityManager.TaskDescription(app.label, icon));
        } catch (Throwable ignore) {
            // disguise is best effort, it must never break the app
        }
    }

    // ------------------------------------------------------------- notifications

    public static void notify(NotificationManagerCompat manager, int id, Notification n) {
        manager.notify(id, disguise(n));
    }

    public static void notify(NotificationManagerCompat manager, String tag, int id, Notification n) {
        manager.notify(tag, id, disguise(n));
    }

    /** Title, text and picture of a notification become those of the chosen app; nothing of the real message is left. */
    static Notification disguise(Notification n) {
        if (n == null || !isEnabled()) {
            return n;
        }
        try {
            Context context = ApplicationLoader.applicationContext;
            App app = current(context);
            Bundle ex = n.extras;
            if (app == null || ex == null) {
                return n;
            }
            ex.putCharSequence(Notification.EXTRA_TITLE, app.label);
            ex.putCharSequence(Notification.EXTRA_TEXT, "ru".equals(Locale.getDefault().getLanguage()) ? "Новое уведомление" : "New notification");
            ex.remove(Notification.EXTRA_BIG_TEXT);
            ex.remove(Notification.EXTRA_TEXT_LINES);
            ex.remove(Notification.EXTRA_SUB_TEXT);
            ex.remove(Notification.EXTRA_SUMMARY_TEXT);
            ex.remove(Notification.EXTRA_MESSAGES);
            ex.remove(Notification.EXTRA_HISTORIC_MESSAGES);
            ex.remove(Notification.EXTRA_TEMPLATE);
            ex.remove(Notification.EXTRA_CONVERSATION_TITLE);
            ex.putString("android.substName", app.label);
            Bitmap icon = bitmap(icon(context, app), 192);
            if (icon != null) {
                ex.putParcelable(Notification.EXTRA_LARGE_ICON, icon);
            }
            n.actions = null;
            n.tickerText = null;
        } catch (Throwable ignore) {
            // best effort
        }
        return n;
    }

    // ------------------------------------------------------------- launcher

    /** Asks the system to put the launch widget on the home screen. */
    public static boolean requestPinWidget(Context context) {
        try {
            AppWidgetManager manager = AppWidgetManager.getInstance(context);
            if (!manager.isRequestPinAppWidgetSupported()) {
                return false;
            }
            return manager.requestPinAppWidget(new ComponentName(context, SofntLaunchWidget.class), null, null);
        } catch (Throwable t) {
            return false;
        }
    }

    public static boolean hasWidget(Context context) {
        try {
            AppWidgetManager manager = AppWidgetManager.getInstance(context);
            return manager.getAppWidgetIds(new ComponentName(context, SofntLaunchWidget.class)).length > 0;
        } catch (Throwable t) {
            return false;
        }
    }

    /** Redraws the widgets: they show the picture of the chosen app. */
    public static void updateWidgets(Context context) {
        try {
            AppWidgetManager manager = AppWidgetManager.getInstance(context);
            int[] ids = manager.getAppWidgetIds(new ComponentName(context, SofntLaunchWidget.class));
            if (ids.length > 0) {
                manager.updateAppWidget(ids, SofntLaunchWidget.build(context));
            }
        } catch (Throwable ignore) {
            // best effort
        }
    }

    private static boolean healed;

    /** If the icon is switched off but there is no widget to open the app, the icon comes back. */
    private static void healOnce(Context context) {
        if (healed) {
            return;
        }
        healed = true;
        try {
            if (SofntConfig.getBoolean(SofntKeys.HIDE_ICON_HIDDEN) && !hasWidget(context)) {
                setLauncherIconVisible(context, true);
            }
        } catch (Throwable ignore) {
            // best effort
        }
    }

    /** Hides or shows the real launcher icon. Hide only after the disguise shortcut is on the home screen. */
    public static void setLauncherIconVisible(Context context, boolean visible) {
        PackageManager pm = context.getPackageManager();
        // exteraGram keeps every launcher icon as an activity-alias described by AppIconController: all of them go off to hide
        // the icon, and the one the user had chosen (the default when unknown) comes back
        final AppIcon back = visible ? AppIconController.getSelectedIcon() : null;
        for (AppIcon icon : AppIconController.getAllIcons()) {
            boolean wanted = visible && icon == back;
            try {
                pm.setComponentEnabledSetting(icon.getComponentName(context), wanted ? PackageManager.COMPONENT_ENABLED_STATE_ENABLED : PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP);
            } catch (Throwable ignore) {
                // an alias that does not exist in this build
            }
        }
        SofntConfig.put(SofntKeys.HIDE_ICON_HIDDEN, !visible);
    }
}
