package com.sofnt.messenger.ui;

import android.app.AlertDialog;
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
    static LinearLayout chips(BaseFragment f,String tags,Map<String,Integer> draft) {
        LinearLayout bar=new LinearLayout(f.getParentActivity());
        long actor=owner(f);
        for (String tag:tags.split(", ")) {
            if (tag.isEmpty()) continue;
            int tint=draft!=null && draft.containsKey(tag) ? draft.get(tag) : colors(actor).getInt(tag,0x386aac);
            TextView chip=LookStrip.chip(f.getParentActivity(),tag,tint);
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-2,dp(32));
            lp.setMargins(dp(3),dp(4),dp(3),dp(4));
            bar.addView(chip,lp);
            if (draft!=null) chip.setOnClickListener(v->{
                SofntColorPickerView picker=new SofntColorPickerView(f.getParentActivity());
                picker.setColor(draft.containsKey(tag)?draft.get(tag):tint);
                new AlertDialog.Builder(f.getParentActivity()).setTitle(tag).setView(picker)
                    .setNegativeButton(getString(R.string.Cancel),null)
                    .setPositiveButton(getString(R.string.Save),(d,i)->{
                        draft.put(tag,picker.getColor());
                        chip.setBackground(LookStrip.glass(picker.getColor()));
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
        f.showDialog(new AlertDialog.Builder(f.getParentActivity()).setTitle(getString(R.string.SofntTagsTitle))
            .setMessage(getString(R.string.SofntTagsHint)).setView(box)
            .setNegativeButton(getString(R.string.Cancel),null)
            .setPositiveButton(getString(R.string.Save),(d,i) -> {
                if (actor!=owner(f) || SofntConfig.isStreamerMode()) return;
                String result=clean(field.getText().toString());
                SharedPreferences.Editor editor=colors(actor).edit();
                for (String tag:result.split(", ")) if (draft.containsKey(tag)) editor.putInt(tag,draft.get(tag));
                editor.apply();
                store(actor).edit().putString(String.valueOf(dialog),result.isEmpty() ? null : result).apply();
                NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.sofntProfileDataChanged,actor,true);
                browse(f);
            }).create());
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
        root.addView(list,-1,org.telegram.messenger.AndroidUtilities.dp(360));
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
        AlertDialog dlg=new AlertDialog.Builder(f.getParentActivity()).setTitle(getString(R.string.SofntTagsTitle))
                .setView(root).setNegativeButton(getString(R.string.Cancel),null).create();
        list.setOnItemClickListener((p,v,pos,row) -> {
            if (actor!=owner(f) || SofntConfig.isStreamerMode()) return;
            long id=ids.get(pos);
            dlg.dismiss();
            f.showDialog(new AlertDialog.Builder(f.getParentActivity()).setTitle(all.get(id))
                    .setItems(new String[]{getString(R.string.SofntTagsEdit),getString(R.string.SofntTagsOpen)},(d,i) -> {
                        if (actor!=owner(f) || SofntConfig.isStreamerMode()) return;
                        if (i==0) { edit(f,id); return; }
                        Bundle args=new Bundle();
                        args.putLong(id>0 ? "user_id" : "chat_id",Math.abs(id));
                        f.presentFragment(new ChatActivity(args));
                    }).create());
        });
        f.showDialog(dlg);
    }
}
