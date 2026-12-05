package com.sofnt.messenger.ui;

import android.content.Context;
import android.widget.Toast;

import com.sofnt.messenger.theme.SofntFTheme;
import com.sofnt.messenger.theme.SofntThemeEdit;

import org.telegram.messenger.R;

/**
 * FR-50: the variants of one theme (up to 8): look, create from one accent color (the existing palette generator), copy, rename, delete, reorder,
 * choose the type (Light, Dark, AMOLED), apply and preview.
 */
public class SofntThemeVariantsActivity extends SofntRowsActivity {

    @Override
    protected String screenTitle() {
        return str(R.string.SofntThVariants);
    }

    @Override
    protected void build() {
        final SofntFTheme.Theme theme = SofntThemeSession.theme();
        header(str(R.string.SofntThVariantsHeader));
        for (int i = 0; i < theme.variants.size(); i++) {
            final SofntFTheme.Variant v = theme.variants.get(i);
            final int index = i;
            boolean applied = SofntThemeRuntime.isOursActive() && v.id.equals(SofntThemeRuntime.activeVariantId());
            boolean editing = v.id.equals(SofntThemeSession.variantId());
            row((i + 1) + ". " + v.name, SofntThemeFiles.modeName(v.mode) + (applied ? " · " + str(R.string.SofntThActive) : "") + (editing ? " ✎" : ""),
                    () -> menu(theme, v, index));
        }
        shadow();
        header(str(R.string.SofntThNewVariantHeader));
        row(str(R.string.SofntThNewVariant), str(R.string.SofntThNewVariantValue), () -> {
            if (!SofntThemeEdit.canAddVariant(theme)) {
                toast(R.string.SofntThVariantLimit);
                return;
            }
            SofntThemeDialogs.pickColor(this, str(R.string.SofntThemeColorTitle), SofntThemeEdit.accentOf(SofntThemeSession.variant()), argb ->
                    SofntThemeDialogs.list(this, str(R.string.SofntThemeModeTitle),
                            new CharSequence[]{str(R.string.SofntThemeModeLight), str(R.string.SofntThemeModeDark), str(R.string.SofntThemeModeAmoled)}, which -> {
                                String[] modes = {SofntFTheme.LIGHT, SofntFTheme.DARK, SofntFTheme.AMOLED};
                                SofntFTheme.Variant nv = SofntThemeEdit.addVariant(theme, SofntThemeFiles.modeName(modes[which]), modes[which], argb);
                                if (nv != null) {
                                    SofntThemeSession.select(nv.id);
                                    SofntThemeSession.markDirty();
                                }
                                refresh();
                            }));
        });
        row(str(R.string.SofntThCopyVariant), str(R.string.SofntThCopyVariantValue), () -> {
            SofntFTheme.Variant cur = SofntThemeSession.variant();
            SofntFTheme.Variant c = SofntThemeEdit.duplicate(theme, cur, cur.name + " 2");
            if (c == null) {
                toast(R.string.SofntThVariantLimit);
                return;
            }
            SofntThemeSession.select(c.id);
            SofntThemeSession.markDirty();
            refresh();
        });
        info(str(R.string.SofntThVariantsInfo));
    }

    private void menu(SofntFTheme.Theme theme, SofntFTheme.Variant v, int index) {
        CharSequence[] items = {
                str(R.string.SofntThEditVariant), str(R.string.SofntThApplyVariant), str(R.string.SofntThPreviewVariant), str(R.string.SofntThRename),
                str(R.string.SofntThCopy), str(R.string.SofntThType), str(R.string.SofntThMoveUp), str(R.string.SofntThMoveDown), str(R.string.SofntThDelete)};
        SofntThemeDialogs.list(this, v.name, items, which -> {
            switch (which) {
                case 0:
                    SofntThemeSession.select(v.id);
                    refresh();
                    break;
                case 1:
                    SofntThemeSession.select(v.id);
                    SofntThemeRuntime.applyNow(theme, v, ok -> {
                        if (ok) {
                            SofntThemeSession.committed();
                        }
                        toast(ok ? R.string.SofntThApplied : R.string.SofntThApplyFailed);
                        refresh();
                    });
                    break;
                case 2:
                    presentFragment(new SofntThemePreviewActivity(null, v.id));
                    break;
                case 3:
                    SofntThemeDialogs.askText(this, str(R.string.SofntThRename), v.name, text -> {
                        if (!text.isEmpty()) {
                            SofntThemeEdit.rename(v, text);
                            SofntThemeSession.markDirty();
                            refresh();
                        }
                    });
                    break;
                case 4:
                    if (SofntThemeEdit.duplicate(theme, v, v.name + " 2") == null) {
                        toast(R.string.SofntThVariantLimit);
                    } else {
                        SofntThemeSession.markDirty();
                    }
                    refresh();
                    break;
                case 5:
                    SofntThemeDialogs.list(this, str(R.string.SofntThType),
                            new CharSequence[]{str(R.string.SofntThemeModeLight), str(R.string.SofntThemeModeDark), str(R.string.SofntThemeModeAmoled)}, m -> {
                                SofntThemeEdit.setMode(v, new String[]{SofntFTheme.LIGHT, SofntFTheme.DARK, SofntFTheme.AMOLED}[m]);
                                SofntThemeSession.markDirty();
                                refresh();
                            });
                    break;
                case 6:
                    if (SofntThemeEdit.move(theme, index, index - 1)) {
                        SofntThemeSession.markDirty();
                    }
                    refresh();
                    break;
                case 7:
                    if (SofntThemeEdit.move(theme, index, index + 1)) {
                        SofntThemeSession.markDirty();
                    }
                    refresh();
                    break;
                default:
                    askDelete(theme, v);
                    break;
            }
        });
    }

    private void askDelete(SofntFTheme.Theme theme, SofntFTheme.Variant v) {
        if (theme.variants.size() <= 1) {
            toast(R.string.SofntThLastVariant);
            return;
        }
        SofntThemeDialogs.confirm(this, v.name, str(R.string.SofntThDeleteVariantAsk), str(R.string.SofntThDelete), () -> {
            boolean wasSelected = v.id.equals(SofntThemeSession.variantId());
            if (SofntThemeEdit.delete(theme, v)) {
                if (wasSelected) {
                    SofntThemeSession.select(theme.variants.get(0).id);
                }
                SofntThemeSession.markDirty();
            }
            refresh();
        });
    }

    private void toast(int res) {
        Context c = getParentActivity();
        if (c != null) {
            Toast.makeText(c, str(res), Toast.LENGTH_SHORT).show();
        }
    }
}
