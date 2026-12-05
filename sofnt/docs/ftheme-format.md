# Формат `.ftheme` (версия 1)

Спецификация для NFR-2. Реализация: `overlay/.../com/sofnt/messenger/theme/` (`SofntFTheme` — формат, `SofntPalette` — умный подбор цветов, `SofntThemeLogic` — правила, слои, тема из цвета), экран: `ui/SofntThemeUi.java`. Тесты: `sofnt/tests/FThemeTest.java`, запуск `sofnt/tests/run_theme.sh`.

Обычные темы Telegram `.attheme` поддерживаются полностью: открываются тем же экраном, при импорте превращаются в тему с одним вариантом. Внутри приложения любой вариант `.ftheme` передаётся загрузчику Telegram как `.attheme`, поэтому тема проходит штатный экран предпросмотра.

## Контейнер

ZIP-архив (deflate), расширение `.ftheme`, весь текст в UTF-8 JSON. Порядок записей важен:

| Запись | Что |
|---|---|
| `manifest.json` | **первая**. `format` = `"ftheme"`, `formatVersion`, `name`, `author`, `createdAt` (мс), `app`, `appVersion`, `blocks` (имя блока → версия) |
| `blocks/theme.json` | варианты и правила |
| `files/wallpapers/<id>.<png\|jpg\|webp>` | необязательные обои варианта `<id>` |
| *(будущие блоки)* | `blocks/<имя>.json` или `files/...` |
| `end.json` | **последняя**, `{"end":true}`. Нет её — файл оборван, импорт отказывает |

## Блок `theme` (v1)

```json
{
  "variants": [
    {
      "id": "dark", "name": "Dark", "mode": "dark",
      "seed":   { "accent": "#3390EC", "background": "#101418", "text": "#F2F4F7" },
      "colors": { "chat_outBubble": "#FF2B5278" },
      "gradients": [ { "target": "chat_wallpaper", "type": "linear", "angle": 135,
                       "stops": [ {"pos": 0, "color": "#FF101418"}, {"pos": 1, "color": "#FF1C2A3A"} ] } ],
      "wallpaper": true
    }
  ],
  "rules": [ { "use": "amoled", "batterySaver": true }, { "use": "dark", "systemDark": true } ]
}
```

**Вариант.** `id` — `[a-z0-9][a-z0-9_-]{0,31}`, уникален. `mode` — `light`, `dark` или `amoled` (иное читается как `light`). До 8 вариантов.

**Цвета.** Ключи как в `.attheme` (`[A-Za-z][A-Za-z0-9_]{0,63}`), значения `#RRGGBB` (непрозрачный) или `#AARRGGBB`. Ключи, начинающиеся с `sofnt`, **зарезервированы** под плашку «Изменено в SoFntGram» и всегда отбрасываются (NFR-1: тема не может её изменить). До 2000 цветов на файл.

**Умный подбор (`seed`).** Из `accent` (и по желанию `background`, `text`) приложение вычисляет около 45 основных цветов: фон и серый фон, тексты, разделители, нажатия, панели, список чатов, пузыри, поле ввода, диалоги, переключатели. Контраст текста к своему фону не ниже 4.5:1, отметок (акцент, иконки) не ниже 3:1; нечитаемый `text` автора исправляется. Явные `colors` всегда сильнее подобранных. Ключи, которых нет ни в `seed`-палитре, ни в `colors`, берут значения Telegram по умолчанию.

**Градиенты.** `target` — имя места интерфейса, `type` — `linear` или `radial`, `angle` в градусах (только linear), 2–8 остановок `pos` 0..1 с цветом `#AARRGGBB` (прозрачность допустима). До 16 на вариант. Формат хранит и проверяет градиенты уже сейчас; применение к интерфейсу добавляется отдельным шагом, а неизвестные `target` читатель сохраняет и игнорирует.

**Правила.** Первое подошедшее правило выбирает вариант (`use`). Все заданные условия должны совпасть: `systemDark` (bool), `batterySaver` (bool), `batteryBelow` (0–100, строго меньше), окно времени `hourFrom`–`hourTo` (часы 0–23, окно может проходить через полночь; задаётся парой). Нет подходящего правила — берётся первый вариант, подходящий по режиму системы (светлая/тёмная), иначе первый. До 16 правил.

**Слои.** `SofntThemeLogic.layer(base, overlays...)`: цвета, `seed` и градиенты верхнего слоя переопределяют нижние по `id` варианта, обои верхнего заменяют нижние, варианты, которых нет в базе, добавляются. Это ядро для «базовая тема + градиенты из другой темы».

## Версионирование и безопасность

* `formatVersion` растёт только при несовместимом изменении контейнера; читатель с меньшей версией отказывает (`too_new`).
* Новый функционал — новый блок или новое поле. Читатель пропускает неизвестное.
* В файле нет кода и нет ссылок: только цвета, числа, текст и картинки. Обои проверяются по первым байтам (png, jpg, webp), всё остальное отбрасывается.
* Лимиты: 24 записи, JSON до 2 МиБ, обои до 8 МиБ, файл целиком до 24 МиБ.
* Коды отказа: `not_ftheme`, `too_new`, `broken`, `too_big`, `empty`.

## Зарезервировано на следующие шаги

* Блок `reactive` (подстройка под музыку: режимы «Обложка», «Настроение», «Визуализатор», «Статичная»; Spotify и Яндекс Музыка). Делается после `.ftheme`, вместе с FR-48 и FR-84. Сейчас такой блок пропускается как неизвестный.
* Ресурсы помимо обоев (обои разделов, узоры, иконки, звуки, шрифты, эффекты): только безопасные форматы, проверка по содержимому, отдельные блоки.
* Автоматическое переключение вариантов по правилам в фоне. Сейчас вариант выбирается при установке темы, подходящий для устройства предлагается первым.

## fix30: what changed

**Gradients now reach the interface** for two targets that Telegram draws itself, so no drawing code of ours is needed:
`chat_wallpaper` (up to 4 stops, the angle is the rotation) and `chat_outBubble` (up to 4 stops). Linear only, stops are used in order of
`pos` and made opaque. Other targets (and radial gradients) are still stored and checked, but not drawn.

**Dark underlay.** In `dark` and `amoled` variants the keys that nothing sets (palette, `colors`) take the values of Telegram's own dark
theme (519 keys, `SofntDarkBase`) instead of the DAY defaults. This removes the light leftovers on a dark theme. Palette and `colors` win.

**Block `reactive` (v1)** — `blocks/reactive.json`: `{"mode": "static|cover|mood|visualizer", "minIntervalSec": 5..600}`.
`cover`: while the theme is current and a track plays, the seed accent is replaced by the main color of the cover (changes smaller than
a visible step, or more often than `minIntervalSec`, are skipped). Without music the accent returns to the theme's own. `mood` and
`visualizer` are stored and read but act as `static` (Spotify closed audio features to new apps, and Android gives no audio of other apps).
Themes that set many keys by hand in `colors` react less: the explicit color wins over the accent.

**Automatic switch.** The theme that went to the preview is remembered (copy in `files/sofnt_themes/active.ftheme`). While it is the
current theme, the app is open and Telegram's own auto-night is off, the variant is chosen by the rules: on return to the app, every
minute, and when the track changes. There is no background service.

**Export of built-in themes.** "Save current theme" now also works for Day, Night and the others: the colors are read from the
interface (`Theme.getColor`).

**Layers screen.** Design -> Themes -> "Build from layers": base file, up to 4 layers, then preview or save as `.ftheme`.

## FR-50: what changed (format stays `formatVersion` 1; every addition is optional and an older reader skips it)

* **Gradient** (`gradients[]`): radial gets `radius` (fraction of the longer side, 0.05..2, default 0.7), `centerX`, `centerY` (0..1, default 0.5).
  The editor offers up to 4 stops (the format keeps 8). A radial gradient for `chat_wallpaper` is drawn into the wallpaper picture
  (`SofntWallpaper`); linear gradients are drawn by Telegram from its own keys. Radial is refused for `chat_outBubble` (Telegram cannot draw it).
* **Variant `wallpaperOptions`**: `{"mode": "image|gradient|default", "scale": 100..400, "offsetX": -100..100, "offsetY": -100..100, "dim": 0..80, "opacity": 10..100}`.
  The picture in `files/wallpapers/` stays untouched; the app renders the options into the wallpaper that Telegram gets. No block, no change.
* **Rule `enabled`** (written only when `false`): a switched-off rule is kept and skipped.
* **`blocks/reactive.json`**: adds `intensity` 10..100 (default 100), `transitionSec` 0..10 (default 0), `pause` `hold|restore` (default `hold`).
  Modes `mood` and `visualizer` now act (see `fr50-theme-editor.md`); an old file without the new keys reads with the defaults.
* **Block `images` (v1)**: up to 8 pictures `files/images/<id>.<png|jpg|webp>`, each up to 8 MB, checked by content. A variant can take one as its wallpaper.
