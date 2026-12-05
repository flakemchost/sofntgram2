package com.sofnt.messenger.ui;

import com.sofnt.messenger.theme.SofntFTheme;
import com.sofnt.messenger.theme.SofntThemeEdit;
import com.sofnt.messenger.theme.SofntThemeLogic;

/**
 * FR-50: the theme that the editor screens work on. One working copy, shared by all screens, and a snapshot of what is applied or stored
 * (for "original value" and "cancel"). Nothing reaches the interface until SofntThemeRuntime.applyNow is called.
 */
public final class SofntThemeSession {
    private SofntThemeSession() {}

    private static SofntFTheme.Theme working;
    private static SofntFTheme.Theme snapshot;
    private static String variantId = "";
    private static boolean dirty;

    /** The working theme (loaded on first use: the active theme of ours, else the theme on screen now). UI thread. */
    public static synchronized SofntFTheme.Theme theme() {
        ensure();
        return working;
    }

    private static void ensure() {
        if (working != null) {
            return;
        }
        SofntFTheme.Theme t = null;
        boolean ours = SofntThemeRuntime.isOursActive();
        if (ours) {
            t = SofntThemeRuntime.loadActiveCopy();
        }
        if (t == null) {
            t = SofntThemeUi.currentAsTheme();
            ours = false;
        }
        if (t == null || t.variants.isEmpty()) {
            t = SofntThemeLogic.fromAccent("SoFntGram", SofntThemeEdit.DEFAULT_ACCENT & 0xFFFFFF, null, true);
            ours = false;
        }
        working = t;
        snapshot = SofntThemeEdit.copyTheme(t);
        String id = ours ? SofntThemeRuntime.activeVariantId() : "";
        variantId = t.variant(id) != null ? id : t.variants.get(0).id;
        dirty = false;
    }

    /** The variant that the screens edit. */
    public static synchronized SofntFTheme.Variant variant() {
        ensure();
        SofntFTheme.Variant v = working.variant(variantId);
        if (v == null) {
            v = working.variants.get(0);
            variantId = v.id;
        }
        return v;
    }

    public static synchronized void select(String id) {
        ensure();
        if (working.variant(id) != null) {
            variantId = id;
        }
    }

    public static synchronized String variantId() {
        ensure();
        return variantId;
    }

    /** The variant as it was when the session started or when it was last applied. Null for a variant that is new. */
    public static synchronized SofntFTheme.Variant original() {
        ensure();
        return snapshot.variant(variantId);
    }

    public static synchronized void markDirty() {
        dirty = true;
    }

    public static synchronized boolean isDirty() {
        return dirty;
    }

    /** Puts another theme in (from a file, a new theme, layers). It counts as a change until it is applied. */
    public static synchronized void replace(SofntFTheme.Theme theme) {
        working = theme;
        snapshot = SofntThemeEdit.copyTheme(theme);
        variantId = theme.variants.get(0).id;
        dirty = true;
    }

    /** Throws the changes away: the next use loads again. */
    public static synchronized void discard() {
        working = null;
        snapshot = null;
        dirty = false;
    }

    /** After a successful apply: what is applied is the new "original". */
    public static synchronized void committed() {
        if (working != null) {
            snapshot = SofntThemeEdit.copyTheme(working);
        }
        dirty = false;
    }

    /** The applied or stored state, to reset one color to what it was. */
    public static synchronized SofntFTheme.Theme snapshot() {
        ensure();
        return snapshot;
    }
}
