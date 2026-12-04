package com.sofnt.messenger.music.app;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Handler;
import android.os.HandlerThread;

import com.sofnt.messenger.SofntConfig;
import com.sofnt.messenger.SofntKeys;
import com.sofnt.messenger.music.SofntSpotifyClient;
import com.sofnt.messenger.music.SofntTrack;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.NotificationCenter;

import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * "What plays now" (FR-48), for yourself, on the device only. Three feeds are merged by the chosen source (Settings -> Music services):
 * the Spotify session, the Yandex Music session (both from SofntMediaListener) and the Spotify Web API (polled every 5 s while the app is
 * open, only when the Spotify session is not there). Nothing is sent anywhere; showing it to others needs the server (later).
 * Changes are announced with NotificationCenter.sofntConfigChanged("now_playing") and to Listener (the reactive theme uses it).
 */
public final class SofntMusicHub {
    private SofntMusicHub() {}

    public interface Listener {
        /** track is null when nothing plays; cover may be null. Called on the UI thread. */
        void onTrack(SofntTrack track, Bitmap cover);
    }

    private static final class Entry {
        SofntTrack track;
        Bitmap cover;
    }

    public static final int SOURCE_SPOTIFY = 0;
    public static final int SOURCE_YANDEX = 1;
    public static final int SOURCE_AUTO = 2;

    private static final Object lock = new Object();
    private static final Entry spotifySession = new Entry();
    private static final Entry yandexSession = new Entry();
    private static final Entry spotifyApi = new Entry();
    private static final CopyOnWriteArrayList<Listener> listeners = new CopyOnWriteArrayList<>();

    private static SofntTrack shown;
    private static Bitmap shownCover;
    private static String lastError = "";
    private static String apiCoverUrl = "";
    private static long backoffUntil;

    private static HandlerThread thread;
    private static Handler worker;
    private static boolean resumed;

    // ------------------------------------------------------------------ public

    public static boolean isEnabled() {
        return SofntConfig.getBoolean(SofntKeys.NOW_PLAYING_ENABLED);
    }

    public static SofntTrack current() {
        synchronized (lock) {
            return shown;
        }
    }

    public static Bitmap currentCover() {
        synchronized (lock) {
            return shownCover;
        }
    }

    /** "" or a short code of the last problem of the Spotify polling: auth, network, forbidden, limit, http<code> */
    public static String lastError() {
        return lastError;
    }

    public static void addListener(Listener l) {
        listeners.addIfAbsent(l);
    }

    public static void removeListener(Listener l) {
        listeners.remove(l);
    }

    public static void onResume(Context context) {
        resumed = true;
        ensureWorker();
        worker.removeCallbacks(poll);
        worker.post(poll);
    }

    public static void onPause() {
        resumed = false;
        if (worker != null) {
            worker.removeCallbacks(poll);
        }
    }

    /** A setting changed (on/off, source): show the right feed and start or stop the polling. */
    public static void refresh() {
        publish();
        if (resumed) {
            ensureWorker();
            worker.removeCallbacks(poll);
            worker.post(poll);
        }
    }

    /** An account was connected or disconnected. */
    public static void onAccountChanged() {
        if (!SofntMusicAuth.isSpotifyConnected()) {
            synchronized (lock) {
                spotifyApi.track = null;
                spotifyApi.cover = null;
                apiCoverUrl = "";
            }
            lastError = "";
        }
        refresh();
    }

    // ------------------------------------------------------------------ feeds

    static void onSession(String source, SofntTrack track, Bitmap cover) {
        synchronized (lock) {
            Entry e = SofntTrack.YANDEX.equals(source) ? yandexSession : spotifySession;
            e.track = track;
            e.cover = cover;
        }
        publish();
    }

    private static final Runnable poll = new Runnable() {
        @Override
        public void run() {
            long next = 5000;
            try {
                next = pollOnce();
            } catch (Throwable e) {
                FileLog.e(e);
            }
            if (resumed && wantsPolling() && worker != null) {
                worker.postDelayed(this, next);
            }
        }
    };

    private static boolean wantsPolling() {
        return isEnabled() && SofntMusicAuth.isSpotifyConnected() && SofntConfig.getInt(SofntKeys.NOW_PLAYING_SOURCE) != SOURCE_YANDEX;
    }

    private static void ensureWorker() {
        if (thread == null) {
            thread = new HandlerThread("sofnt-music");
            thread.start();
            worker = new Handler(thread.getLooper());
        }
    }

    /** One call of the Spotify Web API. Returns the wait before the next one in ms. */
    private static long pollOnce() {
        if (!wantsPolling()) {
            synchronized (lock) {
                spotifyApi.track = null;
                spotifyApi.cover = null;
            }
            publish();
            return 5000;
        }
        synchronized (lock) {
            if (spotifySession.track != null) { // the session is faster and needs no network
                return 5000;
            }
        }
        if (System.currentTimeMillis() < backoffUntil) {
            return 5000;
        }
        String token = SofntMusicAuth.spotifyAccessToken();
        if (token == null) {
            lastError = "auth";
            return 15000;
        }
        SofntSpotifyClient.Response r = SofntSpotifyClient.currentlyPlaying(token);
        if (r == null) {
            lastError = "network";
            return 10000;
        }
        long wait = 5000;
        if (r.status == 200) {
            SofntTrack t = SofntSpotifyClient.parseCurrentlyPlaying(r.body);
            lastError = "";
            Bitmap cover = null;
            if (t != null && !t.coverUrl.isEmpty()) {
                if (!t.coverUrl.equals(apiCoverUrl)) {
                    cover = fetchBitmap(t.coverUrl);
                    apiCoverUrl = cover == null ? "" : t.coverUrl;
                } else {
                    synchronized (lock) {
                        cover = spotifyApi.cover;
                    }
                }
            }
            synchronized (lock) {
                spotifyApi.track = t;
                spotifyApi.cover = cover;
            }
        } else if (r.status == 204) {
            lastError = "";
            synchronized (lock) {
                spotifyApi.track = null;
                spotifyApi.cover = null;
            }
        } else if (r.status == 401) {
            SofntMusicAuth.expireSpotifyAccess();
            wait = 1000;
        } else if (r.status == 403) {
            lastError = "forbidden"; // the account is not allowed for this Spotify app (development mode)
            wait = 60000;
        } else if (r.status == 429) {
            lastError = "limit";
            backoffUntil = System.currentTimeMillis() + 30000;
        } else {
            lastError = "http" + r.status;
            wait = 15000;
        }
        publish();
        return wait;
    }

    private static Bitmap fetchBitmap(String url) {
        HttpURLConnection c = null;
        try {
            if (!url.startsWith("https://")) {
                return null;
            }
            c = (HttpURLConnection) new URL(url).openConnection();
            c.setConnectTimeout(6000);
            c.setReadTimeout(6000);
            if (c.getResponseCode() != 200) {
                return null;
            }
            try (InputStream in = c.getInputStream()) {
                return BitmapFactory.decodeStream(in);
            }
        } catch (Exception e) {
            return null;
        } finally {
            if (c != null) {
                c.disconnect();
            }
        }
    }

    // ------------------------------------------------------------------ choose and announce

    private static void publish() {
        final SofntTrack pick;
        final Bitmap pickCover;
        synchronized (lock) {
            Entry chosen = null;
            if (isEnabled()) {
                int mode = SofntConfig.getInt(SofntKeys.NOW_PLAYING_SOURCE);
                Entry sp = spotifySession.track != null ? spotifySession : spotifyApi;
                Entry ya = yandexSession;
                if (mode == SOURCE_SPOTIFY) {
                    chosen = sp;
                } else if (mode == SOURCE_YANDEX) {
                    chosen = ya;
                } else if (sp.track != null && sp.track.playing) {
                    chosen = sp;
                } else if (ya.track != null && ya.track.playing) {
                    chosen = ya;
                } else {
                    chosen = sp.track != null ? sp : ya;
                }
            }
            pick = chosen == null ? null : chosen.track;
            pickCover = chosen == null ? null : chosen.cover;
            boolean changed;
            if (pick == null || shown == null) {
                changed = pick != shown;
            } else {
                changed = !pick.sameTrack(shown) || pick.playing != shown.playing || (pickCover == null) != (shownCover == null);
            }
            if (!changed) {
                return;
            }
            shown = pick;
            shownCover = pickCover;
        }
        AndroidUtilities.runOnUIThread(() -> {
            NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.sofntConfigChanged, "now_playing");
            for (Listener l : listeners) {
                l.onTrack(pick, pickCover);
            }
        });
    }
}
