package com.sofnt.messenger.ui;

import android.content.Context;
import android.widget.Toast;

import com.sofnt.messenger.theme.SofntColorKeys;
import com.sofnt.messenger.theme.SofntContrast;
import com.sofnt.messenger.theme.SofntFTheme;
import com.sofnt.messenger.theme.SofntThemeEdit;

import org.telegram.messenger.R;

import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * FR-50: colors. First the nine groups (main, panels, text, buttons, chats, messages, links, dividers, helpers), then the keys of a group with search.
 * A color opens the color dialog (picker, HEX, RGB, before and now, live picture, 4.5:1 warning with a fix). A key can be reset, and so can a group.
 */
public class SofntThemeColorsActivity extends SofntRowsActivity {

    private final String group;
    private String query = "";
    private boolean searching;
    private SofntThemePreviewView preview;

    /** @param group null = the list of groups */
    public SofntThemeColorsActivity(String group) {
        this.group = group;
    }

    /** the list over all groups, filtered */
    SofntThemeColorsActivity(String group, String query) {
        this.group = group;
        this.query = query == null ? "" : query;
        this.searching = true;
    }

    @Override
    protected String screenTitle() {
        return group == null ? str(R.string.SofntThColors) : groupTitle(group);
    }

    private String groupTitle(String g) {
        switch (g) {
            case SofntColorKeys.MAIN: return str(R.string.SofntThGroupMain);
            case SofntColorKeys.PANELS: return str(R.string.SofntThGroupPanels);
            case SofntColorKeys.TEXT: return str(R.string.SofntThGroupText);
            case SofntColorKeys.BUTTONS: return str(R.string.SofntThGroupButtons);
            case SofntColorKeys.CHATS: return str(R.string.SofntThGroupChats);
            case SofntColorKeys.MESSAGES: return str(R.string.SofntThGroupMessages);
            case SofntColorKeys.LINKS: return str(R.string.SofntThGroupLinks);
            case SofntColorKeys.DIVIDERS: return str(R.string.SofntThGroupDividers);
            default: return str(R.string.SofntThGroupHelpers);
        }
    }

    @Override
    protected void build() {
        final SofntFTheme.Variant v = SofntThemeSession.variant();
        Context context = getParentActivity();
        if (context != null) {
            if (preview == null) {
                preview = new SofntThemePreviewView(context);
            }
            preview.setVariant(v);
        }
        if (group == null && query.isEmpty()) {
            buildGroups(v);
        } else {
            buildKeys(v);
        }
    }

    private void buildGroups(SofntFTheme.Variant v) {
        header(v.name + " · " + SofntThemeFiles.modeName(v.mode));
        row(str(R.string.SofntThSearchKey), "", this::askSearch);
        List<SofntContrast.Issue> issues = SofntThemeEdit.contrastIssues(v);
        if (!issues.isEmpty()) {
            row(str(R.string.SofntThContrastIssues), String.valueOf(issues.size()), () ->
                    SofntThemeDialogs.confirm(this, str(R.string.SofntThContrastIssues), contrastText(issues), str(R.string.SofntThContrastFixAll), () -> {
                        SofntThemeEdit.fixContrast(v, issues);
                        SofntThemeSession.markDirty();
                        refresh();
                    }));
        }
        shadow();
        Map<String, Integer> counts = SofntColorKeys.counts();
        for (String g : SofntColorKeys.GROUPS) {
            final String gg = g;
            int manual = SofntThemeEdit.manualCount(v, g);
            row(groupTitle(g), counts.get(g) + (manual > 0 ? " · ✎ " + manual : ""), () -> presentFragment(new SofntThemeColorsActivity(gg)));
        }
        info(str(R.string.SofntThColorsInfo));
    }

    private String contrastText(List<SofntContrast.Issue> issues) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < issues.size() && i < 8; i++) {
            SofntContrast.Issue x = issues.get(i);
            sb.append(String.format(Locale.US, "%s: %.1f (%.1f)\n", x.textKey, x.ratio, x.limit));
        }
        return sb.toString().trim();
    }

    private void buildKeys(SofntFTheme.Variant v) {
        view(preview);
        shadow();
        row(str(R.string.SofntThSearchKey), query.isEmpty() ? "" : query, this::askSearch);
        if (group != null) {
            int manual = SofntThemeEdit.manualCount(v, group);
            if (manual > 0) {
                row(str(R.string.SofntThResetGroup), String.valueOf(manual), () ->
                        SofntThemeDialogs.confirm(this, groupTitle(group), str(R.string.SofntThResetGroupAsk), str(R.string.SofntReset), () -> {
                            SofntThemeEdit.resetGroup(v, group);
                            SofntThemeSession.markDirty();
                            refresh();
                        }));
            }
        }
        shadow();
        final Map<String, Integer> full = SofntFTheme.resolveFull(v, true);
        List<String> keys = SofntColorKeys.keys(group, query);
        if (keys.isEmpty()) {
            info(str(R.string.SofntThNothingFound));
            return;
        }
        for (String key : keys) {
            Integer c = full.get(key);
            final String k = key;
            boolean manual = v.colors.containsKey(key);
            colorRow(key, c == null ? "—" : SofntThemeDialogs.hex(c), c == null ? 0x00000000 : c, manual, () -> edit(v, k));
        }
    }

    private void askSearch() {
        SofntThemeDialogs.askText(this, str(R.string.SofntThSearchKey), query, text -> {
            query = text;
            if (group == null && !query.isEmpty() && !searching) {
                presentFragment(new SofntThemeColorsSearch(query));
                query = "";
            } else {
                refresh();
            }
        });
    }

    private void edit(SofntFTheme.Variant v, String key) {
        boolean manual = v.colors.containsKey(key);
        SofntThemeDialogs.editColor(this, key, v, argb -> {
            if (!SofntThemeEdit.setColor(v, key, argb)) {
                Context c = getParentActivity();
                if (c != null) {
                    Toast.makeText(c, str(R.string.SofntThColorLimit), Toast.LENGTH_SHORT).show();
                }
            }
            SofntThemeSession.markDirty();
            refresh();
        }, manual ? () -> {
            SofntThemeEdit.resetColor(v, key);
            SofntThemeSession.markDirty();
            refresh();
        } : null);
    }
}
