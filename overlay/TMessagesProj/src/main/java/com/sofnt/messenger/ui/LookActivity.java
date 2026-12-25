package com.sofnt.messenger.ui;

import android.app.Activity;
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
import org.telegram.messenger.ImageLocation;
import org.telegram.messenger.UserObject;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.Components.AvatarDrawable;
import org.telegram.ui.Components.BackupImageView;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.UserConfig;
import java.util.*;
import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.LocaleController.getString;

/** 0 hub, 1 avatar, 2 banner, 3 badges, 4 links, 5 name. */
public final class LookActivity extends SofntRowsActivity {
    private static final int[] TITLES={R.string.sofnt_menu_profile_look_title,R.string.SofntFrame,
            R.string.SofntBanner,R.string.SofntExtraBadges,R.string.SofntExtraLinks,R.string.SofntStyleName};
    private final int page;
    private final long owner;
    private final boolean links,ring;
    private JSONObject style;
    private ProfileDecor.Layer previewLayer;
    private TextView sample;
    private boolean dirty;
    private final Runnable delayed=()->persist(false);
    static JSONObject menu(ProfileData data) {
        try { return new JSONObject(data.menuStyleJson); }
        catch (JSONException invalid) { return new JSONObject(); }
    }
    private void slide(String key,int v) {
        put(style,key,v);
        if (previewLayer!=null) previewLayer.configure(style);
        if (page==5) samplePlate();
        dirty=true;
        AndroidUtilities.cancelRunOnUIThread(delayed);
        AndroidUtilities.runOnUIThread(delayed,300);
    }
    @Override public void onPause() {
        if (dirty) persist(false);
        super.onPause();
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
        previewLayer=null;
        if (page==0) {
            preview(data,false);
            for (int i=1;i<=5;i++) {
                final int target=i;
                String value=i<3 ? ((i==1 ? data.frameJson : data.bannerJson).isEmpty() ? "—" : "✓")
                        : i==5 ? "" : Integer.toString(read(data,i==4).size());
                row(getString(TITLES[i]),value,()->presentFragment(new LookActivity(target)));
            }
            info(getString(R.string.SofntArtFormats));
        } else if (page==5) {
            style=menu(data);
            preview(data,false);
            choice(R.string.SofntStylePlate,R.string.SofntStylePlateList,"plate",1);
            if (style.optInt("plate",1)!=0) {
                slider(getString(R.string.SofntArtOpacity),0,100,style.optInt("plateAlpha",52),"%",v->slide("plateAlpha",v));
                slider(getString(R.string.SofntStyleRadius),0,32,style.optInt("radius",12)," dp",v->slide("radius",v));
            }
            info(getString(R.string.SofntStyleAutoHint));
        } else if (page<3) {
            style=ProfileDecor.read(ring ? data.frameJson : data.bannerJson);
            preview(data,false);
            if (style!=null) {
                if (ring) frameOptions(); else bannerOptions();
                slider(getString(R.string.SofntArtOpacity),0,100,style.optInt("opacity",ring?100:65),"%",v->slide("opacity",v));
                shadow();
            }
            row(getString(R.string.SofntArtPick),"",()->pick(null));
            if (style==null || style.optString("file").isEmpty() || ring && style.optInt("base",0)==3)
                row(getString(R.string.SofntArtGradient),"",()->{
                    if (dirty) persist(false);
                    ProfileDecor.edit(this,ring);
                });
            info(getString(R.string.SofntArtFormats));
            if (style!=null) {
                if (!style.optString("file").isEmpty()) row(getString(R.string.SofntStyleClearImage),"",()->{
                    String old=style.optString("file");
                    style.remove("file");
                    put(style,"base",3);
                    saveStyle();
                    ProfileArt.discard(old);
                });
                row(getString(R.string.SofntDecorRemove),"",()->{
                    String file=style.optString("file");
                    style=null;
                    saveStyle();
                    ProfileArt.discard(file);
                });
            }
        } else {
            style=menu(data);
            if (pending==null) items=read(data,links);
            preview(data,true);
            choice(R.string.SofntStyleBubble,R.string.SofntStyleBubbleList,links ? "socialStyle" : "badgeStyle",3);
            if (links) {
                toggle(R.string.SofntStyleFetch,"fetch",true);
                info(getString(R.string.SofntStyleFetchHint));
            }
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
                int rgb=o.optInt("color",ProfileSheet.accent());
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
    private void choice(int title,int labels,String key,int def) {
        String[] values=getString(labels).split("\\|");
        int index=style.optInt(key,def);
        int selected=index<0 || index>=values.length ? def : index;
        row(getString(title),values[selected],()->showDialog(new ProfileSheet.Builder(getParentActivity())
                .setTitle(getString(title)).setSingleChoiceItems(values,selected,(d,i)->{
                    put(style,key,i);
                    saveStyle();
                }).create()));
    }
    private void toggle(int title,String key,boolean def) {
        check(getString(title),style.optBoolean(key,def),value->{ put(style,key,value); persist(false); });
    }
    private void bannerOptions() {
        choice(R.string.SofntStyleBlend,R.string.SofntStyleBlendList,"blend",1);
        choice(R.string.SofntStyleHeight,R.string.SofntStyleHeightList,"size",1);
        int unit=style.optInt("size",1);
        if (unit==3) {
            int max=Math.max(1,Math.round(AndroidUtilities.displaySize.y/AndroidUtilities.density));
            slider(getString(R.string.SofntStyleHeight),1,max,style.optInt("dp",320)," dp",v->slide("dp",v));
        } else if (unit==4) {
            slider(getString(R.string.SofntStyleHeight),1,100,style.optInt("percent",50),"%",v->slide("percent",v));
        }
        if (unit==3 || unit==4) row(getString(R.string.SofntStyleExact),"",()->exact(unit==3));
        if (!style.optString("file").isEmpty()) choice(R.string.SofntStyleCrop,R.string.SofntStyleCropList,"crop",1);
        toggle(R.string.SofntStyleScrim,"scrim",true);
        toggle(R.string.SofntStylePattern,"pattern",false);
        toggle(R.string.SofntArtDrawer,"drawer",true);
    }
    private void exact(boolean pixels) {
        String key=pixels ? "dp" : "percent";
        int max=pixels ? Math.max(1,Math.round(AndroidUtilities.displaySize.y/AndroidUtilities.density)) : 100;
        EditText input=new EditText(getParentActivity());
        input.setSingleLine();
        input.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        input.setText(Integer.toString(style.optInt(key,pixels ? 320 : 50)));
        input.selectAll();
        ProfileSheet sheet=new ProfileSheet.Builder(getParentActivity()).setTitle(getString(R.string.SofntStyleHeight))
                .setMessage("1 – "+max+(pixels ? " dp" : "%")).setView(input)
                .setPositiveButton(getString(R.string.Save),null).setNegativeButton(getString(R.string.Cancel),null).create();
        sheet.primaryAction().setOnClickListener(v->{
            int value=0;
            try { value=Integer.parseInt(input.getText().toString()); } catch (NumberFormatException ignored) {}
            if (value<1 || value>max) { input.setError("1 – "+max); return; }
            put(style,key,value);
            sheet.dismiss();
            saveStyle();
        });
        showDialog(sheet);
    }
    private void frameOptions() {
        boolean image=!style.optString("file").isEmpty();
        toggle(R.string.SofntStyleOutside,"outside",false);
        boolean outer=style.optBoolean("outside");
        if (outer || !image || style.optBoolean("border",true)) {
            slider(getString(R.string.SofntArtWidth),1,30,style.optInt("stroke",style.optInt("width",6))," dp",v->slide("stroke",v));
        }
        if (outer) slider(getString(R.string.SofntStyleGap),0,20,style.optInt("gap",2)," dp",v->slide("gap",v));
        if (image) {
            slider(getString(R.string.SofntStyleZoom),-40,100,style.optInt("zoom",0)," dp",v->slide("zoom",v));
            if (!outer) check(getString(R.string.SofntArtOverlay),!style.optBoolean("border",true),
                    value->{ put(style,"border",!value); persist(false); });
        }
        choice(R.string.SofntStyleBase,R.string.SofntStyleBaseList,"base",image?0:3);
        if (style.optInt("base",0)==1) info(getString(R.string.SofntStyleCopyHint));
    }
    private void samplePlate() {
        if (sample==null) return;
        int mode=style.optInt("plate",1);
        boolean show=mode==2 || mode==1 && !ProfileDataStore.getOwn(owner).bannerJson.isEmpty();
        android.graphics.drawable.GradientDrawable bg=new android.graphics.drawable.GradientDrawable();
        bg.setColor(Color.argb(show ? Math.round(style.optInt("plateAlpha",52)*2.55f) : 0,0,0,0));
        bg.setCornerRadius(dp(style.optInt("radius",12)));
        sample.setBackground(bg);
    }
    private void preview(ProfileData data,boolean onlyIcons) {
        FrameLayout canvas=new FrameLayout(getParentActivity());
        canvas.setLayoutParams(new FrameLayout.LayoutParams(-1,dp(onlyIcons?108:ring?220:246)));
        canvas.setBackgroundColor(Theme.getColor(Theme.key_actionBarDefault));
        if (!onlyIcons) {
            View backdrop=new View(getParentActivity());
            canvas.addView(backdrop,new FrameLayout.LayoutParams(-1,-1));
            ProfileDecor.Layer back=ProfileDecor.Layer.attach(backdrop,false,ProfileDecor.read(data.bannerJson));
            if (page==2) {
                previewLayer=back;
                if (back!=null) back.preview=true;
            }
            BackupImageView avatar=new BackupImageView(getParentActivity());
            avatar.setRoundRadius(dp(48));
            TLRPC.User user=UserConfig.getInstance(getCurrentAccount()).getCurrentUser();
            AvatarDrawable placeholder=new AvatarDrawable();
            if (user!=null && !com.sofnt.messenger.SofntConfig.isStreamerMode()) {
                placeholder.setInfo(getCurrentAccount(),user);
                avatar.setImage(ImageLocation.getForUserOrChat(user,ImageLocation.TYPE_SMALL),"100_100",placeholder,user);
            } else avatar.setImageDrawable(placeholder);
            FrameLayout.LayoutParams lp=new FrameLayout.LayoutParams(dp(96),dp(96),(ring ? Gravity.CENTER : Gravity.TOP|Gravity.CENTER_HORIZONTAL));
            lp.topMargin=ring ? 0 : dp(28);
            canvas.addView(avatar,lp);
            ProfileDecor.Layer rim=ProfileDecor.Layer.frame(avatar,canvas,ProfileDecor.read(data.frameJson),back);
            if (ring) previewLayer=rim;
        }
        if (page==5) {
            sample=new TextView(getParentActivity());
            TLRPC.User user=UserConfig.getInstance(getCurrentAccount()).getCurrentUser();
            sample.setText(user==null || com.sofnt.messenger.SofntConfig.isStreamerMode()
                    ? "SoFntGram" : UserObject.getUserName(user));
            sample.setSingleLine();
            sample.setEllipsize(android.text.TextUtils.TruncateAt.END);
            sample.setMaxWidth(Math.max(dp(100),AndroidUtilities.displaySize.x-dp(48)));
            sample.setTextSize(20);
            sample.setTextColor(Color.WHITE);
            sample.setTypeface(AndroidUtilities.bold());
            sample.setPadding(dp(12),dp(6),dp(12),dp(6));
            samplePlate();
            FrameLayout.LayoutParams pos=new FrameLayout.LayoutParams(-2,-2,Gravity.TOP|Gravity.CENTER_HORIZONTAL);
            pos.topMargin=dp(144);
            canvas.addView(sample,pos);
        } else if (!ring) {
            View strip=LookStrip.icons(this,getParentActivity(),owner,false);
            canvas.addView(strip,new FrameLayout.LayoutParams(-1,dp(92),Gravity.BOTTOM));
        }
        view(canvas);
    }
    private void edit(JSONObject existing) {
        EditText field=new EditText(getParentActivity());
        field.setSingleLine();
        field.setHint(links ? "GitHub | https://github.com/name" : "Owner");
        if (existing!=null) field.setText(existing.optString("line"));
        ProfileSheet dialog=new ProfileSheet.Builder(getParentActivity()).setTitle(screenTitle())
            .setView(field).setNegativeButton(getString(R.string.Cancel),null)
            .setPositiveButton(getString(R.string.Save),null).create();
        dialog.primaryAction().setOnClickListener(v->{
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
        });
        showDialog(dialog);
    }
    private void tint(JSONObject o) {
        SofntColorPickerView picker=new SofntColorPickerView(getParentActivity());
        picker.setColor(o.optInt("color",ProfileSheet.accent()));
        showDialog(new ProfileSheet.Builder(getParentActivity()).setTitle(getString(R.string.SofntArtTint))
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
    private void saveStyle() { persist(true); }
    private void persist(boolean rebuild) {
        dirty=false;
        org.telegram.messenger.AndroidUtilities.cancelRunOnUIThread(delayed);
        if (!active()) return;
        ProfileDataStore.Editor editor=ProfileDataStore.edit(owner);
        String value=style==null ? "" : style.toString();
        if (page>=3) editor.setMenuStyleJson(value);
        else if (ring) editor.setFrameJson(value);
        else editor.setBannerJson(value);
        editor.apply();
        if (rebuild) refresh();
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
