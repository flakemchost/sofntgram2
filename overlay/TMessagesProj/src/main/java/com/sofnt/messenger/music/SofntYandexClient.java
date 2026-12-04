package com.sofnt.messenger.music;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

import org.json.JSONException;
import org.json.JSONObject;

/**
 * Yandex side of the login. The token of our own client id proves the Yandex account (login, name); Yandex Music itself has no public
 * "now playing" API for third-party clients, so the track of Yandex Music comes from the system media session (see SofntMediaListener).
 */
public final class SofntYandexClient {
    private SofntYandexClient() {}

    public static final String USER_INFO = "https://login.yandex.ru/info?format=json";

    /** Display name of the account for the settings screen, or null if the token is not accepted / the network failed. */
    public static String accountName(String token) {
        HttpURLConnection c = null;
        try {
            c = (HttpURLConnection) new URL(USER_INFO).openConnection();
            c.setConnectTimeout(8000);
            c.setReadTimeout(8000);
            c.setRequestProperty("Authorization", "OAuth " + token);
            if (c.getResponseCode() != 200) {
                return null;
            }
            try (InputStream in = c.getInputStream()) {
                ByteArrayOutputStream bo = new ByteArrayOutputStream();
                byte[] buf = new byte[4096];
                int n;
                while ((n = in.read(buf)) > 0 && bo.size() < 256 * 1024) {
                    bo.write(buf, 0, n);
                }
                return parseAccountName(new String(bo.toByteArray(), StandardCharsets.UTF_8));
            }
        } catch (Exception e) {
            return null;
        } finally {
            if (c != null) {
                c.disconnect();
            }
        }
    }

    public static String parseAccountName(String json) {
        try {
            JSONObject o = new JSONObject(json);
            String name = o.optString("display_name", "");
            if (name.isEmpty()) {
                name = o.optString("real_name", "");
            }
            if (name.isEmpty()) {
                name = o.optString("login", "");
            }
            return name.isEmpty() ? null : name;
        } catch (JSONException e) {
            return null;
        }
    }
}
