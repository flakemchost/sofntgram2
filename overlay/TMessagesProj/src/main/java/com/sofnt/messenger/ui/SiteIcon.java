package com.sofnt.messenger.ui;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.util.LruCache;
import android.view.Gravity;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.TextView;
import com.sofnt.messenger.SofntConfig;
import com.sofnt.messenger.gifts.wasm.app.SofntSvgClient;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import java.io.*;
import java.lang.ref.WeakReference;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;
import java.util.regex.*;
import javax.net.ssl.HttpsURLConnection;

/** Fetch public icon metadata by host only. No profile paths, web view or external icon index. */
final class SiteIcon {
    private static final long WEEK=7L*24*60*60*1000;
    private static final ThreadPoolExecutor workers=new ThreadPoolExecutor(2,2,30,TimeUnit.SECONDS,
            new ArrayBlockingQueue<>(24));
    static { workers.allowCoreThreadTimeOut(true); }
    private static final class CacheEntry {
        final Bitmap bitmap;
        final long expires;
        CacheEntry(Bitmap value,long time) { bitmap=value; expires=time; }
    }
    private static final LruCache<String,CacheEntry> memory=new LruCache<>(48);
    private static final Map<String,List<WeakReference<FrameLayout>>> pending=new HashMap<>();

    static FrameLayout view(android.content.Context c,String url,int tint,boolean load) {
        FrameLayout holder=new FrameLayout(c);
        String host=URI.create(url).getHost().toLowerCase(Locale.ROOT);
        String name=host.startsWith("www.") ? host.substring(4) : host;
        TextView letter=new TextView(c);
        letter.setGravity(Gravity.CENTER);
        letter.setTextColor(LookStrip.onTint(tint));
        letter.setTypeface(AndroidUtilities.bold());
        letter.setText(name.substring(0,1).toUpperCase(Locale.ROOT));
        holder.addView(letter,-1,-1);
        if (!load || SofntConfig.isStreamerMode()) return holder;
        if (host.equals("youtu.be") || host.equals("youtube.com")) host="www.youtube.com";
        if (host.equals("t.me") || host.equals("telegram.me")) host="telegram.org";
        if (publicName(host)) enqueue(holder,host);
        return holder;
    }
    private static void show(FrameLayout v,Bitmap bitmap) {
        if (bitmap==null || v==null) return;
        ImageView icon=new ImageView(v.getContext());
        icon.setScaleType(ImageView.ScaleType.FIT_CENTER);
        icon.setImageBitmap(bitmap);
        v.removeAllViews();
        v.addView(icon,-1,-1);
    }
    private static void enqueue(FrameLayout holder,String host) {
        CacheEntry hit=memory.get(host);
        if (hit!=null && hit.expires>System.currentTimeMillis()) { show(holder,hit.bitmap); return; }
        List<WeakReference<FrameLayout>> requests=pending.get(host);
        if (requests!=null) { requests.add(new WeakReference<>(holder)); return; }
        requests=new ArrayList<>();
        requests.add(new WeakReference<>(holder));
        pending.put(host,requests);
        try {
            workers.execute(()->{
                CacheEntry value;
                try { value=read(host); }
                catch (Exception | OutOfMemoryError error) { value=null; }
                final CacheEntry entry=value==null ? new CacheEntry(null,System.currentTimeMillis()+600000) : value;
                AndroidUtilities.runOnUIThread(()->{
                    memory.put(host,entry);
                    for (WeakReference<FrameLayout> ref:pending.remove(host)) show(ref.get(),entry.bitmap);
                });
            });
        } catch (RejectedExecutionException full) { pending.remove(host); }
    }
    private static CacheEntry read(String host) throws Exception {
        File dir=new File(ApplicationLoader.applicationContext.getCacheDir(),"profile-icons");
        File file=new File(dir,host+".png");
        long now=System.currentTimeMillis(), expiry=file.lastModified()+WEEK;
        Bitmap stale=file.isFile() ? BitmapFactory.decodeFile(file.getPath()) : null;
        if (stale!=null && now<expiry) return new CacheEntry(stale,expiry);
        Bitmap bitmap=download(host);
        if (bitmap==null) return new CacheEntry(stale,now+600000);
        try {
            dir.mkdirs();
            File tmp=File.createTempFile("icon",".tmp",dir);
            try {
                try (OutputStream out=new FileOutputStream(tmp)) {
                    if (!bitmap.compress(Bitmap.CompressFormat.PNG,100,out)) throw new IOException();
                }
                tmp.renameTo(file);
            } finally { tmp.delete(); }
            File[] files=dir.listFiles((d,n)->n.endsWith(".png"));
            if (files!=null && files.length>96) {
                Arrays.sort(files,Comparator.comparingLong(File::lastModified));
                for (int i=0;i<files.length-96;i++) files[i].delete();
            }
        } catch (IOException ignored) {}
        return new CacheEntry(bitmap,now+WEEK);
    }

    static boolean publicName(String host) {
        return host!=null && host.length()<244 && host.matches("[a-z0-9.-]+[.][a-z][a-z0-9-]+")
                && !host.contains("..") && !host.matches(".*[.](local|internal|localhost|lan|onion|home|invalid)");
    }
    private static boolean allowed(URI uri,String host) {
        if (!"https".equalsIgnoreCase(uri.getScheme()) || uri.getUserInfo()!=null || uri.getPort()!=-1
                || uri.getHost()==null || uri.toString().length()>2048) return false;
        String site=host.startsWith("www.") ? host.substring(4) : host;
        String cdn=uri.getHost().toLowerCase(Locale.ROOT);
        if (cdn.equals(site) || cdn.equals("www."+site)) return true;
        switch (site) {
            case "youtube.com": return cdn.endsWith(".ytimg.com");
            case "instagram.com": return cdn.endsWith(".cdninstagram.com");
            case "github.com": return cdn.equals("github.githubassets.com");
            case "x.com": case "twitter.com": return cdn.equals("abs.twimg.com");
            case "discord.com": case "discord.gg": return cdn.equals("cdn.discordapp.com") || cdn.equals("discord.com");
            case "vk.com": return cdn.endsWith(".vkuser.net") || cdn.endsWith(".userapi.com");
            default: return false;
        }
    }
    private static final Pattern LINK=Pattern.compile("(?i)<link\\s+[^>]{1,2048}>");
    private static final Pattern ATTRIBUTE=Pattern.compile("(?i)\\s(rel|href|type)\\s*=\\s*(?:\"([^\"]*)\"|'([^']*)'|([^\\s>]+))");
    static List<URI> candidates(String host,String html) {
        URI root=URI.create("https://"+host+"/");
        LinkedHashSet<URI> preferred=new LinkedHashSet<>(),others=new LinkedHashSet<>();
        Matcher links=LINK.matcher(html);
        for (int n=0;n<128 && links.find();n++) {
            Matcher m=ATTRIBUTE.matcher(links.group());
            String href="",rel="",type="";
            while (m.find()) {
                String value=m.group(2)!=null ? m.group(2) : m.group(3)!=null ? m.group(3) : m.group(4);
                if ("rel".equalsIgnoreCase(m.group(1))) rel=value.toLowerCase(Locale.ROOT);
                else if ("type".equalsIgnoreCase(m.group(1))) type=value.toLowerCase(Locale.ROOT);
                else href=value;
            }
            if (href.isEmpty() || !rel.matches(".*\\bicon\\b.*")) continue;
            try {
                URI uri=root.resolve(href.replace("&amp;","&"));
                if (!allowed(uri,host)) continue;
                boolean transparent=type.matches("image/(png|webp|svg\\+xml)") ||
                        uri.getPath().toLowerCase(Locale.ROOT).matches(".*\\.(png|webp|svg)");
                (transparent ? preferred : others).add(uri);
            } catch (IllegalArgumentException ignored) {}
        }
        ArrayList<URI> out=new ArrayList<>(preferred);
        if (out.size()>3) out.subList(3,out.size()).clear();
        if (out.isEmpty()) out.add(root.resolve("/favicon.png"));
        if (!others.isEmpty()) out.add(others.iterator().next());
        URI ico=root.resolve("/favicon.ico");
        if (!out.contains(ico)) out.add(ico);
        return out;
    }
    private static int read32(byte[] data,int off) {
        return (data[off]&255) | ((data[off+1]&255)<<8) | ((data[off+2]&255)<<16) | (data[off+3]<<24);
    }
    // Android decoders vary in their support for ICO containers. Prefer a PNG entry.
    static byte[] pngEntry(byte[] data) {
        if (data.length<22 || read32(data,0)!=65536) return data;
        int count=(data[4]&255)+((data[5]&255)<<8);
        if (count<1 || 6+count*16>data.length) return data;
        int best=0,at=0,size=0;
        for (int i=6;i<6+count*16;i+=16) {
            int len=read32(data,i+8),offset=read32(data,i+12);
            if (len<8 || offset<6+count*16 || offset>data.length-len || read32(data,offset)!=0x474e5089) continue;
            int width=data[i]==0 ? 256 : data[i]&255;
            if (width>best) { best=width; at=offset; size=len; }
        }
        return best==0 ? data : Arrays.copyOfRange(data,at,at+size);
    }
    private static byte[] get(URI uri,String host,boolean html,long deadline) throws IOException {
        for (int redirects=0;redirects<=2 && allowed(uri,host);redirects++) {
            if (SofntConfig.isStreamerMode() || android.os.SystemClock.elapsedRealtime()>=deadline) break;
            for (InetAddress ip:InetAddress.getAllByName(uri.getHost())) {
                byte[] a=ip.getAddress();
                if (ip.isAnyLocalAddress() || ip.isSiteLocalAddress() || ip.isLoopbackAddress() ||
                        ip.isLinkLocalAddress() || ip.isMulticastAddress() || a.length==16 && (a[0]&254)==252 ||
                        a.length==4 && (a[0]&255)==100 && (a[1]&192)==64) throw new IOException();
            }
            HttpsURLConnection con=(HttpsURLConnection)uri.toURL().openConnection();
            try {
                con.setInstanceFollowRedirects(false);
                con.setConnectTimeout(2200);
                con.setReadTimeout(2300);
                con.setRequestProperty("Accept",html ? "text/html" : "image/png,image/webp,image/svg+xml,image/*;q=0.7");
                int status=con.getResponseCode();
                if (status>=300 && status<400 && con.getHeaderField("Location")!=null) {
                    uri=uri.resolve(con.getHeaderField("Location"));
                    continue;
                }
                if (status!=200) break;
                int limit=html ? 98304 : 262144;
                try (InputStream in=con.getInputStream(); ByteArrayOutputStream bytes=new ByteArrayOutputStream()) {
                    byte[] chunk=new byte[8192];
                    while (bytes.size()<limit && android.os.SystemClock.elapsedRealtime()<deadline) {
                        int n=in.read(chunk,0,Math.min(chunk.length,limit-bytes.size()));
                        if (n<0) return bytes.toByteArray();
                        bytes.write(chunk,0,n);
                    }
                    if (html) return bytes.toByteArray();
                }
            } finally { con.disconnect(); }
        }
        throw new IOException();
    }
    private static Bitmap download(String host) {
        long deadline=android.os.SystemClock.elapsedRealtime()+9500;
        String html="";
        try { html=new String(get(URI.create("https://"+host+"/"),host,true,deadline),StandardCharsets.UTF_8); }
        catch (Exception ignored) {}
        for (URI uri:candidates(host,html)) {
            try {
                byte[] data=pngEntry(get(uri,host,false,deadline));
                BitmapFactory.Options o=new BitmapFactory.Options();
                o.inJustDecodeBounds=true;
                BitmapFactory.decodeByteArray(data,0,data.length,o);
                Bitmap result=null;
                if (o.outWidth>0 && o.outHeight>0 && Math.max(o.outWidth,o.outHeight)<=2048) {
                    o.inJustDecodeBounds=false;
                    o.inSampleSize=1;
                    while (Math.max(o.outWidth,o.outHeight)/o.inSampleSize>128) o.inSampleSize*=2;
                    result=BitmapFactory.decodeByteArray(data,0,data.length,o);
                } else if (new String(data,0,Math.min(1024,data.length),StandardCharsets.UTF_8).contains("<svg")) {
                    SofntSvgClient client=new SofntSvgClient(ApplicationLoader.applicationContext);
                    try { result=client.render(data,96,96); } finally { client.finish(); }
                }
                if (result!=null) return result;
            } catch (Exception ignored) {}
        }
        return null;
    }
}
