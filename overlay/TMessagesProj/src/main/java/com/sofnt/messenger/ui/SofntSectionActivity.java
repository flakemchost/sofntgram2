package com.sofnt.messenger.ui;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.Toast;

import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.sofnt.messenger.SofntConfig;
import com.sofnt.messenger.SofntKeys;
import com.sofnt.messenger.backup.SofntBackup;
import com.sofnt.messenger.backup.SofntBackupHost;
import com.sofnt.messenger.hide.DisguiseManager;
import com.sofnt.messenger.profile.localdata.ProfileData;
import com.sofnt.messenger.profile.localdata.ProfileDataStore;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.BuildVars;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.R;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.Utilities;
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

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.text.DateFormat;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * One screen of working SoFntGram settings, opened from the settings menu (SofntSettingsActivity -> SofntMenuActivity).
 * The section id (SofntMenuNode.section) decides which rows are shown; every row changes something that already works.
 * New features get their own case in updateRows() together with the section id in SofntMenuTree.
 */
public class SofntSectionActivity extends BaseFragment implements NotificationCenter.NotificationCenterDelegate {

    private static final int TYPE_HEADER = 0;
    private static final int TYPE_CHECK = 1;
    private static final int TYPE_VALUE = 2;
    private static final int TYPE_SHADOW = 3;
    private static final int TYPE_INFO = 4;

    private static final int REQUEST_BACKUP_EXPORT = 7301;
    private static final int REQUEST_BACKUP_IMPORT = 7302;

    private final String section;

    public SofntSectionActivity(String section) {
        this.section = section;
    }

    private RecyclerListView listView;
    private ListAdapter adapter;

    private int rowCount;
    private int profileHeaderRow;
    private int phoneRow, numbersRow, tagsRow;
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
    private int burstRow, styleRow, burstInfoRow;
    private int pingRow;
    private int pingSettingsRow;
    private int pingInfoRow;
    private int hideHeaderRow;
    private int hideRow;
    private int hideAppRow;
    private int hidePinRow;
    private int hideIconRow;
    private int hideInfoRow;
    private int backupHeaderRow;
    private int backupExportRow;
    private int backupImportRow;
    private int backupInfoRow;
    private int themeCreateHeaderRow;
    private int themeCreateRow;
    private int themeCreateInfoRow;
    private int themeFilesHeaderRow;
    private int themeImportRow;
    private int themeExportRow;
    private int themeInfoRow;
    private int themeLayersRow;
    private int themeAutoRow;
    private int aboutHeaderRow;
    private int filterRow;
    private int filterInfoRow;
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

    private static String[] reactionStyles() {
        return new String[] {
            LocaleController.getString(R.string.SofntBurstRandom),
            LocaleController.getString(R.string.SofntBurstPop),
            LocaleController.getString(R.string.SofntBurstFountain),
            LocaleController.getString(R.string.SofntBurstSpiral)
        };
    }

    private void updateRows() {
        rowCount = 0;
        profileHeaderRow = numbersRow = tagsRow = phoneRow = usernamesRow = starsRow = tonRow = giftsRow = giftsSectionRow = -1;
        streamerRow = streamerInfoRow = autoHideHeaderRow = autoHideRecentsRow = autoHideAlwaysRow = autoHideInfoRow = -1;
        pingRow = pingSettingsRow = pingInfoRow = hideHeaderRow = hideRow = hideAppRow = hidePinRow = hideIconRow = hideInfoRow = -1;
        backupHeaderRow = backupExportRow = backupImportRow = backupInfoRow = aboutHeaderRow = versionRow = aboutInfoRow = -1;
        filterRow = filterInfoRow = -1;
        themeCreateHeaderRow = themeCreateRow = themeCreateInfoRow = themeFilesHeaderRow = themeImportRow = themeExportRow = themeInfoRow = themeLayersRow = themeAutoRow = -1;
        burstRow = styleRow = burstInfoRow = -1;
        switch (section) {
            case "chats_reactions":
                burstRow = rowCount++;
                styleRow = rowCount++;
                burstInfoRow = rowCount++;
                break;
            case "profile_mydata":
                phoneRow = rowCount++;
                numbersRow = rowCount++;
                tagsRow = rowCount++;
                usernamesRow = rowCount++;
                break;
            case "integrations_music":
                break; // opened as SofntMusicActivity by SofntMenuActivity; this screen is never built for it
            case "profile_look":
                break; // SofntMenuActivity opens LookActivity directly
            case "profile_gifts":
                giftsSectionRow = rowCount++;
                giftsRow = rowCount++;
                break;
            case "profile_balances":
                starsRow = rowCount++;
                tonRow = rowCount++;
                break;
            case "protect_privacy":
                streamerRow = rowCount++;
                streamerInfoRow = rowCount++;
                hideRow = rowCount++;
                hideAppRow = rowCount++;
                hidePinRow = rowCount++;
                hideIconRow = rowCount++;
                hideInfoRow = rowCount++;
                break;
            case "protect_auto":
                autoHideRecentsRow = rowCount++;
                autoHideAlwaysRow = rowCount++;
                autoHideInfoRow = rowCount++;
                break;
            case "design_themes":
                themeCreateHeaderRow = rowCount++;
                themeCreateRow = rowCount++;
                themeCreateInfoRow = rowCount++;
                themeFilesHeaderRow = rowCount++;
                themeImportRow = rowCount++;
                themeExportRow = rowCount++;
                themeLayersRow = rowCount++;
                themeAutoRow = rowCount++;
                themeInfoRow = rowCount++;
                break;
            case "design_statusbar":
            case "design_wallpapers":
            case "design_fonts":
            case "design_parallax":
            case "design_animations":
            case "design_bubbles":
            case "design_reactive":
                break; // FR-50: opened as their own screens by SofntMenuActivity (SofntThemeWallpaperActivity, SofntReactiveActivity)
            case "design_filter":
                filterRow = rowCount++;
                filterInfoRow = rowCount++;
                break;
            case "net_connection":
                pingRow = rowCount++;
                pingSettingsRow = rowCount++;
                pingInfoRow = rowCount++;
                break;
            case "data_backup":
                backupExportRow = rowCount++;
                backupImportRow = rowCount++;
                backupInfoRow = rowCount++;
                break;
            case "about_info":
                versionRow = rowCount++;
                aboutInfoRow = rowCount++;
                break;
            default:
                break;
        }
    }

    @Override
    public View createView(Context context) {
        actionBar.setBackButtonImage(R.drawable.ic_ab_back);
        actionBar.setAllowOverlayTitle(true);
        actionBar.setTitle(SofntMenuRes.title(context, com.sofnt.messenger.menu.SofntMenuTree.findBySection(section)));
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
            if (position == burstRow) {
                boolean on = !SofntConfig.getBoolean(SofntKeys.REACTION_BURST);
                SofntConfig.put(SofntKeys.REACTION_BURST, on);
                if (view instanceof TextCheckCell) ((TextCheckCell) view).setChecked(on);
                return;
            }
            if (position == styleRow) {
                AlertDialog.Builder picker = new AlertDialog.Builder(getParentActivity(), getResourceProvider());
                picker.setTitle(LocaleController.getString(R.string.SofntBurstStyle));
                picker.setItems(reactionStyles(), (dialog, which) -> SofntConfig.put(SofntKeys.REACTION_STYLE, which));
                showDialog(picker.create());
                return;
            }
            if (position == numbersRow || position == tagsRow) {
                if (position == tagsRow) ChatTags.browse(this);
                else NumberSheet.open(this, 0);
                return;
            }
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
            } else if (position == filterRow) {
                boolean enabled = !SofntConfig.getBoolean(SofntKeys.COLOR_FILTER_BW);
                SofntConfig.put(SofntKeys.COLOR_FILTER_BW, enabled);
                com.sofnt.messenger.filter.SofntColorFilter.refresh();
                if (view instanceof TextCheckCell) {
                    ((TextCheckCell) view).setChecked(enabled);
                }
            } else if (position == themeCreateRow) {
                SofntThemeUi.startCreate(this);
            } else if (position == themeImportRow) {
                SofntThemeUi.startImport(this);
            } else if (position == themeExportRow) {
                SofntThemeUi.startExport(this);
            } else if (position == themeLayersRow) {
                SofntThemeUi.startLayers(this);
            } else if (position == themeAutoRow) {
                boolean enabled = !SofntConfig.getBoolean(SofntKeys.THEME_AUTO_SWITCH);
                SofntConfig.put(SofntKeys.THEME_AUTO_SWITCH, enabled);
                if (view instanceof TextCheckCell) {
                    ((TextCheckCell) view).setChecked(enabled);
                }
            } else if (position == backupExportRow) {
                startBackupExport();
            } else if (position == backupImportRow) {
                startBackupImport();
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

    // ------------------------------------------------------------------ backup (FR-58)

    private void startBackupExport() {
        if (getParentActivity() == null) {
            return;
        }
        Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("application/octet-stream");
        intent.putExtra(Intent.EXTRA_TITLE, "SoFntGram_" + new SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(new Date()) + ".sofntbackup");
        startActivityForResult(intent, REQUEST_BACKUP_EXPORT);
    }

    private void startBackupImport() {
        if (getParentActivity() == null) {
            return;
        }
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("*/*"); // the .sofntbackup extension has no mime type of its own
        startActivityForResult(intent, REQUEST_BACKUP_IMPORT);
    }

    @Override
    public void onActivityResultFragment(int requestCode, int resultCode, Intent data) {
        if (resultCode != Activity.RESULT_OK || data == null || data.getData() == null) {
            return;
        }
        if (SofntThemeUi.handles(requestCode)) {
            SofntThemeUi.onResult(this, requestCode, data.getData());
        } else if (requestCode == REQUEST_BACKUP_EXPORT) {
            runBackupExport(data.getData());
        } else if (requestCode == REQUEST_BACKUP_IMPORT) {
            askBackupRestore(data.getData());
        }
    }

    private void runBackupExport(Uri uri) {
        final Context context = getParentActivity();
        if (context == null) {
            return;
        }
        final AlertDialog progress = new AlertDialog(context, AlertDialog.ALERT_TYPE_SPINNER);
        progress.show();
        Utilities.globalQueue.postRunnable(() -> {
            boolean ok = false;
            try (OutputStream raw = context.getContentResolver().openOutputStream(uri, "wt")) {
                if (raw != null) {
                    BufferedOutputStream out = new BufferedOutputStream(raw, 64 * 1024);
                    SofntBackupHost.export(out);
                    out.flush();
                    ok = true;
                }
            } catch (Exception ignore) {
                ok = false;
            }
            final boolean saved = ok;
            AndroidUtilities.runOnUIThread(() -> {
                progress.dismiss();
                Context c = getParentActivity();
                if (c != null) {
                    Toast.makeText(c, LocaleController.getString(saved ? R.string.SofntBackupSaved : R.string.SofntBackupSaveFailed), Toast.LENGTH_LONG).show();
                }
                if (adapter != null) {
                    adapter.notifyDataSetChanged();
                }
            });
        });
    }

    private void askBackupRestore(Uri uri) {
        if (getParentActivity() == null) {
            return;
        }
        AlertDialog.Builder builder = new AlertDialog.Builder(getParentActivity(), getResourceProvider());
        builder.setTitle(LocaleController.getString(R.string.SofntBackupAskTitle));
        builder.setMessage(LocaleController.getString(R.string.SofntBackupAskText));
        builder.setPositiveButton(LocaleController.getString(R.string.SofntBackupRestore), (d, w) -> runBackupRestore(uri));
        builder.setNegativeButton(LocaleController.getString(R.string.Cancel), null);
        showDialog(builder.create());
    }

    private void runBackupRestore(Uri uri) {
        final Context context = getParentActivity();
        if (context == null) {
            return;
        }
        final AlertDialog progress = new AlertDialog(context, AlertDialog.ALERT_TYPE_SPINNER);
        progress.show();
        Utilities.globalQueue.postRunnable(() -> {
            SofntBackup.Result result = null;
            int errorRes = 0;
            try (InputStream raw = context.getContentResolver().openInputStream(uri)) {
                if (raw == null) {
                    errorRes = R.string.SofntBackupErrFailed;
                } else {
                    result = SofntBackupHost.restore(new BufferedInputStream(raw, 64 * 1024));
                }
            } catch (SofntBackup.BackupException e) {
                errorRes = "not_backup".equals(e.code) ? R.string.SofntBackupErrNotBackup
                        : "too_new".equals(e.code) ? R.string.SofntBackupErrTooNew
                        : "too_big".equals(e.code) ? R.string.SofntBackupErrTooBig
                        : R.string.SofntBackupErrBroken;
            } catch (Exception e) {
                errorRes = R.string.SofntBackupErrFailed;
            }
            final SofntBackup.Result done = result;
            final int error = errorRes;
            AndroidUtilities.runOnUIThread(() -> {
                progress.dismiss();
                if (done != null) {
                    SofntBackupHost.afterRestore(done);
                }
                showBackupResult(done, error);
                if (adapter != null) {
                    adapter.notifyDataSetChanged();
                }
            });
        });
    }

    private void showBackupResult(SofntBackup.Result r, int errorRes) {
        if (getParentActivity() == null) {
            return;
        }
        AlertDialog.Builder b = new AlertDialog.Builder(getParentActivity(), getResourceProvider());
        b.setTitle(LocaleController.getString(R.string.SofntBackupImport));
        if (r == null) {
            b.setMessage(LocaleController.getString(errorRes));
        } else {
            StringBuilder sb = new StringBuilder(String.format(LocaleController.getString(R.string.SofntBackupDone), r.configApplied, r.profiles, r.files));
            int skipped = r.configSkipped + r.filesSkipped + r.blocksSkipped;
            if (skipped > 0) {
                sb.append("\n").append(String.format(LocaleController.getString(R.string.SofntBackupSkipped), skipped));
            }
            if (r.files > 0) {
                sb.append("\n\n").append(LocaleController.getString(R.string.SofntBackupRestart));
            }
            b.setMessage(sb.toString());
        }
        b.setPositiveButton(LocaleController.getString(R.string.OK), null);
        showDialog(b.create());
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
            return position == burstRow || position == styleRow || position == numbersRow || position == tagsRow || position == phoneRow || position == usernamesRow || position == starsRow || position == tonRow || position == giftsRow || position == giftsSectionRow || position == streamerRow || position == pingRow || position == pingSettingsRow || position == autoHideRecentsRow || position == autoHideAlwaysRow || position == hideRow || position == hideAppRow || position == hidePinRow || position == hideIconRow || position == backupExportRow || position == backupImportRow || position == filterRow || position == themeCreateRow || position == themeImportRow || position == themeExportRow || position == themeLayersRow || position == themeAutoRow;
        }

        @Override
        public int getItemViewType(int position) {
            if (position == profileHeaderRow || position == aboutHeaderRow || position == hideHeaderRow || position == autoHideHeaderRow || position == backupHeaderRow || position == themeCreateHeaderRow || position == themeFilesHeaderRow) {
                return TYPE_HEADER;
            } else if (position == burstRow || position == streamerRow || position == pingRow || position == autoHideRecentsRow || position == autoHideAlwaysRow || position == hideRow || position == hideIconRow || position == filterRow || position == themeAutoRow) {
                return TYPE_CHECK;
            } else if (position == styleRow || position == numbersRow || position == tagsRow || position == phoneRow || position == usernamesRow || position == starsRow || position == tonRow || position == giftsRow || position == giftsSectionRow || position == pingSettingsRow || position == versionRow || position == hideAppRow || position == hidePinRow || position == backupExportRow || position == backupImportRow || position == themeCreateRow || position == themeImportRow || position == themeExportRow || position == themeLayersRow) {
                return TYPE_VALUE;
            } else if (position == burstInfoRow || position == streamerInfoRow || position == autoHideInfoRow || position == pingInfoRow || position == aboutInfoRow || position == hideInfoRow || position == backupInfoRow || position == filterInfoRow || position == themeCreateInfoRow || position == themeInfoRow) {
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
                            : position == themeCreateHeaderRow
                            ? LocaleController.getString(R.string.SofntThemeHeaderNew)
                            : position == themeFilesHeaderRow
                            ? LocaleController.getString(R.string.SofntThemeHeaderFiles)
                            : position == hideHeaderRow
                            ? LocaleController.getString(R.string.SofntHideHeader)
                            : position == autoHideHeaderRow
                            ? LocaleController.getString(R.string.SofntAutoHideHeader)
                            : position == backupHeaderRow
                            ? LocaleController.getString(R.string.SofntBackupHeader)
                            : LocaleController.getString(R.string.SofntSettingsAbout));
                    break;
                }
                case TYPE_CHECK: {
                    TextCheckCell cell = (TextCheckCell) holder.itemView;
                    if (position == burstRow) {
                        cell.setTextAndCheck(LocaleController.getString(R.string.SofntBurstTitle), SofntConfig.getBoolean(SofntKeys.REACTION_BURST), true);
                    } else if (position == pingRow) {
                        cell.setTextAndCheck(LocaleController.getString(R.string.SofntPing), SofntConfig.getBoolean(SofntKeys.PING_INDICATOR), false);
                    } else if (position == autoHideRecentsRow) {
                        cell.setTextAndCheck(LocaleController.getString(R.string.SofntAutoHideRecents), SofntConfig.getBoolean(SofntKeys.AUTOHIDE_RECENTS), false);
                    } else if (position == autoHideAlwaysRow) {
                        cell.setTextAndCheck(LocaleController.getString(R.string.SofntAutoHideAlways), SofntConfig.getBoolean(SofntKeys.AUTOHIDE_ALWAYS), false);
                    } else if (position == hideRow) {
                        cell.setTextAndCheck(LocaleController.getString(R.string.SofntHideMode), DisguiseManager.isEnabled(), false);
                    } else if (position == themeAutoRow) {
                        cell.setTextAndCheck(LocaleController.getString(R.string.SofntThemeAuto), SofntConfig.getBoolean(SofntKeys.THEME_AUTO_SWITCH), false);
                    } else if (position == filterRow) {
                        cell.setTextAndCheck(LocaleController.getString(R.string.SofntFilterBw), SofntConfig.getBoolean(SofntKeys.COLOR_FILTER_BW), false);
                    } else if (position == hideIconRow) {
                        cell.setTextAndCheck(LocaleController.getString(R.string.SofntHideIcon), SofntConfig.getBoolean(SofntKeys.HIDE_ICON_HIDDEN), false);
                    } else {
                        cell.setTextAndCheck(LocaleController.getString(R.string.SofntStreamerMode), SofntConfig.isStreamerMode(), false);
                    }
                    break;
                }
                case TYPE_VALUE: {
                    TextCell cell = (TextCell) holder.itemView;
                    if (position == styleRow) {
                        String[] names = reactionStyles();
                        int style = SofntConfig.getInt(SofntKeys.REACTION_STYLE);
                        cell.setTextAndValue(LocaleController.getString(R.string.SofntBurstStyle),
                                names[style >= 0 && style < names.length ? style : 0], false);
                    } else if (position == numbersRow || position == tagsRow) {
                        cell.setTextAndValue(LocaleController.getString(position == numbersRow ? R.string.SofntNumbers : R.string.SofntTagsTitle), "", true);
                    } else if (position == phoneRow) {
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
                    } else if (position == backupExportRow) {
                        long last = SofntConfig.getLong(SofntKeys.BACKUP_LAST_EXPORT);
                        String shown = last == 0
                                ? LocaleController.getString(R.string.SofntBackupNever)
                                : String.format(LocaleController.getString(R.string.SofntBackupLast), DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(new Date(last)));
                        cell.setTextAndValue(LocaleController.getString(R.string.SofntBackupExport), shown, false);
                    } else if (position == backupImportRow) {
                        cell.setTextAndValue(LocaleController.getString(R.string.SofntBackupImport), "", false);
                    } else if (position == themeCreateRow) {
                        cell.setTextAndValue(LocaleController.getString(R.string.SofntThemeCreate), LocaleController.getString(R.string.SofntThemeCreateValue), false);
                    } else if (position == themeImportRow) {
                        cell.setTextAndValue(LocaleController.getString(R.string.SofntThemeImport), LocaleController.getString(R.string.SofntThemeImportValue), false);
                    } else if (position == themeLayersRow) {
                        cell.setTextAndValue(LocaleController.getString(R.string.SofntThemeLayers), LocaleController.getString(R.string.SofntThemeLayersValue), false);
                    } else if (position == themeExportRow) {
                        cell.setTextAndValue(LocaleController.getString(R.string.SofntThemeExport), LocaleController.getString(R.string.SofntThemeExportValue), false);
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
                    cell.setText(position == themeCreateInfoRow
                            ? LocaleController.getString(R.string.SofntThemeCreateInfo)
                            : position == themeInfoRow
                            ? LocaleController.getString(R.string.SofntThemeFilesInfo)
                            : position == streamerInfoRow
                            ? LocaleController.getString(R.string.SofntStreamerModeInfo)
                            : position == autoHideInfoRow
                            ? LocaleController.getString(R.string.SofntAutoHideInfo)
                            : position == burstInfoRow
                            ? LocaleController.getString(R.string.SofntBurstInfo)
                            : position == pingInfoRow
                            ? LocaleController.getString(R.string.SofntPingInfo)
                            : position == filterInfoRow
                            ? LocaleController.getString(R.string.SofntFilterBwInfo)
                            : position == backupInfoRow
                            ? LocaleController.getString(R.string.SofntBackupInfo)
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
