package com.sofnt.messenger.ui;

import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.view.*;
import android.widget.*;
import com.sofnt.messenger.SofntConfig;
import com.sofnt.messenger.profile.ProfileExtras;
import com.sofnt.messenger.profile.localdata.ProfileData;
import com.sofnt.messenger.profile.localdata.ProfileDataStore;
import org.json.JSONObject;
import org.telegram.messenger.UserConfig;
import org.telegram.ui.ActionBar.BaseFragment;
import static org.telegram.messenger.AndroidUtilities.dp;

/** The profile strip follows the translated subtitle while collapsing the header. */
public final class LookStrip implements ViewTreeObserver.OnPreDrawListener,View.OnAttachStateChangeListener {
    private final ViewGroup root;
    private final View avatar,status;
    private final boolean drawer;
    private View strip;
    private final int[] base=new int[2],pos=new int[2];
    private long account=-1;
    private String last="";
    private boolean listening;

    static GradientDrawable glass(int color) {
        int rgb=color&0xffffff;
        GradientDrawable g=new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,new int[]{
                Color.argb(168,128+Color.red(rgb)/2,128+Color.green(rgb)/2,128+Color.blue(rgb)/2),
                rgb|0x99000000,rgb|0xbb000000});
        g.setCornerRadius(dp(30));
        g.setStroke(1,0x80ffffff);
        return g;
    }
    static TextView chip(Context context,String text,int color) {
        TextView v=new TextView(context);
        v.setText(text);
        v.setTextSize(13);
        v.setTextColor(Color.WHITE);
        v.setShadowLayer(2,0,1,0x88000000);
        v.setGravity(Gravity.CENTER);
        v.setSingleLine();
        v.setPadding(dp(10),0,dp(10),0);
        v.setBackground(glass(color));
        return v;
    }
    static HorizontalScrollView icons(BaseFragment f,Context c,long id,boolean drawer) {
        HorizontalScrollView scroll=new HorizontalScrollView(c);
        scroll.setHorizontalScrollBarEnabled(false);
        scroll.setFillViewport(true);
        LinearLayout row=new LinearLayout(c);
        row.setGravity(Gravity.CENTER);
        scroll.addView(row,new FrameLayout.LayoutParams(-2,-1));
        ProfileData data=ProfileDataStore.getOwn(id);
        for (boolean link:new boolean[]{false,true}) {
            if (link && drawer) break;
            for (JSONObject o:LookActivity.read(data,link)) {
                if (drawer && !o.optBoolean("drawer",true)) continue;
                ProfileExtras item=ProfileExtras.parse(o.optString("line"),link).get(0);
                String file=o.optString("file");
                int color=o.optInt("color",0x386aac);
                View v;
                int size=dp(drawer ? 28 : 22);
                if (!file.isEmpty()) {
                    v=new View(c) {
                        final ProfileArt art=new ProfileArt(this,file,dp(68),this::invalidate);
                        @Override protected void onDraw(Canvas canvas) {
                            super.onDraw(canvas);
                            canvas.save();
                            canvas.translate(dp(2),dp(2));
                            art.draw(canvas,getWidth()-dp(4),getHeight()-dp(4),false,255);
                            canvas.restore();
                        }
                    };
                    if (link) v.setBackground(glass(color));
                } else if (link) {
                    ImageView image=new ImageView(c);
                    String host=java.net.URI.create(item.url).getHost().toLowerCase(java.util.Locale.ROOT);
                    int icon=android.R.drawable.ic_menu_share;
                    if (host.equals("t.me") || host.endsWith(".t.me")) icon=android.R.drawable.ic_menu_send;
                    else if (host.contains("youtube.") || host.equals("youtu.be")) icon=android.R.drawable.ic_media_play;
                    else if (host.contains("instagram.")) icon=android.R.drawable.ic_menu_camera;
                    image.setImageResource(icon);
                    image.setColorFilter(Color.WHITE);
                    image.setPadding(dp(4),dp(4),dp(4),dp(4));
                    image.setBackground(glass(color));
                    v=image;
                } else v=chip(c,item.label,color);
                v.setContentDescription(item.label);
                LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(link||!file.isEmpty()?size:-2,size);
                lp.setMargins(dp(3),0,dp(3),0);
                row.addView(v,lp);
                if (f!=null && !(f instanceof LookActivity)) v.setOnClickListener(x -> SofntProfileExtras.tap(f,item));
            }
        }
        return scroll;
    }
    private LookStrip(ViewGroup root,View avatar,View status,boolean drawer) {
        this.root=root;
        this.avatar=avatar;
        this.status=status;
        this.drawer=drawer;
        root.addOnAttachStateChangeListener(this);
        if (root.isAttachedToWindow()) onViewAttachedToWindow(root);
    }
    static LookStrip profile(BaseFragment f,FrameLayout root,View avatar,View status,long id) {
        LookStrip holder=new LookStrip(root,avatar,status,false);
        HorizontalScrollView bar;
        if (id==UserConfig.getInstance(f.getCurrentAccount()).getClientUserId()) {
            bar=icons(f,root.getContext(),id,false);
        } else {
            bar=new HorizontalScrollView(root.getContext());
            bar.setHorizontalScrollBarEnabled(false);
            LinearLayout tags=ChatTags.chips(f,ChatTags.read(f,id),null);
            for (int i=0;i<tags.getChildCount();i++) {
                View chip=tags.getChildAt(i);
                chip.setLayoutParams(new LinearLayout.LayoutParams(-2,dp(22)));
                chip.setOnClickListener(v -> ChatTags.edit(f,id));
            }
            tags.setGravity(Gravity.CENTER);
            bar.addView(tags,new FrameLayout.LayoutParams(-2,-1));
        }
        if (((ViewGroup)bar.getChildAt(0)).getChildCount()==0) { holder.remove(); return null; }
        holder.strip=bar;
        FrameLayout.LayoutParams params=new FrameLayout.LayoutParams(-2,dp(28),Gravity.TOP|Gravity.CENTER_HORIZONTAL);
        params.setMargins(dp(12),0,dp(12),0);
        root.addView(bar,params);
        return holder;
    }
    public static void watchDrawer(View root,View avatar) {
        if (root instanceof ViewGroup) new LookStrip((ViewGroup)root,avatar,null,true);
    }
    @Override public void onViewAttachedToWindow(View v) {
        if (!listening) {
            root.getViewTreeObserver().addOnPreDrawListener(this);
            listening=true;
        }
    }
    @Override public void onViewDetachedFromWindow(View v) {
        if (listening && root.getViewTreeObserver().isAlive())
            root.getViewTreeObserver().removeOnPreDrawListener(this);
        listening=false;
        if (drawer && strip!=null) {
            root.getOverlay().remove(strip);
            strip=null;
            account=-1;
        }
    }
    void remove() {
        onViewDetachedFromWindow(root);
        root.removeOnAttachStateChangeListener(this);
        if (strip!=null) root.removeView(strip);
    }
    private void drawDrawer() {
        long id=SofntConfig.isStreamerMode()?0:UserConfig.getInstance(UserConfig.selectedAccount).getClientUserId();
        String json=id>0 ? ProfileDataStore.getOwn(id).badgesJson : "";
        if (account!=id || !last.equals(json)) {
            account=id;
            last=json;
            if (strip!=null) root.getOverlay().remove(strip);
            strip=id==0 || json.isEmpty() || "[]".equals(json) ? null : icons(null,root.getContext(),id,true);
            if (strip!=null) root.getOverlay().add(strip);
        }
        if (strip==null) return;
        int left=dp(100),top=dp(58);
        if (avatar!=null && avatar.getWidth()>0) {
            avatar.getLocationInWindow(pos);
            root.getLocationInWindow(base);
            left=pos[0]-base[0]+avatar.getWidth()+dp(6);
            top=pos[1]-base[1]+avatar.getHeight()-dp(30);
        }
        int w=Math.max(0,root.getWidth()-left-dp(48));
        strip.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.AT_MOST),
                View.MeasureSpec.makeMeasureSpec(dp(30),View.MeasureSpec.EXACTLY));
        strip.layout(left,top,left+strip.getMeasuredWidth(),top+dp(30));
    }
    @Override public boolean onPreDraw() {
        if (drawer) { drawDrawer(); return true; }
        if (strip==null) return true;
        root.getLocationInWindow(base);
        View anchor=status!=null && status.isShown() && status.getHeight()>0 ? status : avatar;
        anchor.getLocationInWindow(pos);
        float bottom=pos[1]-base[1]+anchor.getHeight()*anchor.getScaleY();
        float y=bottom+(anchor==avatar ? dp(66) : dp(1));
        boolean visible=!SofntConfig.isStreamerMode() && avatar.isShown() &&
                avatar.getWidth()*avatar.getScaleX()>dp(52) && y>dp(80) && y<root.getHeight();
        strip.setVisibility(visible ? View.VISIBLE : View.INVISIBLE);
        strip.setTranslationY(y-strip.getTop());
        return true;
    }
}
