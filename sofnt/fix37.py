#!/usr/bin/env python3
"""
Run from the repo root after unzipping sofnt_fix37.zip (it comes after fix36):  python3 sofnt/fix37.py
Scene editor: zoom (pinch with two fingers, buttons Nearer / Farther) and the scroll mode "moves the camera" instead of turning it.
Only texts are added here (and the hint of the editor is made longer); the code comes in the zip. Safe to run twice.
"""
import json, re, sys


def rd(p):
    with open(p, encoding="utf-8") as f:
        return f.read()


TEXT = json.load(open("sofnt/fix37_strings.json", encoding="utf-8"))
HINT = {"en": "One finger on the picked picture moves it along the ray from the camera (depth). One finger elsewhere turns the camera. Two fingers move the camera; spread or pinch them to come nearer or go farther. Tap a picture to pick it.",
        "ru": "Один палец по выбранной картинке двигает её вдоль луча от камеры (глубина). Один палец по пустому месту вращает камеру. Два пальца двигают камеру; разведите или сведите их, чтобы приблизиться или отдалиться. Тап по картинке выбирает её."}
changed = 0
for lang in ("en", "ru"):
    p = "sofnt/strings_%s.xml" % lang
    x = rd(p)
    if "SofntSceneScrollMove" in x:
        continue
    if "SofntSceneHint" not in x:
        print("STOPPED: run fix36.py first")
        sys.exit(1)
    x = re.sub(r'(<string name="SofntSceneHint">).*?(</string>)', lambda m: m.group(1) + HINT[lang] + m.group(2), x, count=1, flags=re.S)
    if not x.endswith("\n"):
        x += "\n"
    for name, text in TEXT[lang].items():
        x += '    <string name="%s">%s</string>\n' % (name, text.replace("&", "&amp;").replace("<", "&lt;").replace("'", "\\'"))
    with open(p, "w", encoding="utf-8") as f:
        f.write(x)
    print("edited:", p)
    changed += 1
print("done" if changed else "already applied")
