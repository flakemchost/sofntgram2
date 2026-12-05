package com.sofnt.messenger.ui;

import android.graphics.LinearGradient;
import android.graphics.RadialGradient;
import android.graphics.Shader;

import com.sofnt.messenger.theme.SofntFTheme;
import com.sofnt.messenger.theme.SofntGradientMath;

import java.util.List;

/** FR-50: an Android shader for a gradient of the format. The positions and angles come from SofntGradientMath (tested without Android). */
public final class SofntGradientPaint {
    private SofntGradientPaint() {}

    public static Shader shader(SofntFTheme.Gradient g, float w, float h) {
        List<SofntFTheme.Stop> stops = SofntGradientMath.sorted(g, SofntFTheme.MAX_STOPS);
        int[] colors = new int[stops.size()];
        float[] pos = new float[stops.size()];
        for (int i = 0; i < colors.length; i++) {
            colors[i] = stops.get(i).color;
            pos[i] = stops.get(i).pos;
        }
        if ("radial".equals(g.type)) {
            float r = Math.max(1f, g.radius * Math.max(w, h));
            return new RadialGradient(g.centerX * w, g.centerY * h, r, colors, pos, Shader.TileMode.CLAMP);
        }
        float[] e = SofntGradientMath.linearEnds(g.angle, Math.round(w), Math.round(h));
        return new LinearGradient(e[0], e[1], e[2], e[3], colors, pos, Shader.TileMode.CLAMP);
    }
}
