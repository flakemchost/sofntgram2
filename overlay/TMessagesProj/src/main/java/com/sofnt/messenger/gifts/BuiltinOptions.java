package com.sofnt.messenger.gifts;

/**
 * Ready colors and pattern shapes to pick from in the editor.
 * These are SoFNTgram's own lists. Telegram does not give the list of the original gifts' colors as a file,
 * the real list would have to be read from Telegram's servers.
 */
public final class BuiltinOptions {
    private BuiltinOptions() {}

    public static final class NamedColor {
        public final String name;
        public final int r, g, b;

        NamedColor(String name, int r, int g, int b) {
            this.name = name;
            this.r = r;
            this.g = g;
            this.b = b;
        }
    }

    public static final NamedColor[] COLORS = {
            new NamedColor("Snow White", 240, 242, 246),
            new NamedColor("Silver", 168, 172, 180),
            new NamedColor("Graphite", 72, 74, 82),
            new NamedColor("Midnight Black", 28, 28, 32),
            new NamedColor("Cherry Red", 214, 40, 57),
            new NamedColor("Crimson", 160, 24, 44),
            new NamedColor("Burgundy", 112, 24, 48),
            new NamedColor("Coral", 255, 111, 97),
            new NamedColor("Candy Pink", 255, 130, 180),
            new NamedColor("Rose", 230, 80, 130),
            new NamedColor("Orange", 255, 140, 40),
            new NamedColor("Amber", 255, 191, 0),
            new NamedColor("Lemon", 250, 225, 60),
            new NamedColor("Lime Green", 150, 210, 50),
            new NamedColor("Emerald Green", 30, 160, 100),
            new NamedColor("Forest Green", 34, 100, 60),
            new NamedColor("Mint", 120, 220, 180),
            new NamedColor("Teal", 0, 150, 150),
            new NamedColor("Sky Blue", 100, 180, 240),
            new NamedColor("Cobalt Blue", 30, 90, 200),
            new NamedColor("Navy", 24, 40, 110),
            new NamedColor("Indigo", 80, 60, 180),
            new NamedColor("Violet", 140, 80, 210),
            new NamedColor("Orchid", 200, 100, 200),
            new NamedColor("Chocolate", 110, 60, 40),
            new NamedColor("Sand", 210, 180, 130),
    };

    /** Shapes of the ready patterns; the pictures are drawn by the app. "none" is the empty pattern. */
    public static final String[] PATTERN_NAMES = {"No Pattern", "Stars", "Hearts", "Dots", "Diamonds", "Crosses", "Triangles", "Drops", "Rings"};
    public static final String[] PATTERN_SHAPES = {"none", "star", "heart", "dot", "diamond", "cross", "triangle", "drop", "ring"};
}
