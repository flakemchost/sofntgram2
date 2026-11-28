package com.sofnt.messenger.gifts;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Random;

/**
 * Numbers of gift variants. Every combination of skin x color x pattern gets one number 1..N (N = number of combinations).
 * The numbers are shuffled once and then kept: when a gift is edited, surviving combinations keep their number
 * whenever it is still inside 1..N, the free numbers go to the new combinations (in random order).
 */
public final class GiftNumbering {
    private GiftNumbering() {}

    /** All combinations in a fixed order: skins, then colors, then patterns, as they are listed in gift.json. */
    public static List<Combo> allCombos(Gift g) {
        List<Combo> out = new ArrayList<>((int) Math.min(g.combinationCount(), 1 << 20));
        for (Gift.SkinEntry s : g.skins) {
            for (Gift.ColorEntry c : g.colors) {
                for (Gift.PatternEntry p : g.patterns) {
                    out.add(new Combo(s.id, c.id, p.id));
                }
            }
        }
        return out;
    }

    /** First numbering of a new gift: all combinations in random order. */
    public static NumberTable create(Gift g, long seed) {
        List<Combo> all = allCombos(g);
        Collections.shuffle(all, new Random(seed));
        return build(seed, all);
    }

    /**
     * Numbering after the gift was edited. Combinations that still exist keep their number if it is still in 1..N.
     * Everything else (new combinations, and old ones whose number is now above N) takes the free numbers in random order.
     */
    public static NumberTable update(Gift g, NumberTable old, long seed) {
        List<Combo> all = allCombos(g);
        int n = all.size();
        HashSet<Combo> current = new HashSet<>(all);
        Combo[] slots = new Combo[n];
        List<Combo> toPlace = new ArrayList<>();
        for (int i = 1; i <= old.size(); i++) {
            Combo c = old.comboFor(i);
            if (!current.contains(c)) {
                continue; // removed combination, its number becomes free
            }
            if (i <= n) {
                slots[i - 1] = c;
            } else {
                toPlace.add(c); // number is above the new N
            }
        }
        for (Combo c : all) {
            if (old.numberOf(c) == 0) {
                toPlace.add(c); // new combination
            }
        }
        Collections.shuffle(toPlace, new Random(seed));
        int next = 0;
        for (int i = 0; i < n; i++) {
            if (slots[i] == null) {
                slots[i] = toPlace.get(next++);
            }
        }
        List<Combo> list = new ArrayList<>(n);
        Collections.addAll(list, slots);
        return build(seed, list);
    }

    private static NumberTable build(long seed, List<Combo> inNumberOrder) {
        try {
            return new NumberTable(seed, inNumberOrder);
        } catch (GiftFormatException e) {
            throw new IllegalStateException(e); // cannot happen: combinations come from a validated gift
        }
    }

    /**
     * Brings an instance in line with the current numbering.
     * The combination still exists: it stays, only the number is refreshed.
     * The combination is gone: the number is taken modulo N, e.g. 8539 with N = 7200 gives 1339, and the instance gets that variant.
     */
    public static GiftInstance migrate(GiftInstance inst, NumberTable table) {
        int number = table.numberOf(inst.combo);
        if (number > 0) {
            return inst.with(inst.combo, number);
        }
        int n = table.size();
        int old = Math.max(1, inst.number);
        int wrapped = (old - 1) % n + 1;
        return inst.with(table.comboFor(wrapped), wrapped);
    }

    /** The number belongs to the combination in this table. */
    public static boolean isConsistent(GiftInstance inst, NumberTable table) {
        return table.numberOf(inst.combo) == inst.number;
    }
}
