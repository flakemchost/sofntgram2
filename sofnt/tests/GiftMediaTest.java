import com.sofnt.messenger.gifts.*;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.zip.GZIPOutputStream;

/** Tests of the five media formats and their limits. The files are built by hand, so no image library is involved. */
public class GiftMediaTest {
    static int passed = 0, failed = 0;

    static void check(boolean ok, String what) {
        if (ok) { passed++; } else { failed++; System.out.println("FAIL: " + what); }
    }

    static void le16(ByteArrayOutputStream o, int v) { o.write(v & 0xFF); o.write((v >> 8) & 0xFF); }
    static void le24(ByteArrayOutputStream o, int v) { le16(o, v); o.write((v >> 16) & 0xFF); }
    static void le32(ByteArrayOutputStream o, int v) { le16(o, v & 0xFFFF); le16(o, (v >>> 16) & 0xFFFF); }

    /** A GIF with the given number of frames, each shown for delayCs hundredths of a second. */
    static byte[] gif(int w, int h, int frames, int delayCs) {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        o.write("GIF89a".getBytes(StandardCharsets.US_ASCII), 0, 6);
        le16(o, w); le16(o, h);
        o.write(0x00); o.write(0); o.write(0);
        for (int i = 0; i < frames; i++) {
            o.write(0x21); o.write(0xF9); o.write(0x04); o.write(0x00); le16(o, delayCs); o.write(0); o.write(0);
            o.write(0x2C); le16(o, 0); le16(o, 0); le16(o, w); le16(o, h); o.write(0x00);
            o.write(0x02);
            o.write(0x02); o.write(0x44); o.write(0x01);
            o.write(0x00);
        }
        o.write(0x3B);
        return o.toByteArray();
    }

    static void riff(ByteArrayOutputStream o, String id, byte[] payload) {
        o.write(id.getBytes(StandardCharsets.US_ASCII), 0, 4);
        le32(o, payload.length);
        o.write(payload, 0, payload.length);
        if ((payload.length & 1) == 1) o.write(0);
    }

    static byte[] webpHeader(ByteArrayOutputStream body) {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        o.write("RIFF".getBytes(StandardCharsets.US_ASCII), 0, 4);
        le32(o, body.size() + 4);
        o.write("WEBP".getBytes(StandardCharsets.US_ASCII), 0, 4);
        byte[] b = body.toByteArray();
        o.write(b, 0, b.length);
        return o.toByteArray();
    }

    /** An animated WebP: canvas w x h and one frame per entry of durationsMs. */
    static byte[] webpAnimated(int w, int h, int... durationsMs) {
        ByteArrayOutputStream body = new ByteArrayOutputStream();
        ByteArrayOutputStream x = new ByteArrayOutputStream();
        x.write(0x02); x.write(0); x.write(0); x.write(0); le24(x, w - 1); le24(x, h - 1);
        riff(body, "VP8X", x.toByteArray());
        for (int d : durationsMs) {
            ByteArrayOutputStream f = new ByteArrayOutputStream();
            le24(f, 0); le24(f, 0); le24(f, w - 1); le24(f, h - 1); le24(f, d); f.write(0);
            riff(body, "ANMF", f.toByteArray());
        }
        return webpHeader(body);
    }

    static byte[] webpLossless(int w, int h) {
        ByteArrayOutputStream body = new ByteArrayOutputStream();
        ByteArrayOutputStream p = new ByteArrayOutputStream();
        p.write(0x2F); le32(p, (w - 1) | ((h - 1) << 14));
        riff(body, "VP8L", p.toByteArray());
        return webpHeader(body);
    }

    static byte[] webpLossy(int w, int h) {
        ByteArrayOutputStream body = new ByteArrayOutputStream();
        ByteArrayOutputStream p = new ByteArrayOutputStream();
        p.write(0); p.write(0); p.write(0); p.write(0x9D); p.write(0x01); p.write(0x2A); le16(p, w); le16(p, h);
        riff(body, "VP8 ", p.toByteArray());
        return webpHeader(body);
    }

    static byte[] tgs(String json) throws IOException {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        try (GZIPOutputStream z = new GZIPOutputStream(o)) { z.write(json.getBytes(StandardCharsets.UTF_8)); }
        return o.toByteArray();
    }

    static String lottie(double fr, double ip, double op, int w, int h) {
        return "{\"tgs\":1,\"v\":\"5.5.2\",\"fr\":" + fr + ",\"ip\":" + ip + ",\"op\":" + op + ",\"w\":" + w + ",\"h\":" + h + ",\"layers\":[]}";
    }

    static byte[] pngHeaderOnly(int w, int h, int totalBytes) {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        byte[] sig = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A};
        o.write(sig, 0, 8);
        le32(o, 0); // placeholder, replaced below
        byte[] b = o.toByteArray();
        ByteArrayOutputStream r = new ByteArrayOutputStream();
        r.write(sig, 0, 8);
        r.write(0); r.write(0); r.write(0); r.write(13);
        r.write("IHDR".getBytes(StandardCharsets.US_ASCII), 0, 4);
        r.write((w >>> 24) & 0xFF); r.write((w >>> 16) & 0xFF); r.write((w >>> 8) & 0xFF); r.write(w & 0xFF);
        r.write((h >>> 24) & 0xFF); r.write((h >>> 16) & 0xFF); r.write((h >>> 8) & 0xFF); r.write(h & 0xFF);
        byte[] head = r.toByteArray();
        return Arrays.copyOf(head, Math.max(totalBytes, head.length));
    }

    static byte[] riv(int total) {
        byte[] b = new byte[total];
        b[0] = 'R'; b[1] = 'I'; b[2] = 'V'; b[3] = 'E';
        return b;
    }

    public static void main(String[] args) throws Exception {
        // ---- recognised by content
        check(GiftMedia.detect(pngHeaderOnly(10, 10, 40)) == GiftMedia.Type.PNG, "detect png");
        check(GiftMedia.detect(gif(4, 4, 1, 10)) == GiftMedia.Type.GIF, "detect gif");
        check(GiftMedia.detect(webpLossless(8, 8)) == GiftMedia.Type.WEBP, "detect webp");
        check(GiftMedia.detect(tgs(lottie(60, 0, 60, 512, 512))) == GiftMedia.Type.TGS, "detect tgs");
        check(GiftMedia.detect(riv(100)) == GiftMedia.Type.RIV, "detect riv");
        check(GiftMedia.detect("hello world".getBytes()) == null && GiftMedia.detect(new byte[0]) == null && GiftMedia.detect(null) == null, "unknown data");
        check("media_unknown_format".equals(GiftMedia.check("<html>not an image</html>".getBytes())), "text file refused");
        check("media_empty".equals(GiftMedia.check(new byte[0])) && "media_empty".equals(GiftMedia.check(null)), "empty refused");

        // ---- PNG
        GiftMedia.Info p = GiftMedia.analyze(pngHeaderOnly(640, 480, 100));
        check(p.type == GiftMedia.Type.PNG && p.width == 640 && p.height == 480 && !p.animated, "png size read");
        check(GiftMedia.check(pngHeaderOnly(2048, 2048, 100)) == null, "png 2048x2048 fine");
        check("media_too_large_px".equals(GiftMedia.check(pngHeaderOnly(2049, 100, 100))) && "media_too_large_px".equals(GiftMedia.check(pngHeaderOnly(100, 4000, 100))), "png over 2048 refused");
        check(GiftMedia.check(pngHeaderOnly(100, 100, 16 * 1024 * 1024)) == null, "png of exactly 16 MB fine");
        check("media_too_heavy".equals(GiftMedia.check(pngHeaderOnly(100, 100, 16 * 1024 * 1024 + 1))), "png over 16 MB refused");
        check("media_unreadable".equals(GiftMedia.check(Arrays.copyOf(new byte[]{(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 0, 0}, 30))), "png without a header chunk refused");
        check(GiftMedia.cardType(p).equals("image"), "png is an image");

        // ---- GIF
        GiftMedia.Info g1 = GiftMedia.analyze(gif(100, 50, 1, 10));
        check(g1.width == 100 && g1.height == 50 && !g1.animated && g1.durationMs == 0, "single frame gif is not animated");
        GiftMedia.Info g10 = GiftMedia.analyze(gif(64, 64, 10, 10));
        check(g10.animated && g10.durationMs == 1000, "10 frames x 0.1 s = 1 s (" + g10.durationMs + ")");
        check(GiftMedia.analyze(gif(8, 8, 5, 0)).durationMs == 500, "a delay of 0 counts as 0.1 s");
        check(GiftMedia.check(gif(8, 8, 60, 100)) == null && GiftMedia.analyze(gif(8, 8, 60, 100)).durationMs == 60000, "gif of exactly 60 s fine");
        check("media_too_long".equals(GiftMedia.check(gif(8, 8, 61, 100))), "gif of 61 s refused");
        check("media_too_large_px".equals(GiftMedia.check(gif(2049, 10, 3, 5))), "gif wider than 2048 refused");
        byte[] cut = gif(8, 8, 4, 10);
        check("media_unreadable".equals(GiftMedia.check(Arrays.copyOf(cut, cut.length - 12))), "a cut gif is refused");
        check(GiftMedia.cardType(g10).equals("animation") && GiftMedia.cardType(g1).equals("animation"), "gif is always an animation card");

        // ---- WebP
        GiftMedia.Info wl = GiftMedia.analyze(webpLossless(300, 200));
        check(wl.type == GiftMedia.Type.WEBP && wl.width == 300 && wl.height == 200 && !wl.animated, "lossless webp size");
        GiftMedia.Info wy = GiftMedia.analyze(webpLossy(320, 240));
        check(wy.width == 320 && wy.height == 240 && !wy.animated, "lossy webp size");
        GiftMedia.Info wa = GiftMedia.analyze(webpAnimated(512, 256, 100, 200, 300));
        check(wa.animated && wa.width == 512 && wa.height == 256 && wa.durationMs == 600, "animated webp: size and 600 ms");
        check(GiftMedia.cardType(wa).equals("animation") && GiftMedia.cardType(wl).equals("image"), "webp card type follows the file");
        check("media_too_large_px".equals(GiftMedia.check(webpLossless(3000, 100))), "webp over 2048 refused");
        int[] manyFrames = new int[61]; Arrays.fill(manyFrames, 1000);
        check("media_too_long".equals(GiftMedia.check(webpAnimated(64, 64, manyFrames))), "animated webp of 61 s refused");
        int[] okFrames = new int[60]; Arrays.fill(okFrames, 1000);
        check(GiftMedia.check(webpAnimated(64, 64, okFrames)) == null, "animated webp of 60 s fine");

        // ---- TGS: any canvas, up to a minute
        GiftMedia.Info t = GiftMedia.analyze(tgs(lottie(60, 0, 300, 512, 512)));
        check(t.type == GiftMedia.Type.TGS && t.animated && t.durationMs == 5000 && t.width == 512, "tgs: 5 s, 512 px");
        check(GiftMedia.check(tgs(lottie(60, 0, 60, 9000, 9000))) == null, "tgs with a huge canvas is fine");
        check(GiftMedia.check(tgs(lottie(30, 0, 1800, 512, 512))) == null, "tgs of exactly 60 s fine");
        check("media_too_long".equals(GiftMedia.check(tgs(lottie(30, 0, 1830, 512, 512)))), "tgs of 61 s refused");
        check(GiftMedia.analyze(tgs(lottie(60, 30, 90, 100, 100))).durationMs == 1000, "tgs counts from in-point to out-point");
        check("media_unreadable".equals(GiftMedia.check(tgs("{broken json"))), "tgs with broken json refused");
        check("media_unreadable".equals(GiftMedia.check(tgs("{\"fr\":0,\"ip\":0,\"op\":10,\"w\":1,\"h\":1,\"layers\":[]}"))), "tgs with frame rate 0 refused");
        check("media_unreadable".equals(GiftMedia.check(new byte[]{0x1F, (byte) 0x8B, 8, 0, 0, 0, 0, 0, 0, 0, 1, 2, 3})), "gzip that is not a gzip stream refused");
        check(GiftMedia.cardType(t).equals("animation"), "tgs is an animation");
        // a tiny file that unpacks to a huge one
        ByteArrayOutputStream bomb = new ByteArrayOutputStream();
        try (GZIPOutputStream z = new GZIPOutputStream(bomb)) {
            byte[] zeros = new byte[1024 * 1024];
            for (int i = 0; i < 40; i++) z.write(zeros);
        }
        check(bomb.size() < 200 * 1024 && "media_too_heavy".equals(GiftMedia.check(bomb.toByteArray())), "unpack bomb refused (" + bomb.size() + " bytes packed)");

        // ---- RIV: only weight can be checked
        check(GiftMedia.check(riv(1000)) == null && GiftMedia.analyze(riv(10)).type == GiftMedia.Type.RIV, "riv accepted");
        check(GiftMedia.check(riv(8 * 1024 * 1024)) == null && "media_too_heavy".equals(GiftMedia.check(riv(8 * 1024 * 1024 + 1))), "riv up to 8 MB");
        check(GiftMedia.cardType(GiftMedia.analyze(riv(10))).equals("rive"), "riv card type is rive");

        // ---- limits per format
        check(GiftMedia.maxBytes(GiftMedia.Type.PNG) == 16L << 20 && GiftMedia.maxBytes(GiftMedia.Type.GIF) == 16L << 20 && GiftMedia.maxBytes(GiftMedia.Type.WEBP) == 16L << 20, "16 MB for pictures");
        check(GiftMedia.maxBytes(GiftMedia.Type.TGS) == 8L << 20 && GiftMedia.maxBytes(GiftMedia.Type.RIV) == 8L << 20, "8 MB for tgs and riv");
        check(GiftMedia.Type.fromExt("TGS") == GiftMedia.Type.TGS && GiftMedia.Type.fromExt("jpg") == null, "type from extension");

        // ---- the validator accepts the new card files and types
        Gift g = new Gift();
        g.id = "media-gift"; g.name = "Media Gift"; g.authorId = 1; g.createdAt = 1; g.updatedAt = 1;
        g.colors.add(new Gift.ColorEntry("c", "C", 1, 2, 3));
        g.patterns.add(new Gift.PatternEntry("p", "P", null));
        String[][] cards = {{"png", "image"}, {"gif", "animation"}, {"webp", "image"}, {"webp", "animation"}, {"tgs", "animation"}, {"riv", "rive"}};
        java.util.Map<String, SkinInfo> infos = new java.util.HashMap<>();
        for (int i = 0; i < cards.length; i++) {
            String id = "s" + i;
            g.skins.add(new Gift.SkinEntry(id, "Skin", id));
            infos.put(id, new SkinInfo(id, "Skin", i == 0, "card." + cards[i][0], cards[i][1]));
        }
        check(GiftValidator.validate(g, infos, true).isEmpty(), "all card file types validate: " + GiftValidator.validate(g, infos, true));
        infos.put("s1", new SkinInfo("s1", "Skin", false, "card.gif", "image"));
        check(GiftValidator.validate(g, infos, true).contains("skin_card_type_mismatch: s1"), "gif marked as image refused");
        infos.put("s1", new SkinInfo("s1", "Skin", false, "card.gif", "animation"));
        infos.put("s5", new SkinInfo("s5", "Skin", false, "card.riv", "image"));
        check(GiftValidator.validate(g, infos, true).contains("skin_card_type_mismatch: s5"), "riv marked as image refused");
        infos.put("s5", new SkinInfo("s5", "Skin", false, "card.bmp", "image"));
        check(GiftValidator.validate(g, infos, true).contains("skin_card_file_invalid: s5"), "unknown card file extension refused");

        // ---- a gift made from all five formats builds, saves, and loads back
        GiftDraft d = new GiftDraft();
        d.name = "All Formats"; d.authorId = 7; d.supporter = true;
        d.skins.add(new GiftDraft.Skin("Png", GiftStorageTest.image("png", 40, 40)));
        d.skins.add(new GiftDraft.Skin("Gif", gif(30, 30, 4, 10)));
        d.skins.add(new GiftDraft.Skin("Webp", webpAnimated(30, 30, 100, 100)));
        d.skins.add(new GiftDraft.Skin("Tgs", tgs(lottie(60, 0, 120, 512, 512))));
        d.skins.add(new GiftDraft.Skin("Riv", riv(500)));
        check(d.skins.get(1).format.equals("GIF") && d.skins.get(1).animated && d.skins.get(3).format.equals("TGS") && d.skins.get(4).format.equals("RIV") && !d.skins.get(0).animated, "draft skins know their format");
        d.colors.add(new GiftDraft.ColorOption("Snow White", 240, 242, 246));
        d.patterns.add(new GiftDraft.PatternOption("No Pattern", null));
        GiftBuilder.Built b = GiftBuilder.build(d, new java.util.HashSet<>(), GiftStorageTest.PROBE, 100, 1);
        check(b.ok(), "gift of five formats builds: " + b.errors);
        check(b.files.containsKey("png/card.png") && b.files.containsKey("gif/card.gif") && b.files.containsKey("webp/card.webp") && b.files.containsKey("tgs/card.tgs") && b.files.containsKey("riv/card.riv"), "each file gets its own extension");
        check(b.infos.get("webp").cardType.equals("animation") && b.infos.get("riv").cardType.equals("rive") && b.infos.get("png").cardType.equals("image"), "card types in info.json");
        LocalGiftRepository repo = new LocalGiftRepository(java.nio.file.Files.createTempDirectory("sofnt-m").toFile());
        repo.writeGift(b.gift, b.infos, b.numbers, b.files);
        Gift back = repo.readGift("all-formats");
        GiftDraft again = GiftEditing.draftFrom(repo, back);
        check(again.skins.size() == 5 && again.skins.get(3).format.equals("TGS") && Arrays.equals(again.skins.get(4).data, riv(500)), "all five formats read back unchanged");
        check(repo.skinCardFile("all-formats", back.skins.get(3), repo.readSkinInfos(back).get("tgs")).getName().equals("card.tgs"), "card file of a tgs skin");

        // ---- total weight of a gift
        GiftDraft heavy = new GiftDraft();
        heavy.name = "Heavy"; heavy.authorId = 7;
        for (int i = 0; i < 7; i++) heavy.skins.add(new GiftDraft.Skin("Skin " + (char) ('A' + i), pngHeaderOnly(100, 100, 15 * 1024 * 1024)));
        heavy.colors.add(new GiftDraft.ColorOption("Snow White", 1, 2, 3));
        heavy.patterns.add(new GiftDraft.PatternOption("No Pattern", null));
        check(GiftBuilder.build(heavy, new java.util.HashSet<>(), GiftStorageTest.PROBE, 1, 1).errors.contains("gift_too_heavy"), "7 skins of 15 MB are over the 96 MB limit of a regular user");
        heavy.supporter = true;
        check(GiftBuilder.build(heavy, new java.util.HashSet<>(), GiftStorageTest.PROBE, 1, 1).ok(), "a supporter has room for it");

        System.out.println("media tests: passed " + passed + ", failed " + failed);
        System.exit(failed == 0 ? 0 : 1);
    }
}
