package com.sofnt.messenger.ui;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import com.sofnt.messenger.SofntConfig;
import com.sofnt.messenger.SofntKeys;
import com.sofnt.messenger.scene3d.Scene3d;
import com.sofnt.messenger.scene3d.Sofnt3dBackground;
import com.sofnt.messenger.scene3d.SofntSceneStore;
import com.sofnt.messenger.scene3d.SceneSpec;
import com.sofnt.messenger.theme.SofntFTheme;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.messenger.Utilities;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;

import java.util.Map;

/** Design -> Chat background parallax -> Scene editor: the model (if any), own camera and up to 8 flat pictures at different depths. */
public class SofntSceneEditorActivity extends BaseFragment implements SceneEditorView.Listener {

    private static final int REQUEST_PICTURE = 7403;

    private SceneEditorView editor;
    private TextView btnDelete, btnSmaller, btnBigger, btnMode, btnScroll;
    private boolean changed;
    private boolean saved;

    @Override
    public View createView(Context context) {
        actionBar.setBackButtonImage(R.drawable.ic_ab_back);
        actionBar.setAllowOverlayTitle(true);
        actionBar.setTitle(LocaleController.getString(R.string.SofntSceneEdit));
        actionBar.setActionBarMenuOnItemClick(new ActionBar.ActionBarMenuOnItemClick() {
            @Override
            public void onItemClick(int id) {
                if (id == -1) {
                    finishFragment();
                }
            }
        });

        LinearLayout root = new LinearLayout(context);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundGray));
        fragmentView = root;

        TextView hint = new TextView(context);
        hint.setText(LocaleController.getString(R.string.SofntSceneHint));
        hint.setTextSize(13);
        hint.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText));
        hint.setPadding(AndroidUtilities.dp(16), AndroidUtilities.dp(8), AndroidUtilities.dp(16), AndroidUtilities.dp(4));
        root.addView(hint, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        editor = new SceneEditorView(context);
        editor.setListener(this);
        root.addView(editor, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        HorizontalScrollView scroll = new HorizontalScrollView(context);
        scroll.setHorizontalScrollBarEnabled(false);
        LinearLayout bar = new LinearLayout(context);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setPadding(AndroidUtilities.dp(8), AndroidUtilities.dp(6), AndroidUtilities.dp(8), AndroidUtilities.dp(10));
        scroll.addView(bar);
        root.addView(scroll, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        button(context, bar, R.string.SofntSceneAdd, v -> pickPicture());
        btnDelete = button(context, bar, R.string.SofntSceneDelete, v -> deleteSelected());
        btnSmaller = button(context, bar, R.string.SofntSceneSmaller, v -> editor.scaleSelected(1f / 1.15f));
        btnBigger = button(context, bar, R.string.SofntSceneBigger, v -> editor.scaleSelected(1.15f));
        btnMode = button(context, bar, R.string.SofntSceneModeRay, v -> {
            editor.setRayMode(!editor.rayMode());
            btnMode.setText(LocaleController.getString(editor.rayMode() ? R.string.SofntSceneModeRay : R.string.SofntSceneModeScreen));
        });
        button(context, bar, R.string.SofntSceneCloser, v -> editor.zoom(1f / 1.2f));
        button(context, bar, R.string.SofntSceneFarther, v -> editor.zoom(1.2f));
        btnScroll = button(context, bar, R.string.SofntSceneScrollRotate, v -> {
            editor.setMoveMode(!editor.moveMode());
            btnScroll.setText(LocaleController.getString(editor.moveMode() ? R.string.SofntSceneScrollMove : R.string.SofntSceneScrollRotate));
        });
        button(context, bar, R.string.SofntSceneCameraReset, v -> editor.resetCamera());
        button(context, bar, R.string.SofntSceneToTheme, v -> toTheme());
        onSelection(null);

        load();
        return fragmentView;
    }

    private TextView button(Context context, LinearLayout bar, int text, View.OnClickListener click) {
        TextView t = new TextView(context);
        t.setText(LocaleController.getString(text));
        t.setTextSize(14);
        t.setGravity(Gravity.CENTER);
        t.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlueText));
        t.setPadding(AndroidUtilities.dp(14), AndroidUtilities.dp(10), AndroidUtilities.dp(14), AndroidUtilities.dp(10));
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(AndroidUtilities.dp(10));
        bg.setColor(Theme.getColor(Theme.key_windowBackgroundWhite));
        t.setBackground(bg);
        t.setOnClickListener(click);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.setMargins(AndroidUtilities.dp(4), 0, AndroidUtilities.dp(4), 0);
        bar.addView(t, lp);
        return t;
    }

    /** Reads the scene on a background thread: the model can be big. */
    private void load() {
        Utilities.globalQueue.postRunnable(() -> {
            SceneSpec spec = SofntSceneStore.loadSpec();
            Map<String, byte[]> images = SofntSceneStore.readImages(spec);
            Scene3d scene = SofntSceneStore.loadModelScene();
            AndroidUtilities.runOnUIThread(() -> {
                if (editor == null) {
                    return;
                }
                if (spec.layers.isEmpty() && spec.camera == null) {
                    // a new scene: the frame has the shape of this screen
                    android.util.DisplayMetrics m = AndroidUtilities.displayMetrics;
                    spec.refAspect = Math.max(0.3f, Math.min(1.2f, m.widthPixels / (float) Math.max(1, m.heightPixels)));
                }
                editor.setData(spec, scene, images);
                if (btnScroll != null) {
                    btnScroll.setText(LocaleController.getString(spec.moveMode ? R.string.SofntSceneScrollMove : R.string.SofntSceneScrollRotate));
                }
                if (editor.failed()) {
                    Toast.makeText(getParentActivity(), LocaleController.getString(R.string.SofntSceneNoGl), Toast.LENGTH_LONG).show();
                }
            });
        });
    }

    @Override
    public void onSelection(String id) {
        float a = id != null ? 1f : 0.4f;
        if (btnDelete != null) {
            btnDelete.setAlpha(a);
            btnSmaller.setAlpha(a);
            btnBigger.setAlpha(a);
            btnMode.setAlpha(a);
        }
    }

    @Override
    public void onChanged() {
        changed = true;
        saved = false;
    }

    // ---------------------------------------------------------------- actions

    private void pickPicture() {
        if (getParentActivity() == null) {
            return;
        }
        if (editor.spec().layers.size() >= SceneSpec.MAX_LAYERS) {
            Toast.makeText(getParentActivity(), LocaleController.getString(R.string.SofntSceneMax), Toast.LENGTH_SHORT).show();
            return;
        }
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("image/*");
        startActivityForResult(intent, REQUEST_PICTURE);
    }

    @Override
    public void onActivityResultFragment(int requestCode, int resultCode, Intent data) {
        if (requestCode != REQUEST_PICTURE || resultCode != Activity.RESULT_OK || data == null || data.getData() == null) {
            return;
        }
        final Context context = getParentActivity();
        final Uri uri = data.getData();
        if (context == null) {
            return;
        }
        Utilities.globalQueue.postRunnable(() -> {
            SofntSceneStore.Picture p = SofntSceneStore.readPicture(context, uri);
            AndroidUtilities.runOnUIThread(() -> {
                if (getParentActivity() == null || editor == null) {
                    return;
                }
                String id = p == null ? null : editor.addPicture(p.bytes, p.ext, p.aspect);
                if (id == null) {
                    Toast.makeText(getParentActivity(), LocaleController.getString(R.string.SofntSceneBadPicture), Toast.LENGTH_SHORT).show();
                    return;
                }
                SceneSpec.LayerSpec l = editor.spec().layer(id);
                try {
                    SofntSceneStore.writeImage(l.fileName(), p.bytes);
                } catch (Throwable t) {
                    editor.deleteSelected();
                    Toast.makeText(getParentActivity(), LocaleController.getString(R.string.SofntSceneBadPicture), Toast.LENGTH_SHORT).show();
                    return;
                }
                if (!SofntConfig.getBoolean(SofntKeys.SCENE3D_ENABLED)) {
                    SofntConfig.put(SofntKeys.SCENE3D_ENABLED, true); // otherwise the picture would not show anywhere
                }
            });
        });
    }

    private void deleteSelected() {
        String file = editor.deleteSelected();
        if (file != null) {
            SofntSceneStore.deleteImage(file);
        }
    }

    private void save() {
        if (editor == null || saved || !changed) {
            return;
        }
        SofntSceneStore.saveSpec(editor.spec());
        Sofnt3dBackground.onSceneChanged();
        saved = true;
    }

    private void toTheme() {
        if (getParentActivity() == null) {
            return;
        }
        save();
        SofntSceneStore.saveSpec(editor.spec());
        SofntFTheme.Scene3dData data = SofntSceneStore.toThemeData();
        SofntFTheme.Theme theme = com.sofnt.messenger.ui.SofntThemeSession.theme();
        theme.scene3d = data;
        com.sofnt.messenger.ui.SofntThemeSession.markDirty();
        Toast.makeText(getParentActivity(), LocaleController.getString(R.string.SofntSceneToThemeDone), Toast.LENGTH_LONG).show();
    }

    @Override
    public void onPause() {
        super.onPause();
        save();
    }

    @Override
    public void onFragmentDestroy() {
        save();
        if (editor != null) {
            editor.release();
            editor = null;
        }
        super.onFragmentDestroy();
    }
}
