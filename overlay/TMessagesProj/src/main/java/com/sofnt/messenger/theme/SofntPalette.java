package com.sofnt.messenger.theme;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Smart color adaptation (FR-20): from one accent color (and, if wanted, a background and a text color) it works out the
 * colors of the main parts of the interface, so an author does not have to write hundreds of lines.
 * Text always gets at least WCAG 4.5:1 against the surface it sits on, other marks at least 3:1.
 * Pure Java. Colors are ARGB ints.
 */
public final class SofntPalette {
    private SofntPalette() {}

    public static final double TEXT_CONTRAST = 4.5;
    public static final double MARK_CONTRAST = 3.0;

    public static Map<String, Integer> derive(String mode, int accentArgb, Integer backgroundArgb, Integer textArgb) {
        boolean amoled = SofntFTheme.AMOLED.equals(mode);
        boolean dark = amoled || SofntFTheme.DARK.equals(mode);
        int accent = 0xFF000000 | accentArgb;
        float[] hsl = toHsl(accent);

        int bg;
        if (backgroundArgb != null) {
            bg = 0xFF000000 | backgroundArgb;
        } else if (amoled) {
            bg = 0xFF000000;
        } else if (dark) {
            bg = fromHsl(hsl[0], Math.min(0.30f, hsl[1] * 0.35f), 0.11f);
        } else {
            bg = fromHsl(hsl[0], Math.min(0.30f, hsl[1] * 0.25f), 0.985f);
        }
        float bgL = toHsl(bg)[2];
        boolean bgDark = bgL < 0.5f;
        // gray section behind cards, raised surface (bubbles, dialogs)
        int gray = amoled ? 0xFF000000 : shift(bg, bgDark ? -0.035f : -0.045f);
        int raised = amoled ? 0xFF1A1A1A : shift(bg, bgDark ? 0.06f : 0.0f);
        if (!bgDark && backgroundArgb == null) {
            raised = 0xFFFFFFFF;
            bg = 0xFFFFFFFF;
        }

        int text = textArgb != null ? (0xFF000000 | textArgb) : (bgDark ? 0xFFF2F4F7 : 0xFF14181C);
        text = ensureContrast(text, bg, TEXT_CONTRAST);
        int textSecondary = ensureContrast(mix(bg, text, 0.62f), bg, TEXT_CONTRAST);
        int accentOnBg = ensureContrast(accent, bg, MARK_CONTRAST);
        int onAccent = bestText(accent);
        int divider = mix(bg, text, 0.12f);
        int selector = (text & 0xFFFFFF) | 0x1A000000;

        // own bubble: accent mixed into the surface, then text chosen for it
        int outBubble = dark ? mix(raised, accent, amoled ? 0.55f : 0.45f) : mix(raised, accent, 0.20f);
        int outText = bestText(outBubble);
        int outSelected = shift(outBubble, bgDark ? 0.05f : -0.05f);
        int inText = ensureContrast(text, raised, TEXT_CONTRAST);

        Map<String, Integer> m = new LinkedHashMap<>();
        m.put("windowBackgroundWhite", bg);
        m.put("windowBackgroundGray", gray);
        m.put("windowBackgroundWhiteBlackText", text);
        m.put("windowBackgroundWhiteGrayText", textSecondary);
        m.put("windowBackgroundWhiteGrayText2", textSecondary);
        m.put("windowBackgroundWhiteGrayText3", textSecondary);
        m.put("windowBackgroundWhiteBlueText", accentOnBg);
        m.put("windowBackgroundWhiteBlueHeader", accentOnBg);
        m.put("windowBackgroundWhiteBlueIcon", accentOnBg);
        m.put("windowBackgroundWhiteLinkText", accentOnBg);
        m.put("windowBackgroundWhiteGrayIcon", textSecondary);
        m.put("divider", divider);
        m.put("listSelector", selector);
        m.put("actionBarDefault", bg);
        m.put("actionBarDefaultTitle", text);
        m.put("actionBarDefaultSubtitle", textSecondary);
        m.put("actionBarDefaultIcon", text);
        m.put("actionBarDefaultSelector", selector);
        m.put("chats_actionBackground", accent);
        m.put("chats_actionIcon", onAccent);
        m.put("chats_name", text);
        m.put("chats_message", textSecondary);
        m.put("chats_date", textSecondary);
        m.put("chats_pinnedIcon", textSecondary);
        m.put("chats_unreadCounter", accentOnBg);
        m.put("chats_unreadCounterText", bestText(accentOnBg));
        m.put("chat_wallpaper", gray);
        m.put("chat_inBubble", raised);
        m.put("chat_inBubbleSelected", shift(raised, bgDark ? 0.05f : -0.05f));
        m.put("chat_messageTextIn", inText);
        m.put("chat_inTimeText", ensureContrast(mix(raised, inText, 0.62f), raised, TEXT_CONTRAST));
        m.put("chat_messageLinkIn", ensureContrast(accent, raised, MARK_CONTRAST));
        m.put("chat_outBubble", outBubble);
        m.put("chat_outBubbleSelected", outSelected);
        m.put("chat_messageTextOut", outText);
        m.put("chat_outTimeText", ensureContrast(mix(outBubble, outText, 0.70f), outBubble, TEXT_CONTRAST));
        m.put("chat_messageLinkOut", ensureContrast(outText, outBubble, TEXT_CONTRAST));
        m.put("chat_messagePanelBackground", bg);
        m.put("chat_messagePanelText", text);
        m.put("chat_messagePanelHint", textSecondary);
        m.put("chat_messagePanelIcons", textSecondary);
        m.put("chat_messagePanelSend", accentOnBg);
        m.put("dialogBackground", raised);
        m.put("dialogTextBlack", ensureContrast(text, raised, TEXT_CONTRAST));
        m.put("dialogTextGray", ensureContrast(textSecondary, raised, TEXT_CONTRAST));
        m.put("dialogTextBlue", ensureContrast(accent, raised, MARK_CONTRAST));
        m.put("switchTrack", mix(bg, text, 0.30f));
        m.put("switchTrackChecked", accentOnBg);
        return m;
    }

    /** light, dark or amoled from the page color of a theme that has no mode of its own (an .attheme). */
    public static String guessMode(Map<String, Integer> colors) {
        Integer bg = colors.get("windowBackgroundWhite");
        if (bg == null) {
            bg = colors.get("chat_wallpaper");
        }
        if (bg == null) {
            return SofntFTheme.LIGHT;
        }
        double l = luminance(bg);
        if (l < 0.0015) {
            return SofntFTheme.AMOLED;
        }
        return l < 0.18 ? SofntFTheme.DARK : SofntFTheme.LIGHT;
    }

    // ------------------------------------------------------------------ color math

    /** WCAG relative luminance, 0 (black) to 1 (white). */
    public static double luminance(int argb) {
        return 0.2126 * lin((argb >> 16) & 0xFF) + 0.7152 * lin((argb >> 8) & 0xFF) + 0.0722 * lin(argb & 0xFF);
    }

    private static double lin(int c) {
        double s = c / 255.0;
        return s <= 0.03928 ? s / 12.92 : Math.pow((s + 0.055) / 1.055, 2.4);
    }

    public static double contrast(int a, int b) {
        double la = luminance(a), lb = luminance(b);
        return (Math.max(la, lb) + 0.05) / (Math.min(la, lb) + 0.05);
    }

    /** Moves the lightness of fg away from bg until the contrast is enough (keeps the hue). */
    public static int ensureContrast(int fg, int bg, double min) {
        fg |= 0xFF000000;
        if (contrast(fg, bg) >= min) {
            return fg;
        }
        float[] hsl = toHsl(fg);
        // keep the side the color is already on (lighter or darker than the surface), unless that side cannot reach the contrast
        boolean lighter = luminance(fg) > luminance(bg);
        if (contrast(lighter ? 0xFFFFFFFF : 0xFF000000, bg) < min) {
            lighter = !lighter;
        }
        for (int i = 0; i < 100; i++) {
            hsl[2] += lighter ? 0.01f : -0.01f;
            hsl[2] = Math.max(0f, Math.min(1f, hsl[2]));
            int c = fromHsl(hsl[0], hsl[1], hsl[2]);
            if (contrast(c, bg) >= min) {
                return c;
            }
            if (hsl[2] <= 0f || hsl[2] >= 1f) {
                break;
            }
        }
        return lighter ? 0xFFFFFFFF : 0xFF000000;
    }

    /** Near-white or near-black, whichever reads better on the given surface. */
    public static int bestText(int surface) {
        int light = 0xFFFFFFFF, dark = 0xFF101418;
        return contrast(light, surface) >= contrast(dark, surface) ? light : dark;
    }

    public static int mix(int a, int b, float t) {
        int r = Math.round(((a >> 16) & 0xFF) * (1 - t) + ((b >> 16) & 0xFF) * t);
        int g = Math.round(((a >> 8) & 0xFF) * (1 - t) + ((b >> 8) & 0xFF) * t);
        int bl = Math.round((a & 0xFF) * (1 - t) + (b & 0xFF) * t);
        return 0xFF000000 | (r << 16) | (g << 8) | bl;
    }

    private static int shift(int argb, float dl) {
        float[] hsl = toHsl(argb);
        return fromHsl(hsl[0], hsl[1], Math.max(0f, Math.min(1f, hsl[2] + dl)));
    }

    static float[] toHsl(int argb) {
        float r = ((argb >> 16) & 0xFF) / 255f, g = ((argb >> 8) & 0xFF) / 255f, b = (argb & 0xFF) / 255f;
        float max = Math.max(r, Math.max(g, b)), min = Math.min(r, Math.min(g, b));
        float l = (max + min) / 2f, h = 0f, s = 0f;
        float d = max - min;
        if (d > 1e-6f) {
            s = l > 0.5f ? d / (2f - max - min) : d / (max + min);
            if (max == r) {
                h = ((g - b) / d + (g < b ? 6f : 0f)) / 6f;
            } else if (max == g) {
                h = ((b - r) / d + 2f) / 6f;
            } else {
                h = ((r - g) / d + 4f) / 6f;
            }
        }
        return new float[]{h, s, l};
    }

    static int fromHsl(float h, float s, float l) {
        float r, g, b;
        if (s <= 1e-6f) {
            r = g = b = l;
        } else {
            float q = l < 0.5f ? l * (1 + s) : l + s - l * s;
            float p = 2 * l - q;
            r = hue(p, q, h + 1f / 3f);
            g = hue(p, q, h);
            b = hue(p, q, h - 1f / 3f);
        }
        return 0xFF000000 | (Math.round(r * 255) << 16) | (Math.round(g * 255) << 8) | Math.round(b * 255);
    }

    private static float hue(float p, float q, float t) {
        if (t < 0) t += 1;
        if (t > 1) t -= 1;
        if (t < 1f / 6f) return p + (q - p) * 6f * t;
        if (t < 0.5f) return q;
        if (t < 2f / 3f) return p + (q - p) * (2f / 3f - t) * 6f;
        return p;
    }
}
