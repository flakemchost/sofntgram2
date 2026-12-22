package com.sofnt.messenger.appearance;

import org.json.JSONException;
import org.json.JSONObject;

/** Stored as a single FR-58 setting so a partial edit cannot mix two styles. */
public final class BarStyle {
    public static final int STOCK = 0, SOLID = 1, GRADIENT = 2;
    public static final int AUTO = 0, LIGHT = 1, DARK = 2;
    public int mode, tone;
    public int first = 0xff173254, second = 0xff27528d;

    public static BarStyle parse(String raw) {
        BarStyle s = new BarStyle();
        if (raw == null || raw.isEmpty() || raw.length() > 256) return s;
        try {
            JSONObject obj = new JSONObject(raw);
            int m = obj.getInt("mode"), t = obj.getInt("tone");
            if (m < STOCK || m > GRADIENT || t < AUTO || t > DARK) return s;
            int a = obj.getInt("first"), b = obj.getInt("second");
            s.mode = m;
            s.tone = t;
            s.first = a | 0xff000000;
            s.second = b | 0xff000000;
        } catch (JSONException ignored) {}
        return s;
    }

    public String encode() {
        return "{\"mode\":" + mode + ",\"tone\":" + tone + ",\"first\":" + first + ",\"second\":" + second + "}";
    }

    private static double linear(int channel) {
        double c = (channel & 255) / 255.0;
        return c <= .04045 ? c / 12.92 : Math.pow((c + .055) / 1.055, 2.4);
    }

    private static double luminance(int rgb) {
        return .2126 * linear(rgb >> 16) + .7152 * linear(rgb >> 8) + .0722 * linear(rgb);
    }

    public boolean dark(boolean original) {
        if (mode == STOCK) return original;
        if (tone != AUTO) return tone == DARK;
        double a = luminance(first), b = mode == GRADIENT ? luminance(second) : a;
        return (Math.min(a, b) + .05) / .05 >= 1.05 / (Math.max(a, b) + .05);
    }
}
