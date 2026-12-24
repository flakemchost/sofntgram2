package com.sofnt.messenger.ui;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Color;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import com.sofnt.messenger.profile.ProfileExtras;
import com.sofnt.messenger.profile.localdata.ProfileData;
import com.sofnt.messenger.profile.localdata.ProfileDataStore;
import org.json.*;
import org.telegram.messenger.R;
import org.telegram.messenger.UserConfig;
import java.util.*;
import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.LocaleController.getString;

/** 0 hub, 1 avatar, 2 banner, 3 badges, 4 links. */
public final class LookActivity extends SofntRowsActivity {
    private static final int[] TITLES={R.string.sofnt_menu_profile_look_title,R.string.SofntFrame,
            R.string.SofntBanner,R.string.SofntExtraBadges,R.string.SofntExtraLinks};
    private final int page;
    private final long owner;
    private final boolean links,ring;
    private JSONObject style;
    private ProfileDecor.Layer previewLayer;
    private final Runnable delayed=this::saveStyle;
    private void slide(String key,int v) {
        put(style,key,v);
        if (previewLayer!=null) {
            if ("width".equals(key)) previewLayer.width=v/100f;
            else previewLayer.opacity=Math.round(v*2.55f);
            previewLayer.resize();
        }
        org.telegram.messenger.AndroidUtilities.cancelRunOnUIThread(delayed);
        org.telegram.messenger.AndroidUtilities.runOnUIThread(delayed,300);
    }
    private ArrayList<JSONObject> items;
    private JSONObject pending;
    private static final int PICK=4219;

    public LookActivity(int page) {
        this.page=page;
        links=page==4;
        ring=page==1;
        owner=UserConfig.getInstance(getCurrentAccount()).getClientUserId();
    }
    private boolean active() {
        return owner>0 && owner==UserConfig.getInstance(getCurrentAccount()).getClientUserId() && getParentActivity()!=null;
    }
    static void put(JSONObject o,String key,Object value) {
        try { o.put(key,value); } catch (JSONException ex) { throw new IllegalArgumentException(ex); }
    }
    static ArrayList<JSONObject> read(ProfileData data,boolean links) {
        ArrayList<JSONObject> out=new ArrayList<>();
        try {
            JSONArray arr=new JSONArray(links ? data.socialLinksJson : data.badgesJson);
            for (int i=0;i<arr.length() && i<ProfileExtras.LIMIT;i++) {
                JSONObject o=arr.optJSONObject(i);
                if (o==null) {
                    o=new JSONObject();
                    put(o,"line",arr.optString(i));
                }
                try {
                    List<ProfileExtras> parsed=ProfileExtras.parse(o.optString("line"),links);
                    if (parsed.size()==1) out.add(o);
                } catch (IllegalArgumentException ignored) {}
            }
        } catch (JSONException ignored) {}
        return out;
    }
    @Override protected String screenTitle() { return getString(TITLES[page]); }
    @Override protected void build() {
        if (!active()) return;
        ProfileData data=ProfileDataStore.getOwn(owner);
        if (page==0) {
            preview(data,false);
            for (int i=1;i<=4;i++) {
                final int target=i;
                String value=i<3 ? ((i==1 ? data.frameJson : data.bannerJson).isEmpty() ? "—" : "✓")
                        : Integer.toString(read(data,i==4).size());
                row(getString(TITLES[i]),value,()->presentFragment(new LookActivity(target)));
            }
            info(getString(R.string.SofntArtFormats));
        } else if (page<3) {
            style=ProfileDecor.read(ring ? data.frameJson : data.bannerJson);
            preview(data,false);
            row(getString(R.string.SofntArtPick),"",()->pick(null));
            info(getString(R.string.SofntArtFormats));
            if (style==null || style.optString("file").isEmpty()) {
                row(getString(R.string.SofntArtGradient),"",()->ProfileDecor.edit(this,ring));
            } else {
                if (ring) check(getString(R.string.SofntArtOverlay),!style.optBoolean("border",true),
                        value -> { put(style,"border",!value); saveStyle(); });
                slider(getString(R.string.SofntArtOpacity),10,100,style.optInt("opacity",ring?100:65),"%",v->{
                    slide("opacity",v);
                });
            }
            if (style!=null) {
                if (ring && style.optBoolean("border",true)) slider(getString(R.string.SofntArtWidth),1,30,
                        style.optInt("width",6),"%",v->{ slide("width",v); });
                row(getString(R.string.SofntDecorRemove),"",()->{
                    String file=style.optString("file");
                    style=null;
                    saveStyle();
                    ProfileArt.discard(file);
                });
            }
        } else {
            if (pending==null) items=read(data,links);
            preview(data,true);
            if (items.size()<ProfileExtras.LIMIT) row(getString(R.string.SofntArtAdd),"+",()->edit(null));
            for (JSONObject o:items) {
                ProfileExtras item=ProfileExtras.parse(o.optString("line"),links).get(0);
                shadow();
                header(item.label);
                row(getString(links ? R.string.SofntArtUrl : R.string.SofntArtText),item.label,()->edit(o));
                row(getString(R.string.SofntArtIcon),o.optString("file").isEmpty() ? "+" : "✓",()->pick(o));
                if (!o.optString("file").isEmpty()) row(getString(R.string.SofntArtClearIcon),"",()->{
                    String old=o.optString("file");
                    o.remove("file");
                    saveItems();
                    ProfileArt.discard(old);
                });
                int rgb=o.optInt("color",0x386aac);
                colorRow(getString(R.string.SofntArtTint),String.format(Locale.ROOT,"#%06X",rgb&0xffffff),
                        0xff000000|rgb,true,()->tint(o));
                if (!links) check(getString(R.string.SofntArtDrawer),o.optBoolean("drawer",true),
                        value->{ put(o,"drawer",value); saveItems(); });
                if (items.indexOf(o)>0) row(getString(R.string.SofntArtUp),"↑",()->{
                    Collections.swap(items,items.indexOf(o),items.indexOf(o)-1);
                    saveItems();
                });
                row(getString(R.string.SofntDecorRemove),"",()->{
                    items.remove(o);
                    saveItems();
                    ProfileArt.discard(o.optString("file"));
                });
            }
        }
    }
    private void preview(ProfileData data,boolean onlyIcons) {
        FrameLayout canvas=new FrameLayout(getParentActivity());
        canvas.setLayoutParams(new FrameLayout.LayoutParams(-1,dp(onlyIcons?96:222)));
        canvas.setBackgroundColor(0xff203650);
        if (!onlyIcons) {
            View backdrop=new View(getParentActivity());
            canvas.addView(backdrop,new FrameLayout.LayoutParams(-1,-1));
            ProfileDecor.Layer back=ProfileDecor.Layer.attach(backdrop,false,ProfileDecor.read(data.bannerJson));
            if (!ring) previewLayer=back;
            TextView avatar=new TextView(getParentActivity());
            avatar.setGravity(Gravity.CENTER);
            avatar.setTextColor(Color.WHITE);
            avatar.setTextSize(28);
            avatar.setText("✦");
            android.graphics.drawable.GradientDrawable bg=new android.graphics.drawable.GradientDrawable();
            bg.setColor(0xff456188);
            bg.setShape(android.graphics.drawable.GradientDrawable.OVAL);
            avatar.setBackground(bg);
            FrameLayout.LayoutParams lp=new FrameLayout.LayoutParams(dp(108),dp(108),Gravity.TOP|Gravity.CENTER_HORIZONTAL);
            lp.topMargin=dp(20);
            canvas.addView(avatar,lp);
            ProfileDecor.Layer rim=ProfileDecor.Layer.attach(avatar,true,ProfileDecor.read(data.frameJson));
            if (ring) previewLayer=rim;
        }
        View strip=LookStrip.icons(this,getParentActivity(),owner,false);
        canvas.addView(strip,new FrameLayout.LayoutParams(-1,dp(92),Gravity.BOTTOM));
        view(canvas);
    }
    private void edit(JSONObject existing) {
        EditText field=new EditText(getParentActivity());
        field.setSingleLine();
        field.setHint(links ? "GitHub | https://github.com/name" : "Owner");
        if (existing!=null) field.setText(existing.optString("line"));
        AlertDialog dialog=new AlertDialog.Builder(getParentActivity()).setTitle(screenTitle())
            .setView(field).setNegativeButton(getString(R.string.Cancel),null)
            .setPositiveButton(getString(R.string.Save),null).create();
        dialog.setOnShowListener(d->dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            String line=field.getText().toString().trim();
            try {
                if (ProfileExtras.parse(line,links).size()!=1) throw new IllegalArgumentException();
                StringBuilder all=new StringBuilder(line);
                for (JSONObject item:items) if (item!=existing) all.append('\n').append(item.optString("line"));
                ProfileExtras.parse(all.toString(),links);
            } catch (IllegalArgumentException invalid) { field.setError(getString(R.string.SofntExtraInvalid)); return; }
            JSONObject o=existing==null ? new JSONObject() : existing;
            put(o,"line",line);
            if (existing==null) items.add(o);
            dialog.dismiss();
            saveItems();
        }));
        showDialog(dialog);
    }
    private void tint(JSONObject o) {
        SofntColorPickerView picker=new SofntColorPickerView(getParentActivity());
        picker.setColor(o.optInt("color",0x386aac));
        showDialog(new AlertDialog.Builder(getParentActivity()).setTitle(getString(R.string.SofntArtTint))
                .setView(picker).setNegativeButton(getString(R.string.Cancel),null)
                .setPositiveButton(getString(R.string.Save),(d,i)->{
                    put(o,"color",picker.getColor());
                    saveItems();
                }).create());
    }
    private void pick(JSONObject o) {
        pending=o;
        SofntImagePicker.pick(this,PICK);
    }
    @Override public void onActivityResultFragment(int request,int result,Intent intent) {
        if (request!=PICK) { super.onActivityResultFragment(request,result,intent); return; }
        if (result!=Activity.RESULT_OK || intent==null || intent.getData()==null || !active()) { pending=null; return; }
        JSONObject picked=pending;
        SofntImagePicker.read(getParentActivity(),intent.getData(),bytes->ProfileArt.save(bytes,key->{
            pending=null;
            if (!active()) { if (key!=null) ProfileArt.discard(key); return; }
            if (key==null) { Toast.makeText(getParentActivity(),getString(R.string.SofntArtBad),Toast.LENGTH_LONG).show(); return; }
            if (page>=3 && !items.contains(picked)) { ProfileArt.discard(key); return; }
            if (page<3 && style==null) {
                style=new JSONObject();
                put(style,"from","#735CFF");
                put(style,"to","#20D9BA");
            }
            JSONObject dest=page<3 ? style : picked;
            String old=dest.optString("file");
            put(dest,"file",key);
            if (page<3) saveStyle(); else saveItems();
            ProfileArt.discard(old);
        }));
    }
    private void saveStyle() {
        org.telegram.messenger.AndroidUtilities.cancelRunOnUIThread(delayed);
        if (!active()) return;
        ProfileDataStore.Editor editor=ProfileDataStore.edit(owner);
        String value=style==null ? "" : style.toString();
        if (ring) editor.setFrameJson(value); else editor.setBannerJson(value);
        editor.apply();
        refresh();
    }
    private void saveItems() {
        if (!active()) return;
        JSONArray array=new JSONArray();
        for (JSONObject o:items) array.put(o);
        ProfileDataStore.Editor editor=ProfileDataStore.edit(owner);
        if (links) editor.setSocialLinksJson(array.toString()); else editor.setBadgesJson(array.toString());
        editor.apply();
        refresh();
    }
}
