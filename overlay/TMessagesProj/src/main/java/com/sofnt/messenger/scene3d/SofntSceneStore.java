package com.sofnt.messenger.scene3d;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;

import com.sofnt.messenger.SofntConfig;
import com.sofnt.messenger.SofntKeys;
import com.sofnt.messenger.theme.SofntFTheme;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.Utilities;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

/**
 * Where the 3D scene lives on the phone: scene.json, model.bin (the .glb / .obj) and the pictures (img_<id>.<ext>) in one folder of
 * the app. The same data goes into and comes out of the "scene3d" block of an .ftheme (toThemeData / applyFromTheme).
 */
public final class SofntSceneStore {
    private SofntSceneStore() {}

    /** A picture that was checked and, when needed, made smaller. */
    public static final class Picture {
        public byte[] bytes;
        public String ext;
        public float aspect;
    }

    public static File dir() {
        File d = new File(ApplicationLoader.applicationContext.getFilesDir(), "sofnt_3d");
        if (!d.isDirectory()) {
            d.mkdirs();
        }
        return d;
    }

    public static File modelFile() {
        return new File(dir(), "model.bin");
    }

    private static File specFile() {
        return new File(dir(), "scene.json");
    }

    private static File imageFile(String fileName) {
        return new File(dir(), "img_" + fileName);
    }

    private static byte[] readAll(File f, long max) throws IOException {
        try (InputStream in = new FileInputStream(f)) {
            ByteArrayOutputStream out = new ByteArrayOutputStream((int) Math.min(f.length(), max));
            byte[] buf = new byte[64 * 1024];
            int n;
            long total = 0;
            while ((n = in.read(buf)) > 0) {
                total += n;
                if (total > max) {
                    throw new IOException("too big");
                }
                out.write(buf, 0, n);
            }
            return out.toByteArray();
        }
    }

    private static void writeAtomic(File f, byte[] data) throws IOException {
        File tmp = new File(f.getParentFile(), f.getName() + ".tmp");
        try (FileOutputStream out = new FileOutputStream(tmp)) {
            out.write(data);
        }
        if (f.exists()) {
            f.delete();
        }
        if (!tmp.renameTo(f)) {
            throw new IOException("rename");
        }
    }

    // ---------------------------------------------------------------- spec and pictures

    public static synchronized SceneSpec loadSpec() {
        try {
            File f = specFile();
            if (f.isFile()) {
                return SceneSpec.fromJson(new String(readAll(f, 2L * 1024 * 1024), StandardCharsets.UTF_8));
            }
        } catch (Throwable ignore) {
            // a broken file means an empty scene
        }
        return new SceneSpec();
    }

    public static synchronized void saveSpec(SceneSpec spec) {
        try {
            writeAtomic(specFile(), spec.toJson().getBytes(StandardCharsets.UTF_8));
        } catch (Throwable ignore) {
            // the scene stays as it was
        }
    }

    /** The pictures of the scene by "id.ext". */
    public static synchronized Map<String, byte[]> readImages(SceneSpec spec) {
        Map<String, byte[]> out = new HashMap<>();
        for (SceneSpec.LayerSpec l : spec.layers) {
            try {
                File f = imageFile(l.fileName());
                if (f.isFile()) {
                    out.put(l.fileName(), readAll(f, SofntFTheme.MAX_IMAGE_BYTES));
                }
            } catch (Throwable ignore) {
                // this picture is left out
            }
        }
        return out;
    }

    public static synchronized void writeImage(String fileName, byte[] data) throws IOException {
        writeAtomic(imageFile(fileName), data);
    }

    public static synchronized void deleteImage(String fileName) {
        imageFile(fileName).delete();
    }

    /** Reads a picture from the phone, checks that it can be shown and keeps it under the size limit of a theme. Null: not a picture. */
    public static Picture readPicture(Context context, Uri uri) {
        try (InputStream in = context.getContentResolver().openInputStream(uri)) {
            if (in == null) {
                return null;
            }
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[64 * 1024];
            int n;
            long total = 0;
            while ((n = in.read(buf)) > 0) {
                total += n;
                if (total > 40L * 1024 * 1024) {
                    return null;
                }
                out.write(buf, 0, n);
            }
            byte[] data = out.toByteArray();
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            BitmapFactory.decodeByteArray(data, 0, data.length, o);
            if (o.outWidth <= 0 || o.outHeight <= 0) {
                return null;
            }
            Picture p = new Picture();
            String ext = SofntFTheme.imageExt(data);
            if (ext != null && data.length <= SofntFTheme.MAX_IMAGE_BYTES && Math.max(o.outWidth, o.outHeight) <= 2048) {
                p.bytes = data;
                p.ext = ext;
                p.aspect = o.outWidth / (float) o.outHeight;
                return p;
            }
            int sample = 1;
            while (Math.max(o.outWidth, o.outHeight) / sample > 2048) {
                sample *= 2;
            }
            BitmapFactory.Options d = new BitmapFactory.Options();
            d.inSampleSize = sample;
            Bitmap b = BitmapFactory.decodeByteArray(data, 0, data.length, d);
            if (b == null) {
                return null;
            }
            boolean alpha = b.hasAlpha();
            int quality = 92;
            byte[] enc;
            do {
                ByteArrayOutputStream bo = new ByteArrayOutputStream();
                b.compress(alpha ? Bitmap.CompressFormat.PNG : Bitmap.CompressFormat.JPEG, alpha ? 100 : quality, bo);
                enc = bo.toByteArray();
                if (enc.length > SofntFTheme.MAX_IMAGE_BYTES) {
                    if (!alpha && quality > 50) {
                        quality -= 15;
                    } else {
                        Bitmap smaller = Bitmap.createScaledBitmap(b, Math.max(1, b.getWidth() * 3 / 4), Math.max(1, b.getHeight() * 3 / 4), true);
                        b.recycle();
                        b = smaller;
                    }
                }
            } while (enc.length > SofntFTheme.MAX_IMAGE_BYTES && b.getWidth() > 64);
            p.bytes = enc;
            p.ext = alpha ? "png" : "jpg";
            p.aspect = b.getWidth() / (float) b.getHeight();
            b.recycle();
            return enc.length > SofntFTheme.MAX_IMAGE_BYTES ? null : p;
        } catch (Throwable t) {
            return null;
        }
    }

    /** The model as a scene (an empty scene when there is no model or it cannot be read). */
    public static Scene3d loadModelScene() {
        try {
            File f = modelFile();
            if (f.isFile()) {
                Scene3d s = ObjParser.parseAny(readAll(f, 50L * 1024 * 1024));
                if (!s.meshes.isEmpty()) {
                    return s;
                }
            }
        } catch (Throwable ignore) {
            // fall through to an empty scene
        }
        return new Scene3d();
    }

    // ---------------------------------------------------------------- the .ftheme

    /** The whole scene as the block of an .ftheme; null when there is nothing to keep. */
    public static synchronized SofntFTheme.Scene3dData toThemeData() {
        SceneSpec spec = loadSpec();
        boolean hasModel = Sofnt3dBackground.hasModel();
        if (!hasModel && spec.layers.isEmpty() && spec.camera == null) {
            return null;
        }
        SofntFTheme.Scene3dData d = new SofntFTheme.Scene3dData();
        d.spec = spec.toJson().getBytes(StandardCharsets.UTF_8);
        try {
            if (hasModel) {
                d.model = readAll(modelFile(), SofntFTheme.MAX_SCENE_MODEL_BYTES);
                d.modelExt = GlbParser.looksLikeGlb(d.model) ? "glb" : "obj";
            }
        } catch (Throwable ignore) {
            d.model = null; // too big for a theme: the scene is saved without it
        }
        d.images.putAll(readImages(spec));
        return d;
    }

    /** A theme with a 3D background: its scene replaces the one in the settings and the 3D background is switched on. */
    public static void applyFromTheme(SofntFTheme.Scene3dData d) {
        if (d == null || !d.valid()) {
            return;
        }
        Utilities.globalQueue.postRunnable(() -> {
            try {
                SceneSpec spec = SceneSpec.fromJson(new String(d.spec, StandardCharsets.UTF_8));
                synchronized (SofntSceneStore.class) {
                    File[] old = dir().listFiles();
                    for (int i = 0; old != null && i < old.length; i++) {
                        if (old[i].getName().startsWith("img_")) {
                            old[i].delete();
                        }
                    }
                    if (d.model != null) {
                        writeAtomic(modelFile(), d.model);
                        Scene3d s = ObjParser.parseAny(d.model);
                        SofntConfig.put(SofntKeys.SCENE3D_MODEL, "theme." + d.modelExt);
                        SofntConfig.put(SofntKeys.SCENE3D_CAM, s.camera != null);
                    } else {
                        modelFile().delete();
                        SofntConfig.put(SofntKeys.SCENE3D_MODEL, "");
                        SofntConfig.put(SofntKeys.SCENE3D_CAM, false);
                    }
                    for (SceneSpec.LayerSpec l : spec.layers) {
                        byte[] img = d.images.get(l.fileName());
                        if (img != null) {
                            writeAtomic(imageFile(l.fileName()), img);
                        }
                    }
                    saveSpec(spec);
                    SofntConfig.put(SofntKeys.SCENE3D_ENABLED, true);
                }
            } catch (Throwable ignore) {
                return; // a broken scene in a theme changes nothing
            }
            AndroidUtilities.runOnUIThread(Sofnt3dBackground::onSceneChanged);
        });
    }
}
