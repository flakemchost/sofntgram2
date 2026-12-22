package com.sofnt.messenger.ui;

import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;

/** Turns the problem codes of the gift core into texts for the screen. */
public final class SofntGiftErrors {
    private SofntGiftErrors() {}

    public static String text(String code) {
        String base = code.contains(":") ? code.substring(0, code.indexOf(':')) : code;
        String detail = code.contains(":") ? code.substring(code.indexOf(':') + 1).trim() : "";
        int res;
        switch (base) {
            case "gift_name_invalid":
                res = R.string.SofntErrName;
                break;
            case "skins_empty":
                res = R.string.SofntErrNoImage;
                break;
            case "colors_empty":
                res = R.string.SofntErrColors;
                break;
            case "patterns_empty":
                res = R.string.SofntErrPatterns;
                break;
            case "skins_limit_for_regular_users":
                res = R.string.SofntErrSkinsLimit;
                break;
            case "image_not_png":
            case "image_not_gif":
            case "image_unreadable":
            case "image_empty":
            case "media_unknown_format":
            case "media_unreadable":
            case "media_empty":
                res = R.string.SofntErrImage;
                break;
            case "image_too_heavy":
            case "media_too_heavy":
                res = R.string.SofntErrHeavy;
                break;
            case "image_too_large_px":
            case "media_too_large_px":
                res = R.string.SofntErrSize;
                break;
            case "image_not_square":
                res = R.string.SofntErrSquare;
                break;
            case "media_too_long":
                res = R.string.SofntErrTooLong;
                break;
            case "media_extension_mismatch":
                res = R.string.SofntErrMismatch;
                break;
            case "gift_too_heavy":
                res = R.string.SofntErrGiftHeavy;
                break;
            case "not_allowed":
                res = R.string.SofntErrNotAllowed;
                break;
            case "gift_missing":
                res = R.string.SofntErrGiftMissing;
                break;
            case "combinations_too_many":
                res = R.string.SofntErrCombos;
                break;
            case "zip_duplicate":
                res = R.string.SofntErrZipDuplicate;
                break;
            case "zip_bomb":
                res = R.string.SofntErrZipBomb;
                break;
            case "drawables_too_big":
            case "scene_missing_or_big":
            case "scene_broken":
            case "scene_unknown_color":
            case "drawable_invalid":
            case "module_missing_or_big":
            case "module_invalid":
            case "manifest_broken":
                res = R.string.SofntErrSkinScript;
                return LocaleController.getString(res) + " (" + code + ")";
            default:
                return code;
        }
        String message = LocaleController.getString(res);
        return detail.isEmpty() ? message : message + " (" + detail + ")";
    }
}
