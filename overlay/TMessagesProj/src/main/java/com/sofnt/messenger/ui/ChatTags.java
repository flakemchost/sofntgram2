package com.sofnt.messenger.ui;

import android.content.SharedPreferences;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.widget.*;
import android.view.View;
import android.view.ViewGroup;
import static org.telegram.messenger.AndroidUtilities.dp;
import com.sofnt.messenger.SofntConfig;
import org.telegram.messenger.*;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ChatActivity;
import java.util.*;
import static org.telegram.messenger.LocaleController.getString;

public final class ChatTags {
    static String clean(String raw) {
        LinkedHashSet<String> tags=new LinkedHashSet<>();
        for (String item:raw.split("[,\n]")) {
            String tag=item.trim();
            if (!tag.isEmpty()) tags.add(tag);
        }
        StringBuilder result=new StringBuilder();
        for (String tag:tags) {
            if (result.length()>0) result.append(", ");
            result.append(tag);
        }
        return result.toString();
    }
    private static SharedPreferences store(long id) {
        return ApplicationLoader.applicationContext.getSharedPreferences("sofnt_chat_tags_"+id,0);
    }
    private static long owner(BaseFragment f) {
        return UserConfig.getInstance(f.getCurrentAccount()).getClientUserId();
    }
    public static String read(BaseFragment f,long dialog) {
        return store(owner(f)).getString(String.valueOf(dialog),"");
    }
    private static SharedPreferences colors(long actor) {
        return ApplicationLoader.applicationContext.getSharedPreferences("sofnt_tag_colors_"+actor,0);
    }
    static SharedPreferences images(long actor) {
        return ApplicationLoader.applicationContext.getSharedPreferences("sofnt_tag_images_"+actor,0);
    }
    static LinearLayout chips(BaseFragment f,String tags,Map<String,Integer> draft) {
        LinearLayout bar=new LinearLayout(f.getParentActivity());
        long actor=owner(f);
        for (String tag:tags.split(", ")) {
            if (tag.isEmpty()) continue;
            int tint=draft!=null && draft.containsKey(tag) ? draft.get(tag) : colors(actor).getInt(tag,ProfileSheet.accent());
            LinearLayout chip=new LinearLayout(f.getParentActivity());
            chip.setGravity(android.view.Gravity.CENTER_VERTICAL);
            chip.setPadding(dp(10),0,dp(10),0);
            chip.setBackground(LookStrip.glass(tint));
            String key=images(actor).getString(tag,"");
            if (!key.isEmpty()) {
                LinearLayout.LayoutParams icon=new LinearLayout.LayoutParams(dp(18),dp(18));
                icon.setMarginEnd(dp(6));
                chip.addView(LookStrip.artwork(f.getParentActivity(),key),icon);
            }
            TextView label=LookStrip.chip(f.getParentActivity(),tag,tint);
            label.setBackground(null);
            label.setPadding(0,0,0,0);
            label.setMaxWidth(dp(218));
            label.setEllipsize(android.text.TextUtils.TruncateAt.END);
            chip.addView(label,-2,-1);
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-2,dp(32));
            lp.setMargins(dp(5),dp(4),dp(5),dp(4));
            bar.addView(chip,lp);
            if (draft!=null) chip.setOnClickListener(v->{
                SofntColorPickerView picker=new SofntColorPickerView(f.getParentActivity());
                picker.setColor(draft.containsKey(tag)?draft.get(tag):tint);
                new ProfileSheet.Builder(f.getParentActivity()).setTitle(tag).setView(picker)
                    .setNegativeButton(getString(R.string.Cancel),null)
                    .setPositiveButton(getString(R.string.Save),(d,i)->{
                        draft.put(tag,picker.getColor());
                        chip.setBackground(LookStrip.glass(picker.getColor()));
                        label.setTextColor(LookStrip.onTint(picker.getColor()));
                    }).show();
            });
        }
        return bar;
    }
    public static void edit(BaseFragment f,long dialog) {
        if (SofntConfig.isStreamerMode() || f.getParentActivity()==null) return;
        long actor=owner(f);
        EditText field=new EditText(f.getParentActivity());
        Map<String,Integer> draft=new HashMap<>();
        LinearLayout box=new LinearLayout(f.getParentActivity());
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(16),dp(6),dp(16),dp(6));
        HorizontalScrollView preview=new HorizontalScrollView(f.getParentActivity());
        box.addView(preview);
        box.addView(field);
        field.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s,int a,int b,int c) {}
            public void onTextChanged(CharSequence s,int a,int b,int c) {}
            public void afterTextChanged(Editable s) {
                preview.removeAllViews();
                preview.addView(chips(f,clean(s.toString()),draft));
            }
        });
        field.setText(read(f,dialog));
        android.content.DialogInterface.OnClickListener save=(d,i) -> {
                if (actor!=owner(f) || SofntConfig.isStreamerMode()) return;
                String result=clean(field.getText().toString());
                SharedPreferences.Editor editor=colors(actor).edit();
                for (String tag:result.split(", ")) if (draft.containsKey(tag)) editor.putInt(tag,draft.get(tag));
                editor.apply();
                store(actor).edit().putString(String.valueOf(dialog),result.isEmpty() ? null : result).apply();
                NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.sofntProfileDataChanged,actor,true);
                if (i==android.content.DialogInterface.BUTTON_NEUTRAL && !result.isEmpty())
                    f.presentFragment(new TagArtActivity(actor,dialog));
        };
        ProfileSheet sheet=new ProfileSheet.Builder(f.getParentActivity()).setTitle(getString(R.string.SofntTagsTitle))
            .setMessage(getString(R.string.SofntTagsHint)).setView(box)
            .setNegativeButton(getString(R.string.Cancel),null)
            .setNeutralButton(getString(R.string.SofntStyleTagArt),save)
            .setPositiveButton(getString(R.string.Save),save).create();
        f.showDialog(sheet);
    }

    public static void browse(BaseFragment f) {
        if (SofntConfig.isStreamerMode() || f.getParentActivity()==null) return;
        long actor=owner(f);
        MessagesController mc=MessagesController.getInstance(f.getCurrentAccount());
        LinearLayout root=new LinearLayout(f.getParentActivity());
        root.setOrientation(LinearLayout.VERTICAL);
        EditText search=new EditText(f.getParentActivity());
        search.setHint(getString(R.string.SofntTagsSearch));
        search.setSingleLine();
        root.addView(search);
        ListView list=new ListView(f.getParentActivity());
        list.setDivider(new android.graphics.drawable.ColorDrawable(ProfileSheet.alpha(ProfileSheet.ink(),36)));
        list.setDividerHeight(1);
        list.setOnTouchListener((v,event)->{ v.getParent().requestDisallowInterceptTouchEvent(true); return false; });
        root.addView(list,-1,Math.min(dp(360),AndroidUtilities.displaySize.y/2));
        LinkedHashMap<Long,String> all=new LinkedHashMap<>();
        for (String key:store(actor).getAll().keySet()) all.put(Long.parseLong(key),"");
        for (TLRPC.Dialog d:mc.getAllDialogs()) {
            if (DialogObject.isUserDialog(d.id) || DialogObject.isChatDialog(d.id)) all.put(d.id,"");
        }
        for (long id:all.keySet()) {
            String name=String.valueOf(id);
            if (id>0) {
                TLRPC.User user=mc.getUser(id);
                if (user!=null) name=UserObject.getUserName(user);
            } else {
                TLRPC.Chat chat=mc.getChat(-id);
                if (chat!=null) name=chat.title;
            }
            String tags=read(f,id);
            all.put(id,name+(tags.isEmpty() ? "" : "\n#"+tags.replace(", ","  #")));
        }
        ArrayList<Long> ids=new ArrayList<>();
        ArrayAdapter<String> adapter=new ArrayAdapter<String>(f.getParentActivity(),android.R.layout.simple_list_item_1) {
            @Override public View getView(int pos,View recycled,ViewGroup parent) {
                LinearLayout block=new LinearLayout(parent.getContext());
                block.setOrientation(LinearLayout.VERTICAL);
                block.setPadding(dp(18),dp(10),dp(18),dp(10));
                TextView name=new TextView(parent.getContext());
                name.setTextSize(16);
                name.setTextColor(ProfileSheet.ink());
                name.setText(getItem(pos).split("\n",2)[0]);
                block.addView(name);
                String tags=read(f,ids.get(pos));
                if (!tags.isEmpty()) block.addView(chips(f,tags,null));
                return block;
            }
        };
        list.setAdapter(adapter);
        Runnable filter=() -> {
            String query=search.getText().toString().trim().toLowerCase(Locale.ROOT);
            ids.clear();
            adapter.clear();
            adapter.setNotifyOnChange(false);
            for (Map.Entry<Long,String> e:all.entrySet()) {
                if (!e.getValue().toLowerCase(Locale.ROOT).contains(query)) continue;
                ids.add(e.getKey());
                adapter.add(e.getValue());
            }
            adapter.notifyDataSetChanged();
        };
        search.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s,int a,int b,int c) {}
            public void afterTextChanged(Editable s) { filter.run(); }
            public void onTextChanged(CharSequence s,int a,int b,int c) {}
        });
        filter.run();
        ProfileSheet dlg=new ProfileSheet.Builder(f.getParentActivity()).setTitle(getString(R.string.SofntTagsTitle))
                .setMessage(getString(R.string.SofntStyleContactHint))
                .setView(root).setNegativeButton(getString(R.string.Cancel),null).create();
        list.setOnItemClickListener((p,v,pos,row) -> {
            if (actor!=owner(f) || SofntConfig.isStreamerMode()) return;
            long id=ids.get(pos);
            dlg.dismiss();
            actions(f,id,all.get(id).split("\n",2)[0],true);
        });
        f.showDialog(dlg);
    }

    static void actions(BaseFragment f,long id,String name,boolean open) {
        if (f.getParentActivity()==null || SofntConfig.isStreamerMode()) return;
        long actor=owner(f);
        TLRPC.User user=id>0 ? MessagesController.getInstance(f.getCurrentAccount()).getUser(id) : null;
        ArrayList<String> entries=new ArrayList<>();
        entries.add(getString(R.string.SofntTagsEdit));
        if (user!=null && user.contact && !user.bot && id!=actor) entries.add(getString(R.string.SofntLogTitle));
        int chatIndex=entries.size();
        if (open) entries.add(getString(R.string.SofntTagsOpen));
        f.showDialog(new ProfileSheet.Builder(f.getParentActivity())
                .setTitle(user==null ? name : UserObject.getUserName(user))
                .setItems(entries.toArray(new String[0]),(d,i) -> {
                    if (actor!=owner(f) || SofntConfig.isStreamerMode()) return;
                    if (i==0) { edit(f,id); return; }
                    if (i!=chatIndex) { ContactLog.show(f,id); return; }
                    Bundle args=new Bundle();
                    args.putLong(id>0 ? "user_id" : "chat_id",Math.abs(id));
                    f.presentFragment(new ChatActivity(args));
                }).create());
    }
}
