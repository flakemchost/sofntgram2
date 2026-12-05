package com.sofnt.messenger.ui;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.widget.Toast;

import com.sofnt.messenger.theme.SofntFTheme;
import com.sofnt.messenger.theme.SofntLayerStack;
import com.sofnt.messenger.theme.SofntThemeEdit;

import org.telegram.messenger.R;

import java.util.Locale;

/**
 * FR-50: the layers screen. A base theme and up to four themes on top: add, reorder, switch off, delete, look at the result, apply it, edit it, or
 * save it as .ftheme. The merge is the existing SofntThemeLogic.layer (through SofntLayerStack). The base can be the theme that is being edited
 * or a file.
 */
public class SofntThemeLayersActivity extends SofntRowsActivity {

    private static final SofntLayerStack stack = new SofntLayerStack();

    @Override
    protected String screenTitle() {
        return str(R.string.SofntThemeLayersTitle);
    }

    @Override
    protected void build() {
        if (stack.base() == null) {
            stack.setBase(SofntThemeEdit.copyTheme(SofntThemeSession.theme()));
        }
        info(str(R.string.SofntThemeLayersIntro));
        header(str(R.string.SofntThLayersBase));
        row(baseName(), stack.base().variants.size() + " " + str(R.string.SofntThLayersVariantsShort), () ->
                SofntThemeDialogs.list(this, str(R.string.SofntThemeLayersPickBase), new CharSequence[]{str(R.string.SofntThLayersBaseCurrent), str(R.string.SofntThLayersBaseFile)}, which -> {
                    if (which == 0) {
                        stack.setBase(SofntThemeEdit.copyTheme(SofntThemeSession.theme()));
                        refresh();
                    } else {
                        SofntThemeFiles.pickThemeFile(this, SofntThemeFiles.REQ_LAYER_BASE);
                    }
                }));
        shadow();
        header(str(R.string.SofntThLayersList));
        for (int i = 0; i < stack.layers().size(); i++) {
            final int index = i;
            final SofntLayerStack.Layer l = stack.layers().get(i);
            row((i + 1) + ". " + (l.theme.name == null || l.theme.name.isEmpty() ? "—" : l.theme.name),
                    l.enabled ? str(R.string.SofntThOn) : str(R.string.SofntThOff), () -> menu(index, l));
        }
        if (stack.layers().size() < SofntLayerStack.MAX_LAYERS) {
            row(str(R.string.SofntThemeLayersAdd), "", () -> SofntThemeFiles.pickThemeFile(this, SofntThemeFiles.REQ_LAYER_ADD));
        }
        shadow();
        header(str(R.string.SofntThLayersResult));
        row(str(R.string.SofntThemeLayersPreview), String.format(Locale.US, str(R.string.SofntThemeLayersState), baseName(), stack.enabledCount()), () -> {
            SofntFTheme.Theme result = stack.compose();
            if (result != null) {
                presentFragment(new SofntThemePreviewActivity(result, null));
            }
        });
        row(str(R.string.SofntThLayersEdit), str(R.string.SofntThLayersEditValue), () -> {
            SofntFTheme.Theme result = stack.compose();
            if (result != null) {
                SofntThemeSession.replace(result);
                Context c = getParentActivity();
                if (c != null) {
                    Toast.makeText(c, str(R.string.SofntThLayersLoaded), Toast.LENGTH_SHORT).show();
                }
            }
        });
        row(str(R.string.SofntThemeLayersSave), "", () -> SofntThemeFiles.askSave(this, SofntThemeFiles.REQ_EXPORT, "SoFntGram_layers"));
    }

    private String baseName() {
        String n = stack.base().name;
        return n == null || n.isEmpty() ? str(R.string.SofntThemeDefaultName) : n;
    }

    private void menu(int index, SofntLayerStack.Layer l) {
        CharSequence[] items = {l.enabled ? str(R.string.SofntThSwitchOff) : str(R.string.SofntThSwitchOn), str(R.string.SofntThMoveUp), str(R.string.SofntThMoveDown), str(R.string.SofntThDelete)};
        SofntThemeDialogs.list(this, l.theme.name == null ? "" : l.theme.name, items, which -> {
            if (which == 0) {
                stack.setEnabled(index, !l.enabled);
            } else if (which == 1) {
                stack.move(index, index - 1);
            } else if (which == 2) {
                stack.move(index, index + 1);
            } else {
                stack.remove(index);
            }
            refresh();
        });
    }

    @Override
    public void onActivityResultFragment(int requestCode, int resultCode, Intent data) {
        if (resultCode != Activity.RESULT_OK || data == null || data.getData() == null) {
            return;
        }
        final Uri uri = data.getData();
        if (requestCode == SofntThemeFiles.REQ_LAYER_BASE) {
            SofntThemeUi.readTheme(this, uri, theme -> {
                stack.setBase(theme);
                refresh();
            });
        } else if (requestCode == SofntThemeFiles.REQ_LAYER_ADD) {
            SofntThemeUi.readTheme(this, uri, theme -> {
                if (!stack.add(theme)) {
                    Context c = getParentActivity();
                    if (c != null) {
                        Toast.makeText(c, str(R.string.SofntThLayersLimit), Toast.LENGTH_SHORT).show();
                    }
                }
                refresh();
            });
        } else if (requestCode == SofntThemeFiles.REQ_EXPORT) {
            SofntFTheme.Theme result = stack.compose();
            if (result != null) {
                SofntThemeFiles.save(this, result, uri);
            }
        }
    }
}
