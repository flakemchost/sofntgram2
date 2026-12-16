# .fntanim (FR-23)

A `.fntanim` file is a zip with animations for the interface. One file may hold many animations; new ones are added to the same file later.
A file only describes pictures and settings, never code. SoFntGram reads it defensively (limits below).

```
manifest.json
res/<animation id>/0001.png     only for kind "frames"
```

## manifest.json

```json
{
  "format": "fntanim",
  "version": 1,
  "name": "My pack",
  "author": "orangefahta",
  "anims": [
    { "id": "pulse-fast", "name": "Fast pulse", "section": "typing", "kind": "proc", "proc": "pulse", "speed": 2.0, "size": 1.0 },
    { "id": "blink", "name": "Blink", "section": "typing", "kind": "frames", "fps": 8, "tint": true,
      "frames": ["res/blink/0001.png", "res/blink/0002.png"], "speed": 1.0, "size": 1.0 }
  ]
}
```

| field | meaning |
| --- | --- |
| `id` | `[a-z0-9_-]{1,40}`, unique in the file. An imported animation with the same id is replaced; a clash with a built-in id gets a suffix (`pulse-2`) |
| `section` | `typing` today. Animations of a section this version does not know are skipped (and counted), never an error |
| `kind` | `proc` = drawn by code, `proc` names one of the 15 built-in ones; `frames` = a row of PNG pictures |
| `speed` | 0.25 .. 4 (clamped) |
| `size` | 0.5 .. 2 (clamped); in the status line the size is held to 0.5 .. 1.4 |
| `fps`, `tint` | frames only: 1 .. 30, and whether the picture is drawn in the color of the status line |

Built-in `proc` ids: pulse, orbit, equalizer, scan, liquid, terminal, squares, echo, neural, hologram, wave, radar, particles, crystal, slide.

## Limits (a file comes from other people)

- `version` above 1: refused ("made by a newer version"); unknown extra fields are ignored.
- entries only `manifest.json` and `res/<id>/<name>`; names with `..`, `\`, or an absolute path make the whole file refused.
- up to 64 animations, 1200 entries, 120 frames per animation, 1 MB per file, 24 MB in total; every picture must be a PNG.
- a frame must belong to its own animation (`res/<its id>/...`).

## Where it is used

- Settings > SoFntGram > Design > Interface animations: import, export (all imported animations), delete (hold).
- Opening a `.fntanim` anywhere (chat, file manager, "open with") asks "Apply "name"? It will change your settings." and then adds the animations and turns the first on. `.ftheme` and `.sofntbackup` ask the same.
- An exported `.ftheme` carries the animation that is on, as `files/typing.fntanim` (block `typinganim`, version 1); applying the theme adds and turns it on.
- A `.sofntbackup` keeps the choice (setting `typing_anim_json`), but not the pictures of imported animations yet.

## Code

`sofnt/tests/run_anim.sh` checks the format and all 15 animations without Android. Pure code: `anim/SofntAnim`, `SofntAnimPack`, `SofntProc`.
Android: `SofntAnimRender`, `SofntAnimStore`, `SofntTypingDrawable`, `ui/SofntAnimationsActivity`, `ui/SofntFileOpen`; hooks in `sofnt/hooks_anim.py`.
