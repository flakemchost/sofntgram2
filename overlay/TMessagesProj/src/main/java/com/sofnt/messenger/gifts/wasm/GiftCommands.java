package com.sofnt.messenger.gifts.wasm;

import java.util.ArrayList;
import java.util.List;

/** The trusted side of the Gift API: whatever the sandbox returns is checked and clamped again before drawing. */
public final class GiftCommands {
    private GiftCommands() {}

    private static final int RECORD = 7;
    private static final int MAX = 256;
    public static final int X = 0, Y = 1, SCALE = 2, ROTATION = 3, ALPHA = 4, VISIBLE = 5;

    public static final class State {
        public float x, y, scale = 1f, rotation, alpha = 1f;
        public boolean visible = true;
        public Integer tint;
    }

    public static final class Shape {
        public boolean circle;
        public float x, y, w, h; // circle: w is the radius
        public int argb;
    }

    public static final class Frame {
        public int nextMs;
        public final State[] elements;
        public final List<Shape> shapes = new ArrayList<>();

        public Frame(int count) {
            elements = new State[count];
            for (int i = 0; i < count; i++) elements[i] = new State();
        }
    }

    /**
     * @param raw      [next_ms, records...] from the sandbox
     * @param previous element states of the last frame (they persist), or null
     * @return null when the data is not a valid frame
     */
    public static Frame decode(int[] raw, int elementCount, Frame previous) {
        if (raw == null || raw.length < 1 || (raw.length - 1) % RECORD != 0 || (raw.length - 1) / RECORD > MAX) return null;
        Frame f = new Frame(elementCount);
        if (previous != null && previous.elements.length == elementCount) {
            System.arraycopy(previous.elements, 0, f.elements, 0, elementCount);
        }
        f.nextMs = raw[0] <= 0 ? 0 : Math.max(33, Math.min(raw[0], 60000));
        for (int i = 1; i < raw.length; i += RECORD) {
            int op = raw[i];
            if (op == 1 || op == 2) {
                int e = raw[i + 1];
                if (e < 0 || e >= elementCount) continue; // a number with no element in this scene
                State s = f.elements[e];
                if (op == 2) {
                    s.tint = raw[i + 2];
                    continue;
                }
                float v = clamp(Float.intBitsToFloat(raw[i + 3]), -10000, 10000);
                switch (raw[i + 2]) {
                    case X: s.x = clamp(v, -1000, 1000); break;
                    case Y: s.y = clamp(v, -1000, 1000); break;
                    case SCALE: s.scale = clamp(v, 0, 3); break;
                    case ROTATION: s.rotation = v % 360; break;
                    case ALPHA: s.alpha = clamp(v, 0, 1); break;
                    case VISIBLE: s.visible = v != 0; break;
                    default: return null;
                }
            } else if (op == 3 || op == 4) {
                Shape s = new Shape();
                s.circle = op == 3;
                s.x = coord(raw[i + 1]);
                s.y = coord(raw[i + 2]);
                s.w = clamp(Float.intBitsToFloat(raw[i + 3]), 0, s.circle ? 100 : 1000);
                s.h = s.circle ? 0 : clamp(Float.intBitsToFloat(raw[i + 4]), 0, 1000);
                s.argb = raw[i + (s.circle ? 4 : 5)];
                f.shapes.add(s);
            } else {
                return null;
            }
        }
        return f;
    }

    private static float coord(int bits) {
        return clamp(Float.intBitsToFloat(bits), 0, 1000);
    }

    private static float clamp(float v, float min, float max) {
        return v != v ? min : Math.max(min, Math.min(max, v));
    }
}
