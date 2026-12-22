package com.sofnt.messenger.appearance;

import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.widget.Toast;

import com.exteragram.messenger.appicons.AppIcon;
import com.exteragram.messenger.appicons.AppIconController;
import com.sofnt.messenger.SofntConfig;
import com.sofnt.messenger.SofntKeys;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;

/** Every built-in pair has a stable manifest alias. Only the enabled aliases require a Binder write. */
public final class LauncherPack {
    private LauncherPack() {}

    public static String id(int name, int icon) {
        return "sf_pack_" + name + "_" + icon;
    }

    public static List<AppIcon> expand(AppIcon[] base) {
        List<AppIcon> all = new ArrayList<>(Arrays.asList(base));
        for (int n = 0; n < IconCatalog.NAMES.length; n++) {
            for (int i = 0; i < IconCatalog.ICONS.length; i++) {
                all.add(AppIcon.of(id(n, i), IconCatalog.PREFIX + n + "_" + i, "always", 0,
                        IconCatalog.TITLES[i], 0, null, 0, null, null, IconCatalog.BG[i], false,
                        IconCatalog.FG[i], IconCatalog.MONO[i]));
            }
        }
        return all;
    }

    // The exteraGram selector needs one row per design, not one per name.
    public static boolean visible(AppIcon icon) {
        return !icon.component.startsWith(IconCatalog.PREFIX) ||
                icon.id.startsWith("sf_pack_" + Math.max(0, SofntConfig.getInt(SofntKeys.APP_NAME_INDEX)) + "_");
    }

    /** Both settings screens use AppIconController.setIcon. Startup repairs do not overwrite custom shortcuts. */
    public static void onChoice(AppIcon choice) {
        int name = 0, icon = 0;
        if (choice.component.startsWith(IconCatalog.PREFIX)) {
            String[] pair = choice.component.substring(IconCatalog.PREFIX.length()).split("_");
            name = Integer.parseInt(pair[0]);
            icon = Integer.parseInt(pair[1]) + 1;
        }
        if (name != SofntConfig.getInt(SofntKeys.APP_NAME_INDEX)) SofntConfig.put(SofntKeys.APP_NAME_INDEX, name);
        if (icon != SofntConfig.getInt(SofntKeys.APP_ICON_INDEX)) SofntConfig.put(SofntKeys.APP_ICON_INDEX, icon);
    }

    public static List<AppIcon> active(Context context, List<AppIcon> all) {
        Intent intent = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                .setPackage(context.getPackageName());
        HashSet<String> names = new HashSet<>();
        for (ResolveInfo r : context.getPackageManager().queryIntentActivities(intent, 0)) {
            if (r.activityInfo != null) names.add(r.activityInfo.name);
        }
        List<AppIcon> found = new ArrayList<>();
        for (AppIcon icon : all) if (names.contains(icon.component)) found.add(icon);
        return found;
    }

    private static void remember(Context context, AppIcon icon) {
        context.getSharedPreferences("sofnt_launcher", 0).edit().putString("selected", icon.id).apply();
    }

    public static AppIcon remembered(AppIcon fallback) {
        String id = ApplicationLoader.applicationContext.getSharedPreferences("sofnt_launcher", 0)
                .getString("selected", "");
        AppIcon saved = AppIconController.findById(id);
        return saved == null ? fallback : saved;
    }

    private static void replace(Context context, List<AppIcon> all, AppIcon target) {
        List<AppIcon> old = active(context, all);
        PackageManager pm = context.getPackageManager();
        if (target != null && !old.contains(target)) {
            pm.setComponentEnabledSetting(target.getComponentName(context),
                    PackageManager.COMPONENT_ENABLED_STATE_ENABLED, PackageManager.DONT_KILL_APP);
        }
        for (AppIcon other : old) {
            if (target == null || !other.id.equals(target.id)) pm.setComponentEnabledSetting(other.getComponentName(context),
                    PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP);
        }
    }

    public static synchronized boolean select(Context context, AppIcon icon, List<AppIcon> all) {
        try {
            if (!SofntConfig.getBoolean(SofntKeys.HIDE_ICON_HIDDEN)) replace(context, all, icon);
            remember(context, icon);
            return true;
        } catch (RuntimeException failed) {
            error(context);
            return false;
        }
    }

    public static synchronized void setVisible(Context context, boolean visible) {
        try {
            AppIcon current = AppIconController.getSelectedIcon();
            remember(context, current);
            replace(context, AppIconController.getAllIcons(), visible ? current : null);
            SofntConfig.put(SofntKeys.HIDE_ICON_HIDDEN, !visible);
        } catch (RuntimeException failed) {
            error(context);
        }
    }

    private static void error(Context context) {
        AndroidUtilities.runOnUIThread(() -> Toast.makeText(context,
                LocaleController.getString(R.string.SofntLookLauncherError), Toast.LENGTH_LONG).show());
    }
}
