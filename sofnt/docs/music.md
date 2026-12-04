# Music connection (FR-48)

Settings -> Integrations -> Music services.

## Spotify (OAuth, Authorization Code + PKCE)
- Client id `1c60a5bc86d449e69a8c61c0e724a37a`, redirect `sofntgram://spotify-callback`. **No client secret is used or needed** (PKCE).
- Scopes: `user-read-currently-playing user-read-playback-state`.
- Flow: browser -> Spotify login -> redirect `sofntgram://spotify-callback?code=..&state=..` -> `SofntOAuthActivity` -> token exchange -> app comes back to the front.
- The `state` and the PKCE verifier are kept (encrypted) for 10 minutes; a wrong or old `state` is refused.
- While the app is open the track is read from the Spotify media session (instant) or, if there is none, from `GET /v1/me/player/currently-playing` every 5 s.
- Spotify development mode: the account must be added in the dashboard (User Management); otherwise the API answers 403 and the screen says so.

## Yandex
- Client id `aa4c38bd977048ac94ea0cbf2024af09`, redirect `sofntgram://yandex-callback` (must be registered in the Yandex OAuth app), `response_type=token`. No secret.
- The token proves the Yandex account (name shown on the screen). Yandex Music has no public "now playing" API for third parties, so the track comes from the
  Yandex Music app's media session (needs "Notification access" for SoFntGram; no notification text is read).

## Storage and privacy
- Tokens: AES-256-GCM with a key in the Android Keystore, in `sofnt_secrets` prefs. Not in `SofntConfig`, so never in a backup. No plain-text fallback.
- The track is for yourself, on the device. Nothing is sent to a server.

## Tests
`sh sofnt/tests/run_music.sh` (PKCE against the RFC 7636 example, addresses, callbacks, token and track parsing, cover color, gradients, reactive block).
