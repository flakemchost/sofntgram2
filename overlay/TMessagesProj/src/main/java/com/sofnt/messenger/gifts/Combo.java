package com.sofnt.messenger.gifts;

/** One combination of characteristics of a gift: skin (model) + color + pattern, by ids. */
public final class Combo {
    public final String skin;
    public final String color;
    public final String pattern;

    public Combo(String skin, String color, String pattern) {
        this.skin = skin;
        this.color = color;
        this.pattern = pattern;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof Combo)) {
            return false;
        }
        Combo c = (Combo) o;
        return skin.equals(c.skin) && color.equals(c.color) && pattern.equals(c.pattern);
    }

    @Override
    public int hashCode() {
        return (skin.hashCode() * 31 + color.hashCode()) * 31 + pattern.hashCode();
    }

    @Override
    public String toString() {
        return skin + "/" + color + "/" + pattern;
    }
}
