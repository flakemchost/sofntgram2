"""FR-12/13. Keep the profile and gift hooks intact across repeated builds."""
def install(root, patch):
    path = root + 'ui/ProfileActivity.java'
    refresh = '    private void sofntRefresh() {\n'
    bind = 'sofntDecor.bind(this, userId, getDialogId(), avatarImage, topView)'
    patch(path, refresh,
          '    private final com.sofnt.messenger.ui.ProfileDecor sofntDecor = new com.sofnt.messenger.ui.ProfileDecor();\n'
          + refresh + '        ' + bind + ';\n', 'sofntDecor')
    # Wait until the profile has created both the avatar and the header.
    anchor = '        giftsView.sofntOwner = this;'
    patch(path, anchor, anchor + '\n        giftsView.post(() -> ' + bind + ');', 'sofntDecor')
