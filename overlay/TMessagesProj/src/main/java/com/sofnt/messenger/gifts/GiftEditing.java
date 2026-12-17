package com.sofnt.messenger.gifts;

import com.sofnt.messenger.gifts.wasm.GiftScene;
import com.sofnt.messenger.gifts.wasm.GiftScript;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Editing a gift that exists: who may do it, loading it into a draft, and moving the copies to the new numbering. */
public final class GiftEditing {
    private GiftEditing() {}

    /** Only the author and the administration may edit a gift, and not a deleted one. */
    public static boolean canEdit(Gift g, long userId, boolean admin) {
        if (g == null || Gift.STATUS_DELETED.equals(g.status)) {
            return false;
        }
        return admin || (userId > 0 && g.authorId == userId);
    }

    /**
     * Reads a gift with all its pictures into a draft. The standard skin comes first, and every part keeps its id.
     * @throws IOException when something that the gift lists is missing on disk
     */
    public static GiftDraft draftFrom(LocalGiftRepository repo, Gift g) throws IOException {
        Map<String, SkinInfo> infos = repo.readSkinInfos(g);
        GiftDraft d = new GiftDraft();
        d.name = g.name;
        d.authorId = g.authorId;
        d.editingGiftId = g.id;

        Gift.SkinEntry standard = null;
        for (Gift.SkinEntry s : g.skins) {
            SkinInfo i = infos.get(s.id);
            if (i != null && i.isDefault) {
                standard = s;
            }
        }
        if (standard == null && !g.skins.isEmpty()) {
            standard = g.skins.get(0);
        }
        List<Gift.SkinEntry> ordered = new ArrayList<>();
        if (standard != null) {
            ordered.add(standard);
        }
        for (Gift.SkinEntry s : g.skins) {
            if (s != standard) {
                ordered.add(s);
            }
        }
        for (Gift.SkinEntry s : ordered) {
            SkinInfo info = infos.get(s.id);
            byte[] data = info == null ? null : repo.readFile(g.id, s.directory + "/" + info.cardFile);
            if (data == null) {
                throw new IOException("picture of skin " + s.id + " is missing");
            }
            GiftDraft.Skin skin = new GiftDraft.Skin(s.id, s.name, data);
            skin.extras = info.extras;
            readExtras(repo, g.id, s.directory, skin);
            d.skins.add(skin);
        }
        for (Gift.ColorEntry c : g.colors) {
            d.colors.add(new GiftDraft.ColorOption(c.id, c.name, c.r, c.g, c.b));
        }
        for (Gift.PatternEntry p : g.patterns) {
            byte[] data = null;
            if (p.file != null) {
                data = repo.readFile(g.id, p.file);
                if (data == null) {
                    throw new IOException("picture of pattern " + p.id + " is missing");
                }
            }
            d.patterns.add(new GiftDraft.PatternOption(p.id, p.name, data));
        }
        return d;
    }

    private static void readExtras(LocalGiftRepository repo, String giftId, String dir, GiftDraft.Skin skin) throws IOException {
        try {
            GiftScript script = GiftScript.parse(skin.extras);
            if (script == null || script.scene == null) {
                return;
            }
            byte[] scene = repo.readSkinExtra(giftId, dir, script.scene);
            if (scene == null) {
                throw new IOException("scene is missing");
            }
            skin.extraFiles.put(script.scene, scene);
            for (GiftScene.Element e : GiftScene.parse(new String(scene, java.nio.charset.StandardCharsets.UTF_8)).elements) {
                if (e.drawable != null) {
                    byte[] d = repo.readSkinExtra(giftId, dir, e.drawable);
                    if (d == null) {
                        throw new IOException(e.drawable + " is missing");
                    }
                    skin.extraFiles.put(e.drawable, d);
                }
            }
            for (String name : new String[]{script.source, script.entry}) {
                byte[] m = name == null ? null : repo.readSkinExtra(giftId, dir, name);
                if (m != null) {
                    skin.extraFiles.put(name, m);
                }
            }
        } catch (GiftFormatException e) {
            throw new IOException(e.getMessage());
        }
    }

    /**
     * After a gift was saved with a new numbering: every copy of it, in every collection on this device,
     * is brought in line (same variant and a refreshed number when it still exists, the wrapped number when it does not).
     * @return how many copies changed
     */
    public static int migrateCollections(LocalGiftRepository repo, String giftId, NumberTable table) throws IOException {
        int changed = 0;
        for (long user : repo.listCollectionUsers()) {
            List<GiftInstance> list = repo.readCollection(user);
            GiftStatus.Ref status = repo.readStatus(user);
            boolean touched = false;
            for (int i = 0; i < list.size(); i++) {
                GiftInstance inst = list.get(i);
                if (!inst.giftId.equals(giftId)) {
                    continue;
                }
                GiftInstance moved = GiftNumbering.migrate(inst, table);
                if (!moved.combo.equals(inst.combo) || moved.number != inst.number) {
                    list.set(i, moved);
                    touched = true;
                    changed++;
                    if (status != null && status.matches(inst)) {
                        status = new GiftStatus.Ref(giftId, moved.number); // the gift shown next to the name keeps pointing at its copy
                        repo.writeStatus(user, status);
                    }
                }
            }
            if (touched) {
                repo.writeCollection(user, list);
            }
        }
        return changed;
    }
}
