package com.sofnt.messenger.ui;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;

import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.sofnt.messenger.gifts.Gift;
import com.sofnt.messenger.gifts.GiftInstance;
import com.sofnt.messenger.gifts.GiftZipImport;
import com.sofnt.messenger.gifts.LocalGiftRepository;
import com.sofnt.messenger.gifts.app.SofntGifts;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.Utilities;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Cells.ShadowSectionCell;
import org.telegram.ui.Cells.TextCell;
import org.telegram.ui.Cells.TextInfoPrivacyCell;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.RecyclerListView;

import java.io.InputStream;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Settings SoFNTgram, Gifts. One class for the four screens: the section itself (hub), the catalog, my gifts, my created gifts.
 * Gifts live on this device for now (see LocalGiftRepository); the same screens will work with the server later.
 */
public class SofntGiftsActivity extends BaseFragment {

    public static final int MODE_HUB = 0;
    public static final int MODE_CATALOG = 1;
    public static final int MODE_MINE = 2;
    public static final int MODE_CREATED = 3;

    private static final int REQUEST_IMPORT = 7201;

    private static final int TYPE_ROW = 0;
    private static final int TYPE_INFO = 1;
    private static final int TYPE_SHADOW = 2;

    private static final int ACTION_CATALOG = 1;
    private static final int ACTION_MINE = 2;
    private static final int ACTION_CREATED = 3;
    private static final int ACTION_ADD_LINK = 4;
    private static final int ACTION_IMPORT = 5;

    private static final class Item {
        final int type;
        final String title;
        final String value;
        final Object tag; // Integer action, String gift id, or GiftInstance

        Item(int type, String title, String value, Object tag) {
            this.type = type;
            this.title = title;
            this.value = value;
            this.tag = tag;
        }
    }

    private final int mode;
    private final ArrayList<Item> items = new ArrayList<>();
    private RecyclerListView listView;
    private ListAdapter adapter;

    public SofntGiftsActivity(int mode) {
        super();
        this.mode = mode;
    }

    private long ownId() {
        return UserConfig.getInstance(currentAccount).getClientUserId();
    }

    @Override
    public View createView(Context context) {
        actionBar.setBackButtonImage(R.drawable.ic_ab_back);
        actionBar.setAllowOverlayTitle(true);
        actionBar.setTitle(LocaleController.getString(mode == MODE_CATALOG ? R.string.SofntGiftsCatalog
                : mode == MODE_MINE ? R.string.SofntGiftsMine
                : mode == MODE_CREATED ? R.string.SofntGiftsCreated : R.string.SofntGifts));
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
            if (position < 0 || position >= items.size()) {
                return;
            }
            onItemClick(items.get(position));
        });
        frameLayout.addView(listView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT, Gravity.TOP | Gravity.LEFT));
        return fragmentView;
    }

    @Override
    public void onResume() {
        super.onResume();
        loadData();
    }

    // ------------------------------------------------------------------ data

    private void loadData() {
        final long own = ownId();
        Utilities.globalQueue.postRunnable(() -> {
            LocalGiftRepository repo = SofntGifts.repo();
            ArrayList<Item> built = new ArrayList<>();
            List<Gift> all = new ArrayList<>();
            for (String id : repo.listGiftIds()) {
                Gift g = repo.readGift(id);
                if (g != null && (Gift.STATUS_PUBLISHED.equals(g.status) || g.authorId == own)) {
                    all.add(g);
                }
            }
            List<Gift> created = new ArrayList<>();
            for (Gift g : all) {
                if (g.authorId == own) {
                    created.add(g);
                }
            }
            if (mode == MODE_HUB) {
                int mine = repo.readCollection(own).size();
                built.add(new Item(TYPE_ROW, str(R.string.SofntGiftsCatalog), String.valueOf(all.size()), ACTION_CATALOG));
                built.add(new Item(TYPE_ROW, str(R.string.SofntGiftsMine), String.valueOf(mine), ACTION_MINE));
                built.add(new Item(TYPE_ROW, str(R.string.SofntGiftsCreated), String.valueOf(created.size()), ACTION_CREATED));
                built.add(new Item(TYPE_SHADOW, null, null, null));
                built.add(new Item(TYPE_ROW, str(R.string.SofntGiftsAddLink), "", ACTION_ADD_LINK));
                built.add(new Item(TYPE_ROW, str(R.string.SofntGiftsImportFile), "", ACTION_IMPORT));
                built.add(new Item(TYPE_INFO, str(R.string.SofntGiftsHubInfo), null, null));
            } else if (mode == MODE_MINE) {
                List<GiftInstance> list = repo.readCollection(own);
                Collections.sort(list, (a, b) -> Long.compare(b.addedAt, a.addedAt));
                for (GiftInstance inst : list) {
                    Gift g = repo.readGift(inst.giftId);
                    built.add(new Item(TYPE_ROW, (g != null ? g.name : inst.giftId) + " #" + inst.number, "", inst));
                }
                if (list.isEmpty()) {
                    built.add(new Item(TYPE_INFO, str(R.string.SofntGiftsEmptyMine), null, null));
                }
            } else {
                List<Gift> source = mode == MODE_CREATED ? created : all;
                for (Gift g : source) {
                    built.add(new Item(TYPE_ROW, g.name, String.format(str(R.string.SofntGiftsVariants), g.combinationCount()), g.id));
                }
                if (source.isEmpty()) {
                    built.add(new Item(TYPE_INFO, str(mode == MODE_CREATED ? R.string.SofntGiftsEmptyCreated : R.string.SofntGiftsEmptyCatalog), null, null));
                }
            }
            AndroidUtilities.runOnUIThread(() -> {
                items.clear();
                items.addAll(built);
                if (adapter != null) {
                    adapter.notifyDataSetChanged();
                }
            });
        });
    }

    private static String str(int res) {
        return LocaleController.getString(res);
    }

    // ------------------------------------------------------------------ clicks

    private void onItemClick(Item item) {
        Object tag = item.tag;
        if (tag instanceof Integer) {
            switch ((Integer) tag) {
                case ACTION_CATALOG:
                    presentFragment(new SofntGiftsActivity(MODE_CATALOG));
                    break;
                case ACTION_MINE:
                    presentFragment(new SofntGiftsActivity(MODE_MINE));
                    break;
                case ACTION_CREATED:
                    presentFragment(new SofntGiftsActivity(MODE_CREATED));
                    break;
                case ACTION_ADD_LINK:
                    SofntGiftDialogs.askLink(this);
                    break;
                case ACTION_IMPORT:
                    pickFile();
                    break;
            }
        } else if (tag instanceof String) {
            final String giftId = (String) tag;
            Utilities.globalQueue.postRunnable(() -> {
                Gift g = SofntGifts.repo().readGift(giftId);
                if (g != null) {
                    AndroidUtilities.runOnUIThread(() -> SofntGiftDialogs.showCatalogGift(this, g));
                }
            });
        } else if (tag instanceof GiftInstance) {
            SofntGiftDialogs.showInstance(this, (GiftInstance) tag, this::loadData);
        }
    }

    // ------------------------------------------------------------------ import from a file

    private void pickFile() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("*/*");
        intent.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{"application/zip", "application/x-zip-compressed", "application/octet-stream"});
        startActivityForResult(intent, REQUEST_IMPORT);
    }

    @Override
    public void onActivityResultFragment(int requestCode, int resultCode, Intent data) {
        if (requestCode != REQUEST_IMPORT || resultCode != Activity.RESULT_OK || data == null || data.getData() == null) {
            return;
        }
        importFrom(data.getData());
    }

    private void importFrom(Uri uri) {
        final Context context = getParentActivity();
        if (context == null) {
            return;
        }
        final AlertDialog progress = new AlertDialog(context, AlertDialog.ALERT_TYPE_SPINNER);
        progress.show();
        Utilities.globalQueue.postRunnable(() -> {
            GiftZipImport.Result result = null;
            String failure = null;
            try (InputStream in = context.getContentResolver().openInputStream(uri)) {
                if (in == null) {
                    failure = "zip_unreadable";
                } else {
                    result = GiftZipImport.importZip(in, SofntGifts.repo(), SofntGifts.PROBE, false, new SecureRandom().nextLong());
                }
            } catch (Exception e) {
                failure = "zip_unreadable";
            }
            final GiftZipImport.Result r = result;
            final String fail = failure;
            AndroidUtilities.runOnUIThread(() -> {
                progress.dismiss();
                showImportResult(r, fail);
                loadData();
            });
        });
    }

    private void showImportResult(GiftZipImport.Result r, String failure) {
        Context context = getParentActivity();
        if (context == null) {
            return;
        }
        AlertDialog.Builder b = new AlertDialog.Builder(context, getResourceProvider());
        b.setTitle(str(R.string.SofntGiftImportTitle));
        if (r != null && r.ok()) {
            Gift g = SofntGifts.repo().readGift(r.giftId);
            b.setMessage(String.format(str(R.string.SofntGiftImportOk), g != null ? g.name : r.giftId));
        } else {
            List<String> errors = r != null ? r.errors : Collections.singletonList(failure);
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < errors.size() && i < 6; i++) {
                sb.append("• ").append(errors.get(i)).append('\n');
            }
            if (errors.size() > 6) {
                sb.append("… +").append(errors.size() - 6);
            }
            b.setMessage(String.format(str(R.string.SofntGiftImportFailed), sb.toString().trim()));
        }
        b.setPositiveButton(str(R.string.SofntGiftClose), null);
        showDialog(b.create());
    }

    // ------------------------------------------------------------------ adapter

    private class ListAdapter extends RecyclerListView.SelectionAdapter {
        private final Context context;

        ListAdapter(Context context) {
            this.context = context;
        }

        @Override
        public int getItemCount() {
            return items.size();
        }

        @Override
        public boolean isEnabled(RecyclerView.ViewHolder holder) {
            int position = holder.getAdapterPosition();
            return position >= 0 && position < items.size() && items.get(position).type == TYPE_ROW;
        }

        @Override
        public int getItemViewType(int position) {
            return items.get(position).type;
        }

        @Override
        public RecyclerView.ViewHolder onCreateViewHolder(ViewGroup parent, int viewType) {
            View view;
            switch (viewType) {
                case TYPE_ROW:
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
            Item item = items.get(position);
            if (item.type == TYPE_ROW) {
                ((TextCell) holder.itemView).setTextAndValue(item.title, item.value == null ? "" : item.value, false);
            } else if (item.type == TYPE_INFO) {
                ((TextInfoPrivacyCell) holder.itemView).setText(item.title);
            }
        }
    }
}
