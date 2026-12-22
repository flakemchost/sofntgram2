"""Profile hooks for the exteraGram revision pinned in build.yml."""
def install(root, patch):
    profile = root + 'ui/ProfileActivity.java'
    picker = root + 'ui/SelectAnimatedEmojiDialog.java'
    pins = root + 'ui/Stars/ProfileGiftsView.java'
    controller = root + 'messenger/MessagesController.java'
    def edit(path, old, new, count=1):
        patch(path, old, new, "M", count=count)

    # A real status transition (including "clear") always takes precedence over the local overlay.
    edit(controller, '            TL_account.updateEmojiStatus req = new TL_account.updateEmojiStatus();',
         '''            com.sofnt.messenger.gifts.app.SofntGiftStatus.clear(currentAccount, getUserConfig().getClientUserId(), null);
            TL_account.updateEmojiStatus req = new TL_account.updateEmojiStatus();''')
    edit(profile, '            peerColor = MessagesController.PeerColor.fromCollectible(user.emoji_status);',
         '''            final TLRPC.TL_emojiStatusCollectible sofntPalette = user.self ? com.sofnt.messenger.gifts.app.SofntGiftStatus.palette(user.id) : null;
            final boolean sofntWorn = user.self && com.sofnt.messenger.gifts.app.SofntGiftStatus.has(user.id);
            peerColor = MessagesController.PeerColor.fromCollectible(sofntWorn ? sofntPalette : user.emoji_status);''')
    edit(profile, '                topView.setBackgroundEmojiId(UserObject.getProfileEmojiId(user),',
         '''                topView.setSofntPattern(sofntWorn ? com.sofnt.messenger.gifts.app.SofntGiftStatus.card(user.id) : null);
                if (sofntWorn) {
                    topView.setBackgroundEmojiId(sofntPalette == null ? 0 : sofntPalette.pattern_document_id, true, true);
                } else topView.setBackgroundEmojiId(UserObject.getProfileEmojiId(user),''')
    edit(profile, '            setCollectibleGiftStatus(!SupporterBadgeHint.hasNumber(user)',
         '            setCollectibleGiftStatus(sofntWorn ? null : !SupporterBadgeHint.hasNumber(user)')
    edit(profile, '        private boolean emojiIsCollectible;', '''        private boolean emojiIsCollectible;
        private java.io.File sofntFile;
        private Drawable sofntPattern;
        public void setSofntPattern(com.sofnt.messenger.gifts.app.GiftCardData card) {
            java.io.File file = card == null ? null : card.pattern;
            if (file == sofntFile) return;
            sofntFile = file;
            sofntPattern = null;
            if (file != null) com.sofnt.messenger.gifts.app.GiftBitmaps.load(file, 128, bitmap -> {
                if (file != sofntFile || bitmap == null) return;
                sofntPattern = new android.graphics.drawable.BitmapDrawable(getResources(), bitmap);
                sofntPattern.setTint(emojiColor);
                invalidate();
            });
            invalidate();
        }''')
    edit(profile, '                if (hasEmoji && !capturing) {',
         '                if ((sofntPattern != null || hasEmoji) && !capturing) {')
    edit(profile, 'final float loadedScale = emojiLoadedT.set(isEmojiLoaded());',
         'final float loadedScale = emojiLoadedT.set(sofntPattern != null || isEmojiLoaded());')
    edit(profile, 'StarGiftPatterns.drawProfileAnimatedPattern(canvas, emoji,',
         'StarGiftPatterns.drawProfileAnimatedPattern(canvas, sofntPattern != null ? sofntPattern : emoji,')
    edit(profile, '        giftsView = new ProfileGiftsView(context, currentAccount, getDialogId(), avatarContainer, avatarImage, resourcesProvider);',
         '''        giftsView = new ProfileGiftsView(context, currentAccount, getDialogId(), avatarContainer, avatarImage, resourcesProvider);
        giftsView.sofntOwner = this;''')

    edit(profile, '                if (infoChanged) {\n                    updateProfileData(true);',
         """                if (infoChanged) {
                    if ((mask & MessagesController.UPDATE_MASK_EMOJI_STATUS) != 0 && giftsView != null) giftsView.update();
                    updateProfileData(true);""")
    edit(profile, '                if (badge != null && (rightDrawable1 == badgeDrawable || rightDrawable2 == badgeDrawable)) {\n                    final SimpleTextView badgeTextView = nameTextView;',
         '                if (!sofntWorn && badge != null && (rightDrawable1 == badgeDrawable || rightDrawable2 == badgeDrawable)) {\n                    final SimpleTextView badgeTextView = nameTextView;')
    edit(picker, '    public void setSelected(Long documentId) {', """    public void setSelected(Long documentId) {
        if (!badgePicker && (type == TYPE_EMOJI_STATUS || type == TYPE_EMOJI_STATUS_TOP)
                && com.sofnt.messenger.gifts.app.SofntGiftStatus.has(getDialogId())) {
            selectedDocumentIds.clear();
            return;
        }""")

    # Separate cell type: never pass local entries to Telegram's click or long-press callbacks.
    edit(picker, '    private int giftsStartRow;', '''    private int giftsStartRow;
    private int sofntStart = -1;
    private java.util.List<com.sofnt.messenger.gifts.app.SofntCollectibles.Entry> sofntEntries = java.util.Collections.emptyList();
    private int giftRows() {
        int size = gifts.size() + sofntEntries.size();
        return size == 0 ? 0 : 1 + size;
    }''')
    edit(picker, '            if (!uniqueGifts.isEmpty()) {', '''            sofntEntries = java.util.Collections.emptyList();
            if (type == TYPE_EMOJI_STATUS || type == TYPE_EMOJI_STATUS_TOP) {
                sofntEntries = com.sofnt.messenger.gifts.app.SofntCollectibles.entries(currentAccount, getDialogId(),
                        () -> updateRows(true, false));
                if (com.sofnt.messenger.gifts.app.SofntGiftStatus.has(getDialogId())) selectedDocumentIds.clear();
            }
            if (!uniqueGifts.isEmpty() || !sofntEntries.isEmpty()) {''')
    edit(picker, '                giftsEndRow = totalCount;', '''                sofntStart = totalCount;
                for (com.sofnt.messenger.gifts.app.SofntCollectibles.Entry entry : sofntEntries) {
                    rowHashCodes.add(0x534f460000000000L + entry.key.hashCode());
                    totalCount++;
                }
                giftsEndRow = totalCount;''')
    edit(picker, '- (gifts.isEmpty() ? 0 : 1 + gifts.size())', '- giftRows()', 3)
    edit(picker, '        public static final int VIEW_TYPE_TOPIC_ICON = 8;',
         '        public static final int VIEW_TYPE_TOPIC_ICON = 8;\n        private static final int VIEW_TYPE_SOFNT = 42;')
    edit(picker, '                    viewType == VIEW_TYPE_TOPIC_ICON\n',
         '                    viewType == VIEW_TYPE_SOFNT || viewType == VIEW_TYPE_TOPIC_ICON\n')
    edit(picker, '            } else if ((position >= giftsStartRow && position < giftsEndRow)) {',
         '''            } else if (sofntStart >= 0 && position >= sofntStart && position < giftsEndRow) {
                return VIEW_TYPE_SOFNT;
            } else if ((position >= giftsStartRow && position < giftsEndRow)) {''')
    edit(picker, '            } else if (viewType == VIEW_TYPE_EMOJI || viewType == VIEW_TYPE_REACTION || viewType == VIEW_TYPE_TOPIC_ICON) {',
         '''            } else if (viewType == VIEW_TYPE_SOFNT) {
                view = new com.sofnt.messenger.ui.SofntCollectibleIcon(getContext());
            } else if (viewType == VIEW_TYPE_EMOJI || viewType == VIEW_TYPE_REACTION || viewType == VIEW_TYPE_TOPIC_ICON) {''')
    edit(picker, '            if (viewType == VIEW_TYPE_TOPIC_ICON) {\n                ImageViewEmoji imageView = (ImageViewEmoji) holder.itemView;',
         '''            if (viewType == VIEW_TYPE_SOFNT) {
                holder.itemView.setScaleX(1);
                holder.itemView.setScaleY(1);
                ((com.sofnt.messenger.ui.SofntCollectibleIcon) holder.itemView).bind(currentAccount, sofntEntries.get(position - sofntStart), false);
                return;
            }
            if (viewType == VIEW_TYPE_TOPIC_ICON) {
                ImageViewEmoji imageView = (ImageViewEmoji) holder.itemView;''')
    click = '        RecyclerListView.OnItemClickListener onItemClick = (view, position) -> {'
    edit(picker, click, click + '''
            if (view instanceof com.sofnt.messenger.ui.SofntCollectibleIcon) {
                ((com.sofnt.messenger.ui.SofntCollectibleIcon) view).choose(currentAccount);
                if (dismiss != null) dismiss.run();
                return;
            }''')

    # Reuse the original six positions, collapse interpolation, particles and hit testing.
    edit(pins, 'public class ProfileGiftsView extends View implements NotificationCenter.NotificationCenterDelegate {',
         '''public class ProfileGiftsView extends android.widget.FrameLayout implements NotificationCenter.NotificationCenterDelegate {
    public ProfileActivity sofntOwner;

    private void syncIcons() {
        int visibility = expandProgress >= 1f || collapseProgress <= 0f ? INVISIBLE : VISIBLE;
        for (int i = 0; i < getChildCount(); i++) getChildAt(i).setVisibility(visibility);
    }''')
    for line in ['this.expandProgress = progress;', 'this.collapseProgress = newProgress;']:
        edit(pins, line, line + '\n            syncIcons();')
    edit(pins, '        public Gift(TL_stars.TL_starGiftUnique gift) {', '''        public com.sofnt.messenger.gifts.app.SofntCollectibles.Entry local;
        public com.sofnt.messenger.ui.SofntCollectibleIcon icon;

        public Gift(com.sofnt.messenger.gifts.app.SofntCollectibles.Entry entry) {
            local = entry;
            id = 0;
            document = null;
            documentId = 0;
            slug = null;
            color = 0xff000000 | (entry.card != null ? entry.card.rgb :
                    MessagesController.emojiStatusCollectibleFromGift(entry.linked).center_color);
            initParticles();
        }

        public Gift(TL_stars.TL_starGiftUnique gift) {''')
    edit(pins, 'return b != null && b.id == id;', '''return b != null && (local == null ? b.local == null && b.id == id :
                    b.local != null && local.key.equals(b.local.key) && local.card == b.local.card && local.linked == b.local.linked);''')
    edit(pins, 'oldGifts.get(j).id == g.id', 'oldGifts.get(j).equals(g)')
    edit(pins, 'gifts.get(j).id == g.id', 'gifts.get(j).equals(g)')
    edit(pins, '            gradient = b.gradient;', '            icon = b.icon;\n            gradient = b.gradient;')
    edit(pins, '        if (emojiStatus instanceof TLRPC.TL_emojiStatusCollectible) {',
         '        if (emojiStatus instanceof TLRPC.TL_emojiStatusCollectible && (dialogId <= 0 || !com.sofnt.messenger.gifts.app.SofntGiftStatus.has(dialogId))) {')
    edit(pins, '        boolean changed = false;', '''        for (com.sofnt.messenger.gifts.app.SofntCollectibles.Entry e :
                com.sofnt.messenger.gifts.app.SofntCollectibles.entries(currentAccount, dialogId, () -> {
                    if (isAttachedToWindow()) update();
                })) {
            if (gifts.size() >= maxCount) break;
            if (com.sofnt.messenger.gifts.app.SofntCollectibles.pinned(dialogId, e.key)
                    && (e.linked == null || !giftIds.contains(e.linked.id))) {
                gifts.add(new Gift(e));
            }
        }
        boolean changed = false;''')
    edit(pins, '                if (g.document != null) {', '''                if (g.local != null) {
                    g.icon = new com.sofnt.messenger.ui.SofntCollectibleIcon(getContext());
                    g.icon.bind(currentAccount, g.local, true);
                    addView(g.icon, new android.widget.FrameLayout.LayoutParams(dp(29), dp(29)));
                } else if (g.document != null) {''')
    for obj, action in [('gift','addView'), ('gift','removeView'), ('g','addView'), ('g','removeView')]:
        line = obj + '.emojiDrawable.' + action + '(this);'
        replacement = 'if (' + obj + '.emojiDrawable != null) ' + line
        if obj == 'g' and action == 'removeView':
            replacement += '\n                if (g.icon != null) removeView(g.icon);'
        edit(pins, line, replacement)
    edit(pins, '        if (changed)\n            invalidate();', '        syncIcons();\n        if (changed)\n            invalidate();')
    edit(pins, '            if (emojiDrawable != null) {', '''            if (icon != null && icon.getWidth() > 0) {
                canvas.translate(-icon.getWidth() / 2f, -icon.getHeight() / 2f);
                int layer = canvas.saveLayerAlpha(0, 0, icon.getWidth(), icon.getHeight(), (int) (255 * alpha));
                icon.draw(canvas);
                canvas.restoreToCount(layer);
                ProfileGiftsView.this.postInvalidateDelayed(40);
            } else if (emojiDrawable != null) {''')
    edit(pins, '            gift.draw(canvas, gx, gy, scale, 0, alpha, 1f);', '''            if (gift.local != null) gy += dp(2) * (float) Math.sin(android.os.SystemClock.uptimeMillis() * .002 + gift.position);
            gift.draw(canvas, gx, gy, scale, 0, alpha, 1f);''')
    edit(pins, '    public void onGiftClick(Gift gift) {', '''    public void onGiftClick(Gift gift) {
        if (gift.local != null) {
            if (sofntOwner == null) return;
            if (gift.local.card != null) {
                com.sofnt.messenger.ui.SofntGiftSheet.showInstance(sofntOwner, gift.local.card.instance, this::update);
            } else {
                com.sofnt.messenger.ui.SofntNftSheet.show(sofntOwner, dialogId, gift.local.linked, null, this::update);
            }
            return;
        }''')

    # The real gift worn underneath a local status must be selectable again.
    sheet = root + 'ui/Stars/StarGiftSheet.java'
    original = '''    public static boolean isWorn(int currentAccount, TL_stars.TL_starGiftUnique gift) {
        if (gift == null) return false;
        final long dialogId = gift.owner_id != null ? DialogObject.getPeerDialogId(gift.owner_id) : DialogObject.getPeerDialogId(gift.host_id);'''
    edit(sheet, original, original + '''
        if (dialogId > 0 && dialogId == UserConfig.getInstance(currentAccount).getClientUserId()
                && com.sofnt.messenger.gifts.app.SofntGiftStatus.has(dialogId)) return false;''')
    for method in ['    private void onWearPressed(View v) {', '    public void toggleWear(boolean checkedLevel) {']:
        edit(sheet, method, method + '''
        if (sofntHolderId != 0) {
            com.sofnt.messenger.ui.SofntNftSheet.localWear(this, currentAccount, sofntHolderId, getUniqueGift());
            return;
        }''')
