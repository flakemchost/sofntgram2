package com.sofnt.messenger.ui;

import android.app.AlertDialog;
import android.content.SharedPreferences;
import com.sofnt.messenger.SofntConfig;
import org.telegram.messenger.*;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.BaseFragment;
import java.text.DateFormat;
import java.util.*;
import static org.telegram.messenger.LocaleController.getString;

/** Opt-in, only status information already sent to this client. */
public final class ContactLog implements NotificationCenter.NotificationCenterDelegate {
    private static final ContactLog instance=new ContactLog();
    private static final Map<Integer,Long> observed=new HashMap<>();
    private static final Runnable expiry=ContactLog::scan;
    private static SharedPreferences prefs(long owner) {
        return ApplicationLoader.applicationContext.getSharedPreferences("sofnt_presence_"+owner,0);
    }
    public static void start() {
        stop();
        for (int i=0;i<UserConfig.MAX_ACCOUNT_COUNT;i++) {
            long id=UserConfig.getInstance(i).getClientUserId();
            if (id<=0 || prefs(id).getAll().isEmpty()) continue;
            observed.put(i,id);
            NotificationCenter.getInstance(i).addObserver(instance,NotificationCenter.updateInterfaces);
        }
        scan();
    }
    public static void stop() {
        AndroidUtilities.cancelRunOnUIThread(expiry);
        for (int i:observed.keySet())
            NotificationCenter.getInstance(i).removeObserver(instance,NotificationCenter.updateInterfaces);
        observed.clear();
    }
    @Override public void didReceivedNotification(int event,int account,Object... args) {
        if (args.length>0 && args[0] instanceof Integer &&
                (((Integer)args[0]) & MessagesController.UPDATE_MASK_STATUS)!=0) scan();
    }
    private static void scan() {
        AndroidUtilities.cancelRunOnUIThread(expiry);
        int next=0;
        for (Map.Entry<Integer,Long> slot:observed.entrySet()) {
            int account=slot.getKey();
            long id=slot.getValue();
            if (id!=UserConfig.getInstance(account).getClientUserId()) continue;
            SharedPreferences store=prefs(id);
            int now=ConnectionsManager.getInstance(account).getCurrentTime();
            for (String key:store.getAll().keySet()) {
                TLRPC.User u=MessagesController.getInstance(account).getUser(Long.parseLong(key));
                if (u==null || !u.contact || u.bot || u.status==null || u.status.expires<=0) continue;
                int remaining=u.status.expires-now;
                if (remaining>0 && (next==0 || remaining<next)) next=remaining;
                String before=store.getString(key,"");
                String after=record(before,remaining>0,now);
                if (!before.equals(after)) store.edit().putString(key,after).apply();
            }
        }
        if (next>0) AndroidUtilities.runOnUIThread(expiry,next*1000L);
    }
    static String record(String log,boolean online,int time) {
        String state=online ? "1:" : "0:";
        if (log.startsWith(state)) return log;
        String[] rows=log.split("\n");
        StringBuilder out=new StringBuilder(state).append(time);
        for (int i=0;i<rows.length && i<99;i++) if (!rows[i].isEmpty()) out.append('\n').append(rows[i]);
        return out.toString();
    }

    public static void show(BaseFragment f,long user) {
        if (SofntConfig.isStreamerMode() || f.getParentActivity()==null) return;
        int account=f.getCurrentAccount();
        long owner=UserConfig.getInstance(account).getClientUserId();
        String key=String.valueOf(user);
        SharedPreferences store=prefs(owner);
        boolean enabled=store.contains(key);
        if (enabled) start();
        StringBuilder text=new StringBuilder(getString(R.string.SofntLogHint));
        DateFormat format=DateFormat.getDateTimeInstance(DateFormat.SHORT,DateFormat.MEDIUM);
        for (String line:store.getString(key,"").split("\n")) {
            if (line.length()<3) continue;
            text.append("\n\n").append(format.format(new Date(Long.parseLong(line.substring(2))*1000L)))
                .append("   ").append(getString(line.startsWith("1:") ? R.string.SofntLogOnline : R.string.SofntLogOffline));
        }
        f.showDialog(new AlertDialog.Builder(f.getParentActivity()).setTitle(getString(R.string.SofntLogTitle))
            .setMessage(text).setNegativeButton(getString(R.string.Cancel),null)
            .setPositiveButton(getString(enabled ? R.string.SofntLogClear : R.string.SofntLogEnable),(d,i) -> {
                if (owner!=UserConfig.getInstance(account).getClientUserId() || SofntConfig.isStreamerMode()) return;
                if (enabled) store.edit().remove(key).apply();
                else store.edit().putString(key,"").apply();
                start();
                if (!enabled) show(f,user);
            }).create());
    }
}
