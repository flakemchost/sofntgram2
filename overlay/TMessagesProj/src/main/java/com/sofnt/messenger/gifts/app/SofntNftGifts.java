package com.sofnt.messenger.gifts.app;

import android.util.Base64;

import org.json.JSONArray;
import org.json.JSONObject;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.UserConfig;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.SerializedData;
import org.telegram.tgnet.TLRPC;
import org.telegram.tgnet.tl.TL_stars;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Telegram collectible gifts that the user put into his profile locally (no purchase, nothing is sent to Telegram
 * except reading the gift by its link). Main thread only; the file is small.
 */
public final class SofntNftGifts {
    private SofntNftGifts() {}

    public static final class Entry {
        public final TL_stars.TL_starGiftUnique gift;
        public final long addedAt;
        private final ArrayList<TLRPC.User> users;

        private Entry(TL_stars.TL_starGiftUnique gift, long addedAt, ArrayList<TLRPC.User> users) {
            this.gift = gift;
            this.addedAt = addedAt;
            this.users = users;
        }
    }

    private static final Map<Long, List<Entry>> CACHE = new HashMap<>();
    private static final Set<String> REFRESHED = new HashSet<>();

    /** Newest first. */
    public static List<Entry> list(long userId) {
        List<Entry> list = CACHE.get(userId);
        if (list == null) {
            list = read(userId);
            CACHE.put(userId, list);
        }
        return list;
    }

    public static int count(long userId) {
        return list(userId).size();
    }

    public static boolean contains(long userId, String slug) {
        for (Entry e : list(userId)) {
            if (e.gift.slug.equalsIgnoreCase(slug)) {
                return true;
            }
        }
        return false;
    }

    public static boolean add(long userId, TL_stars.TL_starGiftUnique gift, ArrayList<TLRPC.User> users) {
        if (contains(userId, gift.slug)) {
            return true;
        }
        List<Entry> list = new ArrayList<>(list(userId));
        list.add(0, new Entry(gift, System.currentTimeMillis() / 1000, users));
        return write(userId, list);
    }

    public static boolean remove(long userId, String slug) {
        List<Entry> list = new ArrayList<>(list(userId));
        for (int i = list.size() - 1; i >= 0; i--) {
            if (list.get(i).gift.slug.equalsIgnoreCase(slug)) {
                list.remove(i);
            }
        }
        return write(userId, list);
    }

    /** Once per app start: reads each gift again, so the real owner and the file references stay fresh. */
    public static void refresh(int account, long userId, Runnable onChanged) {
        for (Entry old : list(userId)) {
            final String slug = old.gift.slug;
            if (!REFRESHED.add(userId + "/" + slug)) {
                continue;
            }
            TL_stars.getUniqueStarGift req = new TL_stars.getUniqueStarGift();
            req.slug = slug;
            ConnectionsManager.getInstance(account).sendRequest(req, (res, err) -> AndroidUtilities.runOnUIThread(() -> {
                if (!(res instanceof TL_stars.TL_payments_uniqueStarGift)) {
                    return;
                }
                TL_stars.TL_payments_uniqueStarGift r = (TL_stars.TL_payments_uniqueStarGift) res;
                if (!(r.gift instanceof TL_stars.TL_starGiftUnique)) {
                    return;
                }
                MessagesController.getInstance(account).putUsers(r.users, false);
                MessagesController.getInstance(account).putChats(r.chats, false);
                List<Entry> list = new ArrayList<>(list(userId));
                for (int i = 0; i < list.size(); i++) {
                    if (list.get(i).gift.slug.equalsIgnoreCase(slug)) {
                        list.set(i, new Entry((TL_stars.TL_starGiftUnique) r.gift, list.get(i).addedAt, r.users));
                        if (write(userId, list) && onChanged != null) {
                            onChanged.run();
                        }
                        break;
                    }
                }
            }));
        }
    }

    private static File file(long userId) {
        File dir = new File(ApplicationLoader.applicationContext.getFilesDir(), "sofnt_nft");
        dir.mkdirs();
        return new File(dir, userId + ".json");
    }

    private static List<Entry> read(long userId) {
        List<Entry> result = new ArrayList<>();
        File f = file(userId);
        if (!f.exists()) {
            return result;
        }
        try (InputStream in = new FileInputStream(f)) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[4096];
            for (int n; (n = in.read(buffer)) > 0; ) {
                out.write(buffer, 0, n);
            }
            JSONArray array = new JSONArray(out.toString("UTF-8"));
            for (int i = 0; i < array.length(); i++) {
                try {
                    JSONObject o = array.getJSONObject(i);
                    SerializedData data = new SerializedData(Base64.decode(o.getString("gift"), Base64.NO_WRAP));
                    TL_stars.StarGift gift = TL_stars.StarGift.TLdeserialize(data, data.readInt32(true), true);
                    ArrayList<TLRPC.User> users = new ArrayList<>();
                    JSONArray saved = o.getJSONArray("users");
                    for (int j = 0; j < saved.length(); j++) {
                        SerializedData u = new SerializedData(Base64.decode(saved.getString(j), Base64.NO_WRAP));
                        users.add(TLRPC.User.TLdeserialize(u, u.readInt32(true), true));
                    }
                    if (gift instanceof TL_stars.TL_starGiftUnique) {
                        result.add(new Entry((TL_stars.TL_starGiftUnique) gift, o.getLong("addedAt"), users));
                        MessagesController.getInstance(UserConfig.selectedAccount).putUsers(users, true);
                    }
                } catch (Exception e) {
                    org.telegram.messenger.FileLog.e(e); // one broken record does not hide the others
                }
            }
        } catch (Exception e) {
            org.telegram.messenger.FileLog.e(e);
        }
        return result;
    }

    private static boolean write(long userId, List<Entry> list) {
        try {
            JSONArray array = new JSONArray();
            for (Entry e : list) {
                JSONObject o = new JSONObject();
                SerializedData data = new SerializedData();
                e.gift.serializeToStream(data);
                o.put("gift", Base64.encodeToString(data.toByteArray(), Base64.NO_WRAP));
                o.put("addedAt", e.addedAt);
                JSONArray users = new JSONArray();
                if (e.users != null) {
                    for (TLRPC.User user : e.users) {
                        SerializedData u = new SerializedData();
                        user.serializeToStream(u);
                        users.put(Base64.encodeToString(u.toByteArray(), Base64.NO_WRAP));
                    }
                }
                o.put("users", users);
                array.put(o);
            }
            File target = file(userId);
            File temp = new File(target.getPath() + ".tmp");
            try (FileOutputStream out = new FileOutputStream(temp)) {
                out.write(array.toString().getBytes("UTF-8"));
            }
            if (!temp.renameTo(target)) {
                return false;
            }
            CACHE.put(userId, list);
            return true;
        } catch (Exception e) {
            org.telegram.messenger.FileLog.e(e);
            return false;
        }
    }
}
