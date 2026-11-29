package com.sofnt.messenger.gifts.app;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;

import java.io.ByteArrayOutputStream;

/** Draws the ready patterns (white shapes on a transparent 64x64 picture) that the editor offers. */
public final class SofntBuiltinPatterns {
    private SofntBuiltinPatterns() {}

    private static final int SIZE = 64;

    /** @return the picture of the shape, or null for "none" */
    public static Bitmap render(String shape) {
        if ("none".equals(shape)) {
            return null;
        }
        Bitmap bitmap = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bitmap);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(0xFFFFFFFF);
        p.setStyle(Paint.Style.FILL);
        final float m = SIZE / 2f;
        Path path = new Path();
        switch (shape) {
            case "star":
                for (int i = 0; i < 10; i++) {
                    double a = Math.PI / 2 + i * Math.PI / 5;
                    float r = i % 2 == 0 ? 28 : 12;
                    float x = (float) (m + r * Math.cos(a));
                    float y = (float) (m + 2 - r * Math.sin(a));
                    if (i == 0) path.moveTo(x, y); else path.lineTo(x, y);
                }
                path.close();
                c.drawPath(path, p);
                break;
            case "heart":
                c.drawCircle(20, 24, 15, p);
                c.drawCircle(44, 24, 15, p);
                path.moveTo(7, 32);
                path.lineTo(57, 32);
                path.lineTo(32, 58);
                path.close();
                c.drawPath(path, p);
                break;
            case "dot":
                c.drawCircle(m, m, 20, p);
                break;
            case "diamond":
                path.moveTo(m, 4);
                path.lineTo(60, m);
                path.lineTo(m, 60);
                path.lineTo(4, m);
                path.close();
                c.drawPath(path, p);
                break;
            case "cross":
                c.drawRoundRect(24, 6, 40, 58, 4, 4, p);
                c.drawRoundRect(6, 24, 58, 40, 4, 4, p);
                break;
            case "triangle":
                path.moveTo(m, 6);
                path.lineTo(58, 56);
                path.lineTo(6, 56);
                path.close();
                c.drawPath(path, p);
                break;
            case "drop":
                path.moveTo(m, 4);
                path.lineTo(50, 38);
                path.addCircle(m, 40, 18, Path.Direction.CW);
                path.lineTo(14, 38);
                path.close();
                c.drawPath(path, p);
                break;
            case "ring":
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(9);
                c.drawCircle(m, m, 22, p);
                break;
            default:
                bitmap.recycle();
                return null;
        }
        return bitmap;
    }

    public static byte[] png(String shape) {
        Bitmap b = render(shape);
        if (b == null) {
            return null;
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        b.compress(Bitmap.CompressFormat.PNG, 100, out);
        b.recycle();
        return out.toByteArray();
    }
}
