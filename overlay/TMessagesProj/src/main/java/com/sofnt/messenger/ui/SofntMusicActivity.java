package com.sofnt.messenger.ui;

import android.content.Context;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;

import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.sofnt.messenger.SofntConfig;
import com.sofnt.messenger.SofntKeys;
import com.sofnt.messenger.music.SofntTrack;
import com.sofnt.messenger.music.app.SofntMediaListener;
import com.sofnt.messenger.music.app.SofntMusicAuth;
import com.sofnt.messenger.music.app.SofntMusicHub;

import org.telegram.messenger.LocaleController;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.R;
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

/**
 * Integrations -> Music services (FR-48): log in to Spotify (OAuth) and Yandex, choose the source, and see what plays now.
 * The track is for yourself, on the device only; nothing is sent anywhere.
 */
public class SofntMusicActivity extends BaseFragment implements NotificationCenter.NotificationCenterDelegate {

    private static final int TYPE_HEADER = 0;
    private static final int TYPE_CHECK = 1;
    private static final int TYPE_VALUE = 2;
    private static final int TYPE_INFO = 3;
    private static final int TYPE_SHADOW = 4;

    private RecyclerListView listView;
    private ListAdapter adapter;

    private int rowCount;
    private int nowHeaderRow;
    private int nowRow;
    private int enabledRow;
    private int sourceRow;
    private int nowInfoRow;
    private int spotifyHeaderRow;
    private int spotifyRow;
    private int spotifyInfoRow;
    private int yandexHeaderRow;
    private int yandexRow;
    private int yandexInfoRow;
    private int accessHeaderRow;
    private int accessRow;
    private int accessInfoRow;

    @Override
    public boolean onFragmentCreate() {
        NotificationCenter.getGlobalInstance().addObserver(this, NotificationCenter.sofntConfigChanged);
        rowCount = 0;
        nowHeaderRow = rowCount++;
        nowRow = rowCount++;
        enabledRow = rowCount++;
        sourceRow = rowCount++;
        nowInfoRow = rowCount++;
        spotifyHeaderRow = rowCount++;
        spotifyRow = rowCount++;
        spotifyInfoRow = rowCount++;
        yandexHeaderRow = rowCount++;
        yandexRow = rowCount++;
        yandexInfoRow = rowCount++;
        accessHeaderRow = rowCount++;
        accessRow = rowCount++;
        accessInfoRow = rowCount++;
        return super.onFragmentCreate();
    }

    @Override
    public void onFragmentDestroy() {
        NotificationCenter.getGlobalInstance().removeObserver(this, NotificationCenter.sofntConfigChanged);
        super.onFragmentDestroy();
    }

    @Override
    public void didReceivedNotification(int id, int account, Object... args) {
        if (adapter != null) {
            adapter.notifyDataSetChanged();
        }
    }

    @Override
    public void onResume() {
        super.onResume();
        if (adapter != null) {
            adapter.notifyDataSetChanged(); // the notification access may have been changed in the system settings
        }
    }

    @Override
    public View createView(Context context) {
        actionBar.setBackButtonImage(R.drawable.ic_ab_back);
        actionBar.setAllowOverlayTitle(true);
        actionBar.setTitle(LocaleController.getString(R.string.sofnt_menu_integrations_music_title));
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
            Context c = getParentActivity();
            if (c == null) {
                return;
            }
            if (position == enabledRow) {
                boolean enabled = !SofntConfig.getBoolean(SofntKeys.NOW_PLAYING_ENABLED);
                SofntConfig.put(SofntKeys.NOW_PLAYING_ENABLED, enabled);
                if (view instanceof TextCheckCell) {
                    ((TextCheckCell) view).setChecked(enabled);
                }
                SofntMusicHub.refresh();
            } else if (position == sourceRow) {
                chooseSource();
            } else if (position == spotifyRow) {
                if (SofntMusicAuth.isSpotifyConnected()) {
                    askDisconnect(true);
                } else {
                    SofntMusicAuth.startSpotify(c);
                }
            } else if (position == yandexRow) {
                if (SofntMusicAuth.isYandexConnected()) {
                    askDisconnect(false);
                } else {
                    SofntMusicAuth.startYandex(c);
                }
            } else if (position == accessRow) {
                SofntMediaListener.openAccessSettings(c);
            }
        });
        frameLayout.addView(listView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));
        return fragmentView;
    }

    private static String sourceName(int source) {
        return LocaleController.getString(source == SofntMusicHub.SOURCE_SPOTIFY ? R.string.SofntMusicSourceSpotify
                : source == SofntMusicHub.SOURCE_YANDEX ? R.string.SofntMusicSourceYandex
                : R.string.SofntMusicSourceAuto);
    }

    private void chooseSource() {
        if (getParentActivity() == null) {
            return;
        }
        final int[] values = {SofntMusicHub.SOURCE_AUTO, SofntMusicHub.SOURCE_SPOTIFY, SofntMusicHub.SOURCE_YANDEX};
        CharSequence[] names = {sourceName(values[0]), sourceName(values[1]), sourceName(values[2])};
        AlertDialog.Builder builder = new AlertDialog.Builder(getParentActivity(), getResourceProvider());
        builder.setTitle(LocaleController.getString(R.string.SofntMusicSource));
        builder.setItems(names, (d, which) -> {
            SofntConfig.put(SofntKeys.NOW_PLAYING_SOURCE, values[which]);
            SofntMusicHub.refresh();
            adapter.notifyDataSetChanged();
        });
        builder.setNegativeButton(LocaleController.getString(R.string.Cancel), null);
        showDialog(builder.create());
    }

    private void askDisconnect(boolean spotify) {
        if (getParentActivity() == null) {
            return;
        }
        AlertDialog.Builder builder = new AlertDialog.Builder(getParentActivity(), getResourceProvider());
        builder.setTitle(LocaleController.getString(spotify ? R.string.SofntMusicSpotify : R.string.SofntMusicYandex));
        builder.setMessage(LocaleController.getString(R.string.SofntMusicDisconnectAsk));
        builder.setPositiveButton(LocaleController.getString(R.string.SofntMusicDisconnect), (d, w) -> {
            if (spotify) {
                SofntMusicAuth.disconnectSpotify();
            } else {
                SofntMusicAuth.disconnectYandex();
            }
        });
        builder.setNegativeButton(LocaleController.getString(R.string.Cancel), null);
        showDialog(builder.create());
    }

    private String nowText() {
        if (!SofntMusicHub.isEnabled()) {
            return LocaleController.getString(R.string.SofntMusicOff);
        }
        SofntTrack t = SofntMusicHub.current();
        if (t != null) {
            String text = t.display();
            return t.playing ? text : text + " (" + LocaleController.getString(R.string.SofntMusicPaused) + ")";
        }
        String error = SofntMusicHub.lastError();
        if ("forbidden".equals(error)) {
            return LocaleController.getString(R.string.SofntMusicErrForbidden);
        } else if ("auth".equals(error)) {
            return LocaleController.getString(R.string.SofntMusicErrAuth);
        } else if ("limit".equals(error)) {
            return LocaleController.getString(R.string.SofntMusicErrLimit);
        } else if ("network".equals(error)) {
            return LocaleController.getString(R.string.SofntMusicErrNetwork);
        }
        return LocaleController.getString(R.string.SofntMusicNothing);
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
            int p = holder.getAdapterPosition();
            return p == enabledRow || p == sourceRow || p == spotifyRow || p == yandexRow || p == accessRow;
        }

        @Override
        public int getItemViewType(int position) {
            if (position == nowHeaderRow || position == spotifyHeaderRow || position == yandexHeaderRow || position == accessHeaderRow) {
                return TYPE_HEADER;
            } else if (position == enabledRow) {
                return TYPE_CHECK;
            } else if (position == nowRow || position == sourceRow || position == spotifyRow || position == yandexRow || position == accessRow) {
                return TYPE_VALUE;
            } else if (position == nowInfoRow || position == spotifyInfoRow || position == yandexInfoRow || position == accessInfoRow) {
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
                    cell.setText(LocaleController.getString(position == nowHeaderRow ? R.string.SofntMusicNow
                            : position == spotifyHeaderRow ? R.string.SofntMusicSpotify
                            : position == yandexHeaderRow ? R.string.SofntMusicYandex
                            : R.string.SofntMusicAccessHeader));
                    break;
                }
                case TYPE_CHECK: {
                    TextCheckCell cell = (TextCheckCell) holder.itemView;
                    cell.setTextAndCheck(LocaleController.getString(R.string.SofntMusicShow), SofntMusicHub.isEnabled(), false);
                    break;
                }
                case TYPE_VALUE: {
                    TextCell cell = (TextCell) holder.itemView;
                    if (position == nowRow) {
                        cell.setTextAndValue(LocaleController.getString(R.string.SofntMusicNowTrack), nowText(), false);
                    } else if (position == sourceRow) {
                        cell.setTextAndValue(LocaleController.getString(R.string.SofntMusicSource), sourceName(SofntConfig.getInt(SofntKeys.NOW_PLAYING_SOURCE)), false);
                    } else if (position == spotifyRow) {
                        boolean on = SofntMusicAuth.isSpotifyConnected();
                        cell.setTextAndValue(LocaleController.getString(on ? R.string.SofntMusicDisconnect : R.string.SofntMusicConnect),
                                LocaleController.getString(on ? R.string.SofntMusicConnectedValue : R.string.SofntMusicNotConnected), false);
                    } else if (position == yandexRow) {
                        boolean on = SofntMusicAuth.isYandexConnected();
                        String name = SofntMusicAuth.yandexName();
                        cell.setTextAndValue(LocaleController.getString(on ? R.string.SofntMusicDisconnect : R.string.SofntMusicConnect),
                                on ? (name == null ? LocaleController.getString(R.string.SofntMusicConnectedValue) : name) : LocaleController.getString(R.string.SofntMusicNotConnected), false);
                    } else {
                        boolean on = SofntMediaListener.isAccessGranted(context);
                        cell.setTextAndValue(LocaleController.getString(R.string.SofntMusicAccess),
                                LocaleController.getString(on ? R.string.SofntMusicAccessOn : R.string.SofntMusicAccessOff), false);
                    }
                    break;
                }
                case TYPE_INFO: {
                    TextInfoPrivacyCell cell = (TextInfoPrivacyCell) holder.itemView;
                    cell.setBackgroundDrawable(Theme.getThemedDrawableByKey(context, R.drawable.greydivider, Theme.key_windowBackgroundGrayShadow));
                    cell.setText(LocaleController.getString(position == nowInfoRow ? R.string.SofntMusicNowInfo
                            : position == spotifyInfoRow ? R.string.SofntMusicSpotifyInfo
                            : position == yandexInfoRow ? R.string.SofntMusicYandexInfo
                            : R.string.SofntMusicAccessInfo));
                    break;
                }
                default:
                    break;
            }
        }
    }
}
