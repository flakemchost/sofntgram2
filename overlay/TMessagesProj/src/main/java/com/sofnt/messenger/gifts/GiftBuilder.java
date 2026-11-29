package com.sofnt.messenger.gifts;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Turns a draft into a real gift: checks everything, makes the ids, the folder layout and the numbers.
 * Nothing is saved here, the result goes to LocalGiftRepository.writeGift.
 */
public final class GiftBuilder {
    private GiftBuilder() {}

    public static final class Built {
        public final Gift gift;
        public final Map<String, SkinInfo> infos;
        public final NumberTable numbers;
        public final Map<String, byte[]> files;
        public final List<String> errors;

        Built(Gift gift, Map<String, SkinInfo> infos, NumberTable numbers, Map<String, byte[]> files, List<String> errors) {
            this.gift = gift;
            this.infos = infos;
            this.numbers = numbers;
            this.files = files;
            this.errors = errors;
        }

        public boolean ok() {
            return errors.isEmpty();
        }
    }

    /**
     * @param takenGiftIds ids of gifts that exist already (the new id gets -2, -3, ... when needed)
     * @param nowSeconds   creation time, unix seconds
     * @param seed         seed of the first shuffle of the numbers
     */
    public static Built build(GiftDraft d, Set<String> takenGiftIds, GiftImages.ImageProbe probe, long nowSeconds, long seed) {
        List<String> errors = new ArrayList<>();
        if (!GiftText.isValidName(d.name)) errors.add("gift_name_invalid");
        if (d.authorId <= 0) errors.add("author_invalid");
        if (d.skins.isEmpty()) errors.add("skins_empty");
        if (d.colors.isEmpty()) errors.add("colors_empty");
        if (d.patterns.isEmpty()) errors.add("patterns_empty");
        if (!d.supporter && d.skins.size() > GiftLimits.MAX_SKINS_REGULAR) errors.add("skins_limit_for_regular_users");
        if (!errors.isEmpty()) {
            return new Built(null, null, null, null, errors);
        }

        Gift g = new Gift();
        g.id = GiftSlug.unique(GiftSlug.fromName(d.name), takenGiftIds);
        g.name = d.name;
        g.authorId = d.authorId;
        g.createdAt = nowSeconds;
        g.updatedAt = nowSeconds;
        g.status = Gift.STATUS_PUBLISHED;

        Map<String, SkinInfo> infos = new LinkedHashMap<>();
        Map<String, byte[]> files = new LinkedHashMap<>();

        Set<String> ids = new HashSet<>();
        for (int i = 0; i < d.skins.size(); i++) {
            GiftDraft.Skin s = d.skins.get(i);
            String id = GiftSlug.unique(GiftSlug.part(s.name), ids);
            ids.add(id);
            boolean gif = GiftImages.isGif(s.data);
            String problem = GiftImages.check(s.data, gif, GiftLimits.CARD_SIDE_MAX_PX, false,
                    gif ? GiftLimits.CARD_GIF_MAX_BYTES : GiftLimits.CARD_PNG_MAX_BYTES, probe);
            if (problem != null) {
                errors.add(problem + ": " + s.name);
                continue;
            }
            String cardFile = gif ? "card.gif" : "card.png";
            g.skins.add(new Gift.SkinEntry(id, s.name, id));
            infos.put(id, new SkinInfo(id, s.name, i == 0, cardFile, gif ? SkinInfo.TYPE_ANIMATION : SkinInfo.TYPE_IMAGE));
            files.put(id + "/" + cardFile, s.data);
        }

        ids.clear();
        for (GiftDraft.ColorOption c : d.colors) {
            String id = GiftSlug.unique(GiftSlug.part(c.name), ids);
            ids.add(id);
            g.colors.add(new Gift.ColorEntry(id, c.name, c.r, c.g, c.b));
        }

        ids.clear();
        for (GiftDraft.PatternOption p : d.patterns) {
            String id = GiftSlug.unique(GiftSlug.part(p.name), ids);
            ids.add(id);
            if (p.data == null) {
                g.patterns.add(new Gift.PatternEntry(id, p.name, null));
                continue;
            }
            String problem = GiftImages.check(p.data, false, GiftLimits.PATTERN_SIDE_MAX_PX, true, GiftLimits.PATTERN_MAX_BYTES, probe);
            if (problem != null) {
                errors.add(problem + ": " + p.name);
                continue;
            }
            String file = "patterns/" + id + ".png";
            g.patterns.add(new Gift.PatternEntry(id, p.name, file));
            files.put(file, p.data);
        }

        if (errors.isEmpty()) {
            errors.addAll(GiftValidator.validate(g, infos, d.supporter));
        }
        if (!errors.isEmpty()) {
            return new Built(null, null, null, null, errors);
        }
        return new Built(g, infos, GiftNumbering.create(g, seed), files, errors);
    }
}
