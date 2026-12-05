package com.sofnt.messenger.theme;

import java.util.ArrayList;
import java.util.List;

/**
 * FR-50: the list behind the layers screen: one base theme and up to 4 themes on top, each of which can be switched off or moved.
 * The merge itself is SofntThemeLogic.layer (the existing mechanism); this class only decides which layers go into it and in what order.
 */
public final class SofntLayerStack {
    public static final int MAX_LAYERS = 4;

    public static final class Layer {
        public final SofntFTheme.Theme theme;
        public boolean enabled = true;

        Layer(SofntFTheme.Theme theme) {
            this.theme = theme;
        }
    }

    private SofntFTheme.Theme base;
    private final List<Layer> layers = new ArrayList<>();

    public SofntFTheme.Theme base() {
        return base;
    }

    /** A new base. The layers stay (they are put on top of the new base). */
    public void setBase(SofntFTheme.Theme theme) {
        base = theme;
    }

    public List<Layer> layers() {
        return layers;
    }

    public boolean add(SofntFTheme.Theme theme) {
        if (theme == null || layers.size() >= MAX_LAYERS) {
            return false;
        }
        layers.add(new Layer(theme));
        return true;
    }

    public boolean remove(int index) {
        if (index < 0 || index >= layers.size()) {
            return false;
        }
        layers.remove(index);
        return true;
    }

    public boolean move(int from, int to) {
        if (from < 0 || to < 0 || from >= layers.size() || to >= layers.size() || from == to) {
            return false;
        }
        layers.add(to, layers.remove(from));
        return true;
    }

    public void setEnabled(int index, boolean enabled) {
        if (index >= 0 && index < layers.size()) {
            layers.get(index).enabled = enabled;
        }
    }

    public int enabledCount() {
        int n = 0;
        for (Layer l : layers) {
            if (l.enabled) {
                n++;
            }
        }
        return n;
    }

    /** The result: base + enabled layers in order, by SofntThemeLogic.layer. Null without a base. The base itself is not changed. */
    public SofntFTheme.Theme compose() {
        if (base == null) {
            return null;
        }
        List<SofntFTheme.Theme> on = new ArrayList<>();
        for (Layer l : layers) {
            if (l.enabled) {
                on.add(l.theme);
            }
        }
        return SofntThemeLogic.layer(base, on.toArray(new SofntFTheme.Theme[0]));
    }
}
