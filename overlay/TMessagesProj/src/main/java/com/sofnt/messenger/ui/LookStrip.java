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
import org.telegram.ui.ActionBar.Theme;
import static org.telegram.messenger.AndroidUtilities.dp;

/** The profile strip follows the translated subtitle while collapsing the header. */
public final class LookStrip implements ViewTreeObserver.OnPreDrawListener,View.OnAttachStateChangeListener {
    private final ViewGroup root;
    private final View avatar,status;
    private final boolean drawer;
    private View strip;
    private final int[] base=new int[2],pos=new int[2];
    private long account=-1;
    private boolean listening;

    static int onTint(int color) {
        int brightness=Color.red(color)*299+Color.green(color)*587+Color.blue(color)*114;
        return brightness>146000 ? Color.BLACK : Color.WHITE;
    }
    static GradientDrawable glass(int color) { return bubble(color,3,false); }
    static GradientDrawable bubble(int color,int mode,boolean small) {
        int rgb=color&0xffffff;
        GradientDrawable g=new GradientDrawable();
        if (mode==3) {
            int light=Color.rgb(74+Color.red(rgb)*7/10,74+Color.green(rgb)*7/10,74+Color.blue(rgb)*7/10);
            g.setOrientation(GradientDrawable.Orientation.TOP_BOTTOM);
            g.setColors(new int[]{ProfileSheet.alpha(light,198),rgb|0xaa000000,rgb|0xdd000000});
        } else g.setColor(ProfileSheet.alpha(rgb,mode==4 ? 65 : 232));
        g.setCornerRadius(dp(mode==2 ? 3 : mode==1 ? (small?6:10) : 30));
        int line=mode==4 ? rgb : Theme.getColor(Theme.key_dialogTextBlack);
        g.setStroke(dp(mode==4 ? 1.5f : .5f),ProfileSheet.alpha(line,mode==4 ? 230 : 92));
        return g;
    }
    static TextView chip(Context context,String text,int color) {
        TextView v=new TextView(context);
        v.setText(text);
        v.setTextSize(13);
        v.setTextColor(onTint(color));
        v.setShadowLayer(2,0,1,0x88000000);
        v.setGravity(Gravity.CENTER);
        v.setSingleLine();
        v.setPadding(dp(10),0,dp(10),0);
        v.setBackground(glass(color));
        return v;
    }
    private float bottom = -1;
    void setBottom(float value) {
        if (bottom == value) return;
        bottom=value;
        // The native header paints after pre-draw. Account for the first frame
        // and the last frame of a snap even when the avatar is static.
        root.postInvalidateOnAnimation();
    }
    static int space(int rows) { return rows<=0 ? 0 : rows*dp(38); }
    static float fit(float available, int height) {
        return Math.min(1f,Math.max(0f,(available-height)/dp(7f)));
    }

    static View artwork(Context c,String file) {
        return new View(c) {
            final ProfileArt art=new ProfileArt(this,file,dp(72),this::invalidate);
            @Override protected void onDraw(Canvas canvas) {
                super.onDraw(canvas);
                art.draw(canvas,getWidth(),getHeight(),false,255);
            }
        };
    }

    private static View badge(Context c, ProfileExtras item, String file, int color, boolean drawer,int mode) {
        LinearLayout pill=new LinearLayout(c);
        pill.setGravity(Gravity.CENTER_VERTICAL);
        int inset=dp(drawer ? 6 : 11);
        pill.setPadding(inset,0,inset,0);
        GradientDrawable background=bubble(color,mode,drawer);
        pill.setBackground(background);
        if (!file.isEmpty()) {
            LinearLayout.LayoutParams icon=new LinearLayout.LayoutParams(dp(drawer ? 14 : 20),dp(drawer ? 14 : 20));
            icon.setMarginEnd(dp(5));
            pill.addView(artwork(c,file),icon);
        }
        TextView text=chip(c,item.label,color);
        text.setBackground(null);
        text.setPadding(0,0,0,0);
        text.setTextSize(drawer ? 10 : 14);
        if (mode==4) text.setTextColor(Color.WHITE);
        text.setMaxWidth(dp(drawer ? 78 : 240));
        text.setEllipsize(android.text.TextUtils.TruncateAt.END);
        pill.addView(text,-2,-1);
        return pill;
    }

    private static View social(Context c,ProfileExtras item,String file,int color,int mode,boolean fetch) {
        FrameLayout box=new FrameLayout(c);
        View icon=file.isEmpty() ? SiteIcon.view(c,item.url,color,fetch) : artwork(c,file);
        box.setBackground(bubble(color,mode,false));
        box.addView(icon,new FrameLayout.LayoutParams(dp(21),dp(21),Gravity.CENTER));
        return box;
    }

    /** Dedicated scroll lanes so a long badge cannot push every link off screen. */
    static LinearLayout icons(BaseFragment f,Context c,long id,boolean drawer) {
        LinearLayout stack=new LinearLayout(c);
        stack.setOrientation(LinearLayout.VERTICAL);
        stack.setGravity(Gravity.CENTER);
        ProfileData data=ProfileDataStore.getOwn(id);
        JSONObject prefs=LookActivity.menu(data);
        for (boolean link:new boolean[]{false,true}) {
            if (link && drawer) break;
            LinearLayout row=new LinearLayout(c);
            row.setGravity(Gravity.CENTER);
            int mode=prefs.optInt(link ? "socialStyle" : "badgeStyle",3);
            for (JSONObject o:LookActivity.read(data,link)) {
                if (drawer && !o.optBoolean("drawer",true)) continue;
                ProfileExtras item=ProfileExtras.parse(o.optString("line"),link).get(0);
                String file=o.optString("file");
                int color=o.optInt("color",ProfileSheet.accent());
                View v=link ? social(c,item,file,color,mode,prefs.optBoolean("fetch",true)) : badge(c,item,file,color,drawer,mode);
                v.setContentDescription(item.label);
                LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(
                        link?dp(36):-2,dp(drawer?20:32));
                int gap=dp(drawer ? 3 : 5);
                lp.setMargins(gap,0,gap,0);
                row.addView(v,lp);
                if (f!=null && !(f instanceof LookActivity))
                    v.setOnClickListener(x -> SofntProfileExtras.tap(f,item));
            }
            if (row.getChildCount()==0) continue;
            HorizontalScrollView scroll=new HorizontalScrollView(c);
            scroll.setHorizontalScrollBarEnabled(false);
            scroll.addView(row,new FrameLayout.LayoutParams(-2,dp(drawer?22:36),Gravity.CENTER_VERTICAL));
            stack.addView(scroll,new LinearLayout.LayoutParams(-2,dp(drawer?24:38)));
        }
        return stack;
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
        View bar;
        int lanes;
        if (id==UserConfig.getInstance(f.getCurrentAccount()).getClientUserId()) {
            LinearLayout stack=icons(f,root.getContext(),id,false);
            lanes=stack.getChildCount();
            bar=stack;
        } else {
            HorizontalScrollView scroll=new HorizontalScrollView(root.getContext());
            scroll.setHorizontalScrollBarEnabled(false);
            bar=scroll;
            LinearLayout tags=ChatTags.chips(f,ChatTags.read(f,id),null);
            for (int i=0;i<tags.getChildCount();i++) {
                View chip=tags.getChildAt(i);
                LinearLayout.LayoutParams lp=(LinearLayout.LayoutParams)chip.getLayoutParams();
                lp.height=dp(28);
                chip.setLayoutParams(lp);
                chip.setOnClickListener(v -> ChatTags.edit(f,id));
            }
            tags.setGravity(Gravity.CENTER);
            scroll.addView(tags,new FrameLayout.LayoutParams(-2,-1));
            lanes=tags.getChildCount()>0 ? 1 : 0;
        }
        if (lanes==0) { holder.remove(); return null; }
        holder.strip=bar;
        FrameLayout.LayoutParams params=new FrameLayout.LayoutParams(-2,space(lanes),Gravity.TOP|Gravity.CENTER_HORIZONTAL);
        params.setMargins(dp(12),0,dp(12),0);
        bar.setVisibility(View.INVISIBLE);
        root.addView(bar,params);
        return holder;
    }
    public static LookStrip watchDrawer(View root,View avatar) {
        return root instanceof ViewGroup ? new LookStrip((ViewGroup)root,avatar,null,true) : null;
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
        if (drawer) {
            if (strip!=null) root.getOverlay().remove(strip);
            clearBackdrop();
            strip=null;
            account=-1;
        }
    }
    void remove() {
        onViewDetachedFromWindow(root);
        root.removeOnAttachStateChangeListener(this);
        if (strip!=null) root.removeView(strip);
    }
    private ProfileDecor.Layer backdropLayer;
    private ProfileData previous;
    private int accent;
    private void clearBackdrop() {
        if (backdropLayer!=null) backdropLayer.remove();
        backdropLayer=null;
    }
    public void drawBackdrop(Canvas canvas) {
        if (canvas==null || backdropLayer==null || SofntConfig.isStreamerMode()) return;
        int save=canvas.save();
        try {
            canvas.clipRect(0,0,root.getWidth(),root.getHeight());
            backdropLayer.render(canvas,root.getWidth(),root.getHeight());
        } finally { canvas.restoreToCount(save); }
    }
    private void drawDrawer() {
        long id=SofntConfig.isStreamerMode()?0:UserConfig.getInstance(UserConfig.selectedAccount).getClientUserId();
        ProfileData data=id>0 ? ProfileDataStore.getOwn(id) : null;
        if (account!=id || previous!=data || accent!=ProfileSheet.accent()) {
            account=id;
            accent=ProfileSheet.accent();
            previous=data;
            String json=data==null ? "" : data.badgesJson;
            clearBackdrop();
            JSONObject style=data==null ? null : ProfileDecor.read(data.bannerJson);
            if (style!=null && style.optBoolean("drawer",true)) {
                backdropLayer=ProfileDecor.Layer.create(root,false,style,false);
            }
            root.invalidate();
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
            top=pos[1]-base[1]+avatar.getHeight()-dp(24);
        }
        int w=Math.max(0,root.getWidth()-left-dp(48));
        strip.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.AT_MOST),
                View.MeasureSpec.makeMeasureSpec(dp(24),View.MeasureSpec.EXACTLY));
        strip.layout(left,top,left+strip.getMeasuredWidth(),top+dp(24));
    }
    @Override public boolean onPreDraw() {
        if (drawer) { drawDrawer(); return true; }
        if (strip==null) return true;
        root.getLocationInWindow(base);
        View anchor=status!=null && status.isShown() && status.getHeight()>0 ? status : avatar;
        anchor.getLocationInWindow(pos);
        float subtitleEnd=pos[1]-base[1]+anchor.getHeight()*anchor.getScaleY();
        float y=subtitleEnd+(anchor==avatar ? dp(66) : dp(3));
        float available=bottom-y;
        float alpha=fit(available,strip.getHeight())*Math.min(1f,Math.max(0f,(y-dp(105))/dp(36)));
        boolean visible=alpha>0 && !SofntConfig.isStreamerMode() && avatar.isShown() &&
                avatar.getWidth()*avatar.getScaleX()>dp(52) && y>dp(80) && y<root.getHeight();
        strip.setAlpha(alpha);
        strip.setVisibility(visible ? View.VISIBLE : View.INVISIBLE);
        strip.setTranslationY(y-strip.getTop());
        return true;
    }
}
