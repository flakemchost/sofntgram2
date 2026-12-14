package com.sofnt.messenger.ui;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.Toast;

import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.sofnt.messenger.SofntConfig;
import com.sofnt.messenger.SofntKeys;
import com.sofnt.messenger.scene3d.Sofnt3dBackground;

import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Cells.HeaderCell;
import org.telegram.ui.Cells.ShadowSectionCell;
import org.telegram.ui.Cells.SlideIntChooseView;
import org.telegram.ui.Cells.TextCell;
import org.telegram.ui.Cells.TextCheckCell;
import org.telegram.ui.Cells.TextInfoPrivacyCell;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.RecyclerListView;

/**
 * Design -> Chat background parallax (FR-24): the background of a chat moves a little while the messages scroll (2D), or a 3D model
 * (GLB / OBJ) is drawn behind the chat and its camera turns with the scroll.
 */
public class SofntParallaxActivity extends BaseFragment {

    private static final int TYPE_CHECK = 0;
    private static final int TYPE_HEADER = 1;
    private static final int TYPE_SLIDER = 2;
    private static final int TYPE_INFO = 3;
    private static final int TYPE_SHADOW = 4;
    private static final int TYPE_VALUE = 5;

    private static final int REQUEST_MODEL = 7402;

    private RecyclerListView listView;
    private ListAdapter adapter;

    private int rowCount;
    private int enabledRow;
    private int enabledInfoRow;
    private int strengthHeaderRow;
    private int strengthRow;
    private int strengthInfoRow;
    private int threeHeaderRow;
    private int threeEnabledRow;
    private int threeModelRow;
    private int threeEditorRow;
    private int threeAngleHeaderRow;
    private int threeAngleRow;
    private int threeInfoRow;

    @Override
    public boolean onFragmentCreate() {
        rowCount = 0;
        enabledRow = rowCount++;
        enabledInfoRow = rowCount++;
        strengthHeaderRow = rowCount++;
        strengthRow = rowCount++;
        strengthInfoRow = rowCount++;
        threeHeaderRow = rowCount++;
        threeEnabledRow = rowCount++;
        threeModelRow = rowCount++;
        threeEditorRow = rowCount++;
        threeAngleHeaderRow = rowCount++;
        threeAngleRow = rowCount++;
        threeInfoRow = rowCount++;
        return super.onFragmentCreate();
    }

    @Override
    public View createView(Context context) {
        actionBar.setBackButtonImage(R.drawable.ic_ab_back);
        actionBar.setAllowOverlayTitle(true);
        actionBar.setTitle(LocaleController.getString(R.string.sofnt_menu_design_parallax_title));
        actionBar.setActionBarMenuOnItemClick(new ActionBar.ActionBarMenuOnItemClick() {
            @Override
            public void onItemClick(int id) {
                if (id == -1) {
                    finishFragment();
                }
            }
        });

        fragmentView = new FrameLayout(context);
        fragmentView.setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundGray));
        FrameLayout frameLayout = (FrameLayout) fragmentView;

        adapter = new ListAdapter(context);
        listView = new RecyclerListView(context);
        listView.setVerticalScrollBarEnabled(false);
        listView.setLayoutManager(new LinearLayoutManager(context, LinearLayoutManager.VERTICAL, false));
        listView.setAdapter(adapter);
        listView.setOnItemClickListener((view, position) -> {
            if (position == enabledRow) {
                boolean enabled = !SofntConfig.getBoolean(SofntKeys.PARALLAX_ENABLED);
                SofntConfig.put(SofntKeys.PARALLAX_ENABLED, enabled);
                if (view instanceof TextCheckCell) {
                    ((TextCheckCell) view).setChecked(enabled);
                }
            } else if (position == threeEnabledRow) {
                if (!Sofnt3dBackground.hasContent()) {
                    toast(R.string.SofntScene3dNeedModel);
                    return;
                }
                boolean enabled = !SofntConfig.getBoolean(SofntKeys.SCENE3D_ENABLED);
                SofntConfig.put(SofntKeys.SCENE3D_ENABLED, enabled);
                Sofnt3dBackground.onSettingsChanged();
                if (view instanceof TextCheckCell) {
                    ((TextCheckCell) view).setChecked(enabled);
                }
            } else if (position == threeModelRow) {
                chooseModel();
            } else if (position == threeEditorRow) {
                presentFragment(new SofntSceneEditorActivity());
            }
        });
        frameLayout.addView(listView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));
        return fragmentView;
    }

    private void toast(int res) {
        if (getParentActivity() != null) {
            Toast.makeText(getParentActivity(), LocaleController.getString(res), Toast.LENGTH_LONG).show();
        }
    }

    // ---------------------------------------------------------------- choosing the model

    private void chooseModel() {
        if (getParentActivity() == null) {
            return;
        }
        if (!Sofnt3dBackground.hasModel()) {
            pickFile();
            return;
        }
        AlertDialog.Builder builder = new AlertDialog.Builder(getParentActivity(), getResourceProvider());
        builder.setTitle(LocaleController.getString(R.string.SofntScene3dModel));
        builder.setItems(new CharSequence[]{
                LocaleController.getString(R.string.SofntScene3dPick),
                LocaleController.getString(R.string.SofntScene3dRemove)
        }, (dialog, which) -> {
            if (which == 0) {
                pickFile();
            } else {
                Sofnt3dBackground.removeModel();
                refresh();
            }
        });
        builder.setNegativeButton(LocaleController.getString(R.string.Cancel), null);
        showDialog(builder.create());
    }

    private void pickFile() {
        if (getParentActivity() == null) {
            return;
        }
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("*/*"); // .glb / .obj have no reliable mime type: the content of the file is checked instead
        startActivityForResult(intent, REQUEST_MODEL);
    }

    @Override
    public void onActivityResultFragment(int requestCode, int resultCode, Intent data) {
        if (requestCode != REQUEST_MODEL || resultCode != Activity.RESULT_OK || data == null || data.getData() == null) {
            return;
        }
        final Context context = getParentActivity();
        if (context == null) {
            return;
        }
        final Uri uri = data.getData();
        final AlertDialog progress = new AlertDialog(context, AlertDialog.ALERT_TYPE_SPINNER);
        progress.showDelayed(300);
        Sofnt3dBackground.importModel(context, uri, result -> {
            progress.dismiss();
            if (getParentActivity() == null) {
                return;
            }
            int text;
            switch (result) {
                case Sofnt3dBackground.OK:
                    text = R.string.SofntScene3dSaved;
                    SofntConfig.put(SofntKeys.SCENE3D_ENABLED, true);
                    Sofnt3dBackground.onSettingsChanged();
                    break;
                case Sofnt3dBackground.ERR_TOO_BIG:
                    text = R.string.SofntScene3dTooBig;
                    break;
                case Sofnt3dBackground.ERR_BAD:
                    text = R.string.SofntScene3dBad;
                    break;
                case Sofnt3dBackground.ERR_EMPTY:
                    text = R.string.SofntScene3dEmpty;
                    break;
                case Sofnt3dBackground.ERR_HEAVY:
                    text = R.string.SofntScene3dHeavy;
                    break;
                default:
                    text = R.string.SofntScene3dReadError;
                    break;
            }
            toast(text);
            refresh();
        });
    }

    private void refresh() {
        if (adapter != null) {
            adapter.notifyDataSetChanged();
        }
    }

    // ---------------------------------------------------------------- adapter

    private class ListAdapter extends RecyclerListView.SelectionAdapter {
        private final Context context;

        ListAdapter(Context context) {
            this.context = context;
        }

        @Override
        public int getItemCount() {
            return rowCount;
        }

        @Override
        public boolean isEnabled(RecyclerView.ViewHolder holder) {
            int p = holder.getAdapterPosition();
            return p == enabledRow || p == threeEnabledRow || p == threeModelRow || p == threeEditorRow;
        }

        @Override
        public int getItemViewType(int position) {
            if (position == enabledRow || position == threeEnabledRow) {
                return TYPE_CHECK;
            } else if (position == strengthHeaderRow || position == threeHeaderRow || position == threeAngleHeaderRow) {
                return TYPE_HEADER;
            } else if (position == strengthRow || position == threeAngleRow) {
                return TYPE_SLIDER;
            } else if (position == threeModelRow || position == threeEditorRow) {
                return TYPE_VALUE;
            } else if (position == enabledInfoRow || position == strengthInfoRow || position == threeInfoRow) {
                return TYPE_INFO;
            }
            return TYPE_SHADOW;
        }

        @Override
        public RecyclerView.ViewHolder onCreateViewHolder(ViewGroup parent, int viewType) {
            View view;
            switch (viewType) {
                case TYPE_CHECK:
                    view = new TextCheckCell(context);
                    view.setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundWhite));
                    break;
                case TYPE_HEADER:
                    view = new HeaderCell(context);
                    view.setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundWhite));
                    break;
                case TYPE_SLIDER:
                    view = new SlideIntChooseView(context, getResourceProvider());
                    view.setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundWhite));
                    break;
                case TYPE_VALUE:
                    view = new TextCell(context);
                    view.setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundWhite));
                    break;
                case TYPE_INFO:
                    view = new TextInfoPrivacyCell(context);
                    break;
                default:
                    view = new ShadowSectionCell(context);
                    break;
            }
            view.setLayoutParams(new RecyclerView.LayoutParams(RecyclerView.LayoutParams.MATCH_PARENT, RecyclerView.LayoutParams.WRAP_CONTENT));
            return new RecyclerListView.Holder(view);
        }

        @Override
        public void onBindViewHolder(RecyclerView.ViewHolder holder, int position) {
            switch (holder.getItemViewType()) {
                case TYPE_CHECK: {
                    TextCheckCell cell = (TextCheckCell) holder.itemView;
                    if (position == enabledRow) {
                        cell.setTextAndCheck(LocaleController.getString(R.string.SofntParallax), SofntConfig.getBoolean(SofntKeys.PARALLAX_ENABLED), false);
                    } else {
                        cell.setTextAndCheck(LocaleController.getString(R.string.SofntScene3d),
                                SofntConfig.getBoolean(SofntKeys.SCENE3D_ENABLED) && Sofnt3dBackground.hasContent(), true);
                    }
                    break;
                }
                case TYPE_HEADER: {
                    HeaderCell cell = (HeaderCell) holder.itemView;
                    if (position == strengthHeaderRow) {
                        cell.setText(LocaleController.getString(R.string.SofntParallaxStrength));
                    } else if (position == threeHeaderRow) {
                        cell.setText(LocaleController.getString(R.string.SofntScene3dHeader));
                    } else {
                        cell.setText(LocaleController.getString(R.string.SofntScene3dAngle));
                    }
                    break;
                }
                case TYPE_SLIDER: {
                    SlideIntChooseView cell = (SlideIntChooseView) holder.itemView;
                    if (position == strengthRow) {
                        cell.set(SofntConfig.getInt(SofntKeys.PARALLAX_STRENGTH),
                                SlideIntChooseView.Options.make(0, 10, 100,
                                        v -> LocaleController.formatString("SofntPingPercent", R.string.SofntPingPercent, v)),
                                value -> SofntConfig.put(SofntKeys.PARALLAX_STRENGTH, value));
                    } else {
                        cell.set(SofntConfig.getInt(SofntKeys.SCENE3D_ANGLE),
                                SlideIntChooseView.Options.make(0, 5, 45,
                                        v -> LocaleController.formatString("SofntScene3dDegrees", R.string.SofntScene3dDegrees, v)),
                                value -> SofntConfig.put(SofntKeys.SCENE3D_ANGLE, value));
                    }
                    break;
                }
                case TYPE_VALUE: {
                    TextCell cell = (TextCell) holder.itemView;
                    if (position == threeEditorRow) {
                        cell.setText(LocaleController.getString(R.string.SofntSceneEdit), false);
                    } else {
                        String name = Sofnt3dBackground.modelName();
                        cell.setTextAndValue(LocaleController.getString(R.string.SofntScene3dModel),
                                name != null ? name : LocaleController.getString(R.string.SofntScene3dNone), true);
                    }
                    break;
                }
                case TYPE_INFO: {
                    TextInfoPrivacyCell cell = (TextInfoPrivacyCell) holder.itemView;
                    cell.setBackgroundDrawable(Theme.getThemedDrawableByKey(context, position == threeInfoRow ? R.drawable.greydivider_bottom : R.drawable.greydivider, Theme.key_windowBackgroundGrayShadow));
                    if (position == enabledInfoRow) {
                        cell.setText(LocaleController.getString(R.string.SofntParallaxInfo));
                    } else if (position == strengthInfoRow) {
                        cell.setText(LocaleController.getString(R.string.SofntParallaxStrengthInfo));
                    } else {
                        String text = LocaleController.getString(R.string.SofntScene3dInfo);
                        if (Sofnt3dBackground.hasModel()) {
                            text += "\n\n" + LocaleController.getString(Sofnt3dBackground.modelHasCamera() ? R.string.SofntScene3dCamFound : R.string.SofntScene3dCamAuto);
                        }
                        cell.setText(text);
                    }
                    break;
                }
                case TYPE_SHADOW:
                default:
                    break;
            }
        }
    }
}
