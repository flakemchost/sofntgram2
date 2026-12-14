# FR-21 (own fonts) and FR-24 (chat background parallax): hooks into the Telegram sources.
# This file is run by sofnt/prepare.py (exec), so patch() and J are the ones from there. Safe to run many times.

# ---- fonts: Telegram asks AndroidUtilities for every font; we answer first when the user picked one
AU = J + "messenger/AndroidUtilities.java"
patch(AU,
      "    public static Typeface bold() {\n",
      "    public static Typeface bold() {\n"
      "        Typeface sofntFont = com.sofnt.messenger.fonts.SofntFonts.slot(\"bold\");\n"
      "        if (sofntFont != null) {\n            return sofntFont;\n        }\n",
      "M", skip_if="SofntFonts.slot(\"bold\")")
patch(AU,
      "        return typefaceCache.computeIfAbsent(assetPath, path -> {\n            try {\n",
      "        return typefaceCache.computeIfAbsent(assetPath, path -> {\n"
      "            Typeface sofntFont = com.sofnt.messenger.fonts.SofntFonts.forAsset(path);\n"
      "            if (sofntFont != null) {\n                return sofntFont;\n            }\n"
      "            try {\n",
      "M", skip_if="SofntFonts.forAsset(path)")

# ---- fonts: message text, chat list text and code blocks use plain paints, not the asset fonts
TH = J + "ui/ActionBar/Theme.java"
patch(TH,
      "                chat_msgTextPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);\n",
      "                chat_msgTextPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);\n"
      "                com.sofnt.messenger.fonts.SofntFonts.applyBody(chat_msgTextPaint);\n",
      "M", skip_if="SofntFonts.applyBody(chat_msgTextPaint)")
patch(TH,
      "                dialogs_messagePaint[a] = new TextPaint(TextPaint.ANTI_ALIAS_FLAG);\n",
      "                dialogs_messagePaint[a] = new TextPaint(TextPaint.ANTI_ALIAS_FLAG);\n"
      "                com.sofnt.messenger.fonts.SofntFonts.applyBody(dialogs_messagePaint[a]);\n",
      "M", skip_if="SofntFonts.applyBody(dialogs_messagePaint[a])")
for _name in ("chat_msgTextCodePaint", "chat_msgTextCode2Paint", "chat_msgTextCode3Paint"):
    patch(TH,
          "%s.setTypeface(Typeface.MONOSPACE);" % _name,
          "%s.setTypeface(com.sofnt.messenger.fonts.SofntFonts.mono(Typeface.MONOSPACE));" % _name,
          "M")
patch(J + "ui/Components/ChatActivityEnterView.java",
      "messageEditText.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 18);\n",
      "messageEditText.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 18);\n"
      "        com.sofnt.messenger.fonts.SofntFonts.applyBody(messageEditText);\n",
      "M", skip_if="SofntFonts.applyBody(messageEditText)")

# ---- parallax: the background view draws shifted, ChatActivity reports the scrolling
SNF = J + "ui/Components/SizeNotifierFrameLayout.java"
patch(SNF,
      "    private int backgroundTranslationY;\n    private boolean paused = true;\n",
      "    private int backgroundTranslationY;\n"
      "    private final com.sofnt.messenger.parallax.SofntParallaxDriver sofntParallax = new com.sofnt.messenger.parallax.SofntParallaxDriver();\n"
      "    private boolean paused = true;\n",
      "M", skip_if="SofntParallaxDriver sofntParallax")
patch(SNF,
      "    protected void onBackgroundViewInvalidate() {\n\n    }\n",
      "    public void sofntParallaxScroll(int dy) {\n        sofntParallax.scroll(backgroundView, dy);\n    }\n\n"
      "    public void sofntParallaxRelease() {\n        sofntParallax.release(backgroundView);\n    }\n\n"
      "    protected void onBackgroundViewInvalidate() {\n\n    }\n",
      "M", skip_if="sofntParallaxScroll(int dy)")
patch(SNF,
      "            themeAnimationValue = Utilities.clamp(themeAnimationValue + AndroidUtilities.screenRefreshTime / 200, 1f, 0);\n"
      "            for (int a = 0; a < 2; a++) {\n",
      "            themeAnimationValue = Utilities.clamp(themeAnimationValue + AndroidUtilities.screenRefreshTime / 200, 1f, 0);\n"
      "            boolean sofntSaved = sofntParallax.begin(canvas, getMeasuredWidth(), getMeasuredHeight());\n"
      "            for (int a = 0; a < 2; a++) {\n",
      "M", skip_if="boolean sofntSaved")
patch(SNF,
      "            if (themeAnimationValue != 1f) {\n                backgroundView.invalidate();\n            }\n        }\n\n        @Override\n        public void invalidate() {\n",
      "            sofntParallax.end(canvas, sofntSaved);\n"
      "            if (themeAnimationValue != 1f) {\n                backgroundView.invalidate();\n            }\n        }\n\n        @Override\n        public void invalidate() {\n",
      "M", skip_if="sofntParallax.end(canvas, sofntSaved)")
CA = J + "ui/ChatActivity.java"
patch(CA,
      "                chatListView.invalidate();\n                if (contentView != null) {\n                    contentView.updateBlurContent();\n                }\n                if (chatListThanosEffect != null) {",
      "                chatListView.invalidate();\n                if (contentView != null) {\n                    contentView.updateBlurContent();\n                    contentView.sofntParallaxScroll(dy);\n                }\n                if (chatListThanosEffect != null) {",
      "M", skip_if="contentView.sofntParallaxScroll(dy)")
patch(CA,
      "                    scrollingFloatingTopic = false;\n                    scrollingChatListView = false;\n                    checkTextureViewPosition = false;\n",
      "                    scrollingFloatingTopic = false;\n                    scrollingChatListView = false;\n                    checkTextureViewPosition = false;\n"
      "                    if (contentView != null) {\n                        contentView.sofntParallaxRelease();\n                    }\n",
      "M", skip_if="contentView.sofntParallaxRelease()")
