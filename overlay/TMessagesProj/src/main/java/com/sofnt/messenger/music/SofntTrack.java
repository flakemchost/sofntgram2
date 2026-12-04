package com.sofnt.messenger.music;

/** What plays now (FR-48). Android-free value object. */
public final class SofntTrack {
    public static final String SPOTIFY = "spotify";
    public static final String YANDEX = "yandex";

    public String source = "";      // SPOTIFY or YANDEX
    public String title = "";
    public String artist = "";
    public String album = "";
    public String coverUrl = "";    // only when the source gives a link (Spotify API); sessions give a bitmap instead
    public long durationMs;
    public long positionMs;
    public boolean playing;

    public boolean sameTrack(SofntTrack o) {
        return o != null && source.equals(o.source) && title.equals(o.title) && artist.equals(o.artist) && album.equals(o.album);
    }

    /** "Artist - Title" (or only the title) */
    public String display() {
        if (artist.isEmpty()) {
            return title;
        }
        return artist + " \u2014 " + title;
    }
}
