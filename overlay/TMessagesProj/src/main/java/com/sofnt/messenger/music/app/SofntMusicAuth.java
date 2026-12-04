package com.sofnt.messenger.music.app;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.widget.Toast;

import com.sofnt.messenger.music.SofntOAuth;
import com.sofnt.messenger.music.SofntPkce;
import com.sofnt.messenger.music.SofntSpotifyClient;
import com.sofnt.messenger.music.SofntYandexClient;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.R;
import org.telegram.messenger.Utilities;

import java.security.SecureRandom;

/**
 * Login to Spotify (OAuth Authorization Code + PKCE, no secret) and Yandex (OAuth token in the redirect, no secret).
 * Flow: start*() opens the browser; the service redirects to sofntgram://spotify-callback or sofntgram://yandex-callback;
 * SofntOAuthActivity receives that address, calls handleCallback(), and brings SoFntGram back to the front.
 */
public final class SofntMusicAuth {
    private SofntMusicAuth() {}

    private static final String S_ACCESS = "spotify_access";
    private static final String S_REFRESH = "spotify_refresh";
    private static final String S_EXPIRES = "spotify_expires";
    private static final String S_PENDING = "spotify_pending";
    private static final String Y_TOKEN = "yandex_token";
    private static final String Y_NAME = "yandex_name";
    private static final String Y_PENDING = "yandex_pending";
    private static final long PENDING_MAX_MS = 10 * 60 * 1000L;
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final Object refreshLock = new Object();

    // ------------------------------------------------------------------ state

    public static boolean isSpotifyConnected() {
        return SofntSecrets.get(S_REFRESH) != null || SofntSecrets.get(S_ACCESS) != null;
    }

    public static boolean isYandexConnected() {
        return SofntSecrets.get(Y_TOKEN) != null;
    }

    public static String yandexName() {
        return SofntSecrets.get(Y_NAME);
    }

    public static void disconnectSpotify() {
        SofntSecrets.remove(S_ACCESS);
        SofntSecrets.remove(S_REFRESH);
        SofntSecrets.remove(S_EXPIRES);
        SofntSecrets.remove(S_PENDING);
        SofntMusicHub.onAccountChanged();
        changed();
    }

    public static void disconnectYandex() {
        SofntSecrets.remove(Y_TOKEN);
        SofntSecrets.remove(Y_NAME);
        SofntSecrets.remove(Y_PENDING);
        changed();
    }

    private static void changed() {
        NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.sofntConfigChanged, "music_account");
    }

    // ------------------------------------------------------------------ start

    public static void startSpotify(Context context) {
        String verifier = SofntPkce.verifier(RANDOM);
        String state = SofntPkce.state(RANDOM);
        if (!SofntSecrets.put(S_PENDING, state + "|" + verifier + "|" + System.currentTimeMillis())) {
            Toast.makeText(context, LocaleController.getString(R.string.SofntMusicKeystoreFailed), Toast.LENGTH_LONG).show();
            return;
        }
        open(context, SofntOAuth.spotifyAuthorizeUrl(SofntPkce.challenge(verifier), state));
    }

    public static void startYandex(Context context) {
        String state = SofntPkce.state(RANDOM);
        if (!SofntSecrets.put(Y_PENDING, state + "|" + System.currentTimeMillis())) {
            Toast.makeText(context, LocaleController.getString(R.string.SofntMusicKeystoreFailed), Toast.LENGTH_LONG).show();
            return;
        }
        open(context, SofntOAuth.yandexAuthorizeUrl(state));
    }

    private static void open(Context context, String url) {
        Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
        if (!(context instanceof Activity)) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        }
        try {
            context.startActivity(intent);
        } catch (ActivityNotFoundException e) {
            Toast.makeText(context, LocaleController.getString(R.string.SofntMusicNoBrowser), Toast.LENGTH_LONG).show();
        }
    }

    // ------------------------------------------------------------------ the answer

    /** Called with the address that the browser opened. Does the network work off the UI thread and shows the result as a toast. */
    public static void handleCallback(final Context context, final String uri) {
        final SofntOAuth.Callback cb = SofntOAuth.parseCallback(uri);
        if (cb.service.isEmpty()) {
            return;
        }
        Utilities.globalQueue.postRunnable(() -> {
            final int message = "spotify".equals(cb.service) ? finishSpotify(cb) : finishYandex(cb);
            AndroidUtilities.runOnUIThread(() -> {
                Toast.makeText(context, LocaleController.getString(message), Toast.LENGTH_LONG).show();
                changed();
                SofntMusicHub.onAccountChanged();
            });
        });
    }

    /** pending value is "state|verifier|time" (Spotify) or "state|time" (Yandex); null when it is missing, old or for another state */
    private static String[] takePending(String name, String state, int parts) {
        String pending = SofntSecrets.get(name);
        SofntSecrets.remove(name); // one try per start
        if (pending == null) {
            return null;
        }
        String[] p = pending.split("\\|");
        if (p.length != parts || state.isEmpty() || !p[0].equals(state)) {
            return null;
        }
        try {
            if (System.currentTimeMillis() - Long.parseLong(p[parts - 1]) > PENDING_MAX_MS) {
                return null;
            }
        } catch (NumberFormatException e) {
            return null;
        }
        return p;
    }

    private static int finishSpotify(SofntOAuth.Callback cb) {
        String[] p = takePending(S_PENDING, cb.state, 3);
        if (!cb.error.isEmpty()) {
            return R.string.SofntMusicDenied;
        }
        if (p == null || cb.code.isEmpty()) {
            return R.string.SofntMusicFailedState;
        }
        SofntOAuth.Token t = SofntSpotifyClient.tokenRequest(SofntOAuth.spotifyCodeBody(cb.code, p[1]), System.currentTimeMillis());
        if (t == null) {
            return R.string.SofntMusicFailedNetwork;
        }
        store(t);
        return R.string.SofntMusicConnected;
    }

    private static int finishYandex(SofntOAuth.Callback cb) {
        String[] p = takePending(Y_PENDING, cb.state, 2);
        if (!cb.error.isEmpty()) {
            return R.string.SofntMusicDenied;
        }
        if (p == null || cb.accessToken.isEmpty()) {
            return R.string.SofntMusicFailedState;
        }
        if (!SofntSecrets.put(Y_TOKEN, cb.accessToken)) {
            return R.string.SofntMusicKeystoreFailed;
        }
        String name = SofntYandexClient.accountName(cb.accessToken);
        SofntSecrets.put(Y_NAME, name == null ? "Yandex" : name);
        return R.string.SofntMusicConnected;
    }

    private static void store(SofntOAuth.Token t) {
        SofntSecrets.put(S_ACCESS, t.access);
        if (!t.refresh.isEmpty()) {
            SofntSecrets.put(S_REFRESH, t.refresh);
        }
        SofntSecrets.put(S_EXPIRES, String.valueOf(t.expiresAtMs));
    }

    // ------------------------------------------------------------------ access token for the API

    /** A valid access token, refreshed when it is about to expire. Blocks on the network: call it off the UI thread. null if not connected / refresh failed. */
    public static String spotifyAccessToken() {
        synchronized (refreshLock) {
            String access = SofntSecrets.get(S_ACCESS);
            long expires = 0;
            try {
                String e = SofntSecrets.get(S_EXPIRES);
                expires = e == null ? 0 : Long.parseLong(e);
            } catch (NumberFormatException ignore) {
            }
            if (access != null && expires - System.currentTimeMillis() > 60_000L) {
                return access;
            }
            String refresh = SofntSecrets.get(S_REFRESH);
            if (refresh == null) {
                return access != null && expires > System.currentTimeMillis() ? access : null;
            }
            SofntOAuth.Token t = SofntSpotifyClient.tokenRequest(SofntOAuth.spotifyRefreshBody(refresh), System.currentTimeMillis());
            if (t == null) {
                return null;
            }
            store(t);
            return t.access;
        }
    }

    /** The server said 401: the access token is not valid; the next call refreshes it. */
    public static void expireSpotifyAccess() {
        SofntSecrets.put(S_EXPIRES, "0");
    }
}
