package com.sofnt.messenger.gifts;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.zip.GZIPInputStream;

/**
 * The picture or animation of a skin. Five formats are allowed: PNG, GIF, WebP (still or animated),
 * TGS (Telegram's Lottie sticker) and RIV (Rive). The format is found from the first bytes of the file, never from its name.
 *
 * Limits, everything is checked before a skin is accepted:
 *  - PNG, GIF, WebP: up to 2048 x 2048 pixels and 16 MB;
 *  - TGS: any canvas size (it is vector), up to 8 MB packed;
 *  - RIV: up to 8 MB (the size of the artboard is not read from the file);
 *  - every animation (GIF, animated WebP, TGS) lasts at most 60 seconds. RIV length cannot be read from the file, so only its weight is limited.
 */
public final class GiftMedia {
    private GiftMedia() {}

    public enum Type {
        PNG("png"), GIF("gif"), WEBP("webp"), TGS("tgs"), RIV("riv");

        public final String ext;

        Type(String ext) {
            this.ext = ext;
        }

        public static Type fromExt(String ext) {
            for (Type t : values()) {
                if (t.ext.equalsIgnoreCase(ext)) {
                    return t;
                }
            }
            return null;
        }
    }

    public static final int MAX_SIDE_PX = 2048;
    public static final long MAX_BYTES_IMAGE = 16L * 1024 * 1024;   // PNG, GIF, WebP
    public static final long MAX_BYTES_TGS = 8L * 1024 * 1024;      // packed
    public static final long MAX_BYTES_RIV = 8L * 1024 * 1024;
    public static final long MAX_TGS_UNPACKED_BYTES = 32L * 1024 * 1024; // protection against a tiny file that unpacks to gigabytes
    public static final long MAX_ANIMATION_MS = 60_000L;

    /** What was found in a file. width and height are 0 when they could not be read (always for RIV). */
    public static final class Info {
        public final Type type;
        public final int width;
        public final int height;
        public final boolean animated;
        public final long durationMs;   // 0 when it is not an animation or not known (RIV)
        public final long bytes;
        public final boolean unpackedTooBig;

        Info(Type type, int width, int height, boolean animated, long durationMs, long bytes, boolean unpackedTooBig) {
            this.type = type;
            this.width = width;
            this.height = height;
            this.animated = animated;
            this.durationMs = durationMs;
            this.bytes = bytes;
            this.unpackedTooBig = unpackedTooBig;
        }
    }

    public static long maxBytes(Type t) {
        switch (t) {
            case TGS:
                return MAX_BYTES_TGS;
            case RIV:
                return MAX_BYTES_RIV;
            default:
                return MAX_BYTES_IMAGE;
        }
    }

    // ------------------------------------------------------------------ detecting

    public static Type detect(byte[] d) {
        if (d == null || d.length < 4) {
            return null;
        }
        if (GiftImages.isPng(d)) {
            return Type.PNG;
        }
        if (GiftImages.isGif(d)) {
            return Type.GIF;
        }
        if (d.length >= 12 && d[0] == 'R' && d[1] == 'I' && d[2] == 'F' && d[3] == 'F' && d[8] == 'W' && d[9] == 'E' && d[10] == 'B' && d[11] == 'P') {
            return Type.WEBP;
        }
        if ((d[0] & 0xFF) == 0x1F && (d[1] & 0xFF) == 0x8B) {
            return Type.TGS;
        }
        if (d[0] == 'R' && d[1] == 'I' && d[2] == 'V' && d[3] == 'E') {
            return Type.RIV;
        }
        return null;
    }

    /** @return the facts about the file, or null when it is not one of the five formats */
    public static Info analyze(byte[] d) {
        Type t = detect(d);
        if (t == null) {
            return null;
        }
        switch (t) {
            case PNG:
                return png(d);
            case GIF:
                return gif(d);
            case WEBP:
                return webp(d);
            case TGS:
                return tgs(d);
            default:
                return new Info(Type.RIV, 0, 0, true, 0, d.length, false);
        }
    }

    /** @return null when the file is fine, otherwise a problem code */
    public static String check(byte[] d) {
        if (d == null || d.length == 0) {
            return "media_empty";
        }
        Info i = analyze(d);
        if (i == null) {
            return "media_unknown_format";
        }
        if (i.bytes > maxBytes(i.type) || i.unpackedTooBig) {
            return "media_too_heavy";
        }
        if (i.type != Type.RIV && (i.width <= 0 || i.height <= 0)) {
            return "media_unreadable";
        }
        if ((i.type == Type.PNG || i.type == Type.GIF || i.type == Type.WEBP) && (i.width > MAX_SIDE_PX || i.height > MAX_SIDE_PX)) {
            return "media_too_large_px";
        }
        if (i.animated && i.type != Type.RIV && i.durationMs > MAX_ANIMATION_MS) {
            return "media_too_long";
        }
        return null;
    }

    /** The type that goes into info.json: image, animation, or rive. */
    public static String cardType(Info i) {
        switch (i.type) {
            case PNG:
                return SkinInfo.TYPE_IMAGE;
            case GIF:
            case TGS:
                return SkinInfo.TYPE_ANIMATION;
            case RIV:
                return SkinInfo.TYPE_RIVE;
            default:
                return i.animated ? SkinInfo.TYPE_ANIMATION : SkinInfo.TYPE_IMAGE; // WebP is either
        }
    }

    // ------------------------------------------------------------------ PNG

    private static Info png(byte[] d) {
        if (d.length < 24 || d[12] != 'I' || d[13] != 'H' || d[14] != 'D' || d[15] != 'R') {
            return new Info(Type.PNG, 0, 0, false, 0, d.length, false);
        }
        return new Info(Type.PNG, be32(d, 16), be32(d, 20), false, 0, d.length, false);
    }

    // ------------------------------------------------------------------ GIF

    private static Info gif(byte[] d) {
        if (d.length < 13) {
            return new Info(Type.GIF, 0, 0, false, 0, d.length, false);
        }
        int w = le16(d, 6);
        int h = le16(d, 8);
        int pos = 13;
        int packed = d[10] & 0xFF;
        if ((packed & 0x80) != 0) {
            pos += 3 * (1 << ((packed & 7) + 1));
        }
        int frames = 0;
        long totalCs = 0;
        int pendingDelay = 0;
        boolean broken = false;
        while (pos < d.length) {
            int b = d[pos] & 0xFF;
            if (b == 0x3B) {
                break;
            } else if (b == 0x21) {
                if (pos + 1 >= d.length) {
                    broken = true;
                    break;
                }
                if ((d[pos + 1] & 0xFF) == 0xF9 && pos + 5 < d.length) {
                    pendingDelay = le16(d, pos + 4);
                }
                pos = skipSubBlocks(d, pos + 2);
            } else if (b == 0x2C) {
                if (pos + 10 > d.length) {
                    broken = true;
                    break;
                }
                int flags = d[pos + 9] & 0xFF;
                pos += 10;
                if ((flags & 0x80) != 0) {
                    pos += 3 * (1 << ((flags & 7) + 1));
                }
                pos++; // the LZW minimum code size
                pos = skipSubBlocks(d, pos);
                frames++;
                totalCs += pendingDelay <= 1 ? 10 : pendingDelay; // browsers show 0 and 1 as 0.1 s
                pendingDelay = 0;
            } else {
                broken = true;
                break;
            }
            if (pos < 0) {
                broken = true;
                break;
            }
        }
        if (broken || frames == 0) {
            return new Info(Type.GIF, 0, 0, false, 0, d.length, false);
        }
        return new Info(Type.GIF, w, h, frames > 1, frames > 1 ? totalCs * 10 : 0, d.length, false);
    }

    /** pos points at the size byte of the first sub-block. @return the position after the terminator, or -1 when the data ends too early */
    private static int skipSubBlocks(byte[] d, int pos) {
        while (pos < d.length) {
            int size = d[pos] & 0xFF;
            if (size == 0) {
                return pos + 1;
            }
            pos += size + 1;
        }
        return -1;
    }

    // ------------------------------------------------------------------ WebP

    private static Info webp(byte[] d) {
        int w = 0, h = 0;
        boolean animated = false;
        long durationMs = 0;
        int frames = 0;
        int pos = 12;
        while (pos + 8 <= d.length) {
            String id = new String(d, pos, 4, StandardCharsets.US_ASCII);
            long size = le32(d, pos + 4) & 0xFFFFFFFFL;
            int body = pos + 8;
            if (id.equals("VP8X") && body + 10 <= d.length) {
                animated = (d[body] & 0x02) != 0;
                w = 1 + le24(d, body + 4);
                h = 1 + le24(d, body + 7);
            } else if (id.equals("VP8L") && body + 5 <= d.length && (d[body] & 0xFF) == 0x2F) {
                int bits = le32(d, body + 1);
                if (w == 0) {
                    w = (bits & 0x3FFF) + 1;
                    h = ((bits >> 14) & 0x3FFF) + 1;
                }
            } else if (id.equals("VP8 ") && body + 10 <= d.length) {
                if (w == 0) {
                    w = le16(d, body + 6) & 0x3FFF;
                    h = le16(d, body + 8) & 0x3FFF;
                }
            } else if (id.equals("ANMF") && body + 15 <= d.length) {
                durationMs += le24(d, body + 12);
                frames++;
            }
            long next = body + size + (size & 1);
            if (next > d.length) {
                break;
            }
            pos = (int) next;
        }
        boolean isAnimation = animated && frames > 0;
        return new Info(Type.WEBP, w, h, isAnimation, isAnimation ? durationMs : 0, d.length, false);
    }

    // ------------------------------------------------------------------ TGS (a gzipped Lottie animation)

    private static Info tgs(byte[] d) {
        byte[] json;
        try (GZIPInputStream in = new GZIPInputStream(new ByteArrayInputStream(d))) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[64 * 1024];
            long total = 0;
            int n;
            while ((n = in.read(buf)) > 0) {
                total += n;
                if (total > MAX_TGS_UNPACKED_BYTES) {
                    return new Info(Type.TGS, 0, 0, true, 0, d.length, true);
                }
                out.write(buf, 0, n);
            }
            json = out.toByteArray();
        } catch (IOException e) {
            return new Info(Type.TGS, 0, 0, true, 0, d.length, false);
        }
        String text = new String(json, StandardCharsets.UTF_8);
        if (JsonGuard.tooDeep(text, JsonGuard.MAX_DEPTH_MEDIA)) {
            return new Info(Type.TGS, 0, 0, true, 0, d.length, false);
        }
        try {
            JSONObject o = new JSONObject(text);
            double fr = o.getDouble("fr");
            double ip = o.getDouble("ip");
            double op = o.getDouble("op");
            int w = (int) o.getDouble("w");
            int h = (int) o.getDouble("h");
            if (fr <= 0 || op <= ip || !o.has("layers")) {
                return new Info(Type.TGS, 0, 0, true, 0, d.length, false);
            }
            return new Info(Type.TGS, w, h, true, Math.round((op - ip) / fr * 1000.0), d.length, false);
        } catch (JSONException | StackOverflowError e) {
            return new Info(Type.TGS, 0, 0, true, 0, d.length, false);
        }
    }

    // ------------------------------------------------------------------ small readers

    private static int be32(byte[] d, int p) {
        return ((d[p] & 0xFF) << 24) | ((d[p + 1] & 0xFF) << 16) | ((d[p + 2] & 0xFF) << 8) | (d[p + 3] & 0xFF);
    }

    private static int le16(byte[] d, int p) {
        return (d[p] & 0xFF) | ((d[p + 1] & 0xFF) << 8);
    }

    private static int le24(byte[] d, int p) {
        return (d[p] & 0xFF) | ((d[p + 1] & 0xFF) << 8) | ((d[p + 2] & 0xFF) << 16);
    }

    private static int le32(byte[] d, int p) {
        return (d[p] & 0xFF) | ((d[p + 1] & 0xFF) << 8) | ((d[p + 2] & 0xFF) << 16) | ((d[p + 3] & 0xFF) << 24);
    }
}
