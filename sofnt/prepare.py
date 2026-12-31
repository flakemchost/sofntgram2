#!/usr/bin/env python3
"""
SoFntGram: turns an exteraGram source tree (exteraSquad/exteraGram, itself a fork of Telegram-Android) into the SoFntGram build base.
Safe to run many times (every step checks whether it is already done).
Run it from the root of the exteraGram tree (the one that contains settings.gradle): python3 ../sofnt/prepare.py

Secrets are taken from the environment: SOFNT_APP_ID, SOFNT_APP_HASH (api_id / api_hash from my.telegram.org),
SOFNT_KEYSTORE_FILE + SOFNT_KEYSTORE_PASSWORD (own signing key, alias "sofnt").

Layout of exteraGram that matters here (it differs from the official tree):
  - one application module, TMessagesProj (no TMessagesProj_App); flavors appType (lite/full) x minApi (arm64, afat, ...)
  - api_id/api_hash, signing and the maps key come from the file API_KEYS in the root (read by TMessagesProj/build.gradle)
  - launcher icons are activity-aliases generated from TMessagesProj/appicons (see com.exteragram.messenger.appicons)

"""
import json, os, re, shutil, subprocess, sys, uuid

# Application id of the test build. It stays ".beta" until the very end of development; then it becomes "com.sofnt.messenger".
# (Changing it makes Android treat the APK as a different app: no update over the installed one, data is not shared.)
PACKAGE = "com.sofnt.messenger.beta"
# ids that need a Firebase client entry: the current one and the final one
FIREBASE_PACKAGES = ("com.sofnt.messenger.beta", "com.sofnt.messenger")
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

    else:
        # A local tree already prepared before FR-29/30 still needs the new resources.
        for line in read(os.path.join(here, snippet)).splitlines():
            match = re.match(r'\s*<string name="(SofntStyle\w+|SofntLook\w+|SofntExtra\w+|SofntFrame|SofntBanner|SofntDecor\w+|SofntArt\w+|SofntNumbers\w*|SofntTags\w+|SofntBurst\w+|SofntLog\w+|sofnt_menu_design_statusbar_desc)">', line)
            if not match:
                continue
            key = match.group(1)
            if 'name="' + key + '"' not in text:
                i = text.rindex("</resources>")
                text = text[:i] + line + "\n" + text[i:]
            elif key == "sofnt_menu_design_statusbar_desc":
                text = re.sub(r'<string name="' + key + r'">[^<]*</string>', lambda _: line.strip(), text)
        if text != read(target):
            write(target, text)

# 1. application id
sub_once("gradle.properties", r"^APP_PACKAGE=.*$", "APP_PACKAGE=" + PACKAGE, re.M)

# 1b. APK file name: exteraGram-<full|lite>-<abi>-<date>.apk -> sofntgram-<full|lite>-<date>.apk (the ABI is fixed by the build task anyway)
sub_once("TMessagesProj/build.gradle",
         r'output\.outputFileName\.set\("exteraGram-\$\{appTypeFlavorName\}-\$\{buildTypePrefix\}\$\{abi\}-\$\{formattedDate\}\.apk"\)',
         lambda m: 'output.outputFileName.set("sofntgram-${appTypeFlavorName}-${formattedDate}.apk")')

# 2. API_KEYS: exteraGram reads api_id, api_hash, the maps key and the signing data from this file (it is git-ignored upstream).
#    Without SOFNT_APP_ID / SOFNT_APP_HASH the public keys of Telegram-Android are used: enough for a quick look, not for real use.
app_id, app_hash = os.environ.get("SOFNT_APP_ID"), os.environ.get("SOFNT_APP_HASH")
if app_id and app_hash:
    app_id, app_hash = str(int(app_id)), app_hash.strip().strip('"')
else:
    print("prepare: SOFNT_APP_ID / SOFNT_APP_HASH not set, the public test keys of Telegram-Android are used (fine for a quick look, not for real use)")
    app_id, app_hash = "4", "014b35b6184100b085b0d0572f9b5103"

# 3. signing: TMessagesProj/build.gradle signs debug and release with config/exteraGram.jks
ks_target = "TMessagesProj/config/exteraGram.jks"
ks_file, ks_pass = os.environ.get("SOFNT_KEYSTORE_FILE"), os.environ.get("SOFNT_KEYSTORE_PASSWORD")
if ks_file and ks_pass and os.path.exists(ks_file):
    shutil.copyfile(ks_file, ks_target)
else:
    ks_pass = "sofnt-" + uuid.uuid4().hex[:16]
    if os.path.exists(ks_target):
        os.remove(ks_target)
    subprocess.check_call(["keytool", "-genkeypair", "-keystore", ks_target, "-storetype", "PKCS12", "-alias", KEY_ALIAS,
                           "-keyalg", "RSA", "-keysize", "2048", "-validity", "10000", "-storepass", ks_pass, "-keypass", ks_pass,
                           "-dname", "CN=SoFntGram, O=SoFntGram"], stdout=subprocess.DEVNULL)
    print("prepare: no SOFNT_KEYSTORE_FILE / SOFNT_KEYSTORE_PASSWORD: the APK is signed with a new throwaway key "
          "(Android will not install it as an update over a build signed with another key)")
write("API_KEYS", "APP_ID=%s\nAPP_HASH=\"%s\"\nMAPS_V2_API=\nSIGNING_KEY_STORE_PASSWORD=%s\nSIGNING_KEY_ALIAS=%s\nSIGNING_KEY_PASSWORD=%s\n"
      % (app_id, app_hash, ks_pass, KEY_ALIAS, ks_pass))

# 4. application name: manifests use @string/exteraAppName, the in-app texts use AppName
strings = "TMessagesProj/src/main/res/values/strings.xml"
sub_once(strings, r'(<string name="AppName">)[^<]*(</string>)', r"\g<1>" + APP_NAME + r"\g<2>")
sub_once(strings, r'(<string name="AppNameBeta">)[^<]*(</string>)', r"\g<1>" + APP_NAME + r"\g<2>")
sub_once("TMessagesProj/src/main/res/values/extera.xml", r'(<string name="exteraAppName"[^>]*>)[^<]*(</string>)', r"\g<1>" + APP_NAME + r"\g<2>")

# 5. Firebase config: the plugin wants a client entry for every application id we build
gs = "TMessagesProj/google-services.json"
data = json.load(open(gs, encoding="utf-8"))
have = {c["client_info"]["android_client_info"]["package_name"] for c in data["client"]}
template = data["client"][0]
for name in FIREBASE_PACKAGES:
    if name not in have:
        c = json.loads(json.dumps(template))
        c["client_info"]["android_client_info"]["package_name"] = name
        data["client"].append(c)
json.dump(data, open(gs, "w", encoding="utf-8"), indent=2)

# (the architecture is chosen by the build task: assembleLiteArm64Debug builds arm64-v8a only, no patch needed)

# 6. keep the stack trace of a Java crash in Downloads (see SofntCrashLog)
app_loader = "TMessagesProj/src/main/java/org/telegram/messenger/ApplicationLoader.java"
if "SofntCrashLog" not in read(app_loader):
    sub_once(app_loader, r"(protected void attachBaseContext\(Context base\) \{\n        super\.attachBaseContext\(base\);\n)",
             r"\1        com.sofnt.messenger.SofntCrashLog.install(this);\n")


# 7. fork settings: no Google Play billing, no passkeys (they only work for official application ids)
build_vars = "TMessagesProj/src/main/java/org/telegram/messenger/BuildVars.java"
sub_once(build_vars, r"IS_BILLING_UNAVAILABLE = [^;]*;", "IS_BILLING_UNAVAILABLE = true;")
sub_once(build_vars, r"SUPPORTS_PASSKEYS = [^;]*;", "SUPPORTS_PASSKEYS = false;")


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
patch(PA, "                settingsSectionRow2 = rowCount++;\n                exteraRow = rowCount++;\n                chatRow = rowCount++;\n",
      "                settingsSectionRow2 = rowCount++;\n                exteraRow = rowCount++;\n                sofntRow = rowCount++;\n                chatRow = rowCount++;\n", M)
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
patch(PA, "                        } else if (user != null && !TextUtils.isEmpty(user.phone) && !(ExteraConfig.getHidePhoneNumber() && user.id == UserConfig.getInstance(currentAccount).getClientUserId())) {\n                            text = PhoneFormat.getInstance().format(\"+\" + user.phone);\n                            phoneNumber = user.phone;\n",
      "                        } else if (user != null && !(ExteraConfig.getHidePhoneNumber() && user.id == UserConfig.getInstance(currentAccount).getClientUserId()) && !(shownPhone = DisplayResolver.phone(user.id, user.id == UserConfig.getInstance(currentAccount).getClientUserId(), user.phone)).isHidden() && !TextUtils.isEmpty(shownPhone.text)) {\n"
      "                            text = shownPhone.isChanged() ? shownPhone.text : PhoneFormat.getInstance().format(\"+\" + shownPhone.text);\n"
      "                            phoneNumber = com.sofnt.messenger.profile.SofntPhone.digits(shownPhone.text);\n", M)
patch(PA, "                        } else if (user != null && user.phone != null && user.phone.length() != 0) {\n                            value = PhoneFormat.getInstance().format(\"+\" + user.phone);\n                        } else {\n                            value = LocaleController.getString(R.string.NumberUnknown);\n                        }\n",
      "                        } else if (SofntConfig.isStreamerMode()) {\n                            value = StreamerMask.MASK;\n"
      "                        } else if (user != null && (shownNumber = DisplayResolver.phone(user.id, true, user.phone)) != null && !TextUtils.isEmpty(shownNumber.text)) {\n"
      "                            value = shownNumber.isChanged() ? shownNumber.text : PhoneFormat.getInstance().format(\"+\" + shownNumber.text);\n"
      "                        } else {\n                            value = LocaleController.getString(R.string.NumberUnknown);\n                        }\n", M)
patch(PA, "                        TLRPC.User user = UserConfig.getInstance(currentAccount).getCurrentUser();\n                        String value;\n                        if (ExteraConfig.getHidePhoneNumber()) {\n                            value = LocaleController.getString(R.string.MobileHidden);\n",
      "                        TLRPC.User user = UserConfig.getInstance(currentAccount).getCurrentUser();\n                        String value;\n                        DisplayResolver.Value shownNumber = null;\n                        if (ExteraConfig.getHidePhoneNumber()) {\n                            value = LocaleController.getString(R.string.MobileHidden);\n", M, skip_if="DisplayResolver.Value shownNumber = null;")

import profile_extras
profile_extras.install(PA, patch)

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
patch(PA, "            o.setLongPressSelectionEnabled(false);\n            if (position == phoneRow) {\n                if (false && userInfo != null && userInfo.phone_calls_available) {",
      "            o.setLongPressSelectionEnabled(false);\n            if (user.id == getUserConfig().getClientUserId()) {\n                o.add(R.drawable.msg_edit, getString(R.string.SofntEditPhoneAsk), () -> SofntEditors.editPhone(this));\n            }\n"
      "            if (position == phoneRow) {\n                if (false && userInfo != null && userInfo.phone_calls_available) {", M)
patch(PA, "            if (user == null || user.phone == null || user.phone.length() == 0 || getParentActivity() == null ||\n                    (ExteraConfig.getHidePhoneNumber() && user.id == UserConfig.getInstance(currentAccount).getClientUserId())) {\n                return false;\n            }\n",
      "            if (user == null || user.phone == null || user.phone.length() == 0 || getParentActivity() == null || SofntConfig.isStreamerMode() || com.sofnt.messenger.profile.localdata.NumberBook.get().primary(user.id) != null ||\n                    (ExteraConfig.getHidePhoneNumber() && user.id == UserConfig.getInstance(currentAccount).getClientUserId())) {\n                return false;\n            }\n", M)
patch(PA, "Uri.parse(\"tel:+\" + user.phone)", "Uri.parse(\"tel:+\" + sofntShownPhone(user))", M, count=1)
patch(PA, "android.content.ClipData.newPlainText(\"label\", \"+\" + user.phone)", "android.content.ClipData.newPlainText(\"label\", \"+\" + sofntShownPhone(user))", M, skip_if="sofntShownPhoneText(user)")
patch(PA, "            textToCopy = user.phone;\n", "            textToCopy = sofntShownPhone(user);\n", M, skip_if="textToCopy = sofntShownPhoneText(user)")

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

# top of the Settings tab: "phone . @username", also shows a number changed in SoFntGram (exteraGram's own "hide number" stays in force)
SA = J + "ui/SettingsActivity.java"
old_header = ('        if (user != null && !ExteraConfig.getHidePhoneNumber()) {\n            sb.append(PhoneFormat.getInstance().format("+" + user.phone));\n        }\n'
              '        final String username = UserObject.getPublicUsername(user);\n        if (username != null) {\n            if (!TextUtils.isEmpty(sb)) {\n                sb.append(" \u2022 ");\n            }\n            sb.append("@").append(username);\n        }\n')
new_header = ('        if (com.sofnt.messenger.profile.StreamerMask.active()) {\n'
              '            sb.append(com.sofnt.messenger.profile.StreamerMask.MASK).append(" \u2022 ").append(com.sofnt.messenger.profile.StreamerMask.MASK);\n'
              '        } else {\n'
              '            if (user != null && !ExteraConfig.getHidePhoneNumber()) {\n'
              '                com.sofnt.messenger.profile.DisplayResolver.Value sofntPhone = com.sofnt.messenger.profile.DisplayResolver.phone(user.id, true, user.phone);\n'
              '                sb.append(sofntPhone.isChanged() ? sofntPhone.text : PhoneFormat.getInstance().format("+" + user.phone));\n'
              '            }\n'
              '            final String username = UserObject.getPublicUsername(user);\n'
              '            if (username != null) {\n'
              '                if (!TextUtils.isEmpty(sb)) {\n'
              '                    sb.append(" \u2022 ");\n'
              '                }\n'
              '                sb.append("@").append(username);\n'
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

# app icons. exteraGram keeps every launcher icon as an activity-alias that is generated from appicons/icons.json and committed
# (AndroidManifest-appicons.xml + GeneratedAppIcons.java), and does not use LauncherIconController. We edit the generated files:
#   - the "default" icon becomes the colour SoFntGram icon, two black-and-white SoFntGram icons follow it
#   - exteraGram's own icon files that carry the same resource name as ours are removed (a .webp next to our .png is a duplicate resource)
GAI = "TMessagesProj/src/main/java/com/exteragram/messenger/appicons/GeneratedAppIcons.java"
default_old = ('AppIcon.of("default", "com.exteragram.messenger.DefaultIcon", "always", R.string.AppIconDefault, null, R.string.AppIconDefaultInfo, null, 0, "exteraGram", null, '
               'R.color.ic_background, true, R.mipmap.ic_launcher_foreground, R.drawable.ic_monochrome),\n')
default_new = ('AppIcon.of("default", "com.exteragram.messenger.DefaultIcon", "always", R.string.SofntIconDefault, null, 0, null, 0, "exteraGram", null, '
               'R.drawable.sofnt_icon_bg, false, R.mipmap.sofnt_icon_fg, R.mipmap.sofnt_icon_mono),\n'
               '            AppIcon.of("sofnt_mono", "com.exteragram.messenger.SofntMonoIcon", "always", R.string.SofntIconMono, null, 0, null, 0, "exteraGram", null, '
               'R.drawable.sofnt_mono_bg, false, R.mipmap.sofnt_mono_fg, 0),\n'
               '            AppIcon.of("sofnt_mono_light", "com.exteragram.messenger.SofntMonoLightIcon", "always", R.string.SofntIconMonoLight, null, 0, null, 0, "exteraGram", null, '
               'R.drawable.sofnt_mono_light_bg, false, R.mipmap.sofnt_mono_light_fg, 0),\n')
patch(GAI, default_old, default_new, "sofnt_mono_light")

# The debug build type takes <application android:icon> from config/debug/AndroidManifest.xml, which points at exteraGram's
# own beta icon (ic_launcher_beta). Point it at our launcher icon instead. Do NOT also set the icon in src/main:
# the manifest merger fails on two different values for the same attribute.
MF_DBG = "TMessagesProj/config/debug/AndroidManifest.xml"
md = read(MF_DBG)
md2 = (md.replace('android:icon="@mipmap/ic_launcher_beta"', 'android:icon="@mipmap/ic_launcher"')
         .replace('android:roundIcon="@mipmap/ic_launcher_beta"', 'android:roundIcon="@mipmap/ic_launcher_round"'))
if md2 == md and 'ic_launcher_beta' in md:
    raise SystemExit("prepare: could not patch the debug manifest icon")
write(MF_DBG, md2)
# the default launcher alias gets the same icon explicitly
MF_ICONS = "TMessagesProj/src/main/AndroidManifest-appicons.xml"
mi = read(MF_ICONS)
default_alias_old = ('android:name="com.exteragram.messenger.DefaultIcon"\n            android:enabled="true"\n            android:exported="true"\n')
if default_alias_old in mi and 'DefaultIcon"\n            android:enabled="true"\n            android:exported="true"\n            android:icon' not in mi:
    write(MF_ICONS, mi.replace(default_alias_old, default_alias_old + '            android:icon="@mipmap/ic_launcher"\n            android:roundIcon="@mipmap/ic_launcher_round"\n', 1))

MFI = "TMessagesProj/src/main/AndroidManifest-appicons.xml"
alias = ('        <activity-alias\n            android:name="com.exteragram.messenger.%s"\n            android:enabled="false"\n            android:exported="true"\n'
         '            android:icon="@mipmap/%s_launcher"\n            android:roundIcon="@mipmap/%s_launcher_round"\n'
         '            android:targetActivity="org.telegram.ui.LaunchActivity">\n\n'
         '            <intent-filter>\n                <action android:name="android.intent.action.MAIN" />\n\n'
         '                <category android:name="android.intent.category.LAUNCHER" />\n'
         '                <category android:name="android.intent.category.MULTIWINDOW_LAUNCHER" />\n            </intent-filter>\n\n'
         '            <meta-data\n                android:name="android.app.shortcuts"\n                android:resource="@xml/shortcuts" />\n        </activity-alias>\n\n')
mfi = read(MFI)
if "SofntMonoIcon" not in mfi:
    anchor = '        <activity-alias\n            android:name="com.exteragram.messenger.WinterIcon"'
    if mfi.count(anchor) != 1:
        sys.exit("prepare: WinterIcon alias not found in " + MFI)
    write(MFI, mfi.replace(anchor, alias % ("SofntMonoIcon", "sofnt_mono", "sofnt_mono") + alias % ("SofntMonoLightIcon", "sofnt_mono_light", "sofnt_mono_light") + anchor, 1))

# a launcher icon that was hidden by hide mode must not be brought back by exteraGram's own start-up check
AIC = "TMessagesProj/src/main/java/com/exteragram/messenger/appicons/AppIconController.java"
patch(AIC, "    public static void fixLauncherIconIfNeeded() {\n",
      "    public static void fixLauncherIconIfNeeded() {\n        if (com.sofnt.messenger.SofntConfig.getBoolean(com.sofnt.messenger.SofntKeys.HIDE_ICON_HIDDEN)) {\n            return;\n        }\n", "M", skip_if="SofntKeys.HIDE_ICON_HIDDEN")
# debug builds count as "beta" for exteraGram and would show its beta picture instead of the SoFntGram icon
AI = "TMessagesProj/src/main/java/com/exteragram/messenger/appicons/AppIcon.java"
ai = read(AI)
if "isDefault() && BuildVars.isBetaApp()" in ai:
    write(AI, ai.replace("isDefault() && BuildVars.isBetaApp()", "false"))

# our launcher icon files (default icon + its round version) live in res-appicons, next to exteraGram's: drop the same-named files of other types
RA = "TMessagesProj/src/main/res-appicons"
for dirpath, _, files in os.walk(RA):
    for f in files:
        stem, ext = os.path.splitext(f)
        if stem in ("ic_launcher", "ic_launcher_round") and ext in (".png", ".xml"):
            for other in files:
                if other != f and os.path.splitext(other)[0] == stem:
                    os.remove(os.path.join(dirpath, other))

# leftovers of the old layout (the launcher icons used to live in res/mipmap-*; unzip over an old checkout keeps them): duplicate resources otherwise
RM = "TMessagesProj/src/main/res"
if os.path.isdir(RM):
    for d in os.listdir(RM):
        if d.startswith("mipmap-"):
            for f in os.listdir(os.path.join(RM, d)):
                if os.path.splitext(f)[0] in ("ic_launcher", "ic_launcher_round"):
                    os.remove(os.path.join(RM, d, f))

# exteraGram checks its own releases channel: a SoFntGram build must not offer exteraGram's APK as its update
UU = "TMessagesProj/src/main/java/com/exteragram/messenger/updater/UpdaterUtils.java"
patch(UU, "    public static void getAppUpdate(Utilities.Callback2<TLRPC.TL_help_appUpdate, TLRPC.TL_error> callback) {\n",
      "    public static void getAppUpdate(Utilities.Callback2<TLRPC.TL_help_appUpdate, TLRPC.TL_error> callback) {\n"
      "        if (true) { // SoFntGram: no exteraGram updates\n            TLRPC.TL_error sofntError = new TLRPC.TL_error();\n            sofntError.text = \"NO_UPDATE_METADATA\";\n            callback.run(null, sofntError);\n            return;\n        }\n", "M", skip_if="SoFntGram: no exteraGram updates")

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
      "            gatherLinks(links, plainText, LinkifyPort.WEB_URL, new String[]{\"http://\", \"https://\", \"tg://\", \"tonsite://\"}, sUrlMatchFilter, internalOnly);\n        }\n        pruneOverlaps(links);\n",
      "            gatherLinks(links, plainText, LinkifyPort.WEB_URL, new String[]{\"http://\", \"https://\", \"tg://\", \"tonsite://\"}, sUrlMatchFilter, internalOnly);\n"
      "            java.util.regex.Matcher sofntGift = com.sofnt.messenger.gifts.app.SofntGiftLinks.PATTERN.matcher(plainText);\n"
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
# our gifts go right after the pinned Telegram ones (first when nothing is pinned), and are counted for the number of columns
patch(PGC,
      "            final int spanCount = Math.max(1, list == null || list.totalCount == 0 ? 3 : Math.min(3, list.totalCount));\n"
      "            if (list != null) {\n"
      "                int spanCountLeft = 3;\n"
      "                for (TL_stars.SavedStarGift userGift : list.gifts) {\n",
      "            final java.util.List<UItem> sofntItems = (parent.list == list && !isCollection) ? com.sofnt.messenger.ui.SofntGiftCellFactory.profileItems(parent.dialogId, currentAccount, () -> update(false)) : new java.util.ArrayList<UItem>();\n"
      "            final int sofntCount = sofntItems.size();\n"
      "            final int spanCount = Math.max(1, list == null || list.totalCount + sofntCount == 0 ? 3 : Math.min(3, list.totalCount + sofntCount));\n"
      "            if (list != null) {\n"
      "                int spanCountLeft = 3;\n"
      "                boolean sofntPlaced = false;\n"
      "                for (TL_stars.SavedStarGift userGift : list.gifts) {\n"
      "                    if (!sofntPlaced && !userGift.pinned_to_top) {\n"
      "                        sofntPlaced = true;\n"
      "                        items.addAll(sofntItems);\n"
      "                        spanCountLeft = 3 - (3 - spanCountLeft + sofntCount) % 3;\n"
      "                    }\n", "M", skip_if="sofntItems")
# nothing but pinned gifts (or no Telegram gifts at all): ours close the list
patch(PGC,
      "                if (list.loading || !list.endReached) {\n                    for (int i = 0; i < (spanCountLeft <= 0 ? 3 : spanCountLeft); ++i) {\n",
      "                if (!sofntPlaced) {\n"
      "                    items.addAll(sofntItems);\n"
      "                    spanCountLeft = 3 - (3 - spanCountLeft + sofntCount) % 3;\n"
      "                }\n"
      "                if (list.loading || !list.endReached) {\n                    for (int i = 0; i < (spanCountLeft <= 0 ? 3 : spanCountLeft); ++i) {\n", "M", skip_if="if (!sofntPlaced) {\n")
# a tap on one of them opens its sheet; Telegram's actions (pin, transfer...) must never reach a local copy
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
      "            }\n"
      "            if (item.object instanceof com.sofnt.messenger.ui.SofntGiftCellFactory.NftGift) {\n"
      "                if (!reordering) {\n"
      "                    com.sofnt.messenger.ui.SofntNftSheet.show(parent.fragment, parent.dialogId, (org.telegram.tgnet.tl.TL_stars.TL_starGiftUnique) ((TL_stars.SavedStarGift) item.object).gift, null, () -> update(false));\n"
      "                }\n"
      "                return;\n"
      "            }\n", "M", skip_if="SofntGiftSheet.showInstance")
patch(PGC,
      "            if (view instanceof GiftSheet.GiftCell && item.object instanceof TL_stars.SavedStarGift) {\n",
      "            if (item.object instanceof com.sofnt.messenger.ui.SofntGiftCellFactory.NftGift) return com.sofnt.messenger.ui.SofntNftSheet.options(parent.fragment, parent.dialogId, (TL_stars.TL_starGiftUnique) ((TL_stars.SavedStarGift) item.object).gift, () -> update(false));\n"
      "            if (view instanceof GiftSheet.GiftCell && item.object instanceof TL_stars.SavedStarGift) {\n", "M", skip_if="SofntNftSheet.options")

# ---------------------------------------------------------------- Telegram collectible gifts added by link (SofntNftSheet)
SGSH = J + "ui/Stars/StarGiftSheet.java"
patch(SGSH, "    private TL_stars.TL_starGiftUnique slugStarGift;\n",
      "    private TL_stars.TL_starGiftUnique slugStarGift;\n"
      "    // SoFntGram: not 0 = the page of a gift added by link; this user is shown as the owner\n"
      "    public long sofntHolderId;\n"
      "    public java.util.ArrayList<TLRPC.User> sofntUsers;\n"
      "    public Runnable sofntOnChanged;\n\n"
      "    private void sofntButton() {\n"
      "        final TL_stars.TL_starGiftUnique gift = getUniqueGift();\n"
      "        if (sofntHolderId != 0 && gift != null) {\n"
      "            com.sofnt.messenger.ui.SofntNftSheet.bindButton(this, button, currentAccount, sofntHolderId, gift, sofntUsers, sofntOnChanged);\n"
      "        }\n"
      "    }\n", "M", skip_if="sofntHolderId;")
patch(SGSH, "        this.resale = gift.resell_amount != null && !isMine(",
      "        this.resale = sofntHolderId == 0 && gift.resell_amount != null && !isMine(", "M")
patch(SGSH, "        if (resale) {\n            setButtonTextResale(gift);\n            button.setOnClickListener(v -> onBuyPressed());\n        }\n\n        if (firstSet) {\n",
      "        if (resale) {\n            setButtonTextResale(gift);\n            button.setOnClickListener(v -> onBuyPressed());\n        }\n        sofntButton();\n\n        if (firstSet) {\n", "M")
patch(SGSH, "        currentPage = new PageTransition(currentPage == null ? PAGE_INFO : currentPage.to, page, 0.0f);\n",
      "        currentPage = new PageTransition(currentPage == null ? PAGE_INFO : currentPage.to, page, 0.0f);\n"
      "        if (page == PAGE_INFO) {\n            sofntButton();\n        }\n", "M", skip_if="            sofntButton();\n        }\n")
patch(SGSH, ".addIf(giftUnique != null && giftUnique.offer_min_stars > 0,",
      ".addIf(sofntHolderId == 0 && giftUnique != null && giftUnique.offer_min_stars > 0,", "M")
# the owner row shows the holder of the profile
patch(SGSH, "        if (!refunded) {\n            if (gift.host_id != null) {\n",
      "        if (!refunded && sofntHolderId != 0) {\n"
      "            final long holder = sofntHolderId;\n"
      "            TableRow row = tableView.addRowUserWithEmojiStatus(getString(R.string.Gift2Owner), currentAccount, holder, () -> openProfile(holder));\n"
      "            ownerTextView = ((TableView.TableRowContent) row.getChildAt(1)).getChildAt(0);\n"
      "        } else if (!refunded) {\n            if (gift.host_id != null) {\n", "M")
# and below the attributes: the real owner (TON wallet or account) and how the gift got here
DETAILS = "        final TL_stars.starGiftAttributeOriginalDetails details = findAttribute(gift.attributes, TL_stars.starGiftAttributeOriginalDetails.class);\n        if (details != null) {\n"
patch(SGSH, DETAILS,
      "        if (sofntHolderId != 0) {\n"
      "            if (!TextUtils.isEmpty(gift.owner_address)) {\n"
      "                tableView.addWalletAddressRow(getString(R.string.SofntNftRealOwner), gift.owner_address, () -> {\n"
      "                    getBulletinFactory().createSimpleBulletin(R.raw.copy, getString(R.string.WalletAddressCopied)).show(false);\n"
      "                });\n"
      "            } else if (owner_id != 0) {\n"
      "                tableView.addRowUser(getString(R.string.SofntNftRealOwner), currentAccount, owner_id, () -> openProfile(owner_id));\n"
      "            } else if (gift.owner_name != null) {\n"
      "                tableView.addRow(getString(R.string.SofntNftRealOwner), gift.owner_name);\n"
      "            }\n"
      "            tableView.addFullRow(getString(R.string.SofntNftVia));\n"
      "        }\n" + DETAILS, "M", skip_if="R.string.SofntNftVia")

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
# profile header: tap the local status to reopen the normal status picker
patch(PA2,
      "                if (leftIcon == null && currentEncryptedChat == null && user.bot_verification_icon != 0) {\n",
      "                final Drawable sofntStatus = com.sofnt.messenger.gifts.app.SofntCollectibles.icon(currentAccount, user.self ? user.id : 0, nameTextView);\n"
      "                if (sofntStatus != null) {\n"
      "                    rightIconIsStatus = true;\n"
      "                    nameTextView.setRightDrawable(sofntStatus);\n"
      "                    nameTextViewRightDrawableContentDescription = LocaleController.getString(R.string.SofntGifts);\n"
      "                    nameTextView.setRightDrawableOnClick(v -> showStatusSelect());\n"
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
      "            final android.graphics.drawable.Drawable sofntStatus = com.sofnt.messenger.gifts.app.SofntCollectibles.icon(account, user == null || !user.self ? 0 : user.id, textView);\n"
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

# black and white filter (Design -> Color filter)
patch(LA, "com.sofnt.messenger.ping.SofntPing.onResume(this);\n",
      "com.sofnt.messenger.ping.SofntPing.onResume(this);\n        com.sofnt.messenger.filter.SofntColorFilter.install(this);\n", "M", skip_if="SofntColorFilter.install(")

# ping editor takes the back button first (FR-49)
patch(LA, "    public boolean onBackPressed(boolean invoked) {\n        if (FloatingDebugController.onBackPressed(invoked) || IconPickerController.onBackPressed(invoked)) {\n",
      "    public boolean onBackPressed(boolean invoked) {\n        if (com.sofnt.messenger.ping.SofntPing.onBack(invoked)) {\n            return false;\n        }\n        if (FloatingDebugController.onBackPressed(invoked) || IconPickerController.onBackPressed(invoked)) {\n",
      "M", skip_if="SofntPing.onBack(")

# ---------------------------------------------------------------- music connection (FR-48) and themes that follow rules and music (FR-20, FR-84)
# the OAuth return address (sofntgram://spotify-callback, sofntgram://yandex-callback) and the media-session reader
MFM = "TMessagesProj/src/main/AndroidManifest.xml"
mfm = read(MFM)
if "SofntOAuthActivity" not in mfm:
    music_manifest = (
        '    <!-- sofnt: login return address of Spotify and Yandex (FR-48) -->\n'
        '    <activity\n        android:name="com.sofnt.messenger.music.app.SofntOAuthActivity"\n        android:exported="true"\n'
        '        android:launchMode="singleTask"\n        android:excludeFromRecents="true"\n        android:noHistory="true"\n'
        '        android:theme="@android:style/Theme.Translucent.NoTitleBar">\n'
        '        <intent-filter>\n            <action android:name="android.intent.action.VIEW" />\n'
        '            <category android:name="android.intent.category.DEFAULT" />\n            <category android:name="android.intent.category.BROWSABLE" />\n'
        '            <data android:scheme="sofntgram" android:host="spotify-callback" />\n        </intent-filter>\n'
        '        <intent-filter>\n            <action android:name="android.intent.action.VIEW" />\n'
        '            <category android:name="android.intent.category.DEFAULT" />\n            <category android:name="android.intent.category.BROWSABLE" />\n'
        '            <data android:scheme="sofntgram" android:host="yandex-callback" />\n        </intent-filter>\n    </activity>\n\n'
        '    <!-- sofnt: reads what Spotify and Yandex Music play from the media sessions (needs notification access) -->\n'
        '    <service\n        android:name="com.sofnt.messenger.music.app.SofntMediaListener"\n        android:exported="true"\n'
        '        android:label="@string/exteraAppName"\n        android:permission="android.permission.BIND_NOTIFICATION_LISTENER_SERVICE">\n'
        '        <intent-filter>\n            <action android:name="android.service.notification.NotificationListenerService" />\n        </intent-filter>\n    </service>\n\n')
    head, sep, tail = mfm.rpartition("</application>")
    if not sep:
        sys.exit("prepare: no </application> in the manifest")
    write(MFM, head + music_manifest + "    " + sep + tail)

LA2 = J + "ui/LaunchActivity.java"
patch(LA2, "com.sofnt.messenger.filter.SofntColorFilter.install(this);\n",
      "com.sofnt.messenger.filter.SofntColorFilter.install(this);\n"
      "        com.sofnt.messenger.music.app.SofntMusicHub.onResume(this);\n"
      "        com.sofnt.messenger.ui.SofntThemeRuntime.onResume(this);\n", "M", skip_if="SofntMusicHub.onResume(this)")
patch(LA2, "com.sofnt.messenger.ping.SofntPing.onPause();\n",
      "com.sofnt.messenger.ping.SofntPing.onPause();\n"
      "        com.sofnt.messenger.music.app.SofntMusicHub.onPause();\n"
      "        com.sofnt.messenger.ui.SofntThemeRuntime.onPause();\n", "M", skip_if="SofntMusicHub.onPause()")

# ---------------------------------------------------------------- message bubble styles (FR-22)
patch(J + "ui/ActionBar/MessageDrawable.java",
      "        Rect bounds = getBounds();\n        if (!shouldRemoveMessageTail() && paintToUse == null && paint.getStyle() == Paint.Style.FILL",
      "        Rect bounds = getBounds();\n"
      "        if ((paintToUse == null || paintToUse.getStyle() == Paint.Style.FILL) && !renderingBackgroundCache\n"
      "                && overrideRoundRadius == 0 && overrideRounding <= 0 && overrideColor == null\n"
      "                && com.sofnt.messenger.bubbles.SofntBubbleStyles.draw(canvas, bounds, isOut,\n"
      "                currentType == TYPE_TEXT || currentType == TYPE_MEDIA || currentType == TYPE_PREVIEW,\n"
      "                currentType == TYPE_MEDIA || shouldRemoveMessageTail(),\n"
      "                (gradientShader != null || (paintToUse != null && paintToUse.getShader() != null)) ? currentColor : (paintToUse != null ? paintToUse : paint).getColor(),\n"
      "                alpha * colorAlpha / 255)) {\n            return;\n        }\n"
      "        if (!shouldRemoveMessageTail() && paintToUse == null && paint.getStyle() == Paint.Style.FILL",
      "M", skip_if="SofntBubbleStyles.draw(")

# ---------------------------------------------------------------- own fonts (FR-21) and chat background parallax (FR-24)
exec(compile(read(os.path.join(here, "hooks_fonts_parallax.py")), "hooks_fonts_parallax.py", "exec"))
exec(compile(read(os.path.join(here, "hooks_scene3d.py")), "hooks_scene3d.py", "exec"))

# ---------------------------------------------------------------- interface animations (FR-23): typing indicator, .fntanim, "Apply?" window
exec(compile(read(os.path.join(here, "hooks_anim.py")), "hooks_anim.py", "exec"))

import appearance
appearance.install(J, patch)

import profile_gifts
profile_gifts.install(J, patch)
import profile_decor
profile_decor.install(J, patch)
import look_hooks
look_hooks.install(J)
import profile_header
profile_header.install(J)

for event, method in (("Resume", "start"), ("Pause", "stop")):
    anchor = "        com.sofnt.messenger.ui.SofntThemeRuntime.on" + event + ("(this);\n" if event == "Resume" else "();\n")
    patch(LA2, anchor, anchor + "        com.sofnt.messenger.ui.ContactLog." + method + "();\n", "ContactLog")

# Virtual identifiers open the local sheet. Never send them to the dialer.
anchor = "        DisplayResolver.Value v = DisplayResolver.phone(user.id, own, user.phone);\n"
patch(PA, anchor, anchor + """        if (own && ExteraConfig.getHidePhoneNumber()) return true;
        if (v.isChanged() && (com.sofnt.messenger.profile.localdata.NumberBook.get().primary(user.id) != null ||
                (TextUtils.isEmpty(user.phone) && v.text.equals(com.sofnt.messenger.profile.localdata.NumberBook.get().firstBound(user.id))))) {
            com.sofnt.messenger.ui.NumberSheet.open(this, user.id);
            return true;
        }
""", "NumberSheet")


# ---------------------------------------------------------------- Gift Sandbox: isolated process for skin modules (Gift API 1.0)
AL = J + "messenger/ApplicationLoader.java"
patch(AL, "        super.attachBaseContext(base);\n",
      "        super.attachBaseContext(base);\n        if (com.sofnt.messenger.gifts.wasm.app.SofntWasmService.isSandboxProcess()) return;\n",
      "M", skip_if="SofntWasmService.isSandboxProcess()) return;\n        com")
patch(AL, "        super.onCreate();\n        if (AppProcess.isPluginAnalyzer()) {",
      "        super.onCreate();\n        if (com.sofnt.messenger.gifts.wasm.app.SofntWasmService.isSandboxProcess()) {\n            return;\n        }\n        if (AppProcess.isPluginAnalyzer()) {",
      "M")

# FR-43: the short overlay is shared by taps, incoming reactions and the
# landing phase of a long reaction. Use the current cell, never a recycled one.
rx = J + "ui/Components/Reactions/ReactionsEffectOverlay.java"
anchor = "        windowView = new FrameLayout(context) {"
patch(rx, anchor, anchor + """
            private final com.sofnt.messenger.ui.ReactionBurst sofntBurst =
                    animationType == SHORT_ANIMATION && !isStories && chatActivity != null
                    && !visibleReaction.isStar && !visibleReaction.isEffect
                    && LiteMode.isEnabled(LiteMode.FLAG_ANIMATED_EMOJI_CHAT)
                    && LiteMode.isEnabled(LiteMode.FLAG_ANIMATED_EMOJI_REACTIONS)
                    && LiteMode.isEnabled(LiteMode.FLAG_PARTICLES)
                    ? com.sofnt.messenger.ui.ReactionBurst.create() : null;
""", "FR43")
anchor = "                View drawingCell;"
patch(rx, anchor, anchor + """
                ReactionsLayoutInBubble.ReactionButton sofntTarget = null;""", "FR43")
anchor = "                        toX += reactionButton.drawingImageRect.left;"
patch(rx, anchor, """                        sofntTarget = reactionButton;
""" + anchor, "FR43")
anchor = "                super.dispatchDraw(canvas);\n\n                if ((animationType == SHORT_ANIMATION"
patch(rx, anchor, """                super.dispatchDraw(canvas);
                if (sofntBurst != null && sofntTarget != null && !sofntTarget.isTag
                        && sofntTarget.drawingImageRect.right != 0) {
                    sofntBurst.draw(canvas, toX + toH * .5f, toY + toH * .5f,
                            sofntTarget.animatedEmojiDrawable == null ? sofntTarget.imageReceiver
                                    : sofntTarget.animatedEmojiDrawable.getImageReceiver(),
                            sofntTarget.lastDrawnTextColor);
                }

                if ((animationType == SHORT_ANIMATION""", "FR43")

# Keep the isolated manifest step last for svg_manifest_test.py.
MFG = "TMessagesProj/src/main/AndroidManifest.xml"
for service, process in (("SofntWasmService", "sofntwasm"), ("SofntSvgService", "sofntsvg")):
    mfg = read(MFG)
    name = "com.sofnt.messenger.gifts.wasm.app." + service
    if name in mfg:
        continue
    head, sep, tail = mfg.rpartition("</application>")
    if not sep:
        sys.exit("prepare: no </application> in the manifest")
    write(MFG, head + f'''    <service
        android:name="{name}"
        android:exported="false"
        android:isolatedProcess="true"
        android:process=":{process}" />

    ''' + sep + tail)

print("prepare: done")
