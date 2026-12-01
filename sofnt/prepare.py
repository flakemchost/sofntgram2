#!/usr/bin/env python3
"""
SoFntGram: turns an official Telegram-Android tree into the SoFntGram build base.
Safe to run many times (every step checks whether it is already done).
Run it from the root of the official tree: python3 ../sofnt/prepare.py

Secrets are taken from the environment: SOFNT_APP_ID, SOFNT_APP_HASH (api_id / api_hash from my.telegram.org).
"""
import json, os, re, shutil, sys

PACKAGE = "com.sofnt.messenger"
APP_NAME = "SoFntGram"
KEY_ALIAS = "sofnt"

def read(p):
    return open(p, encoding="utf-8").read()

def write(p, s):
    open(p, "w", encoding="utf-8").write(s)

def sub_once(path, pattern, repl, flags=0, required=True):
    s = read(path)
    new, n = re.subn(pattern, repl, s, count=1, flags=flags)
    if n == 0 and required and repl not in s:
        sys.exit("prepare: pattern not found in %s: %s" % (path, pattern[:60]))
    if n:
        write(path, new)


# 0. our strings must live inside the official strings.xml files: the build collects translations only from there
#    (a separate file would give "LOC_ERR:null" at run time)
here = os.path.dirname(os.path.abspath(__file__))
for folder in ("values", "values-ru"):
    stale = "TMessagesProj/src/main/res/%s/sofnt.xml" % folder
    if os.path.exists(stale):
        os.remove(stale)
for folder, snippet in (("values", "strings_en.xml"), ("values-ru", "strings_ru.xml")):
    target = "TMessagesProj/src/main/res/%s/strings.xml" % folder
    text = read(target)
    if 'name="SofntSettings"' not in text:
        add = read(os.path.join(here, snippet))
        i = text.rindex("</resources>")
        write(target, text[:i] + "    <!-- SoFntGram -->\n" + add + text[i:])

# 1. application id and signing key (our own key replaces Telegram's public test key)
sub_once("gradle.properties", r"^APP_PACKAGE=.*$", "APP_PACKAGE=" + PACKAGE, re.M)
ks_file, ks_pass = os.environ.get("SOFNT_KEYSTORE_FILE"), os.environ.get("SOFNT_KEYSTORE_PASSWORD")
if ks_file and ks_pass and os.path.exists(ks_file):
    shutil.copyfile(ks_file, "TMessagesProj/config/release.keystore")
    sub_once("gradle.properties", r"^RELEASE_KEY_ALIAS=.*$", "RELEASE_KEY_ALIAS=" + KEY_ALIAS, re.M)
    sub_once("gradle.properties", r"^RELEASE_KEY_PASSWORD=.*$", "RELEASE_KEY_PASSWORD=" + ks_pass, re.M)
    sub_once("gradle.properties", r"^RELEASE_STORE_PASSWORD=.*$", "RELEASE_STORE_PASSWORD=" + ks_pass, re.M)
else:
    print("prepare: no SOFNT_KEYSTORE_FILE / SOFNT_KEYSTORE_PASSWORD, the APK will be signed with Telegram's public test key")

# 2. api_id / api_hash of our own app
build_vars = "TMessagesProj/src/main/java/org/telegram/messenger/BuildVars.java"
app_id, app_hash = os.environ.get("SOFNT_APP_ID"), os.environ.get("SOFNT_APP_HASH")
if app_id and app_hash:
    sub_once(build_vars, r"public static int APP_ID = \d+;", "public static int APP_ID = %d;" % int(app_id))
    sub_once(build_vars, r'public static String APP_HASH = "[0-9a-fA-F]*";', 'public static String APP_HASH = "%s";' % app_hash.strip().strip('"'))
else:
    print("prepare: SOFNT_APP_ID / SOFNT_APP_HASH not set, Telegram's test keys stay (fine for a quick look, not for real use)")

# 3. application name
strings = "TMessagesProj/src/main/res/values/strings.xml"
sub_once(strings, r'(<string name="AppName">)[^<]*(</string>)', r"\g<1>" + APP_NAME + r"\g<2>")
sub_once(strings, r'(<string name="AppNameBeta">)[^<]*(</string>)', r"\g<1>" + APP_NAME + r"\g<2>")

# 4. Firebase config: the plugin wants a client entry for every application id we build
gs = "TMessagesProj_App/google-services.json"
data = json.load(open(gs, encoding="utf-8"))
have = {c["client_info"]["android_client_info"]["package_name"] for c in data["client"]}
template = next(c for c in data["client"] if c["client_info"]["android_client_info"]["package_name"] == "org.telegram.messenger.beta")
for suffix in ("", ".beta", ".web"):
    name = PACKAGE + suffix
    if name not in have:
        c = json.loads(json.dumps(template))
        c["client_info"]["android_client_info"]["package_name"] = name
        data["client"].append(c)
json.dump(data, open(gs, "w", encoding="utf-8"), indent=2)

# 5. build only the architecture of a modern phone (4x faster); remove this step to build for all
app_gradle = "TMessagesProj_App/build.gradle"
s = read(app_gradle)
s2 = re.sub(r'(\n        afat \{\n            ndk \{\n                abiFilters )"[^\n]*"', r'\1"arm64-v8a"', s, count=1)
if s2 != s:
    write(app_gradle, s2)

# 6. keep the stack trace of a Java crash in Downloads (see SofntCrashLog)
app_loader = "TMessagesProj/src/main/java/org/telegram/messenger/ApplicationLoader.java"
if "SofntCrashLog" not in read(app_loader):
    sub_once(app_loader, r"(protected void attachBaseContext\(Context base\) \{\n        super\.attachBaseContext\(base\);\n)",
             r"\1        com.sofnt.messenger.SofntCrashLog.install(this);\n")


# 7. fork settings: no Google Play billing, no passkeys (they only work for official application ids)
sub_once(build_vars, r"IS_BILLING_UNAVAILABLE = false;", "IS_BILLING_UNAVAILABLE = true;")
sub_once(build_vars, r"SUPPORTS_PASSKEYS = true;", "SUPPORTS_PASSKEYS = false;")


# 8. SoFntGram code hooks in the official sources (every patch is checked and skipped when already applied)
def patch(path, old, new, marker, count=1, skip_if=None):
    s = read(path)
    if new in s or (skip_if and skip_if in s):
        return  # already applied
    if s.count(old) != count:
        sys.exit("prepare: expected %d x in %s, found %d: %s" % (count, path, s.count(old), old[:70].replace("\n", "\\n")))
    write(path, s.replace(old, new))

J = "TMessagesProj/src/main/java/org/telegram/"

patch(J + "messenger/NotificationCenter.java",
      "    public static final int communitySwitchedCollapsed = totalEvents++;\n",
      "    public static final int communitySwitchedCollapsed = totalEvents++;\n"
      "    // SoFntGram: config value changed (arg: String key), profile data changed (args: Long userId, Boolean own)\n"
      "    public static final int sofntConfigChanged = totalEvents++;\n"
      "    public static final int sofntProfileDataChanged = totalEvents++;\n",
      "sofntConfigChanged")

PA = J + "ui/ProfileActivity.java"
M = "sofntRow"
patch(PA, "import org.telegram.ui.ActionBar.ActionBar;\n",
      "import org.telegram.ui.ActionBar.ActionBar;\n"
      "import com.sofnt.messenger.SofntConfig;\nimport com.sofnt.messenger.profile.DisplayResolver;\nimport com.sofnt.messenger.profile.StreamerMask;\n"
      "import com.sofnt.messenger.profile.SofntUsername;\nimport com.sofnt.messenger.ui.SofntEditors;\nimport com.sofnt.messenger.ui.SofntSettingsActivity;\nimport com.sofnt.messenger.ui.SofntValueSheet;\n", M)
patch(PA, "    private int chatRow;\n", "    private int chatRow;\n    private int sofntRow;\n", M)
patch(PA, "        chatRow = -1;\n", "        chatRow = -1;\n        sofntRow = -1;\n", M)
patch(PA, "                settingsSectionRow2 = rowCount++;\n                chatRow = rowCount++;\n",
      "                settingsSectionRow2 = rowCount++;\n                sofntRow = rowCount++;\n                chatRow = rowCount++;\n", M)
patch(PA, "            } else if (position == chatRow) {\n                presentFragment(new ThemeActivity(ThemeActivity.THEME_TYPE_BASIC));\n",
      "            } else if (position == sofntRow) {\n                presentFragment(new SofntSettingsActivity());\n"
      "            } else if (position == chatRow) {\n                presentFragment(new ThemeActivity(ThemeActivity.THEME_TYPE_BASIC));\n", M)
patch(PA, "                    } else if (position == chatRow) {\n                        textCell.setTextAndIcon(LocaleController.getString(R.string.ChatSettings), R.drawable.msg2_discussion, true);\n",
      "                    } else if (position == sofntRow) {\n                        textCell.setTextAndIcon(LocaleController.getString(R.string.SofntSettings), R.drawable.sofnt_settings_letters, true);\n"
      "                    } else if (position == chatRow) {\n                        textCell.setTextAndIcon(LocaleController.getString(R.string.ChatSettings), R.drawable.msg2_discussion, true);\n", M)
patch(PA, "position == versionRow || position == dataRow || position == chatRow ||", "position == versionRow || position == dataRow || position == chatRow || position == sofntRow ||", M)
patch(PA, "position == languageRow || position == dataRow || position == chatRow ||", "position == languageRow || position == dataRow || position == chatRow || position == sofntRow ||", M)
patch(PA, "            put(++pointer, chatRow, sparseIntArray);\n", "            put(++pointer, sofntRow, sparseIntArray);\n            put(++pointer, chatRow, sparseIntArray);\n", M)

# redraw at once when SoFntGram values change
patch(PA, "        getNotificationCenter().addWeakObserver(this, NotificationCenter.updateInterfaces);\n",
      "        getNotificationCenter().addWeakObserver(this, NotificationCenter.updateInterfaces);\n"
      "        NotificationCenter.getGlobalInstance().addObserver(this, NotificationCenter.sofntProfileDataChanged);\n"
      "        NotificationCenter.getGlobalInstance().addObserver(this, NotificationCenter.sofntConfigChanged);\n", M)
patch(PA, "        getNotificationCenter().removeObserver(this, NotificationCenter.updateInterfaces);\n",
      "        getNotificationCenter().removeObserver(this, NotificationCenter.updateInterfaces);\n"
      "        NotificationCenter.getGlobalInstance().removeObserver(this, NotificationCenter.sofntProfileDataChanged);\n"
      "        NotificationCenter.getGlobalInstance().removeObserver(this, NotificationCenter.sofntConfigChanged);\n", M)
patch(PA, "        if (id == NotificationCenter.uploadStoryEnd || id == NotificationCenter.chatWasBoostedByUser) {\n            checkCanSendStoryForPosting();\n",
      "        if (id == NotificationCenter.sofntProfileDataChanged || id == NotificationCenter.sofntConfigChanged) {\n            sofntRefresh();\n"
      "        } else if (id == NotificationCenter.uploadStoryEnd || id == NotificationCenter.chatWasBoostedByUser) {\n            checkCanSendStoryForPosting();\n", M)

# the phone row: a number changed in SoFntGram, streamer mode
patch(PA, "boolean hasPhone = user != null && (!TextUtils.isEmpty(user.phone) || !TextUtils.isEmpty(vcardPhone));",
      "boolean hasPhone = user != null && (!TextUtils.isEmpty(user.phone) || !TextUtils.isEmpty(vcardPhone) || DisplayResolver.hasChangedPhone(user.id, user.id == UserConfig.getInstance(currentAccount).getClientUserId()));", M)
patch(PA, "                        String phoneNumber;\n                        if (user != null && !TextUtils.isEmpty(vcardPhone)) {",
      "                        String phoneNumber;\n                        DisplayResolver.Value shownPhone = null;\n                        if (user != null && !TextUtils.isEmpty(vcardPhone)) {", M)
patch(PA, "                        } else if (user != null && !TextUtils.isEmpty(user.phone)) {\n                            text = PhoneFormat.getInstance().format(\"+\" + user.phone);\n                            phoneNumber = user.phone;\n",
      "                        } else if (user != null && !(shownPhone = DisplayResolver.phone(user.id, user.id == UserConfig.getInstance(currentAccount).getClientUserId(), user.phone)).isHidden() && !TextUtils.isEmpty(shownPhone.text)) {\n                            text = PhoneFormat.getInstance().format(\"+\" + shownPhone.text);\n                            phoneNumber = shownPhone.text;\n", M)
patch(PA, "                        if (user != null && user.phone != null && user.phone.length() != 0) {\n                            value = PhoneFormat.getInstance().format(\"+\" + user.phone);\n                        } else {\n                            value = LocaleController.getString(R.string.NumberUnknown);\n                        }\n",
      "                        DisplayResolver.Value shownNumber = user == null ? null : DisplayResolver.phone(user.id, true, user.phone);\n"
      "                        if (SofntConfig.isStreamerMode()) {\n                            value = StreamerMask.MASK;\n"
      "                        } else if (shownNumber != null && !TextUtils.isEmpty(shownNumber.text)) {\n                            value = PhoneFormat.getInstance().format(\"+\" + shownNumber.text);\n"
      "                        } else {\n                            value = LocaleController.getString(R.string.NumberUnknown);\n                        }\n", M)

# tap on a changed value opens the SoFntGram sheet; holding the own number or username offers to change it
patch(PA, "            } else {\n                processOnClickOrPress(position, view, x, y);\n            }\n        });\n\n        listView.setOnItemLongClickListener(",
      "            } else if (sofntOnTap(position)) {\n                // handled by SoFntGram: the value was changed in SoFntGram\n"
      "            } else {\n                processOnClickOrPress(position, view, x, y);\n            }\n        });\n\n        listView.setOnItemLongClickListener(", M)
patch(PA, "            } else if (position == numberRow) {\n                presentFragment(new ActionIntroActivity(ActionIntroActivity.ACTION_TYPE_CHANGE_PHONE_NUMBER));\n",
      "            } else if (position == numberRow) {\n                if (!sofntOnTap(position)) {\n                    presentFragment(new ActionIntroActivity(ActionIntroActivity.ACTION_TYPE_CHANGE_PHONE_NUMBER));\n                }\n", M)
patch(PA, "        } else if (position == usernameRow) {\n            itemOptions.add(R.drawable.msg_edit, getString(R.string.ProfileUsernameEdit), () -> {\n                presentFragment(new ChangeUsernameActivity());\n            });\n",
      "        } else if (position == usernameRow) {\n            itemOptions.add(R.drawable.msg_edit, getString(R.string.ProfileUsernameEdit), () -> {\n                presentFragment(new ChangeUsernameActivity());\n            });\n"
      "            itemOptions.add(R.drawable.msg_edit, getString(R.string.SofntEditUsernamesAsk), () -> SofntEditors.editUsernames(this));\n", M)
patch(PA, "        } else if (position == phoneRow) {\n            itemOptions.add(R.drawable.menu_storage_path, getString(R.string.ProfilePhoneEdit), () -> {\n                presentFragment(new ActionIntroActivity(ActionIntroActivity.ACTION_TYPE_CHANGE_PHONE_NUMBER));\n            });\n",
      "        } else if (position == phoneRow) {\n            itemOptions.add(R.drawable.menu_storage_path, getString(R.string.ProfilePhoneEdit), () -> {\n                presentFragment(new ActionIntroActivity(ActionIntroActivity.ACTION_TYPE_CHANGE_PHONE_NUMBER));\n            });\n"
      "            itemOptions.add(R.drawable.msg_edit, getString(R.string.SofntEditPhoneAsk), () -> SofntEditors.editPhone(this));\n", M)
patch(PA, "            o.setLongPressSelectionEnabled(false);\n            if (position == phoneRow) {\n                if (userInfo != null && userInfo.phone_calls_available) {",
      "            o.setLongPressSelectionEnabled(false);\n            if (user.id == getUserConfig().getClientUserId()) {\n                o.add(R.drawable.msg_edit, getString(R.string.SofntEditPhoneAsk), () -> SofntEditors.editPhone(this));\n            }\n"
      "            if (position == phoneRow) {\n                if (userInfo != null && userInfo.phone_calls_available) {", M)
patch(PA, "            if (user == null || user.phone == null || user.phone.length() == 0 || getParentActivity() == null) {\n                return false;\n            }\n\n            if (position == phoneRow && user.phone.startsWith(\"888\")) {",
      "            if (user == null || user.phone == null || user.phone.length() == 0 || getParentActivity() == null || SofntConfig.isStreamerMode()) {\n                return false;\n            }\n\n            if (position == phoneRow && user.phone.startsWith(\"888\")) {", M)
patch(PA, "Uri.parse(\"tel:+\" + user.phone)", "Uri.parse(\"tel:+\" + sofntShownPhone(user))", M, count=1)
patch(PA, "android.content.ClipData.newPlainText(\"label\", \"+\" + user.phone)", "android.content.ClipData.newPlainText(\"label\", \"+\" + sofntShownPhone(user))", M)
patch(PA, "            textToCopy = user.phone;\n", "            textToCopy = sofntShownPhone(user);\n", M)

# additional usernames that exist only in SoFntGram
patch(PA, "                            usernames = user == null ? new ArrayList<>() : new ArrayList<>(user.usernames);\n",
      "                            usernames = user == null ? new ArrayList<>() : new ArrayList<>(user.usernames);\n"
      "                            if (user != null) {\n                                usernames = DisplayResolver.withFakeUsernames(user.id, user.id == getUserConfig().getClientUserId(), usernames);\n                            }\n", M)
patch(PA, "        public ClickableSpan makeUsernameLinkSpan(TLRPC.TL_username usernameObj) {\n            ClickableSpan span = usernameSpans.get(usernameObj);\n            if (span != null) return span;\n",
      "        public ClickableSpan makeUsernameLinkSpan(TLRPC.TL_username usernameObj) {\n            ClickableSpan span = usernameSpans.get(usernameObj);\n            if (span != null) return span;\n"
      "            if (usernameObj instanceof SofntUsername) {\n"
      "                final String fakeName = usernameObj.username;\n"
      "                span = new ClickableSpan() {\n                    @Override\n                    public void onClick(@NonNull View view) {\n"
      "                        long self = getUserConfig().getClientUserId();\n"
      "                        SofntValueSheet.show(ProfileActivity.this, SofntValueSheet.KIND_USERNAME, fakeName, null, userId, userId == self);\n"
      "                    }\n\n                    @Override\n                    public void updateDrawState(@NonNull TextPaint ds) {\n                        ds.setUnderlineText(false);\n                    }\n                };\n"
      "                usernameSpans.put(usernameObj, span);\n                return span;\n            }\n", M)

# helpers
patch(PA, "    private void updateRowsIds() {\n",
      "    /** SoFntGram: the number as the user sees it (changed in SoFntGram or the real one), used for calling and copying */\n"
      "    private String sofntShownPhone(TLRPC.User user) {\n"
      "        DisplayResolver.Value v = DisplayResolver.phone(user.id, user.id == UserConfig.getInstance(currentAccount).getClientUserId(), user.phone);\n"
      "        return v.text != null && !v.isHidden() ? v.text : user.phone;\n    }\n\n"
      "    /** SoFntGram: a tap on a number that was changed in SoFntGram opens the sheet instead of the usual menu */\n"
      "    private boolean sofntOnTap(int position) {\n"
      "        if (position != phoneRow && position != numberRow) {\n            return false;\n        }\n"
      "        TLRPC.User user = position == numberRow ? getUserConfig().getCurrentUser() : getMessagesController().getUser(userId);\n"
      "        if (user == null) {\n            return false;\n        }\n"
      "        boolean own = user.id == getUserConfig().getClientUserId();\n"
      "        DisplayResolver.Value v = DisplayResolver.phone(user.id, own, user.phone);\n"
      "        if (!v.isChanged()) {\n            return false;\n        }\n"
      "        SofntValueSheet.show(this, SofntValueSheet.KIND_PHONE, v.text, user.phone, user.id, own);\n"
      "        return true;\n    }\n\n"
      "    private void sofntRefresh() {\n        updateRowsIds();\n        if (listAdapter != null) {\n            listAdapter.notifyDataSetChanged();\n        }\n    }\n\n"
      "    private void updateRowsIds() {\n", M, skip_if="private String sofntShownPhone(")


# the Settings tab is SettingsActivity: our entry goes first
SA = J + "ui/SettingsActivity.java"
patch(SA, "        items.add(SettingCell.Factory.of(1, IconBackgroundColors.BLUE.top, IconBackgroundColors.BLUE.bottom, R.drawable.settings_account,",
      "        items.add(SettingCell.Factory.of(100, 0xFFFD9835, 0xFFFC6302, R.drawable.sofnt_settings_letters, getString(R.string.SofntSettings)));\n"
      "        items.add(SettingCell.Factory.of(1, IconBackgroundColors.BLUE.top, IconBackgroundColors.BLUE.bottom, R.drawable.settings_account,", M)
patch(SA, "            case 1:\n                presentSettingFragment(new UserInfoActivity());\n                break;\n",
      "            case 100:\n                presentSettingFragment(new com.sofnt.messenger.ui.SofntSettingsActivity());\n                break;\n"
      "            case 1:\n                presentSettingFragment(new UserInfoActivity());\n                break;\n", M)


# the native libraries are built by the TMessagesProj library module, so the ABI filter has to be there
patch("TMessagesProj/build.gradle",
      "        multiDexEnabled true\n\n        externalNativeBuild {\n            cmake {\n                version '3.22.1'",
      "        multiDexEnabled true\n\n        ndk {\n            abiFilters \"arm64-v8a\"\n        }\n\n        externalNativeBuild {\n            cmake {\n                version '3.22.1'", M)

# ---------------------------------------------------------------- streamer mode: every place that shows personal data
import re as _re


def rpatch(path, pattern, repl, flags=0, count=1, optional=False, skip_if=None):
    """regex version of patch(); skip_if is a text that exists in the file only after the patch was applied"""
    s = read(path)
    if skip_if and skip_if in s:
        return
    new, n = _re.subn(pattern, repl, s, count=0 if count == 0 else count, flags=flags)
    if n == 0:
        if optional:
            print("prepare: WARNING anchor not found in %s: %s" % (path, pattern[:60]))
            return
        sys.exit("prepare: regex not found in %s: %s" % (path, pattern[:60]))
    write(path, new)


PA = J + "ui/ProfileActivity.java"
text = read(PA)
if "sofntSensitiveRow" not in text:
    # rows that must reveal nothing in streamer mode (only the ones this version of Telegram really has)
    names = [n for n in ("phoneRow", "numberRow", "usernameRow", "setUsernameRow", "birthdayRow", "userInfoRow", "bioRow", "bizLocationRow")
             if _re.search(r"position == " + n + r"\b", text)]
    helper = ("    /** SoFntGram streamer mode: rows with personal data. Tap and hold do nothing on them while it is on. */\n"
              "    private boolean sofntSensitiveRow(int position) {\n        return " + " || ".join("position == " + n for n in names) + ";\n    }\n\n")
    # placed right before sofntShownPhone; the older helper patch is guarded by skip_if so it cannot run twice
    patch(PA, "    private String sofntShownPhone(TLRPC.User user) {", helper + "    private String sofntShownPhone(TLRPC.User user) {", "sofntSensitiveRow")
rpatch(PA, r"(\n    private boolean processOnClickOrPress\(final int position, final View view, final float x, final float y\) \{\n)",
       r"\1        if (StreamerMask.active() && sofntSensitiveRow(position)) {\n            return true;\n        }\n",
       skip_if="if (StreamerMask.active() && sofntSensitiveRow(position)) {")
# phone in the profile
patch(PA, "                        } else {\n                            text = LocaleController.getString(R.string.PhoneHidden);\n                            phoneNumber = null;\n",
      "                        } else {\n                            text = StreamerMask.active() ? StreamerMask.MASK : LocaleController.getString(R.string.PhoneHidden);\n                            phoneNumber = null;\n",
      "M", skip_if="text = StreamerMask.active() ? StreamerMask.MASK : LocaleController.getString(R.string.PhoneHidden)")
# username: text, no link, no QR
rpatch(PA, r'text = "@" \+ username;', 'text = StreamerMask.active() ? StreamerMask.MASK : "@" + username;', count=0,
       skip_if='text = StreamerMask.active() ? StreamerMask.MASK : "@" + username;')
rpatch(PA, r"if \(usernameObj != null && !usernameObj\.editable\) \{", "if (!StreamerMask.active() && usernameObj != null && !usernameObj.editable) {",
       skip_if="if (!StreamerMask.active() && usernameObj != null")
rpatch(PA, r"containsQr = !myProfile;", "containsQr = !myProfile && !StreamerMask.active();", count=0,
       skip_if="containsQr = !myProfile && !StreamerMask.active();")
# birthday: text and the gift hint that gives the date away
rpatch(PA, r"(String text = UserInfoActivity\.birthdayString\(userFull\.birthday\);.*?)(\n(\s*)detailCell\.setTextAndValue\()",
       r"\1\n\3if (StreamerMask.active()) {\n\3    text = StreamerMask.MASK;\n\3}\2", flags=_re.S,
       skip_if="text = StreamerMask.MASK;")
rpatch(PA, r"(containsGift = [^;\n]*today[^;\n]*);", r"\1 && !StreamerMask.active();", optional=True,
       skip_if="&& !StreamerMask.active();\n")
# bio
patch(PA, "aboutLinkCell.setTextAndValue(userInfo.about, ", "aboutLinkCell.setTextAndValue(StreamerMask.text(userInfo.about), ", "M")
patch(PA, "value = userInfo == null ? LocaleController.getString(R.string.Loading) : userInfo.about;",
      "value = userInfo == null ? LocaleController.getString(R.string.Loading) : StreamerMask.text(userInfo.about);", "M")

# the address card (business location)
LC = J + "ui/Business/ProfileLocationCell.java"
patch(LC, "textView1.setText(value.address);", "textView1.setText(com.sofnt.messenger.profile.StreamerMask.text(value.address));", "M")
patch(LC, "if (value.geo_point != null) {", "if (value.geo_point != null && !com.sofnt.messenger.profile.StreamerMask.active()) {", "M")

# top of the Settings tab: "phone . @username", also shows a number changed in SoFntGram
SA = J + "ui/SettingsActivity.java"
old_header = ('        if (user != null) {\n            sb.append(PhoneFormat.getInstance().format("+" + user.phone));\n        }\n'
              '        final String username = UserObject.getPublicUsername(user);\n        if (username != null) {\n            sb.append(" \u2022 @").append(username);\n        }\n')
new_header = ('        if (com.sofnt.messenger.profile.StreamerMask.active()) {\n'
              '            sb.append(com.sofnt.messenger.profile.StreamerMask.MASK).append(" \u2022 ").append(com.sofnt.messenger.profile.StreamerMask.MASK);\n'
              '        } else {\n'
              '            if (user != null) {\n'
              '                com.sofnt.messenger.profile.DisplayResolver.Value sofntPhone = com.sofnt.messenger.profile.DisplayResolver.phone(user.id, true, user.phone);\n'
              '                sb.append(PhoneFormat.getInstance().format("+" + (sofntPhone.text != null ? sofntPhone.text : user.phone)));\n'
              '            }\n'
              '            final String username = UserObject.getPublicUsername(user);\n'
              '            if (username != null) {\n'
              '                sb.append(" \u2022 @").append(username);\n'
              '            }\n'
              '        }\n')
patch(SA, old_header, new_header, "M")

# the account screen
UI = J + "ui/UserInfoActivity.java"
rpatch(UI, r'PhoneFormat\.getInstance\(\)\.format\("\+" \+ user\.phone\)',
       '(com.sofnt.messenger.profile.StreamerMask.active() ? com.sofnt.messenger.profile.StreamerMask.MASK : PhoneFormat.getInstance().format("+" + user.phone))',
       optional=True, skip_if="StreamerMask.MASK : PhoneFormat.getInstance().format")
rpatch(UI, r'(R\.drawable\.filled_birthday,\s*)(birthdayString\([^)]*\))',
       r'\1(com.sofnt.messenger.profile.StreamerMask.active() ? com.sofnt.messenger.profile.StreamerMask.MASK : \2)',
       optional=True, skip_if="StreamerMask.MASK : birthdayString")
rpatch(UI, r'(bioEdit\.setText\(currentBio = userFull\.about\);)',
       r'\1\n            if (com.sofnt.messenger.profile.StreamerMask.active()) {\n                bioEdit.editText.setTransformationMethod(android.text.method.PasswordTransformationMethod.getInstance());\n            }',
       optional=True, skip_if="editText.setTransformationMethod(android.text.method.PasswordTransformationMethod")

# the profile QR code shows the username: do not open it
QR = J + "ui/QrShare/QrShareActivity.java"
q = read(QR)
if "StreamerMask" not in q:
    if "public boolean onFragmentCreate() {" in q:
        write(QR, q.replace("public boolean onFragmentCreate() {",
                            "public boolean onFragmentCreate() {\n        if (com.sofnt.messenger.profile.StreamerMask.active()) {\n            return false;\n        }", 1))
    else:
        print("prepare: WARNING QrShareActivity has no onFragmentCreate")

# ---------------------------------------------------------------- hide mode hooks
NC = J + "messenger/NotificationsController.java"
rpatch(NC, r"notificationManager\.notify\(", "com.sofnt.messenger.hide.DisguiseManager.notify(notificationManager, ", count=0,
       skip_if="DisguiseManager.notify(notificationManager, ")
AL = J + "messenger/ApplicationLoader.java"
patch(AL, "com.sofnt.messenger.SofntCrashLog.install(this);\n", "com.sofnt.messenger.SofntCrashLog.install(this);\n        com.sofnt.messenger.hide.DisguiseManager.install(this);\n",
      "M", skip_if="DisguiseManager.install(this)")
MFX = "TMessagesProj/src/main/AndroidManifest.xml"
mf = read(MFX)
if "sofnt: launcher apps" not in mf:
    mf2 = _re.sub(r"(\n\s*)<queries>", r'\1<uses-permission android:name="android.permission.SUBSTITUTE_NOTIFICATION_APP_NAME" />\1<queries>\1    <!-- sofnt: launcher apps are visible for hide mode -->\1    <intent>\1        <action android:name="android.intent.action.MAIN" />\1        <category android:name="android.intent.category.LAUNCHER" />\1    </intent>', mf, count=1)
    if mf2 == mf:
        print("prepare: WARNING no <queries> in the manifest")
    else:
        write(MFX, mf2)



# ---------------------------------------------------------------- phone: shown exactly as typed; launch widget
PA = J + "ui/ProfileActivity.java"
patch(PA, 'text = PhoneFormat.getInstance().format("+" + shownPhone.text);\n                            phoneNumber = shownPhone.text;\n',
      'text = shownPhone.isChanged() ? shownPhone.text : PhoneFormat.getInstance().format("+" + shownPhone.text);\n                            phoneNumber = com.sofnt.messenger.profile.SofntPhone.digits(shownPhone.text);\n',
      "M", skip_if="phoneNumber = com.sofnt.messenger.profile.SofntPhone.digits(shownPhone.text)")
patch(PA, 'value = PhoneFormat.getInstance().format("+" + shownNumber.text);',
      'value = shownNumber.isChanged() ? shownNumber.text : PhoneFormat.getInstance().format("+" + shownNumber.text);',
      "M", skip_if="value = shownNumber.isChanged() ?")
patch(PA, "return v.text != null && !v.isHidden() ? v.text : user.phone;\n    }\n",
      "return v.text != null && !v.isHidden() ? com.sofnt.messenger.profile.SofntPhone.digits(v.text) : user.phone;\n    }\n\n"
      "    /** SoFntGram: the number as text, exactly as it is shown (for copying) */\n"
      "    private String sofntShownPhoneText(TLRPC.User user) {\n"
      "        DisplayResolver.Value v = DisplayResolver.phone(user.id, user.id == UserConfig.getInstance(currentAccount).getClientUserId(), user.phone);\n"
      "        if (v.text == null || v.isHidden()) {\n            return \"+\" + user.phone;\n        }\n"
      "        return v.isChanged() ? v.text : \"+\" + v.text;\n    }\n",
      "M", skip_if="private String sofntShownPhoneText(")
patch(PA, 'android.content.ClipData.newPlainText("label", "+" + sofntShownPhone(user))',
      'android.content.ClipData.newPlainText("label", sofntShownPhoneText(user))', "M")
patch(PA, "textToCopy = sofntShownPhone(user);\n", "textToCopy = sofntShownPhoneText(user);\n", "M")
SA = J + "ui/SettingsActivity.java"
patch(SA, 'sb.append(PhoneFormat.getInstance().format("+" + (sofntPhone.text != null ? sofntPhone.text : user.phone)));',
      'sb.append(sofntPhone.isChanged() ? sofntPhone.text : PhoneFormat.getInstance().format("+" + user.phone));', "M")

# the launch widget (opens the app without a launcher icon)
MFW = "TMessagesProj/src/main/AndroidManifest.xml"
mfw = read(MFW)
if "SofntLaunchWidget" not in mfw:
    receiver = ('    <receiver\n        android:name="com.sofnt.messenger.hide.SofntLaunchWidget"\n        android:exported="false">\n'
                '        <intent-filter>\n            <action android:name="android.appwidget.action.APPWIDGET_UPDATE" />\n        </intent-filter>\n'
                '        <meta-data\n            android:name="android.appwidget.provider"\n            android:resource="@xml/sofnt_widget_info" />\n    </receiver>\n\n')
    head, sep, tail = mfw.rpartition("</application>")
    if not sep:
        sys.exit("prepare: no </application> in the manifest")
    write(MFW, head + receiver + "    " + sep + tail)

# app icons: SoFntGram first (colour and black-and-white), every icon selectable without Premium
LI = J + "ui/LauncherIconController.java"
patch(LI, 'DEFAULT("DefaultIcon", R.drawable.icon_background_sa, R.mipmap.icon_foreground_sa, R.string.AppIconDefault),',
      'DEFAULT("DefaultIcon", R.drawable.sofnt_icon_bg, R.mipmap.sofnt_icon_fg, R.string.SofntIconDefault),\n'
      '        SOFNT_MONO("SofntMonoIcon", R.drawable.sofnt_mono_bg, R.mipmap.sofnt_mono_fg, R.string.SofntIconMono),\n'
      '        SOFNT_MONO_LIGHT("SofntMonoLightIcon", R.drawable.sofnt_mono_light_bg, R.mipmap.sofnt_mono_light_fg, R.string.SofntIconMonoLight),', "SOFNT_MONO")
for key in ("AppIconPremium", "AppIconTurbo", "AppIconNox"):
    s = read(LI)
    write(LI, s.replace("R.string.%s, true)" % key, "R.string.%s)" % key))

MF = "TMessagesProj/src/main/AndroidManifest.xml"
alias = ('        <activity-alias\n            android:enabled="false"\n            android:name="org.telegram.messenger.%s"\n'
         '            android:targetActivity="org.telegram.ui.LaunchActivity"\n            android:icon="@mipmap/%s_launcher"\n'
         '            android:roundIcon="@mipmap/%s_launcher_round"\n            android:exported="true">\n\n'
         '            <intent-filter>\n                <action android:name="android.intent.action.MAIN" />\n'
         '                <category android:name="android.intent.category.LAUNCHER" />\n'
         '                <category android:name="android.intent.category.MULTIWINDOW_LAUNCHER" />\n            </intent-filter>\n'
         '            <meta-data android:name="android.app.shortcuts" android:resource="@xml/shortcuts" />\n        </activity-alias>\n\n')
vintage = '        <activity-alias\n            android:enabled="false"\n            android:name="org.telegram.messenger.VintageIcon"'
patch(MF, vintage, alias % ("SofntMonoIcon", "sofnt_mono", "sofnt_mono") + alias % ("SofntMonoLightIcon", "sofnt_mono_light", "sofnt_mono_light") + vintage, "SofntMonoIcon")

# ---------------------------------------------------------------- FR-3, FR-4, FR-5: Stars, Gram/TON and gifts count shown as set in SoFntGram
# Display only: balance checks before paying or sending a gift keep using Telegram's real balance.
SB = "com.sofnt.messenger.profile.SofntBalances"
TS = "org.telegram.tgnet.tl.TL_stars.StarsAmount"
SA = J + "ui/SettingsActivity.java"
PA = J + "ui/ProfileActivity.java"
patch(SA, "            long balance = c.getBalance().amount;\n            items.add(SettingCell.Factory.of(12, 0xFFEFA612, 0xFFE77512, R.drawable.settings_stars, getString(R.string.TelegramStars), null, c.balanceAvailable() && balance > 0 ? StarsIntroActivity.formatStarsAmount(c.getBalance(), 0.85f, ' ') : \"\"));\n",
      "            final " + TS + " sofntStars = " + SB + ".stars(currentAccount, c.getBalance());\n            long balance = sofntStars.amount;\n"
      "            items.add(SettingCell.Factory.of(12, 0xFFEFA612, 0xFFE77512, R.drawable.settings_stars, getString(R.string.TelegramStars), null, (c.balanceAvailable() || " + SB + ".hasStars(currentAccount)) && balance > 0 ? StarsIntroActivity.formatStarsAmount(sofntStars, 0.85f, ' ') : \"\"));\n",
      "M", skip_if="sofntStars = ")
patch(SA, "            final long balance = c.getBalance().amount;\n            items.add(SettingCell.Factory.of(13, 0xFF1BA4ED, 0xFF1488E1, R.drawable.filled_gram_earnings, getString(R.string.GramEarnings), null, c.balanceAvailable() && balance > 0 ? StarsIntroActivity.formatStarsAmount(c.getBalance(), 0.85f, ' ') : \"\"));\n",
      "            final " + TS + " sofntTon = " + SB + ".ton(currentAccount, c.getBalance());\n            final long balance = sofntTon.amount;\n"
      "            items.add(SettingCell.Factory.of(13, 0xFF1BA4ED, 0xFF1488E1, R.drawable.filled_gram_earnings, getString(R.string.GramEarnings), null, (c.balanceAvailable() || " + SB + ".hasTon(currentAccount)) && balance > 0 ? StarsIntroActivity.formatStarsAmount(sofntTon, 0.85f, ' ') : \"\"));\n",
      "M", skip_if="sofntTon = ")
patch(PA, "                        long balance = c.getBalance().amount;\n                        textCell.setTextAndValueAndIcon(LocaleController.getString(R.string.MenuTelegramStars), c.balanceAvailable() && balance > 0 ? StarsIntroActivity.formatStarsAmount(c.getBalance(), 0.85f, ' ') : \"\",",
      "                        final " + TS + " sofntStars = " + SB + ".stars(currentAccount, c.getBalance());\n                        long balance = sofntStars.amount;\n"
      "                        textCell.setTextAndValueAndIcon(LocaleController.getString(R.string.MenuTelegramStars), (c.balanceAvailable() || " + SB + ".hasStars(currentAccount)) && balance > 0 ? StarsIntroActivity.formatStarsAmount(sofntStars, 0.85f, ' ') : \"\",",
      "M", skip_if="sofntStars = ")
patch(PA, "                        long balance = c.getBalance().amount;\n                        textCell.setTextAndValueAndIcon(getString(R.string.MyTON), c.balanceAvailable() && balance > 0 ? StarsIntroActivity.formatStarsAmount(c.getBalance(), 0.85f, ' ') : \"\",",
      "                        final " + TS + " sofntTon = " + SB + ".ton(currentAccount, c.getBalance());\n                        long balance = sofntTon.amount;\n"
      "                        textCell.setTextAndValueAndIcon(getString(R.string.MyTON), (c.balanceAvailable() || " + SB + ".hasTon(currentAccount)) && balance > 0 ? StarsIntroActivity.formatStarsAmount(sofntTon, 0.85f, ' ') : \"\",",
      "M", skip_if="sofntTon = ")
# the Gram/TON row exists even when Telegram's own TON balance is empty, if a TON value was set in SoFntGram
for f in (SA, PA):
    patch(f, "StarsController.getInstance(currentAccount, true).getBalance().positive()))) {",
          "StarsController.getInstance(currentAccount, true).getBalance().positive())) || " + SB + ".hasTon(currentAccount)) {", "M", skip_if=SB + ".hasTon(currentAccount)) {")

SI = J + "ui/Stars/StarsIntroActivity.java"
patch(SI, "        sb.append(formatStarsAmount(s.getBalance(), 0.66f, ' '));\n        starBalanceTextView.setText(sb);\n",
      "        sb.append(formatStarsAmount(" + SB + ".stars(currentAccount, s.getBalance()), 0.66f, ' '));\n        starBalanceTextView.setText(sb);\n", "M")
patch(SI, "                loading = !c.balanceAvailable();\n                balance = c.getBalance().amount;\n",
      "                loading = !c.balanceAvailable() && !" + SB + ".hasStars(currentAccount);\n                balance = " + SB + ".starsLong(currentAccount, c.getBalance().amount);\n", "M")
patch(SI, "                    loading |= !tc.balanceAvailable();\n                    tonAmount = tc.getBalanceAmount();\n",
      "                    loading |= !tc.balanceAvailable() && !" + SB + ".hasTon(currentAccount);\n                    tonAmount = " + SB + ".tonAmount(currentAccount, tc.getBalanceAmount());\n", "M")
patch(J + "ui/TON/TONIntroActivity.java", "        final TL_stars.StarsAmount balance = s.getBalance();\n\n        final SpannableStringBuilder sb",
      "        final TL_stars.StarsAmount balance = " + SB + ".ton(currentAccount, s.getBalance());\n\n        final SpannableStringBuilder sb", "M")
# tap on the big balance opens the same sheet as a changed number or username (only when the value was changed)
BAL = "        balanceLayout.addView(starBalanceTextView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, 40, Gravity.CENTER, 24, 0, 24, 0));\n"
patch(SI, BAL, "        starBalanceTextView.setOnClickListener(v -> com.sofnt.messenger.ui.SofntValueSheet.showBalance(this, com.sofnt.messenger.ui.SofntValueSheet.KIND_STARS));\n" + BAL, "M", skip_if="SofntValueSheet.KIND_STARS")
patch(J + "ui/TON/TONIntroActivity.java", BAL, "        starBalanceTextView.setOnClickListener(v -> com.sofnt.messenger.ui.SofntValueSheet.showBalance(this, com.sofnt.messenger.ui.SofntValueSheet.KIND_TON));\n" + BAL, "M", skip_if="SofntValueSheet.KIND_TON")
patch(PA, "setMediaCounterText(LocaleController.formatPluralStringComma(\"ProfileGiftsCount\", sharedMediaLayout.giftsContainer == null ? 0 : sharedMediaLayout.giftsContainer.getGiftsCount()));",
      "setMediaCounterText(" + SB + ".giftsPlate(getDialogId(), currentAccount, LocaleController.formatPluralStringComma(\"ProfileGiftsCount\", sharedMediaLayout.giftsContainer == null ? 0 : sharedMediaLayout.giftsContainer.getGiftsCount())));", "M")
patch(J + "ui/Gifts/ProfileGiftsContainer.java", "    public int getGiftsCount() {\n",
      "    public int getGiftsCount() {\n        final Integer sofntCount = " + SB + ".giftsCount(dialogId, currentAccount);\n        if (sofntCount != null) {\n            return sofntCount;\n        }\n        return getRealGiftsCount() + com.sofnt.messenger.gifts.app.SofntProfileGifts.count(dialogId);\n    }\n\n    private int getRealGiftsCount() {\n", "M")

# ---------------------------------------------------------------- gifts: sofnt.gram links
# sofnt.gram is not a real domain: make it clickable in message text, and open it from Browser.openUrl before Telegram sees it
patch(J + "messenger/AndroidUtilities.java",
      "            gatherLinks(links, text, LinkifyPort.WEB_URL, new String[]{\"http://\", \"https://\", \"tg://\", \"tonsite://\"}, sUrlMatchFilter, internalOnly);\n        }\n        pruneOverlaps(links);\n",
      "            gatherLinks(links, text, LinkifyPort.WEB_URL, new String[]{\"http://\", \"https://\", \"tg://\", \"tonsite://\"}, sUrlMatchFilter, internalOnly);\n"
      "            java.util.regex.Matcher sofntGift = com.sofnt.messenger.gifts.app.SofntGiftLinks.PATTERN.matcher(text);\n"
      "            while (sofntGift.find()) {\n"
      "                LinkSpec sofntSpec = new LinkSpec();\n"
      "                sofntSpec.url = sofntGift.group();\n"
      "                sofntSpec.start = sofntGift.start();\n"
      "                sofntSpec.end = sofntGift.end();\n"
      "                links.add(sofntSpec);\n"
      "            }\n"
      "        }\n        pruneOverlaps(links);\n", "M", skip_if="SofntGiftLinks.PATTERN")
patch(J + "messenger/browser/Browser.java",
      "        if (context == null || uri == null) {\n            return;\n        }\n        if (!keepWebAuthTokens) {\n",
      "        if (context == null || uri == null) {\n            return;\n        }\n"
      "        if (com.sofnt.messenger.gifts.app.SofntGiftLinks.open(context, uri.toString())) {\n            return;\n        }\n"
      "        if (!keepWebAuthTokens) {\n", "M", skip_if="SofntGiftLinks.open")

# ---------------------------------------------------------------- gifts of SoFNTgram in the profile (Gifts tab)
SPG = "com.sofnt.messenger.gifts.app.SofntProfileGifts"
PGC = J + "ui/Gifts/ProfileGiftsContainer.java"
# our gifts go first in the list of the main tab, and are counted for the number of columns
patch(PGC,
      "            final int spanCount = Math.max(1, list == null || list.totalCount == 0 ? 3 : Math.min(3, list.totalCount));\n"
      "            if (list != null) {\n"
      "                int spanCountLeft = 3;\n"
      "                for (TL_stars.SavedStarGift userGift : list.gifts) {\n",
      "            final java.util.List<com.sofnt.messenger.gifts.app.GiftCardData> sofntCards = (parent.list == list && !isCollection) ? " + SPG + ".cards(parent.dialogId, () -> update(false)) : null;\n"
      "            final int sofntCount = sofntCards == null ? 0 : sofntCards.size();\n"
      "            final int spanCount = Math.max(1, list == null || list.totalCount + sofntCount == 0 ? 3 : Math.min(3, list.totalCount + sofntCount));\n"
      "            if (list != null) {\n"
      "                int spanCountLeft = 3;\n"
      "                if (sofntCards != null) {\n"
      "                    for (com.sofnt.messenger.gifts.app.GiftCardData sofntCard : sofntCards) {\n"
      "                        items.add(com.sofnt.messenger.ui.SofntGiftCellFactory.asGift(sofntCard));\n"
      "                        spanCountLeft--;\n"
      "                        if (spanCountLeft == 0) {\n"
      "                            spanCountLeft = 3;\n"
      "                        }\n"
      "                    }\n"
      "                }\n"
      "                for (TL_stars.SavedStarGift userGift : list.gifts) {\n", "M", skip_if="sofntCards")
# a tap on one of them opens the SoFNTgram gift sheet
patch(PGC,
      "        public void onItemClick(UItem item, View view, int position, float x, float y) {\n"
      "            if (list == null) return;\n",
      "        public void onItemClick(UItem item, View view, int position, float x, float y) {\n"
      "            if (list == null) return;\n"
      "            if (item.object instanceof com.sofnt.messenger.gifts.GiftInstance) {\n"
      "                com.sofnt.messenger.ui.SofntGiftSheet.showInstance(parent.fragment, (com.sofnt.messenger.gifts.GiftInstance) item.object, () -> {\n"
      "                    " + SPG + ".invalidate(parent.dialogId);\n"
      "                    update(false);\n"
      "                });\n"
      "                return;\n"
      "            }\n", "M", skip_if="SofntGiftSheet.showInstance")
# the Gifts tab exists when the user has SoFNTgram gifts, even without Telegram ones
patch(J + "ui/Components/SharedMediaLayout.java",
      "userInfo != null && userInfo.stargifts_count > 0",
      "userInfo != null && (userInfo.stargifts_count > 0 || " + SPG + ".has(userInfo.id))", "M", count=3, skip_if=SPG)
patch(J + "ui/ProfileActivity.java",
      "userInfo != null && userInfo.stargifts_count > 0",
      "userInfo != null && (userInfo.stargifts_count > 0 || " + SPG + ".has(userInfo.id))", "M", count=2, skip_if=SPG + ".has(userInfo.id))")

# ---------------------------------------------------------------- gift status next to the name
SGS = "com.sofnt.messenger.gifts.app.SofntGiftStatus"
PA2 = J + "ui/ProfileActivity.java"
# profile header: the gift replaces the status icon, a tap opens it
patch(PA2,
      "                if (leftIcon == null && currentEncryptedChat == null && user.bot_verification_icon != 0) {\n",
      "                final Drawable sofntStatus = " + SGS + ".drawable(user.id);\n"
      "                if (sofntStatus != null) {\n"
      "                    rightIconIsStatus = true;\n"
      "                    nameTextView.setRightDrawable(sofntStatus);\n"
      "                    nameTextViewRightDrawableContentDescription = LocaleController.getString(R.string.SofntGifts);\n"
      "                    nameTextView.setRightDrawableOnClick(v -> {\n"
      "                        com.sofnt.messenger.gifts.GiftInstance sofntGift = " + SGS + ".get(user.id);\n"
      "                        if (sofntGift != null) {\n"
      "                            com.sofnt.messenger.ui.SofntGiftSheet.showInstance(ProfileActivity.this, sofntGift, null);\n"
      "                        }\n"
      "                    });\n"
      "                }\n"
      "                if (leftIcon == null && currentEncryptedChat == null && user.bot_verification_icon != 0) {\n", "M", skip_if="sofntStatus")
# Telegram's own tap handlers must not take the click away from the gift
patch(PA2, "                if (user.self && getMessagesController().isPremiumUser(user)) {\n",
      "                if (user.self && getMessagesController().isPremiumUser(user) && !" + SGS + ".has(user.id)) {\n", "M", skip_if=SGS + ".has(user.id)) {")
patch(PA2, "                if (!user.self && getMessagesController().isPremiumUser(user)) {\n",
      "                if (!user.self && getMessagesController().isPremiumUser(user) && !" + SGS + ".has(user.id)) {\n", "M", skip_if="!user.self && getMessagesController().isPremiumUser(user) && !")
# header of Settings
patch(J + "ui/SettingsActivity.java",
      "            textView.setRightDrawable(!emojiStatusDrawable.isEmpty() ? emojiStatusDrawable : null);\n",
      "            textView.setRightDrawable(!emojiStatusDrawable.isEmpty() ? emojiStatusDrawable : null);\n"
      "            final android.graphics.drawable.Drawable sofntStatus = " + SGS + ".drawable(user == null ? 0 : user.id);\n"
      "            if (sofntStatus != null) {\n"
      "                textView.setRightDrawable(sofntStatus);\n"
      "            }\n", "M", skip_if="sofntStatus")

# ---------------------------------------------------------------- auto-hide content (FR-79)
LA = J + "ui/LaunchActivity.java"
patch(LA, "() -> SharedConfig.passcodeHash.length() > 0 && !SharedConfig.allowScreenCapture);\n        flagSecureReason.attach();\n",
      "() -> (SharedConfig.passcodeHash.length() > 0 && !SharedConfig.allowScreenCapture) || com.sofnt.messenger.hide.SofntAutoHide.shouldSecure());\n"
      "        flagSecureReason.attach();\n        com.sofnt.messenger.hide.SofntAutoHide.bind(() -> flagSecureReason.invalidate());\n", \
      "M", skip_if="SofntAutoHide.bind(")
patch(LA, "        super.onPause();\n        isResumed = false;\n",
      "        super.onPause();\n        isResumed = false;\n        com.sofnt.messenger.hide.SofntAutoHide.setPaused(true);\n", "M", skip_if="SofntAutoHide.setPaused(true)")
patch(LA, "        super.onResume();\n        WidgetMedia.onAppPaused(false);\n        isResumed = true;\n",
      "        super.onResume();\n        WidgetMedia.onAppPaused(false);\n        isResumed = true;\n        com.sofnt.messenger.hide.SofntAutoHide.setPaused(false);\n", "M", skip_if="SofntAutoHide.setPaused(false)")

# ---------------------------------------------------------------- ping indicator (FR-49)
patch(LA, "com.sofnt.messenger.hide.SofntAutoHide.setPaused(true);\n",
      "com.sofnt.messenger.hide.SofntAutoHide.setPaused(true);\n        com.sofnt.messenger.ping.SofntPing.onPause();\n", "M", skip_if="SofntPing.onPause()")
patch(LA, "com.sofnt.messenger.hide.SofntAutoHide.setPaused(false);\n",
      "com.sofnt.messenger.hide.SofntAutoHide.setPaused(false);\n        com.sofnt.messenger.ping.SofntPing.onResume(this);\n", "M", skip_if="SofntPing.onResume(this)")

# ping editor takes the back button first (FR-49)
patch(LA, "    public boolean onBackPressed(boolean invoked) {\n        if (FloatingDebugController.onBackPressed(invoked)) {\n",
      "    public boolean onBackPressed(boolean invoked) {\n        if (com.sofnt.messenger.ping.SofntPing.onBack(invoked)) {\n            return false;\n        }\n        if (FloatingDebugController.onBackPressed(invoked)) {\n",
      "M", skip_if="SofntPing.onBack(")

print("prepare: done")
