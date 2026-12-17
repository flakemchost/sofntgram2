package com.sofnt.messenger.ui;

import android.content.Context;
import android.content.SharedPreferences;

import com.sofnt.messenger.gifts.wasm.GiftScript;

import org.telegram.messenger.ApplicationLoader;

/** What the person chose for a skin: only the colors marked customizable and the declared params. Stays on the device. */
final class SofntSkinSettings {
    private SofntSkinSettings() {}

    private static SharedPreferences prefs() {
        return ApplicationLoader.applicationContext.getSharedPreferences("sofnt_gift_skin", Context.MODE_PRIVATE);
    }

    static int[] colors(String key, GiftScript s) {
        int[] out = new int[GiftScript.SLOTS];
        for (int i = 0; i < s.colors.size(); i++) {
            GiftScript.Color c = s.colors.get(i);
            out[i] = c.customizable ? prefs().getInt(key + "/c/" + c.id, c.argb) : c.argb;
        }
        return out;
    }

    static float[] params(String key, GiftScript s) {
        float[] out = new float[GiftScript.SLOTS];
        for (int i = 0; i < s.params.size(); i++) {
            GiftScript.Param p = s.params.get(i);
            out[i] = Math.max(p.min, Math.min(p.max, prefs().getFloat(key + "/p/" + p.id, p.def)));
        }
        return out;
    }

    static void setColor(String key, String id, int argb) {
        prefs().edit().putInt(key + "/c/" + id, argb).apply();
    }

    static void setParam(String key, String id, float v) {
        prefs().edit().putFloat(key + "/p/" + id, v).apply();
    }

    static void reset(String key, GiftScript s) {
        SharedPreferences.Editor e = prefs().edit();
        for (GiftScript.Color c : s.colors) e.remove(key + "/c/" + c.id);
        for (GiftScript.Param p : s.params) e.remove(key + "/p/" + p.id);
        e.apply();
    }
}
