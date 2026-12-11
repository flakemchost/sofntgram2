#!/usr/bin/env python3
"""
Run from the repo root after unzipping sofnt_fix32.zip:  python3 sofnt/fix32.py
Fix for FR-22: the chat list draws message backgrounds through MessageDrawable.drawCached(), which calls draw() with a
shared paint (paintToUse != null). The hook only ran when paintToUse == null, so only the newest message got the style.
Now the hook also runs for a normal filled paint. Stops without writing anything if the place is not found. Safe to run twice.
"""
import sys

PREP = "sofnt/prepare.py"
OLD = ('      "        if (paintToUse == null && overrideRoundRadius == 0 && overrideRounding <= 0 && overrideColor == null\\n"\n'
       '      "                && com.sofnt.messenger.bubbles.SofntBubbleStyles.draw(canvas, bounds, isOut, currentType == TYPE_TEXT || currentType == TYPE_PREVIEW,\\n"\n'
       '      "                gradientShader != null ? currentColor : paint.getColor(), alpha * colorAlpha / 255)) {\\n            return;\\n        }\\n"\n')
NEW = ('      "        if ((paintToUse == null || paintToUse.getStyle() == Paint.Style.FILL) && overrideRoundRadius == 0 && overrideRounding <= 0 && overrideColor == null\\n"\n'
       '      "                && com.sofnt.messenger.bubbles.SofntBubbleStyles.draw(canvas, bounds, isOut, currentType == TYPE_TEXT || currentType == TYPE_PREVIEW,\\n"\n'
       '      "                (gradientShader != null || (paintToUse != null && paintToUse.getShader() != null)) ? currentColor : (paintToUse != null ? paintToUse : paint).getColor(),\\n"\n'
       '      "                alpha * colorAlpha / 255)) {\\n            return;\\n        }\\n"\n')

s = open(PREP, encoding="utf-8").read()
if NEW in s:
    print("already applied")
    sys.exit(0)
if s.count(OLD) != 1:
    print("STOPPED, nothing was changed: the fix31 hook was not found in sofnt/prepare.py exactly once")
    sys.exit(1)
open(PREP, "w", encoding="utf-8").write(s.replace(OLD, NEW))
print("edited: sofnt/prepare.py")
