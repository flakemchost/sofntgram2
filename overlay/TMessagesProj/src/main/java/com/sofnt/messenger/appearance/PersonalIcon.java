package com.sofnt.messenger.appearance;

import android.app.Activity;
import android.app.ActivityManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ShortcutInfo;
import android.content.pm.ShortcutManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.Icon;
import android.net.Uri;
import android.os.Build;
import android.util.Base64;

import com.sofnt.messenger.SofntConfig;
import com.sofnt.messenger.SofntKeys;
import org.telegram.ui.LaunchActivity;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Collections;

public final class PersonalIcon {
    private static final int SIDE = 192;
    private static final String ID = "sofnt-personal";
    private static String last;
    private static Bitmap cached;

    private PersonalIcon() {}

    /** Read the picked content once. Only the bounded, re-encoded square enters preferences and backups. */
    public static Bitmap read(Context context, Uri uri) throws IOException {
        if (!"content".equals(uri.getScheme())) throw new IOException();
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (InputStream in = context.getContentResolver().openInputStream(uri)) {
            if (in == null) throw new IOException();
            byte[] buffer = new byte[16384];
            int n;
            while ((n = in.read(buffer)) != -1) {
                if (bytes.size() + n > 8 * 1024 * 1024) throw new IOException();
                bytes.write(buffer, 0, n);
            }
        }
        return square(bytes.toByteArray());
    }

    private static Bitmap square(byte[] data) throws IOException {
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        BitmapFactory.decodeByteArray(data, 0, data.length, o);
        int w = o.outWidth, h = o.outHeight;
        if (w < 1 || h < 1 || w > 8192 || h > 8192) throw new IOException();
        o.inJustDecodeBounds = false;
        o.inSampleSize = 1;
        while (Math.max(w, h) / o.inSampleSize > 768) o.inSampleSize *= 2;
        Bitmap src = BitmapFactory.decodeByteArray(data, 0, data.length, o);
        if (src == null) throw new IOException();
        int side = Math.min(src.getWidth(), src.getHeight());
        int x = (src.getWidth() - side) / 2, y = (src.getHeight() - side) / 2;
        Bitmap out = Bitmap.createBitmap(SIDE, SIDE, Bitmap.Config.ARGB_8888);
        new Canvas(out).drawBitmap(src, new Rect(x, y, x + side, y + side),
                new Rect(0, 0, SIDE, SIDE), new Paint(Paint.FILTER_BITMAP_FLAG));
        src.recycle();
        return out;
    }

    public static String encode(Bitmap bitmap) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)) throw new IllegalStateException();
        return Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP);
    }

    public static synchronized Bitmap custom() {
        String raw = SofntConfig.getString(SofntKeys.CUSTOM_APP_ICON);
        if (!raw.equals(last)) {
            last = raw;
            cached = null;
            if (!raw.isEmpty() && raw.length() <= 256 * 1024) {
                try {
                    cached = square(Base64.decode(raw, Base64.NO_WRAP));
                } catch (IOException | RuntimeException ignored) {}
            }
        }
        return cached;
    }

    public static String title() {
        int index = SofntConfig.getInt(SofntKeys.APP_NAME_INDEX);
        if (index >= 0 && index < IconCatalog.NAMES.length) return IconCatalog.NAMES[index];
        String name = SofntConfig.getString(SofntKeys.CUSTOM_APP_NAME).trim();
        return name.isEmpty() || name.length() > 32 ? IconCatalog.NAMES[0] : name;
    }

    public static Bitmap picture(Context context) {
        int index = SofntConfig.getInt(SofntKeys.APP_ICON_INDEX);
        if (index == -1) return custom();
        if (index < 1 || index > IconCatalog.ICONS.length) return null;
        Drawable drawable = context.getDrawable(IconCatalog.ICONS[index - 1]);
        if (drawable == null) return null;
        Bitmap out = Bitmap.createBitmap(SIDE, SIDE, Bitmap.Config.ARGB_8888);
        drawable.setBounds(0, 0, SIDE, SIDE);
        drawable.draw(new Canvas(out));
        return out;
    }

    public static void recent(Activity activity) {
        if (SofntConfig.getInt(SofntKeys.APP_ICON_INDEX) == 0) return;
        Bitmap icon = picture(activity);
        if (icon != null) activity.setTaskDescription(new ActivityManager.TaskDescription(title(), icon));
    }

    public static boolean pin(Context context, String name, Bitmap bitmap) {
        if (Build.VERSION.SDK_INT < 26 || bitmap == null) return false;
        try {
            ShortcutManager manager = context.getSystemService(ShortcutManager.class);
            if (manager == null || !manager.isRequestPinShortcutSupported()) return false;
            Intent open = new Intent(context, LaunchActivity.class).setAction(Intent.ACTION_MAIN)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
            ShortcutInfo info = new ShortcutInfo.Builder(context, ID).setShortLabel(name)
                    .setIcon(Icon.createWithBitmap(bitmap)).setIntent(open).build();
            for (ShortcutInfo item : manager.getPinnedShortcuts()) {
                if (ID.equals(item.getId())) return manager.updateShortcuts(Collections.singletonList(info));
            }
            return manager.requestPinShortcut(info, null);
        } catch (RuntimeException failed) {
            return false;
        }
    }
}
