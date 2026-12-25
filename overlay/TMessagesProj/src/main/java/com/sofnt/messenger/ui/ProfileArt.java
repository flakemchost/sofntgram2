package com.sofnt.messenger.ui;

import android.graphics.*;
import android.graphics.drawable.*;
import android.os.Build;
import android.view.View;
import com.sofnt.messenger.gifts.GiftMedia;
import com.sofnt.messenger.gifts.app.GiftLottiePlayer;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.Utilities;
import java.io.*;
import java.util.UUID;

/** Private files, not content URIs. Drawables belong to a single host. */
final class ProfileArt implements View.OnAttachStateChangeListener, Drawable.Callback {
    interface Saved { void accept(String name); }
    private static File file(String name) {
        if (!name.matches("[0-9a-f-]{36}[.](img|tgs)")) return null;
        return new File(ApplicationLoader.applicationContext.getFilesDir(),"look-"+name);
    }
    static void save(byte[] bytes,Saved callback) {
        Utilities.globalQueue.postRunnable(() -> {
            String result=null;
            File out=null;
            try {
                if (bytes==null) throw new IOException();
                boolean tgs=GiftMedia.detect(bytes)==GiftMedia.Type.TGS;
                if (tgs) {
                    if (GiftMedia.check(bytes)!=null) throw new IOException();
                } else {
                    BitmapFactory.Options opts=new BitmapFactory.Options();
                    opts.inJustDecodeBounds=true;
                    BitmapFactory.decodeByteArray(bytes,0,bytes.length,opts);
                    if (opts.outWidth<=0 || opts.outHeight<=0 || (long)opts.outWidth*opts.outHeight>64000000L)
                        throw new IOException();
                }
                String key=UUID.randomUUID()+(tgs ? ".tgs" : ".img");
                out=file(key);
                try (FileOutputStream stream=new FileOutputStream(out)) { stream.write(bytes); }
                result=key;
            } catch (Exception | OutOfMemoryError ignored) {
                if (out!=null) out.delete();
            }
            final String key=result;
            AndroidUtilities.runOnUIThread(() -> callback.accept(key));
        });
    }
    static void discard(String key) {
        File old=file(key);
        if (old!=null) old.delete();
    }

    /** Alpha-weighted average colour of the file (first frame), 0 when it cannot be read as a bitmap. */
    int average() {
        if (source==null) return 0;
        try {
            BitmapFactory.Options o=new BitmapFactory.Options();
            o.inJustDecodeBounds=true;
            BitmapFactory.decodeFile(source.getPath(),o);
            o.inJustDecodeBounds=false;
            o.inSampleSize=Math.max(1,Math.max(o.outWidth,o.outHeight)/32);
            Bitmap b=BitmapFactory.decodeFile(source.getPath(),o);
            if (b==null) return 0;
            long red=0,green=0,blue=0,total=0;
            for (int y=0;y<b.getHeight();y++) for (int x=0;x<b.getWidth();x++) {
                int p=b.getPixel(x,y), a=p>>>24;
                red+=(long)((p>>16)&255)*a;
                green+=(long)((p>>8)&255)*a;
                blue+=(long)(p&255)*a;
                total+=a;
            }
            b.recycle();
            return total==0 ? 0 : Color.rgb((int)(red/total),(int)(green/total),(int)(blue/total));
        } catch (Exception | OutOfMemoryError ignored) { return 0; }
    }

    private final View host;
    private final File source;
    private final int target;
    private final Runnable redraw;
    private Drawable image;
    private GiftLottiePlayer tgs;
    private int generation;
    private final RectF dest=new RectF();

    ProfileArt(View host,String key,int size,Runnable redraw) {
        this.host=host;
        source=file(key);
        target=size;
        this.redraw=redraw;
        host.addOnAttachStateChangeListener(this);
        if (host.isAttachedToWindow()) onViewAttachedToWindow(host);
    }
    @Override public void onViewAttachedToWindow(View v) {
        if (source==null) return;
        int request=++generation;
        if (source.getName().endsWith(".tgs")) {
            tgs=new GiftLottiePlayer(host);
            tgs.setSource(source,null,target);
            tgs.onAttached();
            redraw.run();
            return;
        }
        Utilities.globalQueue.postRunnable(() -> {
            try {
                Drawable decoded=decode(source,target);
                AndroidUtilities.runOnUIThread(() -> {
                    if (generation!=request || decoded==null) return;
                    image=decoded;
                    image.setFilterBitmap(true);
                    if (image instanceof BitmapDrawable) {
                        BitmapDrawable bitmap=(BitmapDrawable)image;
                        bitmap.setAntiAlias(true);
                        if (Build.VERSION.SDK_INT<26 || bitmap.getBitmap().getConfig()!=Bitmap.Config.HARDWARE)
                            bitmap.setMipMap(true);
                    }
                    image.setCallback(this);
                    if (decoded instanceof Animatable) ((Animatable)decoded).start();
                    redraw.run();
                });
            } catch (Exception | OutOfMemoryError ignored) { }
        });
    }
    private static Drawable decode(File f,int limit) throws IOException {
        if (Build.VERSION.SDK_INT>=28) {
            return ImageDecoder.decodeDrawable(ImageDecoder.createSource(f),(decoder,info,src) -> {
                int w=info.getSize().getWidth(), h=info.getSize().getHeight();
                float factor=Math.min(1f,limit/(float)Math.max(w,h));
                decoder.setTargetSize(Math.max(1,Math.round(w*factor)),Math.max(1,Math.round(h*factor)));
            });
        }
        BitmapFactory.Options o=new BitmapFactory.Options();
        o.inJustDecodeBounds=true;
        BitmapFactory.decodeFile(f.getPath(),o);
        o.inJustDecodeBounds=false;
        o.inSampleSize=1;
        o.inPreferredConfig=Bitmap.Config.ARGB_8888;
        o.inPremultiplied=true;
        while (Math.max(o.outWidth,o.outHeight)/o.inSampleSize>limit) o.inSampleSize*=2;
        Bitmap b=BitmapFactory.decodeFile(f.getPath(),o);
        return b==null ? null : new BitmapDrawable(ApplicationLoader.applicationContext.getResources(),b);
    }
    @Override public void onViewDetachedFromWindow(View v) {
        generation++;
        if (tgs!=null) { tgs.onDetached(); tgs.clear(); tgs=null; }
        if (image instanceof Animatable) ((Animatable)image).stop();
        if (image!=null) image.setCallback(null);
        image=null;
    }
    void release() {
        host.removeOnAttachStateChangeListener(this);
        onViewDetachedFromWindow(host);
    }
    boolean draw(Canvas c,float w,float h,boolean crop,int opacity) {
        return draw(c,w,h,crop ? 1 : 3,opacity);
    }
    // 0 top crop, 1 centered crop, 2 fill, 3 fit for icons
    boolean draw(Canvas c,float w,float h,int mode,int opacity) {
        if (w<=0 || h<=0 || opacity<=0) return false;
        if (tgs!=null) {
            int save=c.saveLayerAlpha(0,0,w,h,opacity);
            try {
                float size=mode==3 ? Math.min(w,h) : Math.max(w,h);
                if (mode==2) c.scale(w/size,h/size);
                float left=mode==2 ? 0 : (w-size)/2f;
                float top=mode==0 || mode==2 ? 0 : (h-size)/2f;
                dest.set(left,top,left+size,top+size);
                return tgs.draw(c,dest);
            } finally { c.restoreToCount(save); }
        }
        if (image==null) return false;
        int iw=Math.max(1,image.getIntrinsicWidth()), ih=Math.max(1,image.getIntrinsicHeight());
        float scale=ProfileGeometry.scale(w,h,iw,ih,mode!=3);
        float dw=mode==2 ? w : iw*scale, dh=mode==2 ? h : ih*scale;
        int save=c.save();
        try {
            c.translate((w-dw)/2f,mode==0 ? 0 : (h-dh)/2f);
            c.scale(dw/iw,dh/ih);
            image.setBounds(0,0,iw,ih);
            image.setAlpha(opacity);
            image.draw(c);
            return true;
        } finally { c.restoreToCount(save); }
    }
    @Override public void invalidateDrawable(Drawable d) { redraw.run(); }
    @Override public void scheduleDrawable(Drawable d,Runnable task,long time) {
        host.postDelayed(task,Math.max(0,time-android.os.SystemClock.uptimeMillis()));
    }
    @Override public void unscheduleDrawable(Drawable d,Runnable task) { host.removeCallbacks(task); }
}
