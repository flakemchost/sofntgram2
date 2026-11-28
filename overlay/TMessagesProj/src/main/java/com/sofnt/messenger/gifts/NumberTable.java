package com.sofnt.messenger.gifts;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;

/**
 * numbers.json: which combination has which number. Numbers are 1..N without gaps (N = number of combinations),
 * the position in the list is the number. N is not limited by the design.
 */
public final class NumberTable {
    public final long seed;
    private final List<Combo> combos;
    private HashMap<Combo, Integer> index;

    public NumberTable(long seed, List<Combo> combos) throws GiftFormatException {
        this.seed = seed;
        this.combos = new ArrayList<>(combos);
        this.index = new HashMap<>(Math.max(16, combos.size() * 2));
        for (int i = 0; i < this.combos.size(); i++) {
            if (index.put(this.combos.get(i), i + 1) != null) {
                throw new GiftFormatException("numbers: combination " + this.combos.get(i) + " appears twice");
            }
        }
    }

    public int size() {
        return combos.size();
    }

    /** @return the combination with this number, or null when there is no such number */
    public Combo comboFor(int number) {
        return number >= 1 && number <= combos.size() ? combos.get(number - 1) : null;
    }

    /** @return the number of this combination, or 0 when the gift has no such combination */
    public int numberOf(Combo combo) {
        Integer n = index.get(combo);
        return n == null ? 0 : n;
    }

    public List<Combo> asList() {
        return new ArrayList<>(combos);
    }
}
