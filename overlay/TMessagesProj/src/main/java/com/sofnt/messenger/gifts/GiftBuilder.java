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
 *  - build():   a new gift.
 *  - rebuild(): an edited gift. Skins, colors and patterns that already existed keep their ids, so the copies that people
 *               have still point at them; new ones get new ids. The numbering is brought up to date, not made again.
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
     * A new gift.
     * @param takenGiftIds ids of gifts that exist already (the new id gets -2, -3, ... when needed)
     * @param nowSeconds   creation time, unix seconds
     * @param seed         seed of the first shuffle of the numbers
     */
    public static Built build(GiftDraft d, Set<String> takenGiftIds, GiftImages.ImageProbe probe, long nowSeconds, long seed) {
        return run(d, null, null, takenGiftIds, probe, nowSeconds, seed);
    }

    /**
     * An existing gift after the author changed it.
     * @param oldNumbers the numbering the gift had, it is updated for the new lists
     */
    public static Built rebuild(Gift existing, NumberTable oldNumbers, GiftDraft d, GiftImages.ImageProbe probe, long nowSeconds, long seed) {
        return run(d, existing, oldNumbers, null, probe, nowSeconds, seed);
    }

    private static Built run(GiftDraft d, Gift existing, NumberTable oldNumbers, Set<String> takenGiftIds,
                             GiftImages.ImageProbe probe, long nowSeconds, long seed) {
        List<String> errors = new ArrayList<>();
        final long authorId = existing != null ? existing.authorId : d.authorId;
        if (!GiftText.isValidName(d.name)) errors.add("gift_name_invalid");
        if (authorId <= 0) errors.add("author_invalid");
        if (d.skins.isEmpty()) errors.add("skins_empty");
        if (d.colors.isEmpty()) errors.add("colors_empty");
        if (d.patterns.isEmpty()) errors.add("patterns_empty");
        if (!d.supporter && d.skins.size() > GiftLimits.MAX_SKINS_REGULAR) errors.add("skins_limit_for_regular_users");
        if (!errors.isEmpty()) {
            return new Built(null, null, null, null, errors);
        }

        Gift g = new Gift();
        if (existing == null) {
            g.id = GiftSlug.unique(GiftSlug.fromName(d.name), takenGiftIds);
            g.createdAt = nowSeconds;
            g.status = Gift.STATUS_PUBLISHED;
        } else {
            g.id = existing.id;
            g.createdAt = existing.createdAt;
            g.status = existing.status;
        }
        g.name = d.name;
        g.authorId = authorId;
        g.updatedAt = Math.max(nowSeconds, g.createdAt);

        Map<String, SkinInfo> infos = new LinkedHashMap<>();
        Map<String, byte[]> files = new LinkedHashMap<>();

        List<String> names = new ArrayList<>();
        List<String> given = new ArrayList<>();
        for (GiftDraft.Skin s : d.skins) {
            names.add(s.name);
            given.add(s.id);
        }
        List<String> skinIds = assignIds(names, given, "skin", errors);
        for (int i = 0; i < d.skins.size(); i++) {
            GiftDraft.Skin s = d.skins.get(i);
            String id = skinIds.get(i);
            String problem = GiftMedia.check(s.data);
            if (problem != null) {
                errors.add(problem + ": " + s.name);
                continue;
            }
            GiftMedia.Info media = GiftMedia.analyze(s.data);
            String cardFile = "card." + media.type.ext;
            g.skins.add(new Gift.SkinEntry(id, s.name, id));
            infos.put(id, new SkinInfo(id, s.name, i == 0, cardFile, GiftMedia.cardType(media), s.extras));
            for (Map.Entry<String, byte[]> x : s.extraFiles.entrySet()) {
                files.put(id + "/" + x.getKey(), x.getValue());
            }
            files.put(id + "/" + cardFile, s.data);
        }

        names.clear();
        given.clear();
        for (GiftDraft.ColorOption c : d.colors) {
            names.add(c.name);
            given.add(c.id);
        }
        List<String> colorIds = assignIds(names, given, "color", errors);
        for (int i = 0; i < d.colors.size(); i++) {
            GiftDraft.ColorOption c = d.colors.get(i);
            g.colors.add(new Gift.ColorEntry(colorIds.get(i), c.name, c.r, c.g, c.b));
        }

        names.clear();
        given.clear();
        for (GiftDraft.PatternOption p : d.patterns) {
            names.add(p.name);
            given.add(p.id);
        }
        List<String> patternIds = assignIds(names, given, "pattern", errors);
        for (int i = 0; i < d.patterns.size(); i++) {
            GiftDraft.PatternOption p = d.patterns.get(i);
            String id = patternIds.get(i);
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
            long total = 0;
            for (byte[] f : files.values()) {
                total += f.length;
            }
            if (total > (d.supporter ? GiftLimits.MAX_GIFT_BYTES_SUPPORTER : GiftLimits.MAX_GIFT_BYTES_REGULAR)) {
                errors.add("gift_too_heavy");
            }
        }
        if (!errors.isEmpty()) {
            return new Built(null, null, null, null, errors);
        }
        NumberTable numbers = existing == null || oldNumbers == null
                ? GiftNumbering.create(g, seed)
                : GiftNumbering.update(g, oldNumbers, seed);
        return new Built(g, infos, numbers, files, errors);
    }

    /** Ids that were given are kept; the others get an id made from the name that is not used yet. */
    private static List<String> assignIds(List<String> names, List<String> given, String what, List<String> errors) {
        String[] out = new String[names.size()];
        Set<String> used = new HashSet<>();
        for (int i = 0; i < names.size(); i++) {
            String id = given.get(i);
            if (id == null) {
                continue;
            }
            if (!GiftText.isValidId(id) || !used.add(id)) {
                errors.add(what + "_id_invalid: " + id);
            } else {
                out[i] = id;
            }
        }
        List<String> result = new ArrayList<>(names.size());
        for (int i = 0; i < names.size(); i++) {
            if (out[i] == null) {
                out[i] = GiftSlug.unique(GiftSlug.part(names.get(i)), used);
                used.add(out[i]);
            }
            result.add(out[i]);
        }
        return result;
    }
}
