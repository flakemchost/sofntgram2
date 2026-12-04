package com.sofnt.messenger.music.app;

import android.content.Context;
import android.content.SharedPreferences;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;

import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLog;

import java.nio.charset.StandardCharsets;
import java.security.KeyStore;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/**
 * Tokens of the music services. Each value is encrypted with an AES-256-GCM key that lives in the Android Keystore (it never leaves it),
 * and only the encrypted text is written to the app's private preferences "sofnt_secrets". This file is NOT part of SofntConfig, so the
 * backup (FR-58) never contains a token. If the Keystore does not work on a device, nothing is stored (a token is never written as plain text).
 */
public final class SofntSecrets {
    private SofntSecrets() {}

    private static final String ALIAS = "sofnt_secrets_v1";

    private static SharedPreferences prefs() {
        return ApplicationLoader.applicationContext.getSharedPreferences("sofnt_secrets", Context.MODE_PRIVATE);
    }

    private static SecretKey key() throws Exception {
        KeyStore ks = KeyStore.getInstance("AndroidKeyStore");
        ks.load(null);
        if (!ks.containsAlias(ALIAS)) {
            KeyGenerator kg = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
            kg.init(new KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256)
                    .build());
            kg.generateKey();
        }
        return (SecretKey) ks.getKey(ALIAS, null);
    }

    public static synchronized boolean put(String name, String value) {
        if (value == null) {
            remove(name);
            return true;
        }
        try {
            Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
            c.init(Cipher.ENCRYPT_MODE, key());
            byte[] iv = c.getIV();
            byte[] ct = c.doFinal(value.getBytes(StandardCharsets.UTF_8));
            prefs().edit().putString(name, Base64.encodeToString(iv, Base64.NO_WRAP) + ":" + Base64.encodeToString(ct, Base64.NO_WRAP)).apply();
            return true;
        } catch (Exception e) {
            FileLog.e(e);
            return false;
        }
    }

    public static synchronized String get(String name) {
        String stored = prefs().getString(name, null);
        if (stored == null) {
            return null;
        }
        try {
            int colon = stored.indexOf(':');
            byte[] iv = Base64.decode(stored.substring(0, colon), Base64.NO_WRAP);
            byte[] ct = Base64.decode(stored.substring(colon + 1), Base64.NO_WRAP);
            Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
            c.init(Cipher.DECRYPT_MODE, key(), new GCMParameterSpec(128, iv));
            return new String(c.doFinal(ct), StandardCharsets.UTF_8);
        } catch (Exception e) {
            FileLog.e(e);
            return null;
        }
    }

    public static synchronized void remove(String name) {
        prefs().edit().remove(name).apply();
    }
}
