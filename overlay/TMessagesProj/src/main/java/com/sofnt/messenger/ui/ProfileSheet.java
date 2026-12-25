package com.sofnt.messenger.ui;

import android.content.Context;
import android.content.DialogInterface;
import android.content.res.ColorStateList;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.*;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.BottomSheet;
import org.telegram.ui.ActionBar.Theme;
import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.LocaleController.getString;

/** Shared sheet for local profile tools. Use the same palette and primary action as SofntValueSheet. */
final class ProfileSheet extends BottomSheet {
    private TextView primary;

    static int ink() { return Theme.getColor(Theme.key_dialogTextBlack); }
    static int muted() { return Theme.getColor(Theme.key_dialogTextGray2); }
    static int accent() { return Theme.getColor(Theme.key_windowBackgroundWhiteBlueText); }
    static int alpha(int color,int a) { return (color & 0xffffff) | (a << 24); }
    static GradientDrawable surface(int color,boolean selected) {
        GradientDrawable bg=new GradientDrawable();
        bg.setColor(alpha(color,selected ? 36 : 17));
        bg.setCornerRadius(dp(15));
        bg.setStroke(Math.max(1,dp(.5f)),alpha(color,selected ? 145 : 50));
        return bg;
    }
    static TextView action(Context c,CharSequence label,boolean primary) {
        TextView b=new TextView(c);
        b.setText(label);
        b.setGravity(Gravity.CENTER);
        b.setTextSize(16);
        b.setMinHeight(dp(50));
        b.setPadding(dp(12),dp(9),dp(12),dp(9));
        b.setTypeface(AndroidUtilities.bold());
        b.setTextColor(primary ? Theme.getColor(Theme.key_featuredStickers_buttonText) : ink());
        if (primary) b.setBackground(Theme.AdaptiveRipple.filledRectByKey(Theme.key_featuredStickers_addButton,12));
        else b.setBackground(surface(ink(),false));
        return b;
    }
    private static void style(View v) {
        if (v instanceof EditText) {
            EditText e=(EditText)v;
            e.setTextColor(ink());
            e.setHintTextColor(muted());
            e.setBackground(surface(ink(),false));
            e.setMinHeight(dp(50));
            e.setPadding(dp(12),dp(8),dp(12),dp(8));
        } else if (v instanceof CompoundButton) {
            ((CompoundButton)v).setTextColor(ink());
            ((CompoundButton)v).setButtonTintList(ColorStateList.valueOf(accent()));
        } else if (v instanceof ViewGroup && !(v instanceof AdapterView)) {
            ViewGroup group=(ViewGroup)v;
            for (int i=0;i<group.getChildCount();i++) style(group.getChildAt(i));
        }
    }
    private static void add(LinearLayout parent,View v,int margin) {
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);
        p.topMargin=dp(margin);
        parent.addView(v,p);
    }
    private TextView label(CharSequence s,int size,int color) {
        TextView t=new TextView(getContext());
        t.setText(s);
        t.setTextSize(size);
        t.setTextColor(color);
        t.setGravity(Gravity.CENTER);
        return t;
    }
    private void connect(View v,DialogInterface.OnClickListener fn,int index) {
        v.setOnClickListener(x -> {
            dismiss();
            if (fn!=null) fn.onClick(this,index);
        });
    }
    TextView primaryAction() { return primary; }
    private ProfileSheet(Builder b) {
        super(b.c,true);
        LinearLayout body=new LinearLayout(b.c);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(18),dp(12),dp(18),dp(16));
        TextView title=label(b.title,21,ink());
        title.setTypeface(AndroidUtilities.bold());
        add(body,title,6);
        if (b.message!=null) add(body,label(b.message,15,muted()),10);
        if (b.custom!=null) {
            style(b.custom);
            add(body,b.custom,16);
        }
        if (b.items!=null) {
            for (int i=0;i<b.items.length;i++) {
                TextView t=label(b.items[i],16,i==b.selected ? accent() : ink());
                t.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);
                t.setPadding(dp(14),dp(10),dp(14),dp(10));
                t.setMinHeight(dp(48));
                t.setBackground(i==b.selected ? surface(accent(),true) : Theme.getSelectorDrawable(false));
                connect(t,b.pick,i);
                add(body,t,i==0 ? 12 : 3);
            }
        }
        if (b.positive!=null) {
            primary=action(b.c,b.positive,true);
            connect(primary,b.accept,DialogInterface.BUTTON_POSITIVE);
            add(body,primary,16);
        }
        if (b.neutral!=null) {
            TextView t=action(b.c,b.neutral,false);
            connect(t,b.extra,DialogInterface.BUTTON_NEUTRAL);
            add(body,t,8);
        }
        TextView close=action(b.c,b.negative==null ? getString(R.string.Close) : b.negative,
                primary==null && b.items==null);
        connect(close,b.cancel,DialogInterface.BUTTON_NEGATIVE);
        add(body,close,10);
        ScrollView scroller=new ScrollView(b.c);
        scroller.addView(body);
        setCustomView(scroller);
    }
    static final class Builder {
        final Context c;
        CharSequence title,message,negative,neutral,positive;
        View custom;
        CharSequence[] items;
        int selected=-1;
        DialogInterface.OnClickListener accept,cancel,extra,pick;
        Builder(Context c) { this.c=c; }
        Builder setTitle(CharSequence s) { title=s; return this; }
        Builder setMessage(CharSequence s) { message=s; return this; }
        Builder setView(View v) { custom=v; return this; }
        Builder setItems(CharSequence[] a,DialogInterface.OnClickListener f) { items=a; pick=f; return this; }
        Builder setSingleChoiceItems(CharSequence[] a,int n,DialogInterface.OnClickListener f) {
            selected=n; return setItems(a,f);
        }
        Builder setPositiveButton(CharSequence s,DialogInterface.OnClickListener f) { positive=s; accept=f; return this; }
        Builder setNegativeButton(CharSequence s,DialogInterface.OnClickListener f) { negative=s; cancel=f; return this; }
        Builder setNeutralButton(CharSequence s,DialogInterface.OnClickListener f) { neutral=s; extra=f; return this; }
        ProfileSheet create() { return new ProfileSheet(this); }
        ProfileSheet show() { ProfileSheet dialog=create(); dialog.show(); return dialog; }
    }
}
