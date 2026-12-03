#!/usr/bin/env python3
"""
Run from the repo root after unzipping sofnt_fix28.zip:  python3 sofnt/fix28.py
Edits two files that are yours, only at known places, and stops without writing anything if a place is not found:
 - SofntGiftsActivity.java: adds the "Количество подарков" row to the gifts screen (the whole gift settings are on one screen)
 - strings_en.xml / strings_ru.xml: new texts of the black and white setting (it is about the settings icons)
Safe to run twice.
"""
import os, re, sys

J = "overlay/TMessagesProj/src/main/java/com/sofnt/messenger/ui/SofntGiftsActivity.java"

def rd(p):
    with open(p, encoding="utf-8") as f:
        return f.read()

def fail(msg):
    print("STOPPED, nothing was changed:", msg)
    sys.exit(1)

out = {}

s = rd(J)
if "ACTION_COUNT" not in s:
    def sub(old, new):
        global s
        if s.count(old) != 1:
            fail("%s: place not found exactly once: %r" % (J, old[:60]))
        s = s.replace(old, new)
    sub("    private static final int ACTION_SUPPORTER = 7;\n", "    private static final int ACTION_SUPPORTER = 7;\n    private static final int ACTION_COUNT = 8;\n")
    sub("                built.add(new Item(TYPE_INFO, str(R.string.SofntGiftsHubInfo), null, null));",
        "                Integer shownCount = com.sofnt.messenger.profile.localdata.ProfileDataStore.getOwn(own).giftsCount;\n"
        "                built.add(new Item(TYPE_ROW, str(R.string.SofntEditGifts), shownCount == null ? str(R.string.SofntPhoneAsTelegram) : String.valueOf(shownCount), ACTION_COUNT));\n"
        "                built.add(new Item(TYPE_INFO, str(R.string.SofntGiftsHubInfo), null, null));")
    sub("                case ACTION_SUPPORTER:\n", "                case ACTION_COUNT:\n                    SofntEditors.editGifts(this);\n                    break;\n                case ACTION_SUPPORTER:\n")
    out[J] = s

TEXT = {
    "en": {"SofntFilterBw": "Black and white icons",
           "SofntFilterBwInfo": "Turns the icons in the SoFntGram settings black and white. The gray is tuned separately for the dark and the light theme, so the icons do not get lost on the background. The rest of the app does not change.",
           "sofnt_menu_design_colorfilter_desc": "Black and white settings icons"},
    "ru": {"SofntFilterBw": "Чёрно-белые иконки",
           "SofntFilterBwInfo": "Делает иконки в настройках SoFntGram чёрно-белыми. Серый настраивается отдельно для тёмной и светлой темы, чтобы иконки не терялись на фоне. Остальной интерфейс не меняется.",
           "sofnt_menu_design_colorfilter_desc": "Чёрно-белые иконки настроек"},
}
for lang, items in TEXT.items():
    p = "sofnt/strings_%s.xml" % lang
    x = rd(p)
    for name, text in items.items():
        pat = re.compile(r'(<string name="%s">)(.*?)(</string>)' % re.escape(name))
        if len(pat.findall(x)) != 1:
            fail("%s: string %s not found exactly once" % (p, name))
        x = pat.sub(lambda m: m.group(1) + text + m.group(3), x)
    out[p] = x

for p, text in out.items():
    with open(p, "w", encoding="utf-8") as f:
        f.write(text)
print("edited:", *out.keys(), sep="\n  ")
