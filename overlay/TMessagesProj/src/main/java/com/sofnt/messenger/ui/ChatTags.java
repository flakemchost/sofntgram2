package com.sofnt.messenger.ui;

import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.widget.*;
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
    public static void edit(BaseFragment f,long dialog) {
        if (SofntConfig.isStreamerMode() || f.getParentActivity()==null) return;
        long actor=owner(f);
        EditText field=new EditText(f.getParentActivity());
        field.setText(read(f,dialog));
        f.showDialog(new AlertDialog.Builder(f.getParentActivity()).setTitle(getString(R.string.SofntTagsTitle))
            .setMessage(getString(R.string.SofntTagsHint)).setView(field)
            .setNegativeButton(getString(R.string.Cancel),null)
            .setPositiveButton(getString(R.string.Save),(d,i) -> {
                if (actor!=owner(f) || SofntConfig.isStreamerMode()) return;
                String result=clean(field.getText().toString());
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
        ArrayAdapter<String> adapter=new ArrayAdapter<>(f.getParentActivity(),android.R.layout.simple_list_item_1);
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
