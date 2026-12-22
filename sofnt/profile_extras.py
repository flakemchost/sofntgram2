"""Add self-only rows to the same settings group as sofntRow."""
def install(path, patch):
    def before(anchor, code):
        patch(path, anchor, code + anchor, "sofntExtras")

    before("    private int chatRow;\n", """    private int sofntExtraStart = -1;
    private java.util.List<com.sofnt.messenger.profile.ProfileExtras> sofntExtras = java.util.Collections.emptyList();

    private boolean isSofntExtra(int index) {
        return sofntExtraStart >= 0 && index >= sofntExtraStart && index - sofntExtraStart < sofntExtras.size();
    }

""")
    before("        chatRow = -1;\n", """        sofntExtraStart = -1;
        sofntExtras = java.util.Collections.emptyList();
""")
    phone = "boolean hasPhone = user != null && (!TextUtils.isEmpty(user.phone) || !TextUtils.isEmpty(vcardPhone) || DisplayResolver.hasChangedPhone(user.id, user.id == UserConfig.getInstance(currentAccount).getClientUserId()));"
    patch(path, phone, phone + """
                if (sofntExtraStart < 0 && userId > 0 && userId == UserConfig.getInstance(currentAccount).getClientUserId()) {
                    sofntExtras = com.sofnt.messenger.ui.SofntProfileExtras.rows(ProfileActivity.this);
                    sofntExtraStart = rowCount;
                    rowCount += sofntExtras.size();
                }
""", "sofntExtras")
    # Keep the existing contiguous prepare.py anchors intact on repeated runs.
    anchor = "                settingsSectionRow2 = rowCount++;\n                exteraRow = rowCount++;\n                sofntRow = rowCount++;\n                chatRow = rowCount++;\n"
    patch(path, anchor, anchor + """                if (sofntExtraStart < 0 && (userId == 0 || userId == UserConfig.getInstance(currentAccount).getClientUserId())) {
                    sofntExtras = com.sofnt.messenger.ui.SofntProfileExtras.rows(ProfileActivity.this);
                    sofntExtraStart = rowCount;
                    rowCount += sofntExtras.size();
                }
""", "sofntExtras")
    before("            } else if (position == sofntRow) {\n                presentFragment", """            } else if (isSofntExtra(position)) {
                com.sofnt.messenger.ui.SofntProfileExtras.tap(ProfileActivity.this, sofntExtras.get(position - sofntExtraStart));
""")
    before("                    } else if (position == sofntRow) {\n                        textCell.", """                    } else if (isSofntExtra(position)) {
                        com.sofnt.messenger.profile.ProfileExtras extra = sofntExtras.get(position - sofntExtraStart);
                        textCell.setTextAndIcon((extra.url == null ? "◆  " : "↗  ") + extra.label, R.drawable.sofnt_settings_letters, true);
""")
    for first in ("versionRow", "languageRow"):
        before("position == " + first + " || position == dataRow || position == chatRow || position == sofntRow ||",
               "isSofntExtra(position) || ")
    anchor = "            put(++pointer, sofntRow, sparseIntArray);\n            put(++pointer, chatRow, sparseIntArray);\n"
    patch(path, anchor, anchor + """            for (int slot = 0; slot < 2 * com.sofnt.messenger.profile.ProfileExtras.LIMIT; slot++) {
                put(++pointer, slot < sofntExtras.size() ? sofntExtraStart + slot : -1, sparseIntArray);
            }
""", "sofntExtras")
