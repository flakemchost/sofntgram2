package com.sofnt.messenger.gifts;

/** Checks of the image files of a gift: real PNG / GIF, size in bytes and in pixels. */
public final class GiftImages {
    private GiftImages() {}

    /** Reads the size of an image without decoding it. Android uses BitmapFactory, the tests use ImageIO. */
    public interface ImageProbe {
        /** @return {width, height}, or null when the data is not a readable image */
        int[] size(byte[] data);
    }

    public static boolean isPng(byte[] d) {
        return d != null && d.length > 8 && (d[0] & 0xFF) == 0x89 && d[1] == 'P' && d[2] == 'N' && d[3] == 'G'
                && d[4] == 0x0D && d[5] == 0x0A && d[6] == 0x1A && d[7] == 0x0A;
    }

    public static boolean isGif(byte[] d) {
        return d != null && d.length > 6 && d[0] == 'G' && d[1] == 'I' && d[2] == 'F' && d[3] == '8'
                && (d[4] == '7' || d[4] == '9') && d[5] == 'a';
    }

    /**
     * @return null when fine, otherwise a problem code
     * @param gif true when a GIF is expected, false for a PNG
     */
    public static String check(byte[] data, boolean gif, int maxSidePx, boolean mustBeSquare, long maxBytes, ImageProbe probe) {
        if (data == null || data.length == 0) {
            return "image_empty";
        }
        if (data.length > maxBytes) {
            return "image_too_heavy";
        }
        if (gif ? !isGif(data) : !isPng(data)) {
            return gif ? "image_not_gif" : "image_not_png";
        }
        int[] size = probe.size(data);
        if (size == null || size[0] <= 0 || size[1] <= 0) {
            return "image_unreadable";
        }
        if (size[0] > maxSidePx || size[1] > maxSidePx) {
            return "image_too_large_px";
        }
        if (mustBeSquare && size[0] != size[1]) {
            return "image_not_square";
        }
        return null;
    }
}
