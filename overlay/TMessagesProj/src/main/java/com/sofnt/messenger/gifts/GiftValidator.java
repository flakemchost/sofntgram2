package com.sofnt.messenger.gifts;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Checks a gift before it is saved or accepted. Returns the list of problems, empty means fine.
 * Every problem is "code" or "code: detail"; the screens turn codes into texts.
 * Checks the JSON data only. Sizes and dimensions of the image files are checked when a file is imported.
 */
public final class GiftValidator {
    private GiftValidator() {}

    private static final Pattern PATTERN_FILE = Pattern.compile("patterns/[a-z0-9][a-z0-9._-]{0,63}\\.png");
    private static final Pattern CARD_FILE = Pattern.compile("card\\.(png|gif|webp|tgs|riv)");

    /**
     * @param infos     info.json of every skin by skin id, or null to skip the checks that need them
     * @param supporter the author has the SoFNTgram support badge (no limit on skins)
     */
    public static List<String> validate(Gift g, Map<String, SkinInfo> infos, boolean supporter) {
        List<String> e = new ArrayList<>();
        if (!GiftText.isValidId(g.id)) e.add("gift_id_invalid");
        if (!GiftText.isValidName(g.name)) e.add("gift_name_invalid");
        if (g.authorId <= 0) e.add("author_invalid");
        if (g.createdAt < 0 || g.updatedAt < g.createdAt) e.add("time_invalid");
        if (!isKnownStatus(g.status)) e.add("status_invalid: " + g.status);

        if (g.colors.isEmpty()) e.add("colors_empty");
        if (g.patterns.isEmpty()) e.add("patterns_empty");
        if (g.skins.isEmpty()) e.add("skins_empty");
        if (g.colors.size() > GiftLimits.MAX_COLORS) e.add("colors_too_many");
        if (g.patterns.size() > GiftLimits.MAX_PATTERNS) e.add("patterns_too_many");
        if (g.skins.size() > GiftLimits.MAX_SKINS_TECHNICAL) e.add("skins_too_many");
        if (!supporter && g.skins.size() > GiftLimits.MAX_SKINS_REGULAR) e.add("skins_limit_for_regular_users");
        if (g.combinationCount() > GiftLimits.MAX_COMBINATIONS) e.add("combinations_too_many");

        Set<String> seen = new HashSet<>();
        for (Gift.ColorEntry c : g.colors) {
            if (!GiftText.isValidId(c.id)) e.add("color_id_invalid: " + c.id);
            else if (!seen.add(c.id)) e.add("color_id_duplicate: " + c.id);
            if (!GiftText.isValidName(c.name)) e.add("color_name_invalid: " + c.id);
            if (!inByte(c.r) || !inByte(c.g) || !inByte(c.b)) e.add("color_rgb_invalid: " + c.id);
        }
        seen.clear();
        for (Gift.PatternEntry p : g.patterns) {
            if (!GiftText.isValidId(p.id)) e.add("pattern_id_invalid: " + p.id);
            else if (!seen.add(p.id)) e.add("pattern_id_duplicate: " + p.id);
            if (!GiftText.isValidName(p.name)) e.add("pattern_name_invalid: " + p.id);
            if (p.file != null && (p.file.contains("..") || !PATTERN_FILE.matcher(p.file).matches())) {
                e.add("pattern_file_invalid: " + p.id);
            }
        }
        seen.clear();
        Set<String> dirs = new HashSet<>();
        for (Gift.SkinEntry s : g.skins) {
            if (!GiftText.isValidId(s.id)) e.add("skin_id_invalid: " + s.id);
            else if (!seen.add(s.id)) e.add("skin_id_duplicate: " + s.id);
            if (!GiftText.isValidName(s.name)) e.add("skin_name_invalid: " + s.id);
            if (!GiftText.isValidId(s.directory)) e.add("skin_directory_invalid: " + s.id);
            else if (!dirs.add(s.directory)) e.add("skin_directory_duplicate: " + s.directory);
        }

        if (infos != null) {
            int defaults = 0;
            for (Gift.SkinEntry s : g.skins) {
                SkinInfo i = infos.get(s.id);
                if (i == null) {
                    e.add("skin_info_missing: " + s.id);
                    continue;
                }
                if (!s.id.equals(i.id) || !s.name.equals(i.name)) e.add("skin_info_mismatch: " + s.id);
                if (!CARD_FILE.matcher(i.cardFile).matches()) e.add("skin_card_file_invalid: " + s.id);
                else if (!cardTypeFits(i.cardFile, i.cardType)) {
                    e.add("skin_card_type_mismatch: " + s.id);
                }
                if (i.isDefault) defaults++;
            }
            if (!g.skins.isEmpty() && defaults != 1) e.add("skin_default_must_be_exactly_one");
        }
        return e;
    }

    /** png is an image, gif and tgs are animations, riv is rive, and webp may be either (the file itself says which). */
    private static boolean cardTypeFits(String file, String type) {
        if (file.endsWith(".png")) return SkinInfo.TYPE_IMAGE.equals(type);
        if (file.endsWith(".gif") || file.endsWith(".tgs")) return SkinInfo.TYPE_ANIMATION.equals(type);
        if (file.endsWith(".riv")) return SkinInfo.TYPE_RIVE.equals(type);
        return SkinInfo.TYPE_IMAGE.equals(type) || SkinInfo.TYPE_ANIMATION.equals(type); // webp
    }

    private static boolean inByte(int v) {
        return v >= 0 && v <= 255;
    }

    private static boolean isKnownStatus(String s) {
        return Gift.STATUS_PUBLISHED.equals(s) || Gift.STATUS_HIDDEN.equals(s)
                || Gift.STATUS_PENDING_DELETION.equals(s) || Gift.STATUS_DELETED.equals(s);
    }
}
