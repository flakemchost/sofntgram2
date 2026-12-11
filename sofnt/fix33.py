#!/usr/bin/env python3
"""
Run from the repo root after unzipping sofnt_fix33.zip:  python3 sofnt/fix33.py
FR-22 fixes (replaces the hook of fix31/fix32 in sofnt/prepare.py; safe if fix32 was not applied; safe to run twice):
 - messages inside a group use Telegram's TYPE_MEDIA drawable (no tail) and were skipped: now they get the style without a tail
 - the hook no longer runs while Telegram renders its own nine-patch background cache (that would put a styled bubble into the cache)
"""
import re, sys

PREP = "sofnt/prepare.py"
MARK = "# ---------------------------------------------------------------- message bubble styles (FR-22)\n"
BLOCK = MARK + '''patch(J + "ui/ActionBar/MessageDrawable.java",
      "        Rect bounds = getBounds();\\n        if (!shouldRemoveMessageTail() && paintToUse == null && paint.getStyle() == Paint.Style.FILL",
      "        Rect bounds = getBounds();\\n"
      "        if ((paintToUse == null || paintToUse.getStyle() == Paint.Style.FILL) && !renderingBackgroundCache\\n"
      "                && overrideRoundRadius == 0 && overrideRounding <= 0 && overrideColor == null\\n"
      "                && com.sofnt.messenger.bubbles.SofntBubbleStyles.draw(canvas, bounds, isOut,\\n"
      "                currentType == TYPE_TEXT || currentType == TYPE_MEDIA || currentType == TYPE_PREVIEW,\\n"
      "                currentType == TYPE_MEDIA || shouldRemoveMessageTail(),\\n"
      "                (gradientShader != null || (paintToUse != null && paintToUse.getShader() != null)) ? currentColor : (paintToUse != null ? paintToUse : paint).getColor(),\\n"
      "                alpha * colorAlpha / 255)) {\\n            return;\\n        }\\n"
      "        if (!shouldRemoveMessageTail() && paintToUse == null && paint.getStyle() == Paint.Style.FILL",
      "M", skip_if="SofntBubbleStyles.draw(")
'''

s = open(PREP, encoding="utf-8").read()
if BLOCK in s:
    print("already applied")
    sys.exit(0)
m = re.search(re.escape(MARK) + r'patch\(J \+ "ui/ActionBar/MessageDrawable\.java",.*?skip_if="SofntBubbleStyles\.draw\("\)\n', s, re.S)
if not m or s.count(MARK) != 1:
    print("STOPPED, nothing was changed: the bubble hook of fix31 was not found in sofnt/prepare.py")
    sys.exit(1)
open(PREP, "w", encoding="utf-8").write(s[:m.start()] + BLOCK + s[m.end():])
print("edited: sofnt/prepare.py")
