#!/usr/bin/env python3
"""
Run from the repo root after unzipping sofnt_fix34.zip:  python3 sofnt/fix34.py
FR-21 (own fonts: Design -> Fonts) and FR-24 (chat background parallax: Design -> Chat background parallax).
New files come in the zip (fonts/ and parallax/ code, two screens, sofnt/hooks_fonts_parallax.py, tests).
This script edits files that are yours, only at known places, and stops without writing anything if a place is not found:
 - SofntMenuTree.java: "Fonts" gets its screen, a new item "Chat background parallax" after "Wallpapers"
 - SofntMenuActivity.java: both items open their own screens
 - SofntSectionActivity.java: the section ids are known there (the menu test checks that; design_bubbles was missing too)
 - strings_en.xml / strings_ru.xml: new texts
 - prepare.py: one line that runs sofnt/hooks_fonts_parallax.py (the hooks into Telegram sources live there)
 - build.yml: runs the new test; MenuTest.java: 16 working screens instead of 13
Safe to run twice.
"""
import json, sys

TREE = "overlay/TMessagesProj/src/main/java/com/sofnt/messenger/menu/SofntMenuTree.java"
MENU = "overlay/TMessagesProj/src/main/java/com/sofnt/messenger/ui/SofntMenuActivity.java"
SECT = "overlay/TMessagesProj/src/main/java/com/sofnt/messenger/ui/SofntSectionActivity.java"
PREP = "sofnt/prepare.py"
WF = ".github/workflows/build.yml"
MT = "sofnt/tests/MenuTest.java"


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
if '"design_fonts"' not in s:
    s = once(s, TREE, 'sub("design.fonts", null)', 'sub("design.fonts", "design_fonts")')
if '"design_parallax"' not in s:
    s = once(s, TREE, '                sub("design.wallpapers", "design_wallpapers"),\n',
             '                sub("design.wallpapers", "design_wallpapers"),\n                sub("design.parallax", "design_parallax"),\n')
if s != rd(TREE):
    out[TREE] = s

s = rd(MENU)
if "SofntFontsActivity" not in s:
    s = once(s, MENU, '        if ("design_reactive".equals(child.section)) {\n',
             '        if ("design_fonts".equals(child.section)) {\n            presentFragment(new SofntFontsActivity());\n            return;\n        }\n'
             '        if ("design_parallax".equals(child.section)) {\n            presentFragment(new SofntParallaxActivity());\n            return;\n        }\n'
             '        if ("design_reactive".equals(child.section)) {\n')
    out[MENU] = s

s = rd(SECT)
if 'case "design_fonts":' not in s:
    # design_bubbles (FR-22) was missing here too: the menu test already failed on it before this fix
    add = ''.join('            case "%s":\n' % c for c in ("design_fonts", "design_parallax") + (() if 'case "design_bubbles":' in s else ("design_bubbles",)))
    out[SECT] = once(s, SECT, '            case "design_wallpapers":\n            case "design_reactive":\n',
                     '            case "design_wallpapers":\n' + add + '            case "design_reactive":\n')

TEXT = json.load(open("sofnt/fix34_strings.json", encoding="utf-8"))
for lang in ("en", "ru"):
    p = "sofnt/strings_%s.xml" % lang
    x = rd(p)
    if "SofntFontAllHeader" in x:
        continue
    if not x.endswith("\n"):
        x += "\n"
    for name, text in TEXT[lang].items():
        x += '    <string name="%s">%s</string>\n' % (name, text.replace("&", "&amp;").replace("<", "&lt;").replace("'", "\\'"))
    out[p] = x

s = rd(PREP)
if "hooks_fonts_parallax.py" not in s:
    LINE = '\n# ---------------------------------------------------------------- own fonts (FR-21) and chat background parallax (FR-24)\nexec(compile(read(os.path.join(here, "hooks_fonts_parallax.py")), "hooks_fonts_parallax.py", "exec"))\n'
    out[PREP] = once(s, PREP, '\nprint("prepare: done")', LINE + '\nprint("prepare: done")')

s = rd(WF)
if "run_fonts.sh" not in s:
    out[WF] = once(s, WF, "          sh sofnt/tests/run_bubbles.sh\n", "          sh sofnt/tests/run_bubbles.sh\n          sh sofnt/tests/run_fonts.sh\n")

s = rd(MT)
if "sections.size() == 16" not in s:
    s = once(s, MT, 'check(sections.size() == 13, "13 screens with working settings: " + sections.size());',
             'check(sections.size() == 16, "16 screens with working settings: " + sections.size());')
    out[MT] = s

for path, text in out.items():
    with open(path, "w", encoding="utf-8") as f:
        f.write(text)
    print("edited:", path)
print("done" if out else "already applied")
