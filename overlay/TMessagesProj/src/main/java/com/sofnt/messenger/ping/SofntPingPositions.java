package com.sofnt.messenger.ping;

import android.content.Context;

import com.sofnt.messenger.SofntConfig;
import com.sofnt.messenger.SofntKeys;

import org.json.JSONArray;
import org.json.JSONObject;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.BaseFragment;

/**
 * Where the ping indicator sits in each window (FR-49). A window is the screen class (chat list, chat, profile...).
 * A place is stored as two fractions 0..1 of the free area, so it survives rotation and other screen sizes.
 * Default is the top right corner under the status bar.
 */
public final class SofntPingPositions {

    private SofntPingPositions() {}

    public static float[] get(String key) {
        try {
            JSONObject all = new JSONObject(SofntConfig.getString(SofntKeys.PING_POSITIONS_JSON));
            JSONArray a = all.optJSONArray(key);
            if (a != null && a.length() == 2) {
                return new float[]{clamp((float) a.getDouble(0)), clamp((float) a.getDouble(1))};
            }
        } catch (Throwable ignore) {
        }
        return new float[]{1f, 0f};
    }

    public static void set(String key, float x, float y) {
        try {
            JSONObject all;
            try {
                all = new JSONObject(SofntConfig.getString(SofntKeys.PING_POSITIONS_JSON));
            } catch (Throwable e) {
                all = new JSONObject();
            }
            JSONArray a = new JSONArray();
            a.put(clamp(x));
            a.put(clamp(y));
            all.put(key, a);
            SofntConfig.put(SofntKeys.PING_POSITIONS_JSON, all.toString());
        } catch (Throwable ignore) {
        }
    }

    private static float clamp(float v) {
        return v < 0f ? 0f : Math.min(v, 1f);
    }

    public static String key(BaseFragment fragment) {
        return fragment == null ? "none" : fragment.getClass().getSimpleName();
    }

    /** A name a person understands: "Chat list", "Chat"... other screens show their class name. */
    public static String title(Context context, BaseFragment fragment) {
        String key = key(fragment);
        switch (key) {
            case "DialogsActivity":
                return LocaleController.getString(R.string.SofntPingWinChats);
            case "ChatActivity":
                return LocaleController.getString(R.string.SofntPingWinChat);
            case "ProfileActivity":
                return LocaleController.getString(R.string.SofntPingWinProfile);
            case "SettingsActivity":
                return LocaleController.getString(R.string.SofntPingWinSettings);
            case "SofntSettingsActivity":
            case "SofntMenuActivity":
            case "SofntSectionActivity":
                return LocaleController.getString(R.string.SofntPingWinSofnt);
            case "none":
                return LocaleController.getString(R.string.SofntPingWinOther);
            default:
                return key.endsWith("Activity") ? key.substring(0, key.length() - "Activity".length()) : key;
        }
    }

    /** Pixel top-left of the indicator for fractions (fx, fy), inside a window of W x H, indicator size w x h. */
    public static int[] toPx(float fx, float fy, int W, int H, int w, int h) {
        final int top0 = AndroidUtilities.statusBarHeight;
        final int bottom = Math.max(top0, H - AndroidUtilities.navigationBarHeight);
        final int left = Math.round(fx * Math.max(0, W - w));
        final int top = top0 + Math.round(fy * Math.max(0, bottom - top0 - h));
        return new int[]{left, top};
    }

    /** Inverse of toPx. */
    public static float[] fromPx(int left, int top, int W, int H, int w, int h) {
        final int top0 = AndroidUtilities.statusBarHeight;
        final int bottom = Math.max(top0, H - AndroidUtilities.navigationBarHeight);
        final int rx = Math.max(0, W - w);
        final int ry = Math.max(0, bottom - top0 - h);
        return new float[]{rx == 0 ? 1f : clamp(left / (float) rx), ry == 0 ? 0f : clamp((top - top0) / (float) ry)};
    }
}
