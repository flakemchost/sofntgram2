# FR-23: interface animations. exec'd by prepare.py (uses its read/write/patch helpers and J = path of org/telegram).
#  - the "typing" indicator of the chat header and of the lists becomes SofntTypingDrawable (it hands over to the stock dots when no animation is chosen)
#  - .ftheme / .fntanim / .sofntbackup files ask "Apply <name>?" when they are opened from a chat, a file manager or with "open with"

# ---------------------------------------------------------------- the typing indicator
patch(J + "ui/Components/ChatAvatarContainer.java",
      "            statusDrawables[0] = new TypingDotsDrawable(true);\n",
      "            statusDrawables[0] = new com.sofnt.messenger.anim.SofntTypingDrawable(true);\n",
      "M", skip_if="SofntTypingDrawable")
patch(J + "ui/ActionBar/Theme.java",
      "                chat_status_drawables[0] = new TypingDotsDrawable(true);\n",
      "                chat_status_drawables[0] = new com.sofnt.messenger.anim.SofntTypingDrawable(true);\n",
      "M", skip_if="SofntTypingDrawable")

# ---------------------------------------------------------------- opening our files
AU = J + "messenger/AndroidUtilities.java"
patch(AU,
      "    public static boolean openForView(File f, String fileName, String mimeType, final Activity activity, Theme.ResourcesProvider resourcesProvider, boolean restrict) {\n"
      "        if (f != null && f.exists()) {\n",
      "    public static boolean openForView(File f, String fileName, String mimeType, final Activity activity, Theme.ResourcesProvider resourcesProvider, boolean restrict) {\n"
      "        if (f != null && f.exists() && com.sofnt.messenger.ui.SofntFileOpen.offer(activity, f, fileName)) {\n"
      "            return true;\n"
      "        }\n"
      "        if (f != null && f.exists()) {\n",
      "M", skip_if="SofntFileOpen.offer(activity, f, fileName)")
patch(AU,
      "        File f = FileLoader.getInstance(UserConfig.selectedAccount).getPathToAttach(media, true);\n"
      "        if (f != null && f.exists()) {\n",
      "        File f = FileLoader.getInstance(UserConfig.selectedAccount).getPathToAttach(media, true);\n"
      "        if (f != null && f.exists() && com.sofnt.messenger.ui.SofntFileOpen.offer(activity, f, fileName)) {\n"
      "            return true;\n"
      "        }\n"
      "        if (f != null && f.exists()) {\n",
      "M", skip_if="getPathToAttach(media, true);\n        if (f != null && f.exists() && com.sofnt.messenger.ui.SofntFileOpen")

patch(J + "ui/LaunchActivity.java",
      "                    Uri data = intent.getData();\n\n"
      "                    final LinkManager linkManager = new LinkManager(this, intentAccount[0], progress, openedTelegram);\n",
      "                    Uri data = intent.getData();\n\n"
      "                    if (data != null && com.sofnt.messenger.ui.SofntFileOpen.offer(this, data)) {\n"
      "                        return true;\n"
      "                    }\n"
      "                    final LinkManager linkManager = new LinkManager(this, intentAccount[0], progress, openedTelegram);\n",
      "M", skip_if="SofntFileOpen.offer(this, data)")

# the system may offer SoFntGram for these files (a file manager, "open with"): the same filter that exteraGram uses for .plugin / .icons
MF = "TMessagesProj/src/main/AndroidManifest.xml"
mf = read(MF)
if ".fntanim" not in mf:
    anchor = '                <data android:pathPattern=".*\\\\.pill" />\n'
    if mf.count(anchor) != 1:
        sys.exit("prepare: manifest anchor for .pill not found exactly once")
    write(MF, mf.replace(anchor, anchor
          + '                <data android:pathPattern=".*\\\\.ftheme" />\n'
          + '                <data android:pathPattern=".*\\\\.fntanim" />\n'
          + '                <data android:pathPattern=".*\\\\.sofntbackup" />\n'))
