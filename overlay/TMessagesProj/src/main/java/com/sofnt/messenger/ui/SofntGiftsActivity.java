package com.sofnt.messenger.ui;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;

import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.sofnt.messenger.SofntConfig;
import com.sofnt.messenger.SofntKeys;
import com.sofnt.messenger.gifts.Combo;
import com.sofnt.messenger.gifts.Gift;
import com.sofnt.messenger.gifts.GiftInstance;
import com.sofnt.messenger.gifts.GiftZipImport;
import com.sofnt.messenger.gifts.LocalGiftRepository;
import com.sofnt.messenger.gifts.SkinInfo;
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

import java.io.File;
import java.io.InputStream;
import java.util.Map;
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
    private static final int TYPE_CARD = 3;

    private static final int ACTION_CATALOG = 1;
    private static final int ACTION_MINE = 2;
    private static final int ACTION_CREATED = 3;
    private static final int ACTION_ADD_LINK = 4;
    private static final int ACTION_IMPORT = 5;
    private static final int ACTION_CREATE = 6;
    private static final int ACTION_SUPPORTER = 7;

    /** What a gift card shows. */
    private static final class Card {
        String giftId, directory;
        SkinInfo info;
        String name;
        long authorId;
        int number;          // 0 for a gift of the catalog
        boolean backdrop;    // a gift of a collection has its color and pattern
        int rgb;
        File image;
        File pattern;
    }

    private static final class Item {
        final int type;
        final String title;
        final String value;
        final Object tag; // Integer action, String gift id, or GiftInstance
        Card card;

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
        if (mode == MODE_HUB) {
            listView.setLayoutManager(new LinearLayoutManager(context, LinearLayoutManager.VERTICAL, false));
        } else {
            GridLayoutManager grid = new GridLayoutManager(context, 3);
            grid.setSpanSizeLookup(new GridLayoutManager.SpanSizeLookup() {
                @Override
                public int getSpanSize(int position) {
                    return position >= 0 && position < items.size() && items.get(position).type == TYPE_CARD ? 1 : 3;
                }
            });
            listView.setLayoutManager(grid);
            listView.setPadding(AndroidUtilities.dp(8), AndroidUtilities.dp(8), AndroidUtilities.dp(8), AndroidUtilities.dp(16));
            listView.setClipToPadding(false);
        }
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
                built.add(new Item(TYPE_ROW, str(R.string.SofntGiftsCreate), "", ACTION_CREATE));
                built.add(new Item(TYPE_ROW, str(R.string.SofntGiftsImportFile), "", ACTION_IMPORT));
                built.add(new Item(TYPE_ROW, str(R.string.SofntGiftsSupporter),
                        str(SofntConfig.getBoolean(SofntKeys.GIFTS_SUPPORTER) ? R.string.SofntGiftsOn : R.string.SofntGiftsOff), ACTION_SUPPORTER));
                built.add(new Item(TYPE_INFO, str(R.string.SofntGiftsHubInfo), null, null));
            } else if (mode == MODE_MINE) {
                List<GiftInstance> list = repo.readCollection(own);
                Collections.sort(list, (a, b) -> Long.compare(b.addedAt, a.addedAt));
                for (GiftInstance inst : list) {
                    Item item = new Item(TYPE_CARD, null, null, inst);
                    item.card = instanceCard(repo, inst);
                    built.add(item);
                }
                if (list.isEmpty()) {
                    built.add(new Item(TYPE_INFO, str(R.string.SofntGiftsEmptyMine), null, null));
                }
            } else {
                List<Gift> source = mode == MODE_CREATED ? created : all;
                for (Gift g : source) {
                    Item item = new Item(TYPE_CARD, null, null, g.id);
                    item.card = giftCard(repo, g);
                    built.add(item);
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

    /** A gift of the catalog: its standard skin on a plain card. */
    private static Card giftCard(LocalGiftRepository repo, Gift g) {
        Card c = new Card();
        c.name = g.name;
        c.authorId = g.authorId;
        Map<String, SkinInfo> infos = repo.readSkinInfos(g);
        Gift.SkinEntry chosen = null;
        for (Gift.SkinEntry s : g.skins) {
            SkinInfo i = infos.get(s.id);
            if (i != null && i.isDefault) {
                chosen = s;
            }
        }
        if (chosen == null && !g.skins.isEmpty()) {
            chosen = g.skins.get(0);
        }
        if (chosen != null && infos.get(chosen.id) != null) {
            c.giftId = g.id;
            c.directory = chosen.directory;
            c.info = infos.get(chosen.id);
            c.image = repo.skinCardFile(g.id, chosen, infos.get(chosen.id));
        }
        return c;
    }

    /** One gift of a collection: its own skin, color, pattern and number. */
    private static Card instanceCard(LocalGiftRepository repo, GiftInstance inst) {
        Card c = new Card();
        c.number = inst.number;
        Gift g = repo.readGift(inst.giftId);
        if (g == null) {
            c.name = inst.giftId;
            return c;
        }
        c.name = g.name;
        c.authorId = g.authorId;
        Combo combo = inst.combo;
        Map<String, SkinInfo> infos = repo.readSkinInfos(g);
        for (Gift.SkinEntry s : g.skins) {
            if (s.id.equals(combo.skin) && infos.get(s.id) != null) {
                c.giftId = g.id;
                c.directory = s.directory;
                c.info = infos.get(s.id);
                c.image = repo.skinCardFile(g.id, s, infos.get(s.id));
            }
        }
        for (Gift.ColorEntry col : g.colors) {
            if (col.id.equals(combo.color)) {
                c.backdrop = true;
                c.rgb = (col.r << 16) | (col.g << 8) | col.b;
            }
        }
        for (Gift.PatternEntry p : g.patterns) {
            if (p.id.equals(combo.pattern)) {
                c.pattern = repo.patternFile(g.id, p);
            }
        }
        return c;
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
                case ACTION_CREATE:
                    presentFragment(new SofntGiftEditorActivity());
                    break;
                case ACTION_SUPPORTER:
                    SofntConfig.put(SofntKeys.GIFTS_SUPPORTER, !SofntConfig.getBoolean(SofntKeys.GIFTS_SUPPORTER));
                    loadData();
                    break;
            }
        } else if (tag instanceof String) {
            SofntGiftSheet.showCatalog(this, (String) tag);
        } else if (tag instanceof GiftInstance) {
            SofntGiftSheet.showInstance(this, (GiftInstance) tag, this::loadData);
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
                    result = GiftZipImport.importZip(in, SofntGifts.repo(), SofntGifts.PROBE,
                            com.sofnt.messenger.gifts.wasm.app.SofntWasmClient.CHECKER, false, new SecureRandom().nextLong());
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
            return position >= 0 && position < items.size() && (items.get(position).type == TYPE_ROW || items.get(position).type == TYPE_CARD);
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
                case TYPE_CARD:
                    view = new GiftCardView(context);
                    break;
                default:
                    view = new ShadowSectionCell(context);
                    break;
            }
            RecyclerView.LayoutParams lp = new RecyclerView.LayoutParams(RecyclerView.LayoutParams.MATCH_PARENT, RecyclerView.LayoutParams.WRAP_CONTENT);
            if (viewType == TYPE_CARD) {
                lp.setMargins(AndroidUtilities.dp(4), AndroidUtilities.dp(4), AndroidUtilities.dp(4), AndroidUtilities.dp(4));
            }
            view.setLayoutParams(lp);
            return new RecyclerListView.Holder(view);
        }

        @Override
        public void onBindViewHolder(RecyclerView.ViewHolder holder, int position) {
            Item item = items.get(position);
            if (item.type == TYPE_ROW) {
                ((TextCell) holder.itemView).setTextAndValue(item.title, item.value == null ? "" : item.value, false);
            } else if (item.type == TYPE_INFO) {
                ((TextInfoPrivacyCell) holder.itemView).setText(item.title);
            } else if (item.type == TYPE_CARD && item.card != null) {
                Card c = item.card;
                ((GiftCardView) holder.itemView).bind(c.name, SofntGiftDialogs.author(c.authorId, ownId()), c.number, c.backdrop, c.rgb, c.image, c.pattern);
                ((GiftCardView) holder.itemView).scene(c.giftId, c.directory, c.info);
            }
        }
    }
}
