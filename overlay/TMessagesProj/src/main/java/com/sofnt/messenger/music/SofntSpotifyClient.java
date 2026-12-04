package com.sofnt.messenger.music;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** Spotify Web API calls (token and "currently playing"). Plain HttpURLConnection, no Android classes. Call it off the UI thread. */
public final class SofntSpotifyClient {
    private SofntSpotifyClient() {}

    public static final String CURRENTLY_PLAYING = "https://api.spotify.com/v1/me/player/currently-playing";

    public static final class Response {
        public int status;
        public String body = "";
    }

    /** POST form body; used for the code exchange and for the refresh. null when the network failed. */
    public static SofntOAuth.Token tokenRequest(String formBody, long nowMs) {
        Response r = http("POST", SofntOAuth.SPOTIFY_TOKEN, formBody, null);
        if (r == null || r.status != 200) {
            return null;
        }
        return SofntOAuth.parseSpotifyToken(r.body, nowMs);
    }

    public static Response currentlyPlaying(String accessToken) {
        return http("GET", CURRENTLY_PLAYING + "?additional_types=track,episode", null, accessToken);
    }

    static Response http(String method, String url, String body, String bearer) {
        HttpURLConnection c = null;
        try {
            c = (HttpURLConnection) new URL(url).openConnection();
            c.setRequestMethod(method);
            c.setConnectTimeout(8000);
            c.setReadTimeout(8000);
            c.setRequestProperty("Accept", "application/json");
            if (bearer != null) {
                c.setRequestProperty("Authorization", "Bearer " + bearer);
            }
            if (body != null) {
                c.setDoOutput(true);
                c.setRequestProperty("Content-Type", "application/x-www-form-urlencoded");
                try (OutputStream out = c.getOutputStream()) {
                    out.write(body.getBytes(StandardCharsets.UTF_8));
                }
            }
            Response r = new Response();
            r.status = c.getResponseCode();
            InputStream in = r.status >= 400 ? c.getErrorStream() : c.getInputStream();
            if (in != null) {
                try (InputStream i = in) {
                    ByteArrayOutputStream bo = new ByteArrayOutputStream();
                    byte[] buf = new byte[8192];
                    int n;
                    while ((n = i.read(buf)) > 0 && bo.size() < 1024 * 1024) {
                        bo.write(buf, 0, n);
                    }
                    r.body = new String(bo.toByteArray(), StandardCharsets.UTF_8);
                }
            }
            return r;
        } catch (Exception e) {
            return null;
        } finally {
            if (c != null) {
                c.disconnect();
            }
        }
    }

    /** Answer of currently-playing (status 200) -> track; null for anything that is not a song or an episode (ads, nothing playing). */
    public static SofntTrack parseCurrentlyPlaying(String json) {
        try {
            JSONObject o = new JSONObject(json);
            String type = o.optString("currently_playing_type", "track");
            JSONObject item = o.optJSONObject("item");
            if (item == null || !("track".equals(type) || "episode".equals(type))) {
                return null;
            }
            SofntTrack t = new SofntTrack();
            t.source = SofntTrack.SPOTIFY;
            t.title = item.optString("name", "");
            t.durationMs = item.optLong("duration_ms", 0);
            t.positionMs = o.optLong("progress_ms", 0);
            t.playing = o.optBoolean("is_playing", false);
            JSONArray artists = item.optJSONArray("artists");
            if (artists != null) {
                StringBuilder sb = new StringBuilder();
                for (int i = 0; i < artists.length(); i++) {
                    JSONObject a = artists.optJSONObject(i);
                    if (a != null && !a.optString("name", "").isEmpty()) {
                        if (sb.length() > 0) {
                            sb.append(", ");
                        }
                        sb.append(a.optString("name"));
                    }
                }
                t.artist = sb.toString();
            }
            JSONObject album = item.optJSONObject("album");
            if (album == null) {
                album = item.optJSONObject("show"); // an episode has a show instead of an album
            }
            if (album != null) {
                t.album = album.optString("name", "");
                JSONArray images = album.optJSONArray("images");
                if (images != null && images.length() > 0) {
                    // the smallest picture that is at least 64 px wide: the cover is only used for a color and a small preview
                    String best = "";
                    int bestW = Integer.MAX_VALUE;
                    for (int i = 0; i < images.length(); i++) {
                        JSONObject im = images.optJSONObject(i);
                        if (im == null) {
                            continue;
                        }
                        int w = im.optInt("width", 0);
                        if (w >= 64 && w < bestW) {
                            bestW = w;
                            best = im.optString("url", "");
                        }
                    }
                    if (best.isEmpty()) {
                        best = images.optJSONObject(0) == null ? "" : images.optJSONObject(0).optString("url", "");
                    }
                    t.coverUrl = best;
                }
            }
            return t.title.isEmpty() ? null : t;
        } catch (JSONException e) {
            return null;
        }
    }
}
