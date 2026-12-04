package com.sofnt.messenger.music;

import java.io.UnsupportedEncodingException;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.util.LinkedHashMap;
import java.util.Map;

import org.json.JSONException;
import org.json.JSONObject;

/**
 * Login addresses, bodies and answers of Spotify (Authorization Code with PKCE) and Yandex (token in the redirect). Android-free.
 * Client ids are public by design (they are not secrets); neither flow uses a client secret.
 */
public final class SofntOAuth {
    private SofntOAuth() {}

    public static final String SPOTIFY_CLIENT_ID = "1c60a5bc86d449e69a8c61c0e724a37a";
    public static final String SPOTIFY_REDIRECT = "sofntgram://spotify-callback";
    public static final String SPOTIFY_SCOPES = "user-read-currently-playing user-read-playback-state";
    public static final String SPOTIFY_AUTHORIZE = "https://accounts.spotify.com/authorize";
    public static final String SPOTIFY_TOKEN = "https://accounts.spotify.com/api/token";

    public static final String YANDEX_CLIENT_ID = "aa4c38bd977048ac94ea0cbf2024af09";
    public static final String YANDEX_REDIRECT = "sofntgram://yandex-callback";
    public static final String YANDEX_AUTHORIZE = "https://oauth.yandex.ru/authorize";

    public static String enc(String s) {
        try {
            return URLEncoder.encode(s, "UTF-8");
        } catch (UnsupportedEncodingException e) {
            throw new IllegalStateException(e);
        }
    }

    static String dec(String s) {
        try {
            return URLDecoder.decode(s, "UTF-8");
        } catch (UnsupportedEncodingException | IllegalArgumentException e) {
            return s;
        }
    }

    public static String spotifyAuthorizeUrl(String challenge, String state) {
        return SPOTIFY_AUTHORIZE + "?response_type=code"
                + "&client_id=" + enc(SPOTIFY_CLIENT_ID)
                + "&redirect_uri=" + enc(SPOTIFY_REDIRECT)
                + "&scope=" + enc(SPOTIFY_SCOPES)
                + "&code_challenge_method=S256"
                + "&code_challenge=" + enc(challenge)
                + "&state=" + enc(state);
    }

    public static String spotifyCodeBody(String code, String verifier) {
        return "grant_type=authorization_code&code=" + enc(code) + "&redirect_uri=" + enc(SPOTIFY_REDIRECT)
                + "&client_id=" + enc(SPOTIFY_CLIENT_ID) + "&code_verifier=" + enc(verifier);
    }

    public static String spotifyRefreshBody(String refreshToken) {
        return "grant_type=refresh_token&refresh_token=" + enc(refreshToken) + "&client_id=" + enc(SPOTIFY_CLIENT_ID);
    }

    public static String yandexAuthorizeUrl(String state) {
        return YANDEX_AUTHORIZE + "?response_type=token&client_id=" + enc(YANDEX_CLIENT_ID)
                + "&redirect_uri=" + enc(YANDEX_REDIRECT) + "&state=" + enc(state);
    }

    /** What came back to our address. Spotify puts the answer into the query (?code=), Yandex into the fragment (#access_token=). */
    public static final class Callback {
        /** "spotify", "yandex" or "" for an address that is not ours */
        public String service = "";
        public String code = "";
        public String accessToken = "";
        public long expiresInSec;
        public String state = "";
        public String error = "";
    }

    public static Callback parseCallback(String uri) {
        Callback c = new Callback();
        if (uri == null) {
            return c;
        }
        String rest;
        if (uri.startsWith("sofntgram://spotify-callback")) {
            c.service = "spotify";
            rest = uri.substring("sofntgram://spotify-callback".length());
        } else if (uri.startsWith("sofntgram://yandex-callback")) {
            c.service = "yandex";
            rest = uri.substring("sofntgram://yandex-callback".length());
        } else {
            return c;
        }
        Map<String, String> params = new LinkedHashMap<>();
        int hash = rest.indexOf('#');
        String fragment = hash >= 0 ? rest.substring(hash + 1) : "";
        String beforeHash = hash >= 0 ? rest.substring(0, hash) : rest;
        int q = beforeHash.indexOf('?');
        if (q >= 0) {
            readParams(beforeHash.substring(q + 1), params);
        }
        readParams(fragment, params);
        c.code = nz(params.get("code"));
        c.accessToken = nz(params.get("access_token"));
        c.state = nz(params.get("state"));
        c.error = nz(params.get("error"));
        try {
            c.expiresInSec = Long.parseLong(nz(params.get("expires_in")));
        } catch (NumberFormatException ignore) {
            c.expiresInSec = 0;
        }
        return c;
    }

    private static void readParams(String s, Map<String, String> into) {
        if (s.isEmpty()) {
            return;
        }
        for (String part : s.split("&")) {
            int eq = part.indexOf('=');
            if (eq > 0) {
                into.put(part.substring(0, eq), dec(part.substring(eq + 1)));
            }
        }
    }

    private static String nz(String s) {
        return s == null ? "" : s;
    }

    /** Answer of the Spotify token address. */
    public static final class Token {
        public String access = "";
        public String refresh = "";   // empty when Spotify did not send a new one: keep the old
        public long expiresAtMs;
        public String scope = "";
    }

    public static Token parseSpotifyToken(String json, long nowMs) {
        try {
            JSONObject o = new JSONObject(json);
            Token t = new Token();
            t.access = o.optString("access_token", "");
            t.refresh = o.optString("refresh_token", "");
            t.scope = o.optString("scope", "");
            t.expiresAtMs = nowMs + o.optLong("expires_in", 3600) * 1000L;
            return t.access.isEmpty() ? null : t;
        } catch (JSONException e) {
            return null;
        }
    }
}
