package com.sofnt.messenger.ui;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Rect;
import android.view.View;
import android.view.ViewTreeObserver;
import com.sofnt.messenger.SofntConfig;
import com.sofnt.messenger.ping.SofntPing;
import com.sofnt.messenger.profile.localdata.ProfileDataStore;
import org.json.JSONObject;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.BaseFragment;
import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.LocaleController.getString;

/** Use the same transformed coordinates as ProfileActivity, even during a snap. */
final class ProfileLayout implements ViewTreeObserver.OnPreDrawListener,View.OnAttachStateChangeListener {
    private final BaseFragment fragment;
    private final View root,header,name,status,list,rating;
    private final boolean contact;
    private final ProfileDecor decor;
    private final int[] parent=new int[2],xy=new int[2];
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Rect clip=new Rect(),saved=new Rect(),last=new Rect();
    private boolean clipping,hadClip;
    private final int plate;
    private final float radius;
    private final int alpha;
    private final boolean custom;

    ProfileLayout(BaseFragment f,ProfileDecor decor,View header,long user,long actor) {
        fragment=f;
        this.header=header;
        this.decor=decor;
        name=decor.nameAnchor;
        status=decor.statusAnchor;
        list=decor.listAnchor;
        rating=decor.ratingAnchor;
        root=f.getFragmentView();
        contact=user>0 && user!=actor;
        JSONObject prefs=LookActivity.menu(ProfileDataStore.getOwn(actor));
        plate=prefs.optInt("plate",1);
        radius=dp(prefs.optInt("radius",12));
        alpha=Math.max(0,Math.min(255,Math.round(2.55f*prefs.optInt("plateAlpha",52))));
        custom=!contact && !ProfileDataStore.getOwn(actor).bannerJson.isEmpty();
        if (contact && status!=null) status.setOnLongClickListener(v->{
            ChatTags.actions(f,user,getString(R.string.SofntTagsTitle),false);
            return true;
        });
        root.addOnAttachStateChangeListener(this);
        if (root.isAttachedToWindow()) onViewAttachedToWindow(root);
    }
    @Override public void onViewAttachedToWindow(View v) {
        v.getViewTreeObserver().addOnPreDrawListener(this);
    }
    @Override public void onViewDetachedFromWindow(View v) {
        if (v.getViewTreeObserver().isAlive()) v.getViewTreeObserver().removeOnPreDrawListener(this);
        restore();
        SofntPing.avoidProfileTitle(fragment,null);
    }
    void remove() {
        root.removeOnAttachStateChangeListener(this);
        onViewDetachedFromWindow(root);
        if (contact && status!=null) {
            status.setOnLongClickListener(null);
            status.setLongClickable(false);
        }
    }
    private void restore() {
        if (clipping && list.getClipBounds(clip) && clip.equals(last)) list.setClipBounds(hadClip ? saved : null);
        clipping=false;
    }
    @Override public boolean onPreDraw() {
        if (name==null || !name.isShown() || SofntConfig.isStreamerMode()) {
            restore();
            SofntPing.avoidProfileTitle(fragment,null);
            return true;
        }
        name.getLocationInWindow(xy);
        root.getLocationInWindow(parent);
        int toolbar=AndroidUtilities.statusBarHeight+ActionBar.getCurrentActionBarHeight();
        boolean folded=xy[1]-parent[1] < toolbar;
        SofntPing.avoidProfileTitle(fragment,folded ? name : null);
        if (list!=null && folded) {
            list.getLocationInWindow(xy);
            int top=parent[1]+toolbar-xy[1];
            if (top>0 && top<list.getHeight()) {
                if (!clipping) hadClip=list.getClipBounds(saved);
                last.set(0,top,list.getWidth(),list.getHeight());
                if (hadClip) last.intersect(saved);
                if (!list.getClipBounds(clip) || !last.equals(clip)) list.setClipBounds(last);
                clipping=true;
            } else restore();
        } else restore();
        if (status!=null && status.isShown() && status.getParent()==name.getParent()) {
            // SimpleTextView includes vertical padding. Move the native status as a unit
            // with the rating, preserving Telegram's own horizontal offset and handlers.
            float end=name.getY()+(name.getHeight()-name.getPaddingBottom())*name.getScaleY();
            float delta=end+dp(1)-status.getY()-status.getPaddingTop();
            if (delta>.5f && delta<dp(10)) status.setTranslationY(status.getTranslationY()+delta);
            if (rating!=null && rating.getParent()==status.getParent() && rating.isShown()
                    && rating.getHeight()>0 && status.getHeight()>0) {
                float dy=status.getY()+status.getHeight()/2f-rating.getY()-rating.getHeight()/2f;
                if (Math.abs(dy)>.5f && Math.abs(dy)<dp(12))
                    rating.setTranslationY(rating.getTranslationY()+dy);
            }
        }
        return true;
    }
    void align(ProfileDecor.Layer layer) {
        if (name==null || layer==null) return;
        header.getLocationInWindow(parent);
        name.getLocationInWindow(xy);
        layer.textCenter=xy[1]-parent[1]+name.getHeight();
    }
    void plate(Canvas c,int width,float edge,boolean banner) {
        if (name==null || !name.isShown() || name.getAlpha()<=0 || plate==0 || !custom && plate==1
                || SofntConfig.isStreamerMode() || edge<=0 || plate==1 && !banner) return;
        header.getLocationInWindow(parent);
        name.getLocationInWindow(xy);
        float x=xy[0]-parent[0],y=xy[1]-parent[1];
        float w=Math.min(name.getWidth(),decor.nameWidth==null ? name.getWidth() : decor.nameWidth.width())*name.getScaleX();
        if (w<=0) return;
        float end=y+name.getHeight()*name.getScaleY();
        float left=x-dp(9),right=x+w+dp(9);
        if (status!=null && status.isShown()) {
            status.getLocationInWindow(xy);
            float sy=xy[1]-parent[1];
            if (sy>=y && sy<end+dp(16)) {
                end=Math.max(end,sy+status.getHeight()*status.getScaleY());
                float start=xy[0]-parent[0];
                float sw=decor.statusWidth==null ? status.getWidth() : Math.min(status.getWidth(),decor.statusWidth.width());
                left=Math.min(left,start-dp(6));
                right=Math.max(right,start+sw*status.getScaleX()+dp(10));
                if (rating!=null && rating.isShown() && rating.getAlpha()>0) {
                    rating.getLocationInWindow(xy);
                    left=Math.min(left,xy[0]-parent[0]-dp(2));
                }
            }
        }
        left=Math.max(dp(4),left);
        right=Math.min(width-dp(4),right);
        if (right<=left || y>=edge) return;
        paint.setColor(Color.argb(Math.round(alpha*name.getAlpha()),0,0,0));
        c.drawRoundRect(left,Math.max(0,y),right,Math.min(edge,end+dp(2)),radius,radius,paint);
    }
}
