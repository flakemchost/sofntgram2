package com.sofnt.messenger.music.app;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.media.MediaMetadata;
import android.media.session.MediaController;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;

import com.sofnt.messenger.music.SofntTrack;

import java.util.ArrayList;
import java.util.List;

/**
 * Reads what Spotify and Yandex Music play from the system media sessions (the same data that the lock screen shows).
 * Needs "Notification access" for SoFntGram (Android asks for it for any app that reads media sessions); no notification text is read.
 * This is the source for Yandex Music (it has no public API for a third-party app) and a fast one for Spotify.
 */
public class SofntMediaListener extends NotificationListenerService {

    private static final String SPOTIFY = "com.spotify.music";
    private static final String[] YANDEX = {"ru.yandex.music", "com.yandex.music"};

    private MediaSessionManager manager;
    private ComponentName self;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final List<MediaController> watched = new ArrayList<>();
    private final MediaSessionManager.OnActiveSessionsChangedListener sessionsListener = this::rebuild;

    private final MediaController.Callback callback = new MediaController.Callback() {
        @Override
        public void onMetadataChanged(MediaMetadata metadata) {
            pushAll();
        }

        @Override
        public void onPlaybackStateChanged(PlaybackState state) {
            pushAll();
        }

        @Override
        public void onSessionDestroyed() {
            main.post(SofntMediaListener.this::refreshFromManager);
        }
    };

    // ------------------------------------------------------------------ for the settings screen

    public static boolean isAccessGranted(Context context) {
        String flat = Settings.Secure.getString(context.getContentResolver(), "enabled_notification_listeners");
        if (flat == null || flat.isEmpty()) {
            return false;
        }
        for (String part : flat.split(":")) {
            ComponentName cn = ComponentName.unflattenFromString(part);
            if (cn != null && context.getPackageName().equals(cn.getPackageName())) {
                return true;
            }
        }
        return false;
    }

    public static void openAccessSettings(Context context) {
        Intent intent = new Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS");
        if (!(context instanceof android.app.Activity)) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        }
        try {
            context.startActivity(intent);
        } catch (Exception e) {
            Intent fallback = new Intent(Settings.ACTION_SETTINGS);
            fallback.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            context.startActivity(fallback);
        }
    }

    // ------------------------------------------------------------------ service

    @Override
    public void onListenerConnected() {
        super.onListenerConnected();
        manager = (MediaSessionManager) getSystemService(Context.MEDIA_SESSION_SERVICE);
        self = new ComponentName(this, SofntMediaListener.class);
        try {
            manager.addOnActiveSessionsChangedListener(sessionsListener, self);
        } catch (SecurityException ignore) {
            return;
        }
        refreshFromManager();
    }

    @Override
    public void onListenerDisconnected() {
        if (manager != null) {
            try {
                manager.removeOnActiveSessionsChangedListener(sessionsListener);
            } catch (Exception ignore) {
            }
        }
        unwatchAll();
        SofntMusicHub.onSession(SofntTrack.SPOTIFY, null, null);
        SofntMusicHub.onSession(SofntTrack.YANDEX, null, null);
        super.onListenerDisconnected();
    }

    @Override
    public void onNotificationPosted(StatusBarNotification sbn) {
        // not used: only the media sessions are read
    }

    @Override
    public void onNotificationRemoved(StatusBarNotification sbn) {
        // not used
    }

    // ------------------------------------------------------------------ sessions

    private void refreshFromManager() {
        if (manager == null) {
            return;
        }
        try {
            rebuild(manager.getActiveSessions(self));
        } catch (SecurityException ignore) {
        }
    }

    private static String sourceOf(String pkg) {
        if (SPOTIFY.equals(pkg)) {
            return SofntTrack.SPOTIFY;
        }
        for (String y : YANDEX) {
            if (y.equals(pkg)) {
                return SofntTrack.YANDEX;
            }
        }
        return null;
    }

    private void unwatchAll() {
        for (MediaController c : watched) {
            try {
                c.unregisterCallback(callback);
            } catch (Exception ignore) {
            }
        }
        watched.clear();
    }

    private void rebuild(List<MediaController> controllers) {
        unwatchAll();
        boolean sawSpotify = false;
        boolean sawYandex = false;
        if (controllers != null) {
            for (MediaController c : controllers) {
                String source = sourceOf(c.getPackageName());
                if (source == null) {
                    continue;
                }
                c.registerCallback(callback, main);
                watched.add(c);
                sawSpotify |= SofntTrack.SPOTIFY.equals(source);
                sawYandex |= SofntTrack.YANDEX.equals(source);
            }
        }
        if (!sawSpotify) {
            SofntMusicHub.onSession(SofntTrack.SPOTIFY, null, null);
        }
        if (!sawYandex) {
            SofntMusicHub.onSession(SofntTrack.YANDEX, null, null);
        }
        pushAll();
    }

    private void pushAll() {
        for (MediaController c : watched) {
            String source = sourceOf(c.getPackageName());
            MediaMetadata m = c.getMetadata();
            if (source == null || m == null || m.getString(MediaMetadata.METADATA_KEY_TITLE) == null) {
                if (source != null) {
                    SofntMusicHub.onSession(source, null, null);
                }
                continue;
            }
            SofntTrack t = new SofntTrack();
            t.source = source;
            t.title = nz(m.getString(MediaMetadata.METADATA_KEY_TITLE));
            String artist = m.getString(MediaMetadata.METADATA_KEY_ARTIST);
            if (artist == null) {
                artist = m.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST);
            }
            t.artist = nz(artist);
            t.album = nz(m.getString(MediaMetadata.METADATA_KEY_ALBUM));
            t.durationMs = m.getLong(MediaMetadata.METADATA_KEY_DURATION);
            PlaybackState state = c.getPlaybackState();
            t.playing = state != null && state.getState() == PlaybackState.STATE_PLAYING;
            t.positionMs = state == null ? 0 : Math.max(0, state.getPosition());
            Bitmap art = m.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART);
            if (art == null) {
                art = m.getBitmap(MediaMetadata.METADATA_KEY_ART);
            }
            if (art == null) {
                art = m.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON);
            }
            SofntMusicHub.onSession(source, t, smallCopy(art));
        }
    }

    /** a cover is only used for a color and a small preview: keep at most 96 px */
    private static Bitmap smallCopy(Bitmap src) {
        if (src == null || src.isRecycled()) {
            return null;
        }
        int w = src.getWidth(), h = src.getHeight();
        if (w <= 0 || h <= 0) {
            return null;
        }
        int max = Math.max(w, h);
        if (max <= 96) {
            return src.copy(Bitmap.Config.ARGB_8888, false);
        }
        float k = 96f / max;
        return Bitmap.createScaledBitmap(src, Math.max(1, Math.round(w * k)), Math.max(1, Math.round(h * k)), true);
    }

    private static String nz(String s) {
        return s == null ? "" : s;
    }
}
