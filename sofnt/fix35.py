#!/usr/bin/env python3
"""
Run from the repo root after unzipping sofnt_fix35.zip (it comes after fix34):  python3 sofnt/fix35.py
Step 1 of the 3D chat background: a GLB / OBJ model drawn behind the chat, the camera of the model is used (OBJ: chosen automatically),
the scroll of the chat turns the camera around the model.
New files come in the zip (scene3d/ code, the new SofntParallaxDriver and SofntParallaxActivity, hooks_scene3d.py, tests).
This script edits files that are yours, only at known places, and stops without writing anything if a place is not found:
 - SofntKeys.java: four new settings
 - strings_en.xml / strings_ru.xml: new texts
 - prepare.py: one line that runs sofnt/hooks_scene3d.py
 - build.yml: runs the new test
Safe to run twice.
"""
import json, sys

KEYS = "overlay/TMessagesProj/src/main/java/com/sofnt/messenger/SofntKeys.java"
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

s = rd(KEYS)
if "SCENE3D_ENABLED" not in s:
    out[KEYS] = once(s, KEYS, '    public static final String PARALLAX_STRENGTH = reg("parallax_strength", 50);\n',
                     '    public static final String PARALLAX_STRENGTH = reg("parallax_strength", 50);\n'
                     '    public static final String SCENE3D_ENABLED = reg("scene3d_enabled", false);        // FR-24: 3D chat background\n'
                     '    public static final String SCENE3D_MODEL = reg("scene3d_model", "");               // file name of the chosen model\n'
                     '    public static final String SCENE3D_CAM = reg("scene3d_cam", false);               // the model has its own camera\n'
                     '    public static final String SCENE3D_ANGLE = reg("scene3d_angle", 15);              // degrees the camera may turn\n')

TEXT = json.load(open("sofnt/fix35_strings.json", encoding="utf-8"))
for lang in ("en", "ru"):
    p = "sofnt/strings_%s.xml" % lang
    x = rd(p)
    if "SofntScene3dHeader" in x:
        continue
    if not x.endswith("\n"):
        x += "\n"
    for name, text in TEXT[lang].items():
        x += '    <string name="%s">%s</string>\n' % (name, text.replace("&", "&amp;").replace("<", "&lt;").replace("'", "\\'"))
    out[p] = x

s = rd(PREP)
if "hooks_scene3d.py" not in s:
    if "hooks_fonts_parallax.py" not in s:
        fail("run fix34.py first (sofnt/prepare.py does not run hooks_fonts_parallax.py yet)")
    LINE = 'exec(compile(read(os.path.join(here, "hooks_scene3d.py")), "hooks_scene3d.py", "exec"))\n'
    anchor = 'exec(compile(read(os.path.join(here, "hooks_fonts_parallax.py")), "hooks_fonts_parallax.py", "exec"))\n'
    out[PREP] = once(s, PREP, anchor, anchor + LINE)

s = rd(WF)
if "run_scene3d.sh" not in s:
    out[WF] = once(s, WF, '          JSON_JAVA="$RUNNER_TEMP/json-java" sh sofnt/tests/run_editor.sh\n',
                   '          JSON_JAVA="$RUNNER_TEMP/json-java" sh sofnt/tests/run_editor.sh\n'
                   '          JSON_JAVA="$RUNNER_TEMP/json-java" sh sofnt/tests/run_scene3d.sh\n')

for path, text in out.items():
    with open(path, "w", encoding="utf-8") as f:
        f.write(text)
    print("edited:", path)
print("done" if out else "already applied")
