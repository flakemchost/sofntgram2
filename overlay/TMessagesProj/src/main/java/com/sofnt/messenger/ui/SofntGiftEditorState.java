package com.sofnt.messenger.ui;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;

import com.sofnt.messenger.gifts.BuiltinOptions;
import com.sofnt.messenger.gifts.GiftDraft;
import com.sofnt.messenger.gifts.app.SofntBuiltinPatterns;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * What the "create gift" screens share while they are open: the draft, the colors and patterns the user made,
 * and small pictures for the lists. Lives in memory only, until the gift is created or the editor is left.
 */
public final class SofntGiftEditorState {
    private static SofntGiftEditorState current;

    public static SofntGiftEditorState begin() {
        current = new SofntGiftEditorState();
        return current;
    }

    /** The editor for a gift that exists; the draft is filled by loadFrom() when the gift is read. */
    public static SofntGiftEditorState beginEdit(String giftId) {
        current = new SofntGiftEditorState();
        current.editingGiftId = giftId;
        current.loading = true;
        return current;
    }

    public static SofntGiftEditorState get() {
        if (current == null) {
            current = new SofntGiftEditorState();
        }
        return current;
    }

    public static void end() {
        current = null;
    }

    public final GiftDraft draft = new GiftDraft();
    public final List<GiftDraft.ColorOption> customColors = new ArrayList<>();
    public final List<GiftDraft.PatternOption> customPatterns = new ArrayList<>();
    public boolean dirty;
    public String editingGiftId;   // null when a new gift is made
    public boolean loading;        // an existing gift is still being read
    /** The standard skin, decoded for the preview card. */
    public Bitmap preview;

    private final Map<String, Bitmap> thumbs = new HashMap<>();

    private SofntGiftEditorState() {
        // a gift needs at least one color and one pattern: start with the plainest ones, the user changes them
        draft.colors.add(new GiftDraft.ColorOption(BuiltinOptions.COLORS[0].name, BuiltinOptions.COLORS[0].r, BuiltinOptions.COLORS[0].g, BuiltinOptions.COLORS[0].b));
        draft.patterns.add(new GiftDraft.PatternOption(BuiltinOptions.PATTERN_NAMES[0], null));
    }

    /** Puts a loaded gift into the draft. Colors and patterns that are not on the ready lists become the user's own, so they can be chosen again. */
    public void loadFrom(GiftDraft loaded) {
        draft.name = loaded.name;
        draft.authorId = loaded.authorId;
        draft.editingGiftId = loaded.editingGiftId;
        draft.skins.clear();
        draft.skins.addAll(loaded.skins);
        draft.colors.clear();
        draft.colors.addAll(loaded.colors);
        draft.patterns.clear();
        draft.patterns.addAll(loaded.patterns);
        customColors.clear();
        for (GiftDraft.ColorOption c : draft.colors) {
            boolean ready = false;
            for (BuiltinOptions.NamedColor n : BuiltinOptions.COLORS) ready |= n.name.equalsIgnoreCase(c.name);
            if (!ready) customColors.add(c);
        }
        customPatterns.clear();
        for (GiftDraft.PatternOption p : draft.patterns) {
            boolean ready = false;
            for (String n : BuiltinOptions.PATTERN_NAMES) ready |= n.equalsIgnoreCase(p.name);
            if (!ready) customPatterns.add(p);
        }
        preview = draft.skins.isEmpty() ? null : decode(draft.skins.get(0).data, 400);
        loading = false;
        dirty = false;
    }

    // ---- selection

    public boolean hasColor(String name) {
        return indexOfColor(name) >= 0;
    }

    private int indexOfColor(String name) {
        for (int i = 0; i < draft.colors.size(); i++) {
            if (draft.colors.get(i).name.equals(name)) {
                return i;
            }
        }
        return -1;
    }

    public void toggleColor(GiftDraft.ColorOption option) {
        int i = indexOfColor(option.name);
        if (i >= 0) {
            draft.colors.remove(i);
        } else {
            draft.colors.add(option);
        }
        dirty = true;
    }

    public boolean hasPattern(String name) {
        return indexOfPattern(name) >= 0;
    }

    private int indexOfPattern(String name) {
        for (int i = 0; i < draft.patterns.size(); i++) {
            if (draft.patterns.get(i).name.equals(name)) {
                return i;
            }
        }
        return -1;
    }

    public void togglePattern(GiftDraft.PatternOption option) {
        int i = indexOfPattern(option.name);
        if (i >= 0) {
            draft.patterns.remove(i);
        } else {
            draft.patterns.add(option);
        }
        dirty = true;
    }

    /** A name is free when neither the ready lists nor the user's own colors/patterns have it. */
    public boolean colorNameTaken(String name) {
        for (BuiltinOptions.NamedColor c : BuiltinOptions.COLORS) {
            if (c.name.equalsIgnoreCase(name)) return true;
        }
        for (GiftDraft.ColorOption c : customColors) {
            if (c.name.equalsIgnoreCase(name)) return true;
        }
        return false;
    }

    public boolean patternNameTaken(String name) {
        for (String n : BuiltinOptions.PATTERN_NAMES) {
            if (n.equalsIgnoreCase(name)) return true;
        }
        for (GiftDraft.PatternOption p : customPatterns) {
            if (p.name.equalsIgnoreCase(name)) return true;
        }
        return false;
    }

    // ---- the ready patterns

    /** The ready pattern with this index as a draft option (its PNG is drawn when it is first needed). */
    public GiftDraft.PatternOption builtinPatternOption(int index) {
        String shape = BuiltinOptions.PATTERN_SHAPES[index];
        return new GiftDraft.PatternOption(BuiltinOptions.PATTERN_NAMES[index], SofntBuiltinPatterns.png(shape));
    }

    // ---- small pictures

    public Bitmap thumb(String key, byte[] data) {
        Bitmap b = thumbs.get(key);
        if (b == null && data != null) {
            b = decode(data, 96);
            if (b != null) {
                thumbs.put(key, b);
            }
        }
        return b;
    }

    public void putThumb(String key, Bitmap bitmap) {
        thumbs.put(key, bitmap);
    }

    public void dropThumb(String key) {
        thumbs.remove(key);
    }

    /** Decodes a picture (the first frame of a GIF) no bigger than about maxPx. */
    public static Bitmap decode(byte[] data, int maxPx) {
        try {
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            BitmapFactory.decodeByteArray(data, 0, data.length, o);
            int sample = 1;
            while (o.outWidth / (sample * 2) >= maxPx && o.outHeight / (sample * 2) >= maxPx) {
                sample *= 2;
            }
            BitmapFactory.Options d = new BitmapFactory.Options();
            d.inSampleSize = sample;
            return BitmapFactory.decodeByteArray(data, 0, data.length, d);
        } catch (Throwable t) {
            return null;
        }
    }
}
