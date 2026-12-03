package com.sofnt.messenger.ui;

import com.sofnt.messenger.menu.SofntMenuTree;

/**
 * Entry of the SoFntGram settings: the list of the main categories. Everything below it is in SofntMenuActivity (levels)
 * and SofntSectionActivity (screens with working settings). The class keeps its name because Telegram's settings open it by that name.
 */
public class SofntSettingsActivity extends SofntMenuActivity {
    public SofntSettingsActivity() {
        super(SofntMenuTree.root());
    }
}
