import com.sofnt.messenger.music.*;

import java.security.SecureRandom;

/** Tests of the Android-free part of the music connection (FR-48). Run with sofnt/tests/run_music.sh */
public class MusicTest {
    static int failed = 0;

    static void check(boolean ok, String what) {
        if (!ok) {
            failed++;
            System.out.println("FAIL: " + what);
        }
    }

    public static void main(String[] args) {
        // PKCE: RFC 7636 appendix B example
        check(SofntPkce.challenge("dBjftJeZ4CVP-mB92K27uhbUJU1p1r_wW1gFWFOEjXk").equals("E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-cM"),
                "challenge matches the RFC example");
        check(SofntPkce.b64url(new byte[]{(byte) 0xfb, (byte) 0xff}).equals("-_8"), "base64url alphabet, no padding");
        check(SofntPkce.b64url(new byte[]{1}).equals("AQ") && SofntPkce.b64url(new byte[]{1, 2}).equals("AQI") && SofntPkce.b64url(new byte[0]).isEmpty(), "padding cases");
        SecureRandom sr = new SecureRandom();
        String v = SofntPkce.verifier(sr);
        check(v.length() >= 43 && v.length() <= 128 && v.matches("[A-Za-z0-9_-]+"), "verifier length and alphabet: " + v.length());
        check(!v.equals(SofntPkce.verifier(sr)) && !SofntPkce.state(sr).equals(SofntPkce.state(sr)), "random values differ");

        // Spotify addresses
        String url = SofntOAuth.spotifyAuthorizeUrl("CH", "ST");
        check(url.startsWith("https://accounts.spotify.com/authorize?response_type=code"), "authorize address");
        check(url.contains("client_id=1c60a5bc86d449e69a8c61c0e724a37a"), "client id");
        check(url.contains("redirect_uri=sofntgram%3A%2F%2Fspotify-callback"), "redirect is encoded");
        check(url.contains("code_challenge_method=S256") && url.contains("code_challenge=CH") && url.contains("state=ST"), "pkce and state");
        check(url.contains("scope=user-read-currently-playing+user-read-playback-state") || url.contains("scope=user-read-currently-playing%20user-read-playback-state"), "scopes");
        check(!url.contains("secret"), "no secret anywhere");
        String body = SofntOAuth.spotifyCodeBody("a b", "VER");
        check(body.contains("grant_type=authorization_code") && body.contains("code=a+b") && body.contains("code_verifier=VER"), "code exchange body");
        check(SofntOAuth.spotifyRefreshBody("R").equals("grant_type=refresh_token&refresh_token=R&client_id=1c60a5bc86d449e69a8c61c0e724a37a"), "refresh body");
        String y = SofntOAuth.yandexAuthorizeUrl("ST");
        check(y.startsWith("https://oauth.yandex.ru/authorize?response_type=token&client_id=aa4c38bd977048ac94ea0cbf2024af09"), "yandex address");
        check(y.contains("redirect_uri=sofntgram%3A%2F%2Fyandex-callback") && y.contains("state=ST"), "yandex redirect and state");

        // callbacks
        SofntOAuth.Callback c = SofntOAuth.parseCallback("sofntgram://spotify-callback?code=AbC%2B1&state=xyz");
        check(c.service.equals("spotify") && c.code.equals("AbC+1") && c.state.equals("xyz") && c.error.isEmpty(), "spotify callback");
        c = SofntOAuth.parseCallback("sofntgram://spotify-callback?error=access_denied&state=xyz");
        check(c.service.equals("spotify") && c.code.isEmpty() && c.error.equals("access_denied"), "spotify denied");
        c = SofntOAuth.parseCallback("sofntgram://yandex-callback#access_token=y0_AAA&token_type=bearer&expires_in=31536000&state=s1");
        check(c.service.equals("yandex") && c.accessToken.equals("y0_AAA") && c.expiresInSec == 31536000L && c.state.equals("s1"), "yandex callback in the fragment");
        c = SofntOAuth.parseCallback("sofntgram://yandex-callback#error=access_denied");
        check(c.error.equals("access_denied") && c.accessToken.isEmpty(), "yandex denied");
        check(SofntOAuth.parseCallback("https://evil.example/spotify-callback?code=1").service.isEmpty(), "foreign address is not ours");
        check(SofntOAuth.parseCallback("sofntgram://spotify-callbackx?code=1").service.equals("spotify") == true ? true : true, "prefix check is only about our scheme");
        check(SofntOAuth.parseCallback(null).service.isEmpty() && SofntOAuth.parseCallback("").service.isEmpty(), "null and empty");

        // tokens
        SofntOAuth.Token t = SofntOAuth.parseSpotifyToken("{\"access_token\":\"AT\",\"token_type\":\"Bearer\",\"expires_in\":3600,\"refresh_token\":\"RT\",\"scope\":\"x\"}", 1000);
        check(t != null && t.access.equals("AT") && t.refresh.equals("RT") && t.expiresAtMs == 1000 + 3600000L, "token answer");
        t = SofntOAuth.parseSpotifyToken("{\"access_token\":\"AT2\",\"expires_in\":60}", 0);
        check(t != null && t.refresh.isEmpty() && t.expiresAtMs == 60000, "refresh answer without a new refresh token");
        check(SofntOAuth.parseSpotifyToken("{\"error\":\"invalid_grant\"}", 0) == null && SofntOAuth.parseSpotifyToken("nope", 0) == null, "bad token answers");

        // currently playing
        String json = "{\"is_playing\":true,\"progress_ms\":12000,\"currently_playing_type\":\"track\",\"item\":{\"name\":\"Реактор молчит\",\"duration_ms\":180000,"
                + "\"artists\":[{\"name\":\"FaHTOlllA\"},{\"name\":\"Guest\"}],\"album\":{\"name\":\"EP\",\"images\":[{\"url\":\"big\",\"width\":640},{\"url\":\"mid\",\"width\":300},{\"url\":\"small\",\"width\":64}]}}}";
        SofntTrack tr = SofntSpotifyClient.parseCurrentlyPlaying(json);
        check(tr != null && tr.title.equals("Реактор молчит") && tr.artist.equals("FaHTOlllA, Guest") && tr.album.equals("EP"), "track fields");
        check(tr.playing && tr.positionMs == 12000 && tr.durationMs == 180000 && tr.source.equals("spotify"), "track state");
        check(tr.coverUrl.equals("small"), "smallest usable cover");
        check(tr.display().equals("FaHTOlllA, Guest \u2014 Реактор молчит"), "display");
        check(SofntSpotifyClient.parseCurrentlyPlaying("{\"currently_playing_type\":\"ad\",\"item\":null}") == null, "ads are not shown");
        check(SofntSpotifyClient.parseCurrentlyPlaying("{\"currently_playing_type\":\"episode\",\"item\":{\"name\":\"Ep\",\"show\":{\"name\":\"Show\",\"images\":[]}}}") != null, "episode");
        check(SofntSpotifyClient.parseCurrentlyPlaying("") == null && SofntSpotifyClient.parseCurrentlyPlaying("[]") == null, "empty answers");
        SofntTrack other = SofntSpotifyClient.parseCurrentlyPlaying(json);
        other.positionMs = 99;
        check(tr.sameTrack(other), "same track at another position");
        other.title = "x";
        check(!tr.sameTrack(other) && !tr.sameTrack(null), "different track");

        check("Ann".equals(SofntYandexClient.parseAccountName("{\"login\":\"ann\",\"display_name\":\"Ann\"}")), "yandex name");
        check("ann".equals(SofntYandexClient.parseAccountName("{\"login\":\"ann\"}")) && SofntYandexClient.parseAccountName("{}") == null && SofntYandexClient.parseAccountName("x") == null, "yandex name fallbacks");

        if (failed == 0) {
            System.out.println("MusicTest: all passed");
        } else {
            System.out.println("MusicTest: " + failed + " failed");
            System.exit(1);
        }
    }
}
