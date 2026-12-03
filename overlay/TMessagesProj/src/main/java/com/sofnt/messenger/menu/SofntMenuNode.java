package com.sofnt.messenger.menu;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** One entry of the settings structure (see SofntMenuTree). */
public final class SofntMenuNode {
    /** "profile" for a category, "profile.gifts" for a subcategory. */
    public final String key;
    /** Name of the drawable, null = the icon of the parent. */
    private final String icon;
    /** Id of the screen with working settings (SofntSectionActivity), null = the screen is empty for now. */
    public final String section;

    private final List<SofntMenuNode> children = new ArrayList<>();
    private SofntMenuNode parent;

    SofntMenuNode(String key, String icon, String section) {
        this.key = key;
        this.icon = icon;
        this.section = section;
    }

    void add(SofntMenuNode child) {
        children.add(child);
        child.parent = this;
    }

    public List<SofntMenuNode> children() {
        return Collections.unmodifiableList(children);
    }

    public SofntMenuNode parent() {
        return parent;
    }

    /** Own icon, or the icon of the closest parent that has one. */
    public String iconName() {
        for (SofntMenuNode n = this; n != null; n = n.parent) {
            if (n.icon != null) {
                return n.icon;
            }
        }
        return null;
    }

    public String titleResName() {
        return "sofnt_menu_" + key.replace('.', '_') + "_title";
    }

    public String descResName() {
        return "sofnt_menu_" + key.replace('.', '_') + "_desc";
    }
}
