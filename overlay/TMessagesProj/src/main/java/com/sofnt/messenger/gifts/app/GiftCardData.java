package com.sofnt.messenger.gifts.app;

import com.sofnt.messenger.gifts.Combo;
import com.sofnt.messenger.gifts.Gift;
import com.sofnt.messenger.gifts.GiftInstance;
import com.sofnt.messenger.gifts.LocalGiftRepository;
import com.sofnt.messenger.gifts.SkinInfo;

import java.io.File;
import java.util.Map;

/** What a gift card of a collection shows, read from the files of the gift. Made off the main thread. */
public final class GiftCardData {
    public final GiftInstance instance;
    public String name;
    public long authorId;
    public int number;
    public boolean backdrop;
    public int rgb;
    public String giftId, directory;
    public SkinInfo info;
    public File image;
    public File pattern;

    private GiftCardData(GiftInstance instance) {
        this.instance = instance;
        this.giftId = instance.giftId;
        this.number = instance.number;
        this.name = instance.giftId;
    }

    /** One gift of a collection: its own skin, color, pattern and number. A gift whose files are gone still gets a card. */
    public static GiftCardData forInstance(LocalGiftRepository repo, GiftInstance inst) {
        GiftCardData c = new GiftCardData(inst);
        Gift g = repo.readGift(inst.giftId);
        if (g == null) {
            return c;
        }
        c.name = g.name;
        c.authorId = g.authorId;
        Combo combo = inst.combo;
        Map<String, SkinInfo> infos = repo.readSkinInfos(g);
        for (Gift.SkinEntry s : g.skins) {
            if (s.id.equals(combo.skin) && infos.get(s.id) != null) {
                c.directory = s.directory;
                c.info = infos.get(s.id);
                c.image = repo.skinCardFile(g.id, s, infos.get(s.id));
            }
        }
        for (Gift.ColorEntry col : g.colors) {
            if (col.id.equals(combo.color)) {
                c.backdrop = true;
                c.rgb = (col.r << 16) | (col.g << 8) | col.b;
            }
        }
        for (Gift.PatternEntry p : g.patterns) {
            if (p.id.equals(combo.pattern)) {
                c.pattern = repo.patternFile(g.id, p);
            }
        }
        return c;
    }
}
