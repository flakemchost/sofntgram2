package com.sofnt.messenger.ui;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import com.sofnt.messenger.SofntConfig;
import com.sofnt.messenger.SofntKeys;
import com.sofnt.messenger.theme.SofntFTheme;
import com.sofnt.messenger.theme.SofntThemeEdit;
import com.sofnt.messenger.theme.SofntThemeLogic;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.LayoutHelper;

/**
 * FR-50: Design > Themes. The theme manager: the theme that is current with a small picture of it, its variants (tap to apply, preview or edit),
 * the editors as separate screens (variants, colors, gradients, wallpaper, layers, resources, preview), the automatic switch and Reactive,
 * and the files (new from a color, open .ftheme / .attheme, save .ftheme).
 */
public class SofntThemesActivity extends SofntRowsActivity {

    private SofntThemePreviewView thumb;
    private LinearLayout card;
    private TextView cardTitle;
    private TextView cardSub;

    @Override
    protected String screenTitle() {
        return str(R.string.sofnt_menu_design_themes_title);
    }

    @Override
    protected void build() {
        final SofntFTheme.Theme theme = SofntThemeSession.theme();
        final SofntFTheme.Variant current = SofntThemeSession.variant();
        Context context = getParentActivity();
        if (context != null) {
            if (card == null) {
                card = new LinearLayout(context);
                card.setOrientation(LinearLayout.HORIZONTAL);
                card.setGravity(Gravity.CENTER_VERTICAL);
                card.setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundWhite));
                card.setPadding(AndroidUtilities.dp(16), AndroidUtilities.dp(14), AndroidUtilities.dp(16), AndroidUtilities.dp(14));
                thumb = new SofntThemePreviewView(context);
                card.addView(thumb, new LinearLayout.LayoutParams(AndroidUtilities.dp(120), LinearLayout.LayoutParams.WRAP_CONTENT));
                LinearLayout texts = new LinearLayout(context);
                texts.setOrientation(LinearLayout.VERTICAL);
                texts.setPadding(AndroidUtilities.dp(16), 0, 0, 0);
                cardTitle = new TextView(context);
                cardTitle.setTextSize(20);
                cardTitle.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText));
                cardSub = new TextView(context);
                cardSub.setTextSize(14);
                cardSub.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText));
                texts.addView(cardTitle);
                texts.addView(cardSub);
                card.addView(texts, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
            }
            thumb.setVariant(current);
            cardTitle.setText(theme.name == null || theme.name.isEmpty() ? str(R.string.SofntThemeDefaultName) : theme.name);
            cardSub.setText(current.name + " · " + SofntThemeFiles.modeName(current.mode)
                    + (SofntThemeRuntime.isOursActive() ? "" : "\n" + str(R.string.SofntThNotApplied)));
            view(card);
        }
        shadow();

        if (SofntThemeSession.isDirty()) {
            header(str(R.string.SofntThChanges));
            row(str(R.string.SofntThApply), str(R.string.SofntThApplyValue), this::applyCurrent);
            row(str(R.string.SofntThDiscard), "", () -> {
                SofntThemeSession.discard();
                refresh();
            });
            shadow();
        }

        header(str(R.string.SofntThVariantsHeader));
        for (SofntFTheme.Variant v : theme.variants) {
            boolean applied = SofntThemeRuntime.isOursActive() && v.id.equals(SofntThemeRuntime.activeVariantId());
            boolean editing = v.id.equals(current.id);
            row(v.name, SofntThemeFiles.modeName(v.mode) + (applied ? " · " + str(R.string.SofntThActive) : "") + (editing ? " ✎" : ""),
                    () -> variantMenu(v));
        }
        shadow();

        header(str(R.string.SofntThEditHeader));
        row(str(R.string.SofntThVariants), theme.variants.size() + " / " + SofntFTheme.MAX_VARIANTS, () -> presentFragment(new SofntThemeVariantsActivity()));
        row(str(R.string.SofntThColors), SofntThemeEdit.manualCount(current, null) + "", () -> presentFragment(new SofntThemeColorsActivity(null)));
        row(str(R.string.SofntThGradients), current.gradients.size() + "", () -> presentFragment(new SofntThemeGradientActivity(null)));
        row(str(R.string.SofntThWallpaper), current.wallpaper != null || SofntThemeEdit.gradientOf(current, "chat_wallpaper") != null ? str(R.string.SofntThOwn) : str(R.string.SofntThStandard),
                () -> presentFragment(new SofntThemeWallpaperActivity()));
        row(str(R.string.SofntThemeLayersTitle), "", () -> presentFragment(new SofntThemeLayersActivity()));
        row(str(R.string.SofntThResources), theme.images.size() + "", () -> presentFragment(new SofntThemeResourcesActivity()));
        row(str(R.string.SofntThPreview), "", () -> presentFragment(new SofntThemePreviewActivity(null, null)));
        shadow();

        header(str(R.string.SofntThAutoHeader));
        check(str(R.string.SofntThemeAuto), SofntConfig.getBoolean(SofntKeys.THEME_AUTO_SWITCH), on -> {
            SofntConfig.put(SofntKeys.THEME_AUTO_SWITCH, on);
            SofntThemeRuntime.refreshNow();
        });
        row(str(R.string.SofntThRules), theme.rules.size() + "", () -> presentFragment(new SofntThemeRulesActivity()));
        row(str(R.string.SofntThReactive), theme.reactive == null || !theme.reactive.active() ? str(R.string.SofntThOff) : modeTitle(theme.reactive.mode),
                () -> presentFragment(new SofntReactiveActivity()));
        shadow();

        header(str(R.string.SofntThemeHeaderFiles));
        row(str(R.string.SofntThNew), str(R.string.SofntThemeCreateValue), this::createNew);
        row(str(R.string.SofntThemeImport), str(R.string.SofntThemeImportValue), () -> SofntThemeFiles.pickThemeFile(this, SofntThemeFiles.REQ_IMPORT));
        row(str(R.string.SofntThExport), str(R.string.SofntThemeExportValue), () -> SofntThemeFiles.askSave(this, SofntThemeFiles.REQ_EXPORT, "SoFntGram"));
        info(str(R.string.SofntThemeFilesInfo));
    }

    private String modeTitle(String mode) {
        if (SofntFTheme.Reactive.MOOD.equals(mode)) {
            return str(R.string.SofntThModeMood);
        }
        if (SofntFTheme.Reactive.VISUALIZER.equals(mode)) {
            return str(R.string.SofntThModeVisualizer);
        }
        return str(R.string.SofntThModeCover);
    }

    private void variantMenu(SofntFTheme.Variant v) {
        CharSequence[] items = {str(R.string.SofntThApplyVariant), str(R.string.SofntThPreviewVariant), str(R.string.SofntThEditVariant)};
        SofntThemeDialogs.list(this, v.name, items, which -> {
            SofntThemeSession.select(v.id);
            if (which == 0) {
                applyCurrent();
            } else if (which == 1) {
                presentFragment(new SofntThemePreviewActivity(null, v.id));
            } else {
                refresh();
            }
        });
    }

    private void applyCurrent() {
        SofntThemeRuntime.applyNow(SofntThemeSession.theme(), SofntThemeSession.variant(), ok -> {
            if (ok) {
                SofntThemeSession.committed();
            }
            Context c = getParentActivity();
            if (c != null) {
                Toast.makeText(c, str(ok ? R.string.SofntThApplied : R.string.SofntThApplyFailed), Toast.LENGTH_SHORT).show();
            }
            refresh();
        });
    }

    private void createNew() {
        CharSequence[] items = {str(R.string.SofntThemeModeAll), str(R.string.SofntThemeModeLight), str(R.string.SofntThemeModeDark), str(R.string.SofntThemeModeAmoled)};
        SofntThemeDialogs.list(this, str(R.string.SofntThemeModeTitle), items, which -> {
            SofntThemeDialogs.pickColor(this, str(R.string.SofntThemeColorTitle), 0xFF3390EC, argb -> {
                String[] modes = {null, SofntFTheme.LIGHT, SofntFTheme.DARK, SofntFTheme.AMOLED};
                String mode = modes[which];
                SofntFTheme.Theme t = SofntThemeLogic.fromAccent(str(R.string.SofntThemeDefaultName), argb & 0xFFFFFF, mode, mode == null);
                for (SofntFTheme.Variant v : t.variants) {
                    v.name = SofntThemeFiles.modeName(v.mode);
                }
                SofntThemeSession.replace(t);
                refresh();
            });
        });
    }

    @Override
    public void onActivityResultFragment(int requestCode, int resultCode, Intent data) {
        if (resultCode != Activity.RESULT_OK || data == null || data.getData() == null) {
            return;
        }
        final Uri uri = data.getData();
        if (requestCode == SofntThemeFiles.REQ_IMPORT) {
            SofntThemeUi.readTheme(this, uri, theme -> {
                SofntThemeSession.replace(theme);
                refresh();
            });
        } else if (requestCode == SofntThemeFiles.REQ_EXPORT) {
            SofntThemeFiles.save(this, SofntThemeSession.theme(), uri);
        }
    }
}
