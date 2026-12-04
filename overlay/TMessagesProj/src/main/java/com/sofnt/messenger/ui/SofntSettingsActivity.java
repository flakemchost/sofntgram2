package com.sofnt.messenger.ui;

import android.content.Context;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.Toast;

import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.sofnt.messenger.SofntConfig;
import com.sofnt.messenger.SofntKeys;
import com.sofnt.messenger.hide.DisguiseManager;
import com.sofnt.messenger.profile.localdata.ProfileData;
import com.sofnt.messenger.profile.localdata.ProfileDataStore;

import org.telegram.messenger.BuildVars;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.R;
import org.telegram.messenger.UserConfig;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Cells.HeaderCell;
import org.telegram.ui.Cells.ShadowSectionCell;
import org.telegram.ui.Cells.TextCell;
import org.telegram.ui.Cells.TextCheckCell;
import org.telegram.ui.Cells.TextInfoPrivacyCell;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.RecyclerListView;

import java.util.List;

/**
 * SoFntGram settings screen. Written for SoFntGram on top of Telegram's own base classes.
 * Every row here changes something that already works; new sections are added together with their features.
 */
public class SofntSettingsActivity extends BaseFragment implements NotificationCenter.NotificationCenterDelegate {

    private static final int TYPE_HEADER = 0;
    private static final int TYPE_CHECK = 1;
    private static final int TYPE_VALUE = 2;
    private static final int TYPE_SHADOW = 3;
    private static final int TYPE_INFO = 4;

    private RecyclerListView listView;
    private ListAdapter adapter;

    private int rowCount;
    private int profileHeaderRow;
    private int phoneRow;
    private int usernamesRow;
    private int starsRow;
    private int tonRow;
    private int giftsRow;
    private int giftsSectionRow;
    private int streamerRow;
    private int streamerInfoRow;
    private int autoHideHeaderRow;
    private int autoHideRecentsRow;
    private int autoHideAlwaysRow;
    private int autoHideInfoRow;
    private int pingRow;
    private int pingSettingsRow;
    private int pingInfoRow;
    private int hideHeaderRow;
    private int hideRow;
    private int hideAppRow;
    private int hidePinRow;
    private int hideIconRow;
    private int hideInfoRow;
    private int aboutHeaderRow;
    private int versionRow;
    private int aboutInfoRow;

    @Override
    public boolean onFragmentCreate() {
        NotificationCenter.getGlobalInstance().addObserver(this, NotificationCenter.sofntProfileDataChanged);
        NotificationCenter.getGlobalInstance().addObserver(this, NotificationCenter.sofntConfigChanged);
        updateRows();
        return super.onFragmentCreate();
    }

    @Override
    public void onFragmentDestroy() {
        NotificationCenter.getGlobalInstance().removeObserver(this, NotificationCenter.sofntProfileDataChanged);
        NotificationCenter.getGlobalInstance().removeObserver(this, NotificationCenter.sofntConfigChanged);
        super.onFragmentDestroy();
    }

    @Override
    public void didReceivedNotification(int id, int account, Object... args) {
        if (adapter != null) {
            adapter.notifyDataSetChanged();
        }
    }

    private void updateRows() {
        rowCount = 0;
        profileHeaderRow = rowCount++;
        phoneRow = rowCount++;
        usernamesRow = rowCount++;
        starsRow = rowCount++;
        tonRow = rowCount++;
        giftsRow = rowCount++;
        giftsSectionRow = rowCount++;
        streamerRow = rowCount++;
        streamerInfoRow = rowCount++;
        autoHideHeaderRow = rowCount++;
        autoHideRecentsRow = rowCount++;
        autoHideAlwaysRow = rowCount++;
        autoHideInfoRow = rowCount++;
        pingRow = rowCount++;
        pingSettingsRow = rowCount++;
        pingInfoRow = rowCount++;
        hideHeaderRow = rowCount++;
        hideRow = rowCount++;
        hideAppRow = rowCount++;
        hidePinRow = rowCount++;
        hideIconRow = rowCount++;
        hideInfoRow = rowCount++;
        aboutHeaderRow = rowCount++;
        versionRow = rowCount++;
        aboutInfoRow = rowCount++;
    }

    @Override
    public View createView(Context context) {
        actionBar.setBackButtonImage(R.drawable.ic_ab_back);
        actionBar.setAllowOverlayTitle(true);
        actionBar.setTitle(LocaleController.getString(R.string.SofntSettings));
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
            if (position == phoneRow) {
                SofntEditors.editPhone(this);
            } else if (position == usernamesRow) {
                SofntEditors.editUsernames(this);
            } else if (position == starsRow) {
                SofntEditors.editStars(this);
            } else if (position == tonRow) {
                SofntEditors.editTon(this);
            } else if (position == giftsRow) {
                SofntEditors.editGifts(this);
            } else if (position == giftsSectionRow) {
                presentFragment(new SofntGiftsActivity(SofntGiftsActivity.MODE_HUB));
            } else if (position == streamerRow) {
                boolean enabled = !SofntConfig.isStreamerMode();
                SofntConfig.put(SofntKeys.STREAMER_MODE, enabled);
                if (view instanceof TextCheckCell) {
                    ((TextCheckCell) view).setChecked(enabled);
                }
            } else if (position == pingRow) {
                boolean enabled = !SofntConfig.getBoolean(SofntKeys.PING_INDICATOR);
                SofntConfig.put(SofntKeys.PING_INDICATOR, enabled);
                com.sofnt.messenger.ping.SofntPing.refresh();
                if (view instanceof TextCheckCell) {
                    ((TextCheckCell) view).setChecked(enabled);
                }
            } else if (position == pingSettingsRow) {
                presentFragment(new SofntPingSettingsActivity());
            } else if (position == autoHideRecentsRow || position == autoHideAlwaysRow) {
                String key = position == autoHideRecentsRow ? SofntKeys.AUTOHIDE_RECENTS : SofntKeys.AUTOHIDE_ALWAYS;
                boolean enabled = !SofntConfig.getBoolean(key);
                SofntConfig.put(key, enabled);
                com.sofnt.messenger.hide.SofntAutoHide.refresh();
                if (view instanceof TextCheckCell) {
                    ((TextCheckCell) view).setChecked(enabled);
                }
            } else if (position == hideRow) {
                toggleHide(view);
            } else if (position == hideAppRow) {
                chooseDisguise();
            } else if (position == hidePinRow) {
                pinWidget();
            } else if (position == hideIconRow) {
                boolean hide = !SofntConfig.getBoolean(SofntKeys.HIDE_ICON_HIDDEN);
                if (hide && !DisguiseManager.hasWidget(getParentActivity())) {
                    Toast.makeText(getParentActivity(), LocaleController.getString(R.string.SofntHideNeedWidget), Toast.LENGTH_LONG).show();
                    return;
                }
                DisguiseManager.setLauncherIconVisible(getParentActivity(), !hide);
                if (view instanceof TextCheckCell) {
                    ((TextCheckCell) view).setChecked(hide);
                }
            }
        });
        frameLayout.addView(listView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT, Gravity.TOP | Gravity.LEFT));
        return fragmentView;
    }

    @Override
    public void onResume() {
        super.onResume();
        if (adapter != null) {
            adapter.notifyDataSetChanged();
        }
    }

    private long ownId() {
        return UserConfig.getInstance(currentAccount).getClientUserId();
    }

    private void toggleHide(View view) {
        if (getParentActivity() == null) {
            return;
        }
        if (DisguiseManager.isEnabled()) {
            SofntConfig.put(SofntKeys.HIDE_ENABLED, false);
            DisguiseManager.updateWidgets(getParentActivity());
            if (view instanceof TextCheckCell) {
                ((TextCheckCell) view).setChecked(false);
            }
            return;
        }
        DisguiseManager.App app = DisguiseManager.current(getParentActivity());
        if (app == null) {
            app = DisguiseManager.random(getParentActivity());
            DisguiseManager.choose(app);
        }
        if (app == null) {
            Toast.makeText(getParentActivity(), LocaleController.getString(R.string.SofntHideNoApps), Toast.LENGTH_LONG).show();
            return;
        }
        SofntConfig.put(SofntKeys.HIDE_ENABLED, true);
        DisguiseManager.applyToActivity(getParentActivity());
        DisguiseManager.updateWidgets(getParentActivity());
        if (view instanceof TextCheckCell) {
            ((TextCheckCell) view).setChecked(true);
        }
        if (adapter != null) {
            adapter.notifyDataSetChanged();
        }
    }

    private void chooseDisguise() {
        if (getParentActivity() == null) {
            return;
        }
        final List<DisguiseManager.App> apps = DisguiseManager.candidates(getParentActivity());
        if (apps.isEmpty()) {
            Toast.makeText(getParentActivity(), LocaleController.getString(R.string.SofntHideNoApps), Toast.LENGTH_LONG).show();
            return;
        }
        CharSequence[] items = new CharSequence[apps.size() + 1];
        items[0] = LocaleController.getString(R.string.SofntHideRandom);
        for (int i = 0; i < apps.size(); i++) {
            items[i + 1] = apps.get(i).label;
        }
        AlertDialog.Builder builder = new AlertDialog.Builder(getParentActivity(), getResourceProvider());
        builder.setTitle(LocaleController.getString(R.string.SofntHideApp));
        builder.setItems(items, (dialog, which) -> {
            DisguiseManager.App picked = which == 0 ? apps.get(new java.util.Random().nextInt(apps.size())) : apps.get(which - 1);
            DisguiseManager.choose(picked);
            if (DisguiseManager.isEnabled()) {
                DisguiseManager.applyToActivity(getParentActivity());
            }
            if (adapter != null) {
                adapter.notifyDataSetChanged();
            }
        });
        builder.setNegativeButton(LocaleController.getString(R.string.Cancel), null);
        showDialog(builder.create());
    }

    private void pinWidget() {
        if (getParentActivity() == null) {
            return;
        }
        boolean ok = DisguiseManager.requestPinWidget(getParentActivity());
        Toast.makeText(getParentActivity(), LocaleController.getString(ok ? R.string.SofntHidePinSent : R.string.SofntHidePinFail), Toast.LENGTH_LONG).show();
    }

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
            int position = holder.getAdapterPosition();
            return position == phoneRow || position == usernamesRow || position == starsRow || position == tonRow || position == giftsRow || position == giftsSectionRow || position == streamerRow || position == pingRow || position == pingSettingsRow || position == autoHideRecentsRow || position == autoHideAlwaysRow || position == hideRow || position == hideAppRow || position == hidePinRow || position == hideIconRow;
        }

        @Override
        public int getItemViewType(int position) {
            if (position == profileHeaderRow || position == aboutHeaderRow || position == hideHeaderRow || position == autoHideHeaderRow) {
                return TYPE_HEADER;
            } else if (position == streamerRow || position == pingRow || position == autoHideRecentsRow || position == autoHideAlwaysRow || position == hideRow || position == hideIconRow) {
                return TYPE_CHECK;
            } else if (position == phoneRow || position == usernamesRow || position == starsRow || position == tonRow || position == giftsRow || position == giftsSectionRow || position == pingSettingsRow || position == versionRow || position == hideAppRow || position == hidePinRow) {
                return TYPE_VALUE;
            } else if (position == streamerInfoRow || position == autoHideInfoRow || position == pingInfoRow || position == aboutInfoRow || position == hideInfoRow) {
                return TYPE_INFO;
            }
            return TYPE_SHADOW;
        }

        @Override
        public RecyclerView.ViewHolder onCreateViewHolder(ViewGroup parent, int viewType) {
            View view;
            switch (viewType) {
                case TYPE_HEADER:
                    view = new HeaderCell(context);
                    view.setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundWhite));
                    break;
                case TYPE_CHECK:
                    view = new TextCheckCell(context);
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
                case TYPE_HEADER: {
                    HeaderCell cell = (HeaderCell) holder.itemView;
                    cell.setText(position == profileHeaderRow
                            ? LocaleController.getString(R.string.SofntSettingsProfile)
                            : position == hideHeaderRow
                            ? LocaleController.getString(R.string.SofntHideHeader)
                            : position == autoHideHeaderRow
                            ? LocaleController.getString(R.string.SofntAutoHideHeader)
                            : LocaleController.getString(R.string.SofntSettingsAbout));
                    break;
                }
                case TYPE_CHECK: {
                    TextCheckCell cell = (TextCheckCell) holder.itemView;
                    if (position == pingRow) {
                        cell.setTextAndCheck(LocaleController.getString(R.string.SofntPing), SofntConfig.getBoolean(SofntKeys.PING_INDICATOR), false);
                    } else if (position == autoHideRecentsRow) {
                        cell.setTextAndCheck(LocaleController.getString(R.string.SofntAutoHideRecents), SofntConfig.getBoolean(SofntKeys.AUTOHIDE_RECENTS), false);
                    } else if (position == autoHideAlwaysRow) {
                        cell.setTextAndCheck(LocaleController.getString(R.string.SofntAutoHideAlways), SofntConfig.getBoolean(SofntKeys.AUTOHIDE_ALWAYS), false);
                    } else if (position == hideRow) {
                        cell.setTextAndCheck(LocaleController.getString(R.string.SofntHideMode), DisguiseManager.isEnabled(), false);
                    } else if (position == hideIconRow) {
                        cell.setTextAndCheck(LocaleController.getString(R.string.SofntHideIcon), SofntConfig.getBoolean(SofntKeys.HIDE_ICON_HIDDEN), false);
                    } else {
                        cell.setTextAndCheck(LocaleController.getString(R.string.SofntStreamerMode), SofntConfig.isStreamerMode(), false);
                    }
                    break;
                }
                case TYPE_VALUE: {
                    TextCell cell = (TextCell) holder.itemView;
                    if (position == phoneRow) {
                        ProfileData data = ProfileDataStore.getOwn(ownId());
                        String clean = com.sofnt.messenger.profile.SofntPhone.fromStored(data.phone);
                        String shown = clean != null ? com.sofnt.messenger.profile.SofntPhone.display(clean) : LocaleController.getString(R.string.SofntPhoneAsTelegram);
                        cell.setTextAndValue(LocaleController.getString(R.string.SofntEditPhone), shown, false);
                    } else if (position == starsRow) {
                        Long v = ProfileDataStore.getOwn(ownId()).stars;
                        cell.setTextAndValue(LocaleController.getString(R.string.SofntEditStars), v == null ? LocaleController.getString(R.string.SofntPhoneAsTelegram) : String.valueOf(v), false);
                    } else if (position == tonRow) {
                        String v = ProfileDataStore.getOwn(ownId()).tonBalance;
                        cell.setTextAndValue(LocaleController.getString(R.string.SofntEditTon), v == null ? LocaleController.getString(R.string.SofntPhoneAsTelegram) : v, false);
                    } else if (position == giftsRow) {
                        Integer v = ProfileDataStore.getOwn(ownId()).giftsCount;
                        cell.setTextAndValue(LocaleController.getString(R.string.SofntEditGifts), v == null ? LocaleController.getString(R.string.SofntPhoneAsTelegram) : String.valueOf(v), false);
                    } else if (position == giftsSectionRow) {
                        cell.setTextAndValue(LocaleController.getString(R.string.SofntGifts), "", false);
                    } else if (position == hideAppRow) {
                        String label = SofntConfig.getString(SofntKeys.HIDE_LABEL);
                        cell.setTextAndValue(LocaleController.getString(R.string.SofntHideApp), label.isEmpty() ? LocaleController.getString(R.string.SofntHideNotChosen) : label, false);
                    } else if (position == hidePinRow) {
                        cell.setTextAndValue(LocaleController.getString(R.string.SofntHidePin), "", false);
                    } else if (position == pingSettingsRow) {
                        cell.setTextAndValue(LocaleController.getString(R.string.SofntPingSettings), LocaleController.getString(R.string.SofntPingSettingsValue), false);
                    } else if (position == usernamesRow) {
                        ProfileData data = ProfileDataStore.getOwn(ownId());
                        StringBuilder names = new StringBuilder();
                        for (String name : data.secondUsernames) {
                            if (names.length() > 0) {
                                names.append(", ");
                            }
                            names.append('@').append(name);
                        }
                        String shown = names.length() > 0 ? names.toString() : LocaleController.getString(R.string.SofntNoneSet);
                        cell.setTextAndValue(LocaleController.getString(R.string.SofntEditUsernames), shown, false);
                    } else {
                        cell.setTextAndValue(LocaleController.getString(R.string.SofntVersion), "SoFntGram, Telegram " + BuildVars.BUILD_VERSION_STRING, false);
                    }
                    break;
                }
                case TYPE_INFO: {
                    TextInfoPrivacyCell cell = (TextInfoPrivacyCell) holder.itemView;
                    cell.setBackgroundDrawable(Theme.getThemedDrawableByKey(context, R.drawable.greydivider, Theme.key_windowBackgroundGrayShadow));
                    cell.setText(position == streamerInfoRow
                            ? LocaleController.getString(R.string.SofntStreamerModeInfo)
                            : position == autoHideInfoRow
                            ? LocaleController.getString(R.string.SofntAutoHideInfo)
                            : position == pingInfoRow
                            ? LocaleController.getString(R.string.SofntPingInfo)
                            : position == hideInfoRow
                            ? LocaleController.getString(R.string.SofntHideModeInfo) + "\n\n" + LocaleController.getString(R.string.SofntHideIconInfo)
                            : LocaleController.getString(R.string.SofntAboutInfo));
                    break;
                }
                default:
                    break;
            }
        }
    }
}
