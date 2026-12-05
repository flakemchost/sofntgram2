# FR-50: visual theme editor (repo32)

## Map of what existed and where the screens connect

| Need | Existing code (not rewritten) | FR-50 connection |
|---|---|---|
| .ftheme model, read/write, .attheme import | `theme/SofntFTheme` | extended in place (format v1, optional fields); `resolveFull` is the one place that turns a variant into Telegram keys |
| Palette from one accent | `theme/SofntPalette` via the `seed` of a variant | `SofntThemeEdit.addVariant` only sets the seed |
| Contrast 4.5:1 | `SofntPalette.ensureContrast` | `SofntContrast` (pairs, warning, fix); accent marks (links, blue text) are held to 3:1 like the palette does |
| Layers | `SofntThemeLogic.layer` | `SofntLayerStack` (order, on/off) + `SofntThemeLayersActivity` |
| Rules | `SofntThemeLogic.pickWithRule` | `SofntThemeEdit` (add, edit, order, enabled) + `SofntThemeRulesActivity`; the last fired rule is kept in `SofntKeys.THEME_LAST_RULE*` |
| Gradients | `SofntFTheme.applyGradients` (linear, 2 targets) | `SofntGradientMath` (tested), `SofntGradientView`, `SofntGradientPaint`; radial wallpaper rendered by `SofntWallpaper` |
| Reactive | `SofntCoverColor`, `SofntThemeRuntime`, `SofntMusicHub` | `SofntReactiveEngine` (decisions), `SofntMood`, runtime rewritten around the engine |
| Music | `SofntMusicHub` (Spotify, Yandex; OAuth untouched) | read only: track, cover, position, state |
| Screens | `SofntSectionActivity`, `SofntThemeUi` | `SofntMenuActivity` opens `SofntThemesActivity`, `SofntThemeWallpaperActivity`, `SofntReactiveActivity`; the old rows and `SofntThemeUi` flows are still in the code |

## Reactive: what is real

* **Cover**: accent = main color of the cover.
* **Mood**: brightness, saturation and warm/cold hues of the cover give dark, energetic, bright, warm, cold or calm; the accent is shaped for the mood and a gradient of the two main cover colors goes on the wallpaper.
* **Visualizer**: cover colors on the wallpaper, the gradient angle follows the real position in the track (one turn per track, 15 degree steps). Spotify closed audio features and Android gives no audio of other apps, so no sound is drawn.
* The music layer is temporary (`SofntReactiveEngine.overlay`): the stored theme is not changed; colors set by hand, a wallpaper picture and an own wallpaper gradient win over it.
* Stop, a missing cover, a cover without color, switching off: the colors of the theme come back. Pause: hold or go back (setting).
* Protection from frequent redraws: no redraw for the same track and a near color, minimum interval, a retry is scheduled when a change had to wait.

## Not available (and shown as such)

* Icons, fonts, sounds, wallpaper patterns: Telegram has no place where a theme can replace them.
* A gradient on other elements than the chat wallpaper and outgoing messages: Telegram draws them with a plain color. Radial for outgoing messages: Telegram draws bubbles itself, linear only.
* Wallpaper settings per chat type: Telegram has one wallpaper per theme.

## Tests

`sh sofnt/tests/run_editor.sh` (editors, gradients, wallpaper, pictures, rules, layers, mood, reactive decisions, compatibility), plus the existing `run_theme.sh`, `run_music.sh`, `run_menu.sh`, `run_gifts.sh`, `run_backup.sh`. The Android classes are checked by the build in GitHub Actions.
