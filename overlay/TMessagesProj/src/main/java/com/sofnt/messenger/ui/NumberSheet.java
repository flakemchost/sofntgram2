package com.sofnt.messenger.ui;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.os.Bundle;
import android.view.View;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.ClickableSpan;
import android.text.TextPaint;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.ForegroundColorSpanThemable;
import android.widget.*;
import com.sofnt.messenger.SofntConfig;
import com.sofnt.messenger.profile.SofntPhone;
import com.sofnt.messenger.profile.localdata.NumberBook;
import com.sofnt.messenger.profile.localdata.NumberBook.Action;
import com.sofnt.messenger.profile.localdata.NumberBook.Entry;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.R;
import org.telegram.messenger.UserConfig;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ProfileActivity;
import java.util.ArrayList;
import java.util.List;
import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.LocaleController.getString;

public final class NumberSheet {
    private final BaseFragment fragment;
    private final Context context;
    private final long actor, target;
    private final NumberBook book=NumberBook.get();

    private NumberSheet(BaseFragment f,long id) {
        fragment=f;
        context=f.getParentActivity();
        actor=UserConfig.getInstance(f.getCurrentAccount()).getClientUserId();
        target=id==0 ? actor : id;
    }
    public static void open(BaseFragment f,long id) { new NumberSheet(f,id).show(); }
    /** Use the username cell's own localized sentence, wrapping and theme color. */
    public static CharSequence also(BaseFragment f, long id, String shown, CharSequence fallback,
                                    Theme.ResourcesProvider provider) {
        if (id <= 0 || shown == null || SofntConfig.isStreamerMode()) return fallback;
        boolean collectible = SofntPhone.digits(shown).startsWith("888");
        if (collectible) fallback = getString(R.string.SofntStyleCollectible);
        List<String> labels = NumberBook.get().additional(id, shown);
        if (labels.isEmpty()) return fallback;
        SpannableStringBuilder result = new SpannableStringBuilder((collectible ? fallback + "\n" : "") + getString(R.string.UsernameAlso));
        String key = "%1$s";
        int offset = result.toString().indexOf(key);
        if (offset < 0) {
            key = "%s";
            offset = result.toString().indexOf(key);
        }
        if (offset < 0) return fallback;
        SpannableStringBuilder list = new SpannableStringBuilder();
        final int account = f.getCurrentAccount();
        final long viewer = UserConfig.getInstance(account).getClientUserId();
        for (String label : labels) {
            if (list.length() > 0) list.append(", ");
            int start = list.length();
            // non-breaking characters: a line may break between numbers, never inside one
            list.append(label.replace(' ', '\u00a0').replace('-', '\u2011'));
            list.setSpan(new ClickableSpan() {
                @Override public void updateDrawState(TextPaint paint) { paint.setUnderlineText(false); }
                @Override public void onClick(View view) {
                    if (account != f.getCurrentAccount() || viewer != UserConfig.getInstance(account).getClientUserId()) return;
                    NumberSheet sheet = new NumberSheet(f, id);
                    if (!sheet.active()) return;
                    Entry entry = sheet.book.search(label);
                    if (entry != null && entry.owner == id) sheet.value(entry);
                }
            }, start, list.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            list.setSpan(new ForegroundColorSpanThemable(Theme.key_chat_messageLinkIn, provider),
                    start, list.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        return result.replace(offset, offset + key.length(), list);
    }

    private boolean active() {
        return actor>0 && context!=null && fragment.getParentActivity()==context &&
                UserConfig.getInstance(fragment.getCurrentAccount()).getClientUserId()==actor &&
                !SofntConfig.isStreamerMode();
    }

    /** The same sheet as for any other value changed in SoFntGram. */
    private void value(Entry e) {
        SofntValueSheet.show(fragment,SofntValueSheet.KIND_NUMBER,e.label,null,e.owner,e.owner==actor);
    }

    private LinearLayout column() {
        LinearLayout box=new LinearLayout(context);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(16),dp(8),dp(16),dp(8));
        return box;
    }
    private void button(LinearLayout box,int label,Runnable action) {
        TextView b=ProfileSheet.action(context,getString(label),label==R.string.SofntNumbersAdd);
        b.setOnClickListener(v -> action.run());
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);
        lp.topMargin=dp(10);
        box.addView(b,lp);
    }
    private void show() {
        if (!active()) return;
        LinearLayout box=column();
        box.setPadding(0,0,0,0);
        ProfileSheet dialog=new ProfileSheet.Builder(context).setTitle(getString(R.string.SofntNumbers))
                .setView(box).setNegativeButton(getString(R.string.Cancel),null).create();
        TextView note=new TextView(context);
        note.setTextColor(ProfileSheet.muted());
        note.setText(getString(R.string.SofntNumbersLocal));
        box.addView(note);
        List<Entry> entries=book.list(actor,target);
        for (Entry entry:entries) {
            LinearLayout card=column();
            card.setBackground(ProfileSheet.surface(entry.main ? ProfileSheet.accent() : ProfileSheet.ink(),entry.main));
            TextView title=new TextView(context);
            title.setTextColor(ProfileSheet.ink());
            title.setTextSize(21);
            title.setTextDirection(View.TEXT_DIRECTION_LTR);
            title.setText(SofntPhone.display(entry.label));
            card.addView(title,-1,-2);
            TextView subtitle=new TextView(context);
            subtitle.setTextColor(ProfileSheet.muted());
            subtitle.setText(getString(SofntPhone.digits(entry.label).startsWith("888") ? R.string.SofntStyleCollectible : R.string.SofntNumbersPhone)+(entry.main ? " • "+getString(R.string.SofntNumbersMain) :
                    !entry.bound ? " • "+getString(R.string.SofntNumbersOff) : ""));
            card.addView(subtitle);
            card.setFocusable(true);
            card.setOnClickListener(v -> { dialog.dismiss(); options(entry); });
            LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(-1,-2);
            params.topMargin=dp(10);
            box.addView(card,params);
        }
        if (entries.isEmpty()) {
            TextView empty=new TextView(context);
            empty.setTextColor(ProfileSheet.muted());
            empty.setText(getString(R.string.SofntNumbersEmpty));
            box.addView(empty);
        }
        if (actor==target) button(box,R.string.SofntNumbersAdd,() -> { dialog.dismiss(); input(false); });
        button(box,R.string.SofntNumbersSearch,() -> { dialog.dismiss(); input(true); });
        fragment.showDialog(dialog);
    }

    private void input(boolean search) {
        if (!active()) return;
        EditText field=new EditText(context);
        field.setHint("+2000 0");
        field.setSingleLine(true);
        ProfileSheet dialog=new ProfileSheet.Builder(context)
                .setTitle(getString(search ? R.string.SofntNumbersSearch : R.string.SofntNumbersAdd))
                .setView(field).setNegativeButton(getString(R.string.Cancel),null)
                .setPositiveButton(getString(search ? R.string.SofntNumbersSearch : R.string.Save),null).create();
        dialog.primaryAction().setOnClickListener(v -> {
            if (!active()) { dialog.dismiss(); return; }
            String raw=field.getText().toString();
            if (SofntPhone.normalize(raw)==null) {
                field.setError(getString(R.string.SofntPhoneInvalid)); return;
            }
            if (!search) {
                if (!book.change(actor,Action.ADD,raw,0)) {
                    field.setError(getString(R.string.SofntNumbersTaken)); return;
                }
                dialog.dismiss();
                refresh(0);
                return;
            }
            Entry result=book.search(raw);
            if (result==null) { field.setError(getString(R.string.SofntNumbersMissing)); return; }
            dialog.dismiss();
            fragment.showDialog(new ProfileSheet.Builder(context).setTitle(result.label)
                    .setMessage(getString(R.string.SofntNumbersOwner)+" "+result.owner)
                    .setPositiveButton(getString(R.string.SofntNumbersOpen),(x,i) -> {
                        if (!active()) return;
                        if (result.owner==actor) { open(fragment,actor); return; }
                        Bundle args=new Bundle();
                        args.putLong("user_id",result.owner);
                        if (org.telegram.messenger.MessagesController.getInstance(fragment.getCurrentAccount()).getUser(result.owner)==null)
                            open(fragment,result.owner);
                        else fragment.presentFragment(new ProfileActivity(args));
                    }).setNegativeButton(getString(R.string.Cancel),null).create());
        });
        fragment.showDialog(dialog);
    }

    private void options(Entry e) {
        if (!active()) return;
        ArrayList<String> labels=new ArrayList<>();
        ArrayList<Runnable> actions=new ArrayList<>();
        labels.add(getString(R.string.SofntNumbersCopy));
        actions.add(() -> ((ClipboardManager)context.getSystemService(Context.CLIPBOARD_SERVICE))
                .setPrimaryClip(ClipData.newPlainText("SoFntGram",e.label)));
        if (actor==e.owner) {
            labels.add(getString(e.bound ? R.string.SofntNumbersUnbind : R.string.SofntNumbersBind));
            actions.add(() -> change(e,e.bound ? Action.UNBIND : Action.BIND,0));
            if (e.bound) {
                labels.add(getString(e.main ? R.string.SofntNumbersReset : R.string.SofntNumbersChoose));
                actions.add(() -> change(e,e.main ? Action.RESET : Action.PRIMARY,0));
            }
            labels.add(getString(R.string.SofntNumbersGive));
            actions.add(() -> accounts(e));
            labels.add(getString(R.string.SofntNumbersRemove));
            actions.add(() -> confirm(e,0));
        }
        fragment.showDialog(new ProfileSheet.Builder(context).setTitle(e.label)
                .setItems(labels.toArray(new String[0]),(d,i) -> { if (active()) actions.get(i).run(); }).create());
    }

    private void accounts(Entry e) {
        ArrayList<String> ids=new ArrayList<>();
        for (int i=0;i<UserConfig.MAX_ACCOUNT_COUNT;i++) {
            long id=UserConfig.getInstance(i).getClientUserId();
            if (id>0 && id!=actor) ids.add(String.valueOf(id));
        }
        if (ids.isEmpty()) { toast(R.string.SofntNumbersNoAccounts); return; }
        fragment.showDialog(new ProfileSheet.Builder(context).setTitle(getString(R.string.SofntNumbersGive))
                .setItems(ids.toArray(new String[0]),(d,i) -> confirm(e,Long.parseLong(ids.get(i)))).create());
    }

    private void confirm(Entry e,long to) {
        if (!active()) return;
        String action=getString(to==0 ? R.string.SofntNumbersRemove : R.string.SofntNumbersGive);
        fragment.showDialog(new ProfileSheet.Builder(context).setTitle(action)
                .setMessage(e.label+(to==0 ? "?" : " → "+to+"?"))
                .setNegativeButton(getString(R.string.Cancel),null)
                .setPositiveButton(action,(d,i) -> change(e,to==0 ? Action.REMOVE : Action.TRANSFER,to)).create());
    }

    private void toast(int text) { Toast.makeText(context,getString(text),Toast.LENGTH_SHORT).show(); }
    private void change(Entry e,Action action,long to) {
        if (!active()) return;
        if (to!=0) {
            boolean found=false;
            for (int i=0;i<UserConfig.MAX_ACCOUNT_COUNT;i++)
                if (UserConfig.getInstance(i).getClientUserId()==to) found=true;
            if (!found) { toast(R.string.SofntNumbersNoAccounts); return; }
        }
        if (!book.change(actor,action,e.label,to)) toast(R.string.SofntNumbersMissing);
        refresh(to);
    }
    private void refresh(long to) {
        NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.sofntProfileDataChanged,actor,true);
        if (to!=0) NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.sofntProfileDataChanged,to,false);
        show();
    }
}
