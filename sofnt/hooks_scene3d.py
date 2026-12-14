# 3D chat background: the chat background view draws the 3D picture instead of the wallpaper when it is ready.
# Run by sofnt/prepare.py right after hooks_fonts_parallax.py (needs its patches), so patch() and J are the ones from there.
SNF = J + "ui/Components/SizeNotifierFrameLayout.java"
patch(SNF,
      "    private final com.sofnt.messenger.parallax.SofntParallaxDriver sofntParallax = new com.sofnt.messenger.parallax.SofntParallaxDriver();\n",
      "    private final com.sofnt.messenger.parallax.SofntParallaxDriver sofntParallax = new com.sofnt.messenger.parallax.SofntParallaxDriver();\n"
      "    private final boolean sofntChat = getClass().getSimpleName().startsWith(\"ChatActivityFragmentView\");\n",
      "M", skip_if="boolean sofntChat")
patch(SNF,
      "            boolean sofntSaved = sofntParallax.begin(canvas, getMeasuredWidth(), getMeasuredHeight());\n"
      "            for (int a = 0; a < 2; a++) {\n",
      "            boolean sofntSaved = sofntParallax.begin(canvas, getMeasuredWidth(), getMeasuredHeight());\n"
      "            boolean sofnt3d = sofntChat && com.sofnt.messenger.scene3d.Sofnt3dBackground.draw(this, canvas);\n"
      "            for (int a = 0; a < (sofnt3d ? 0 : 2); a++) {\n",
      "M", skip_if="boolean sofnt3d")
