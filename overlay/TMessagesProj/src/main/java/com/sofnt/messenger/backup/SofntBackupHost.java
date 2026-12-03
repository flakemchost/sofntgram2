package com.sofnt.messenger.backup;

import android.content.Context;

import com.sofnt.messenger.SofntConfig;
import com.sofnt.messenger.SofntKeys;
import com.sofnt.messenger.gifts.app.SofntGiftStatus;
import com.sofnt.messenger.gifts.app.SofntProfileGifts;
import com.sofnt.messenger.profile.localdata.ProfileData;
import com.sofnt.messenger.profile.localdata.ProfileDataStore;

import org.telegram.messenger.ApplicationLoader;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/** The Android side of the backup (FR-58): where settings, profiles and gift files live on this device. */
public final class SofntBackupHost implements SofntBackup.Host {

    /**
     * Never go into a backup and are never taken from one: they belong to this installation, not to the user's customization.
     * Consent to the server (NFR-6) must be given on the device itself, passcode hashes must not travel in a file,
     * and the disguise (hide mode) depends on which apps are installed here.
     */
    private static final Set<String> EXCLUDED = new HashSet<>();

    static {
        EXCLUDED.add(SofntKeys.SERVER_CONSENT);
        EXCLUDED.add(SofntKeys.DURESS_ENABLED);
        EXCLUDED.add(SofntKeys.DURESS_PASSCODE_HASH);
        EXCLUDED.add(SofntKeys.HIDE_ENABLED);
        EXCLUDED.add(SofntKeys.HIDE_PACKAGE);
        EXCLUDED.add(SofntKeys.HIDE_LABEL);
        EXCLUDED.add(SofntKeys.HIDE_ICON_HIDDEN);
        EXCLUDED.add(SofntKeys.BACKUP_LAST_EXPORT);
    }

    @Override
    public Map<String, Object> defaults() {
        Map<String, Object> out = new HashMap<>(SofntKeys.defaults());
        out.keySet().removeAll(EXCLUDED);
        return out;
    }

    @Override
    public Map<String, Object> readConfig() {
        Map<String, Object> out = SofntConfig.snapshot();
        out.keySet().removeAll(EXCLUDED);
        return out;
    }

    @Override
    public void writeConfig(Map<String, Object> values) {
        for (Map.Entry<String, Object> e : values.entrySet()) {
            if (EXCLUDED.contains(e.getKey())) {
                continue;
            }
            Object v = e.getValue();
            if (v instanceof Boolean) {
                SofntConfig.put(e.getKey(), (Boolean) v);
            } else if (v instanceof Integer) {
                SofntConfig.put(e.getKey(), (Integer) v);
            } else if (v instanceof Long) {
                SofntConfig.put(e.getKey(), (Long) v);
            } else if (v instanceof String) {
                SofntConfig.put(e.getKey(), (String) v);
            }
        }
    }

    @Override
    public Map<Long, String> readProfiles() {
        Map<Long, String> out = new LinkedHashMap<>();
        for (long id : ProfileDataStore.getOwnIds()) {
            out.put(id, ProfileDataStore.getOwn(id).toJson(false).toString());
        }
        return out;
    }

    @Override
    public void writeProfiles(Map<Long, String> jsons) {
        for (Map.Entry<Long, String> e : jsons.entrySet()) {
            ProfileDataStore.restoreOwn(e.getKey(), ProfileData.fromJson(e.getValue(), false));
        }
    }

    @Override
    public File filesRoot() {
        return new File(ApplicationLoader.applicationContext.getFilesDir(), "sofnt_server");
    }

    // ---------- used by the settings screen (any thread for the file work)

    public static void export(OutputStream out) throws IOException {
        SofntBackup.export(new SofntBackupHost(), out, System.currentTimeMillis(), org.telegram.messenger.BuildVars.BUILD_VERSION_STRING);
        SofntConfig.put(SofntKeys.BACKUP_LAST_EXPORT, System.currentTimeMillis());
    }

    public static SofntBackup.Result restore(InputStream in) throws SofntBackup.BackupException, IOException {
        File root = new SofntBackupHost().filesRoot();
        if (!root.isDirectory()) {
            root.mkdirs();
        }
        return SofntBackup.importFrom(new SofntBackupHost(), in);
    }

    /** Main thread: drop what the gift screens have cached for the restored users and let the screens refresh. */
    public static void afterRestore(SofntBackup.Result result) {
        for (Long id : result.touchedUsers) {
            SofntProfileGifts.invalidate(id);
            SofntGiftStatus.invalidate(id);
        }
        SofntGiftStatus.refreshUi(org.telegram.messenger.UserConfig.selectedAccount);
        com.sofnt.messenger.ping.SofntPing.refresh();
        com.sofnt.messenger.hide.SofntAutoHide.refresh();
    }
}
