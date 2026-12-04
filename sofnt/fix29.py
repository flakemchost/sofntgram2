#!/usr/bin/env python3
"""
Run from the repo root after unzipping sofnt_fix29.zip:  python3 sofnt/fix29.py
FR-20 (.ftheme). The new files come in the zip. This script edits four files that are yours, only at known places,
and stops without writing anything if a place is not found:
 - SofntMenuTree.java: "Design -> Themes" gets its screen (section design_themes)
 - SofntSectionActivity.java: rows of that screen
 - strings_en.xml / strings_ru.xml: new texts
Needs fix28 applied first. Safe to run twice.
"""
import os, re, sys

TREE = "overlay/TMessagesProj/src/main/java/com/sofnt/messenger/menu/SofntMenuTree.java"
SEC = "overlay/TMessagesProj/src/main/java/com/sofnt/messenger/ui/SofntSectionActivity.java"
WF = ".github/workflows/build.yml"


def rd(p):
    with open(p, encoding="utf-8") as f:
        return f.read()


def fail(msg):
    print("STOPPED, nothing was changed:", msg)
    sys.exit(1)


out = {}


def once(text, path, old, new):
    if text.count(old) != 1:
        fail("%s: place not found exactly once: %r" % (path, old[:70]))
    return text.replace(old, new)


# --- menu tree
s = rd(TREE)
if '"design_themes"' not in s:
    s = once(s, TREE, 'sub("design.themes", null)', 'sub("design.themes", "design_themes")')
    out[TREE] = s

# --- section screen
s = rd(SEC)
if "themeCreateRow" not in s:
    s = once(s, SEC, "    private int aboutHeaderRow;\n",
             "    private int themeCreateHeaderRow;\n    private int themeCreateRow;\n    private int themeCreateInfoRow;\n    private int themeFilesHeaderRow;\n"
             "    private int themeImportRow;\n    private int themeExportRow;\n    private int themeInfoRow;\n    private int aboutHeaderRow;\n")
    s = once(s, SEC, "        filterRow = filterInfoRow = -1;\n",
             "        filterRow = filterInfoRow = -1;\n"
             "        themeCreateHeaderRow = themeCreateRow = themeCreateInfoRow = themeFilesHeaderRow = themeImportRow = themeExportRow = themeInfoRow = -1;\n")
    s = once(s, SEC, '            case "design_filter":\n',
             '            case "design_themes":\n'
             "                themeCreateHeaderRow = rowCount++;\n                themeCreateRow = rowCount++;\n                themeCreateInfoRow = rowCount++;\n"
             "                themeFilesHeaderRow = rowCount++;\n                themeImportRow = rowCount++;\n                themeExportRow = rowCount++;\n                themeInfoRow = rowCount++;\n"
             "                break;\n"
             '            case "design_filter":\n')
    s = once(s, SEC, "            } else if (position == backupExportRow) {\n                startBackupExport();\n",
             "            } else if (position == themeCreateRow) {\n                SofntThemeUi.startCreate(this);\n"
             "            } else if (position == themeImportRow) {\n                SofntThemeUi.startImport(this);\n"
             "            } else if (position == themeExportRow) {\n                SofntThemeUi.startExport(this);\n"
             "            } else if (position == backupExportRow) {\n                startBackupExport();\n")
    s = once(s, SEC, "        if (requestCode == REQUEST_BACKUP_EXPORT) {\n            runBackupExport(data.getData());\n",
             "        if (SofntThemeUi.handles(requestCode)) {\n            SofntThemeUi.onResult(this, requestCode, data.getData());\n"
             "        } else if (requestCode == REQUEST_BACKUP_EXPORT) {\n            runBackupExport(data.getData());\n")
    s = once(s, SEC, "|| position == backupImportRow || position == filterRow;\n        }",
             "|| position == backupImportRow || position == filterRow || position == themeCreateRow || position == themeImportRow || position == themeExportRow;\n        }")
    s = once(s, SEC, "position == hideHeaderRow || position == autoHideHeaderRow || position == backupHeaderRow) {\n                return TYPE_HEADER;",
             "position == hideHeaderRow || position == autoHideHeaderRow || position == backupHeaderRow || position == themeCreateHeaderRow || position == themeFilesHeaderRow) {\n                return TYPE_HEADER;")
    s = once(s, SEC, "|| position == backupExportRow || position == backupImportRow) {\n                return TYPE_VALUE;",
             "|| position == backupExportRow || position == backupImportRow || position == themeCreateRow || position == themeImportRow || position == themeExportRow) {\n                return TYPE_VALUE;")
    s = once(s, SEC, "|| position == backupInfoRow || position == filterInfoRow) {\n                return TYPE_INFO;",
             "|| position == backupInfoRow || position == filterInfoRow || position == themeCreateInfoRow || position == themeInfoRow) {\n                return TYPE_INFO;")
    s = once(s, SEC, "                    cell.setText(position == profileHeaderRow\n                            ? LocaleController.getString(R.string.SofntSettingsProfile)\n",
             "                    cell.setText(position == profileHeaderRow\n                            ? LocaleController.getString(R.string.SofntSettingsProfile)\n"
             "                            : position == themeCreateHeaderRow\n                            ? LocaleController.getString(R.string.SofntThemeHeaderNew)\n"
             "                            : position == themeFilesHeaderRow\n                            ? LocaleController.getString(R.string.SofntThemeHeaderFiles)\n")
    s = once(s, SEC, "                    } else if (position == backupImportRow) {\n                        cell.setTextAndValue(LocaleController.getString(R.string.SofntBackupImport), \"\", false);\n",
             "                    } else if (position == backupImportRow) {\n                        cell.setTextAndValue(LocaleController.getString(R.string.SofntBackupImport), \"\", false);\n"
             "                    } else if (position == themeCreateRow) {\n                        cell.setTextAndValue(LocaleController.getString(R.string.SofntThemeCreate), LocaleController.getString(R.string.SofntThemeCreateValue), false);\n"
             "                    } else if (position == themeImportRow) {\n                        cell.setTextAndValue(LocaleController.getString(R.string.SofntThemeImport), LocaleController.getString(R.string.SofntThemeImportValue), false);\n"
             "                    } else if (position == themeExportRow) {\n                        cell.setTextAndValue(LocaleController.getString(R.string.SofntThemeExport), LocaleController.getString(R.string.SofntThemeExportValue), false);\n")
    s = once(s, SEC, "                    cell.setText(position == streamerInfoRow\n",
             "                    cell.setText(position == themeCreateInfoRow\n                            ? LocaleController.getString(R.string.SofntThemeCreateInfo)\n"
             "                            : position == themeInfoRow\n                            ? LocaleController.getString(R.string.SofntThemeFilesInfo)\n"
             "                            : position == streamerInfoRow\n")
    s = once(s, SEC, "import com.sofnt.messenger.profile.localdata.ProfileDataStore;\n", "import com.sofnt.messenger.profile.localdata.ProfileDataStore;\n")
    out[SEC] = s

# --- texts
TEXT = {
    "en": {
        "SofntThemeHeaderNew": "Make a theme",
        "SofntThemeCreate": "From one color",
        "SofntThemeCreateValue": "Pick a color, the rest is worked out",
        "SofntThemeCreateInfo": "Pick one accent color. SoFntGram works out the text, panels, dividers, bubbles and buttons from it and keeps everything readable. You see the result in a preview first and can go back at any time.",
        "SofntThemeHeaderFiles": "Theme files",
        "SofntThemeImport": "Open a theme file",
        "SofntThemeImportValue": ".ftheme or .attheme",
        "SofntThemeExport": "Save the current theme",
        "SofntThemeExportValue": "As .ftheme",
        "SofntThemeFilesInfo": "A .ftheme can hold several looks in one file (light, dark, AMOLED) and the rules for choosing between them. Ordinary Telegram .attheme files open here too. A theme contains only colors and pictures, never code, and cannot change the \\u201cChanged in SoFntGram\\u201d mark.",
        "SofntThemeModeTitle": "What kind of theme?",
        "SofntThemeModeAll": "All three: light, dark and AMOLED",
        "SofntThemeModeLight": "Light",
        "SofntThemeModeDark": "Dark",
        "SofntThemeModeAmoled": "AMOLED",
        "SofntThemeColorTitle": "Accent color",
        "SofntThemeCreateButton": "Preview",
        "SofntThemeDefaultName": "My theme",
        "SofntThemeVariantTitle": "%s: which look?",
        "SofntThemeVariantNow": "%s (fits right now)",
        "SofntThemeExportNeedCustom": "The built-in themes have no file. Choose a theme from a file first, or make one here.",
        "SofntThemeSaved": "Theme saved",
        "SofntThemeSaveFailed": "Could not save the theme",
        "SofntThemeErrNotTheme": "This is not a theme file",
        "SofntThemeErrTooNew": "This theme was made in a newer version of SoFntGram",
        "SofntThemeErrTooBig": "The theme file is too large",
        "SofntThemeErrEmpty": "The theme has no colors",
        "SofntThemeErrBroken": "The theme file is damaged",
        "SofntThemeErrFailed": "Could not read the theme file",
    },
    "ru": {
        "SofntThemeHeaderNew": "Создать тему",
        "SofntThemeCreate": "Из одного цвета",
        "SofntThemeCreateValue": "Выбери цвет, остальное подберётся",
        "SofntThemeCreateInfo": "Выбери один акцентный цвет. SoFntGram сам подберёт цвета текста, панелей, разделителей, сообщений и кнопок так, чтобы всё читалось. Результат сначала показывается в предпросмотре, из него можно выйти в любой момент.",
        "SofntThemeHeaderFiles": "Файлы тем",
        "SofntThemeImport": "Открыть файл темы",
        "SofntThemeImportValue": ".ftheme или .attheme",
        "SofntThemeExport": "Сохранить текущую тему",
        "SofntThemeExportValue": "В формате .ftheme",
        "SofntThemeFilesInfo": "В одном .ftheme может быть несколько вариантов оформления (светлый, тёмный, AMOLED) и правила выбора между ними. Обычные темы Telegram (.attheme) тоже открываются здесь. Тема содержит только цвета и картинки, никогда код, и не может изменить плашку «Изменено в SoFntGram».",
        "SofntThemeModeTitle": "Какая тема?",
        "SofntThemeModeAll": "Все три: светлая, тёмная и AMOLED",
        "SofntThemeModeLight": "Светлая",
        "SofntThemeModeDark": "Тёмная",
        "SofntThemeModeAmoled": "AMOLED",
        "SofntThemeColorTitle": "Акцентный цвет",
        "SofntThemeCreateButton": "Посмотреть",
        "SofntThemeDefaultName": "Моя тема",
        "SofntThemeVariantTitle": "%s: какой вариант?",
        "SofntThemeVariantNow": "%s (подходит сейчас)",
        "SofntThemeExportNeedCustom": "У встроенных тем нет файла. Сначала выбери тему из файла или создай свою здесь.",
        "SofntThemeSaved": "Тема сохранена",
        "SofntThemeSaveFailed": "Не удалось сохранить тему",
        "SofntThemeErrNotTheme": "Это не файл темы",
        "SofntThemeErrTooNew": "Тема создана в более новой версии SoFntGram",
        "SofntThemeErrTooBig": "Файл темы слишком большой",
        "SofntThemeErrEmpty": "В теме нет цветов",
        "SofntThemeErrBroken": "Файл темы повреждён",
        "SofntThemeErrFailed": "Не удалось прочитать файл темы",
    },
}
for lang, items in TEXT.items():
    p = "sofnt/strings_%s.xml" % lang
    x = rd(p)
    add = ""
    for name, text in items.items():
        if 'name="%s"' % name in x:
            continue
        add += '    <string name="%s">%s</string>\n' % (name, text.replace("\\u201c", "“").replace("\\u201d", "”").replace("'", "\\'"))
    if add:
        # these files are snippets without a root tag (prepare.py puts them into the official strings.xml): append at the end
        out[p] = x + ("" if x.endswith("\n") else "\n") + add

# --- CI: run the theme tests next to the gift tests
w = rd(WF)
if "run_theme.sh" not in w:
    old = '          JSON_JAVA="$RUNNER_TEMP/json-java" sh sofnt/tests/run_gifts.sh\n'
    w = once(w, WF, old, old + '          JSON_JAVA="$RUNNER_TEMP/json-java" sh sofnt/tests/run_theme.sh\n')
    out[WF] = w

for p, text in out.items():
    with open(p, "w", encoding="utf-8") as f:
        f.write(text)
print("edited:", *out.keys(), sep="\n  ") if out else print("nothing to do (already applied)")
