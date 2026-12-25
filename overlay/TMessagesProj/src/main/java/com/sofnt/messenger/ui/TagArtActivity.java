package com.sofnt.messenger.ui;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.widget.HorizontalScrollView;
import android.widget.Toast;
import com.sofnt.messenger.SofntConfig;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.R;
import org.telegram.messenger.UserConfig;
import java.util.Arrays;

/** Like tag colours, a tag icon is shared by equal labels within one local account. */
public final class TagArtActivity extends SofntRowsActivity {
    private final long actor,dialog;
    private static final int PICK=4231;
    private String pending;
    TagArtActivity(long actor,long dialog) { this.actor=actor; this.dialog=dialog; }
    private boolean active() {
        return getParentActivity()!=null && !SofntConfig.isStreamerMode() &&
            UserConfig.getInstance(getCurrentAccount()).getClientUserId()==actor;
    }
    @Override protected String screenTitle() { return str(R.string.SofntTagsTitle); }
    @Override protected void build() {
        if (!active()) return;
        String tags=ChatTags.read(this,dialog);
        HorizontalScrollView preview=new HorizontalScrollView(getParentActivity());
        preview.addView(ChatTags.chips(this,tags,null));
        view(preview);
        info(str(R.string.SofntStyleTagShared));
        for (String tag:tags.split(", ")) {
            if (tag.isEmpty()) continue;
            header(tag);
            row(str(R.string.SofntArtIcon),"+",()->{ pending=tag; SofntImagePicker.pick(this,PICK); });
            if (ChatTags.images(actor).contains(tag))
                row(str(R.string.SofntArtClearIcon),"",()->setIcon(tag,null));
        }
    }
    private void setIcon(String tag,String key) {
        if (!active() || !Arrays.asList(ChatTags.read(this,dialog).split(", ")).contains(tag)) {
            if (key!=null) ProfileArt.discard(key);
            return;
        }
        SharedPreferences prefs=ChatTags.images(actor);
        String old=prefs.getString(tag,"");
        prefs.edit().putString(tag,key).apply();
        ProfileArt.discard(old);
        NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.sofntProfileDataChanged,actor,true);
        refresh();
    }
    @Override public void onActivityResultFragment(int code,int result,Intent data) {
        if (code!=PICK) { super.onActivityResultFragment(code,result,data); return; }
        String tag=pending;
        pending=null;
        if (!active() || result!=Activity.RESULT_OK || tag==null || data==null || data.getData()==null) return;
        SofntImagePicker.read(getParentActivity(),data.getData(),bytes->ProfileArt.save(bytes,key->{
            if (key!=null) setIcon(tag,key);
            else if (active()) Toast.makeText(getParentActivity(),str(R.string.SofntArtBad),Toast.LENGTH_LONG).show();
        }));
    }
}
