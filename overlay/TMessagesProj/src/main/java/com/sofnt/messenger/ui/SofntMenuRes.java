package com.sofnt.messenger.ui;

import android.content.Context;

import com.sofnt.messenger.menu.SofntMenuNode;

import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;

/** Looks up the strings and icons of the settings structure by name (kept from shrinking by res/raw/sofnt_keep.xml). */
final class SofntMenuRes {
    private SofntMenuRes() {}

    private static int id(Context context, String name, String type) {
        return name == null ? 0 : context.getResources().getIdentifier(name, type, context.getPackageName());
    }

    static String title(Context context, SofntMenuNode node) {
        if (node == null) {
            return LocaleController.getString(R.string.SofntSettings);
        }
        int res = id(context, node.titleResName(), "string");
        return res == 0 ? node.key : LocaleController.getString(res);
    }

    static String desc(Context context, SofntMenuNode node) {
        int res = id(context, node.descResName(), "string");
        return res == 0 ? "" : LocaleController.getString(res);
    }

    /** Drawable id, 0 when the icon is missing (the row then simply has no icon, nothing breaks). */
    static int icon(Context context, SofntMenuNode node) {
        return id(context, node.iconName(), "drawable");
    }
}
