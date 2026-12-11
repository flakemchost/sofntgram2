#!/usr/bin/env python3
"""
Run from the repo root after unzipping sofnt_fix31.zip:  python3 sofnt/fix31.py
FR-22: message bubble styles (12 SVG styles drawn by resvg), colors with a color picker, size.
New files come in the zip (bubbles/ code, SofntBubblesActivity, assets/sofnt/bubbles, sofnt/resvg-jni, tests).
This script edits files that are yours, only at known places, and stops without writing anything if a place is not found:
 - SofntMenuTree.java / SofntMenuActivity.java: "Design -> Message bubbles" opens the new screen
 - strings_en.xml / strings_ru.xml: new texts
 - prepare.py: one hook in MessageDrawable.draw()
 - build.yml: builds libsofntresvg.so (Rust, cargo-ndk; the step may fail, then the app builds without styles) and runs the new tests
Safe to run twice.
"""
import json, sys

TREE = "overlay/TMessagesProj/src/main/java/com/sofnt/messenger/menu/SofntMenuTree.java"
MENU = "overlay/TMessagesProj/src/main/java/com/sofnt/messenger/ui/SofntMenuActivity.java"
PREP = "sofnt/prepare.py"
WF = ".github/workflows/build.yml"


def rd(p):
    with open(p, encoding="utf-8") as f:
        return f.read()


def fail(msg):
    print("STOPPED, nothing was changed:", msg)
    sys.exit(1)


def once(text, path, old, new):
    if text.count(old) != 1:
        fail("%s: place not found exactly once: %r" % (path, old[:70]))
    return text.replace(old, new)


out = {}

s = rd(TREE)
if '"design_bubbles"' not in s:
    out[TREE] = once(s, TREE, 'sub("design.bubbles", null)', 'sub("design.bubbles", "design_bubbles")')

s = rd(MENU)
if "SofntBubblesActivity" not in s:
    out[MENU] = once(s, MENU, '        if ("design_reactive".equals(child.section)) {\n',
                     '        if ("design_bubbles".equals(child.section)) {\n            presentFragment(new SofntBubblesActivity());\n            return;\n        }\n'
                     '        if ("design_reactive".equals(child.section)) {\n')

TEXT = json.load(open("sofnt/fix31_strings.json", encoding="utf-8"))
for lang in ("en", "ru"):
    p = "sofnt/strings_%s.xml" % lang
    x = rd(p)
    if "SofntBubbleStyle" in x:
        continue
    if not x.endswith("\n"):
        x += "\n"
    for name, text in TEXT[lang].items():
        x += '    <string name="%s">%s</string>\n' % (name, text.replace("&", "&amp;").replace("<", "&lt;").replace("'", "\\'"))
    out[p] = x

HOOK = '''
# ---------------------------------------------------------------- message bubble styles (FR-22)
patch(J + "ui/ActionBar/MessageDrawable.java",
      "        Rect bounds = getBounds();\\n        if (!shouldRemoveMessageTail() && paintToUse == null && paint.getStyle() == Paint.Style.FILL",
      "        Rect bounds = getBounds();\\n"
      "        if (paintToUse == null && overrideRoundRadius == 0 && overrideRounding <= 0 && overrideColor == null\\n"
      "                && com.sofnt.messenger.bubbles.SofntBubbleStyles.draw(canvas, bounds, isOut, currentType == TYPE_TEXT || currentType == TYPE_PREVIEW,\\n"
      "                gradientShader != null ? currentColor : paint.getColor(), alpha * colorAlpha / 255)) {\\n            return;\\n        }\\n"
      "        if (!shouldRemoveMessageTail() && paintToUse == null && paint.getStyle() == Paint.Style.FILL",
      "M", skip_if="SofntBubbleStyles.draw(")
'''
s = rd(PREP)
if "SofntBubbleStyles.draw(" not in s:
    out[PREP] = once(s, PREP, '\nprint("prepare: done")', HOOK + '\nprint("prepare: done")')

STEPS = '''      # FR-22: resvg (Rust) draws the bubble styles. If this step fails, the app still builds: it just has no styles.
      - name: Rust toolchain (resvg for bubble styles)
        continue-on-error: true
        uses: dtolnay/rust-toolchain@stable
        with:
          targets: aarch64-linux-android

      - name: cargo-ndk
        continue-on-error: true
        uses: taiki-e/install-action@v2
        with:
          tool: cargo-ndk

      - name: build libsofntresvg.so
        continue-on-error: true
        run: |
          export ANDROID_NDK_HOME="$ANDROID_HOME/ndk/29.0.14206865"
          cd sofnt/resvg-jni
          cargo ndk -t arm64-v8a -o "$GITHUB_WORKSPACE/eg/TMessagesProj/jniLibs" build --release
          ls -la "$GITHUB_WORKSPACE/eg/TMessagesProj/jniLibs/arm64-v8a" || true

'''
s = rd(WF)
if "libsofntresvg" not in s:
    s = once(s, WF, "      - name: build\n        working-directory: eg\n", STEPS + "      - name: build\n        working-directory: eg\n")
    s = once(s, WF, '          JSON_JAVA="$RUNNER_TEMP/json-java" sh sofnt/tests/run_editor.sh\n',
             '          JSON_JAVA="$RUNNER_TEMP/json-java" sh sofnt/tests/run_editor.sh\n          sh sofnt/tests/run_bubbles.sh\n')
    out[WF] = s

for p, text in out.items():
    with open(p, "w", encoding="utf-8") as f:
        f.write(text)
print("edited:", *out.keys(), sep="\n  ")
