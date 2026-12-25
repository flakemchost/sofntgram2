package com.sofnt.messenger.ui;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.os.SystemClock;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.*;
import com.sofnt.messenger.SofntConfig;
import com.sofnt.messenger.profile.localdata.ProfileData;
import com.sofnt.messenger.profile.localdata.ProfileDataStore;
import org.json.JSONException;
import org.json.JSONObject;
import org.telegram.messenger.R;
import org.telegram.messenger.UserConfig;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.messenger.AndroidUtilities;
import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.LocaleController.getString;

/** Local, per-owner decoration. Never modifies Telegram's image or gift drawables. */
public final class ProfileDecor {
    private Layer frame, banner;
    private LookStrip strip;
    public View statusAnchor;
    public Runnable resolveAnchors;
    private int reserved = -1;
    private int natural,requested,frameInset;
    private JSONObject bannerStyle;
    public int frameInset() { return SofntConfig.isStreamerMode() ? 0 : frameInset; }
    public View nameAnchor, listAnchor, ratingAnchor;
    public interface NameWidth { float width(); }
    public NameWidth nameWidth,statusWidth;
    private ProfileLayout layout;
    static int targetHeight(JSONObject style,int natural) {
        return ProfileGeometry.height(style.optInt("size",1),dp(Math.max(1,Math.min(2000,style.optInt("dp",320)))),
                style.optInt("percent",50),AndroidUtilities.displaySize.y,natural,dp(52));
    }
    public boolean hidePattern() {
        return banner!=null && !banner.showPattern && banner.opacity>0 && !SofntConfig.isStreamerMode();
    }
    public int bannerPadding(int base,int actions) {
        if (bannerStyle==null || bannerStyle.optInt("opacity",65)==0 || SofntConfig.isStreamerMode()) return 0;
        natural=base+actions+AndroidUtilities.statusBarHeight+org.telegram.ui.ActionBar.ActionBar.getCurrentActionBarHeight();
        requested=targetHeight(bannerStyle,natural);
        return ProfileGeometry.padding(requested,natural,AndroidUtilities.displaySize.y);
    }

    /** The height is queried during measurement, before the posted bind runs. */
    public int reserve(BaseFragment f, long user, long dialog) {
        if (SofntConfig.isStreamerMode()) return 0;
        if (reserved >= 0) return reserved;
        bannerStyle=null;
        frameInset=0;
        long id = owner(f);
        if (id <= 0) return 0;
        if (user > 0 && user != id) {
            reserved = ChatTags.read(f,user).isEmpty() ? 0 : LookStrip.space(1);
        } else if (dialog == 0 || dialog == id) {
            ProfileData data = ProfileDataStore.getOwn(id);
            bannerStyle=read(data.bannerJson);
            JSONObject rim=read(data.frameJson);
            if (rim!=null && rim.optBoolean("outside") && rim.optInt("opacity",100)>0)
                frameInset=dp(Math.max(0,Math.min(42,rim.optInt("stroke",rim.optInt("width",6))+rim.optInt("gap",2)-8)));
            int count = (LookActivity.read(data,false).isEmpty() ? 0 : 1)
                    + (LookActivity.read(data,true).isEmpty() ? 0 : 1);
            reserved = LookStrip.space(count)+frameInset;
        } else reserved = 0;
        return reserved;
    }

    /** Called inside TopView.onDraw, between its native fill and the gift pattern. */
    public void drawBanner(Canvas canvas, int width, float edge, int actions) {
        if (strip != null) strip.setBottom(edge - actions);
        if (layout!=null) layout.align(banner);
        renderBanner(canvas,width,edge);
        if (layout!=null) layout.plate(canvas,width,edge,banner!=null && banner.opacity>0);
    }
    private void renderBanner(Canvas canvas,int width,float edge) {
        if (banner == null || width <= 0 || edge <= 0 || SofntConfig.isStreamerMode()) return;
        int height = ProfileGeometry.bannerClip(requested,natural,Math.min(banner.host.getHeight(), (int) edge));
        if (height <= 0) return;
        int save = canvas.save();
        try {
            if (canvas.clipRect(0, 0, width, height)) banner.render(canvas, width, height);
        } finally {
            canvas.restoreToCount(save);
        }
    }

    private static long owner(BaseFragment f) {
        return UserConfig.getInstance(f.getCurrentAccount()).getClientUserId();
    }

    public void bind(BaseFragment f, long user, long dialog, View avatar, View header) {
        if (resolveAnchors!=null) resolveAnchors.run();
        int oldHeight = reserved;
        reserved = -1;
        int newHeight = reserve(f, user, dialog);
        if (oldHeight != newHeight && f.getFragmentView() != null) f.getFragmentView().requestLayout();
        if (header != null) header.invalidate();
        if (banner!=null && f.getFragmentView()!=null) f.getFragmentView().requestLayout();
        if (strip != null) { strip.remove(); strip=null; }
        if (frame != null) frame.remove();
        if (banner != null) {
            banner.remove();
            banner.host.invalidate();
        }
        if (layout!=null) { layout.remove(); layout=null; }
        frame = banner = null;
        requested=natural=0;
        long id = owner(f);
        if (id <= 0 || SofntConfig.isStreamerMode()) return;
        if (header!=null && f.getFragmentView()!=null && (user>0 || dialog==id || dialog==0)) {
            layout=new ProfileLayout(f,this,header,user,id);
        }
        if (user>0 && user!=id) {
            if (avatar!=null && f.getFragmentView() instanceof android.widget.FrameLayout && !ChatTags.read(f,user).isEmpty())
                strip=LookStrip.profile(f,(android.widget.FrameLayout)f.getFragmentView(),avatar,statusAnchor,user);
            return;
        }
        if (dialog!=0 && dialog!=id) return;
        ProfileData data = ProfileDataStore.getOwn(id);
        if (avatar != null && f.getFragmentView() instanceof android.widget.FrameLayout)
            strip=LookStrip.profile(f,(android.widget.FrameLayout)f.getFragmentView(),avatar,statusAnchor,id);
        if (header != null) {
            banner = Layer.create(header, false, bannerStyle, false);
            if (f.getFragmentView()!=null) f.getFragmentView().requestLayout();
        }
        if (avatar!=null && f.getFragmentView()!=null)
            frame=Layer.frame(avatar,f.getFragmentView(),read(data.frameJson),banner);
    }

    private static boolean valid(String s) {
        return s.matches("#[0-9a-fA-F]{6}");
    }

    static JSONObject read(String raw) {
        if (raw == null || raw.isEmpty()) return null;
        try {
            JSONObject o = new JSONObject(raw);
            if (valid(o.optString("from")) && valid(o.optString("to"))) return o;
        } catch (JSONException ignored) { }
        return null;
    }

    static final class Layer extends Drawable implements View.OnLayoutChangeListener,View.OnAttachStateChangeListener {
        final View host;
        final boolean ring;
        final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Matrix matrix = new Matrix();
        final boolean overlay;
        final Runnable tick = this::redraw;
        private void redraw() {
            if (rim!=null) rim.invalidateSelf();
            if (overlay) invalidateSelf();
            else host.invalidate();
        }
        boolean moving;
        int first, last, opacity=255;
        boolean borderOnly=true;
        ProfileArt art;
        final Path outline=new Path();
        final RectF box=new RectF();
        private Object receiver;
        private java.lang.reflect.Method radiusMethod;
        private java.lang.reflect.Field radiusField;
        private void findRadius() {
            try {
                receiver=host.getClass().getMethod("getImageReceiver").invoke(host);
                try { radiusMethod=receiver.getClass().getMethod("getRoundRadius"); }
                catch (Exception missing) {
                    radiusField=org.telegram.messenger.ImageReceiver.class.getDeclaredField("roundRadius");
                    radiusField.setAccessible(true);
                }
            } catch (Exception ignored) {}
        }
        private float radius(float side) {
            try {
                Object value=radiusMethod!=null ? radiusMethod.invoke(receiver) :
                        radiusField==null ? null : radiusField.get(receiver);
                if (value instanceof int[]) return Math.min(side/2,((int[])value)[0]);
                if (value instanceof Number) return Math.min(side/2,((Number)value).floatValue());
            } catch (Exception ignored) {}
            return side/2;
        }

        private final View surface;
        private JSONObject style;
        private final Paint composite=new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private final Paint shade=new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint cut=new Paint(Paint.ANTI_ALIAS_FLAG);
        private final int[] pos=new int[2], origin=new int[2];
        private final Rect bounds=new Rect();
        private Layer copy;
        boolean preview;
        private int mode,crop,background;
        private int thickness,gap,zoom;
        private boolean outside,showPattern,scrim;
        private int lastHeight;
        private float lastCenter;
        private final android.view.ViewTreeObserver.OnPreDrawListener follow=this::locate;

        static Layer attach(View host, boolean ring, JSONObject style) {
            return create(host,ring,style,true);
        }
        static Layer frame(View host,View root,JSONObject style,Layer banner) {
            if (style==null) return null;
            Layer layer=new Layer(host,true,true,root);
            layer.init(style);
            if (banner!=null) {
                layer.copy=banner;
                banner.rim=layer;
            }
            return layer;
        }
        private Layer rim;
        private int average;
        private Paint lift;
        private final Paint tone=new Paint();
        private final Paint tintMask=new Paint();
        private float paintedWidth,paintedHeight;
        static Layer create(View host, boolean ring, JSONObject style, boolean overlay) {
            if (style==null) return null;
            Layer layer=new Layer(host,ring,overlay,host);
            layer.init(style);
            return layer;
        }
        private void init(JSONObject o) {
            String file=o.optString("file");
            if (!file.isEmpty()) art=new ProfileArt(ring ? surface : host,file,ring ? 512 : 1440,this::redraw);
            configure(o);
            update(o.optString("from"),o.optString("to"),o.optBoolean("motion"));
        }
        void configure(JSONObject o) {
            style=o;
            opacity=Math.min(255,Math.max(0,Math.round(o.optInt("opacity",ring ? 100 : 65)*2.55f)));
            mode=o.optInt("blend",1);
            crop=o.optInt("crop",1);
            showPattern=o.optBoolean("pattern",false);
            scrim=o.optBoolean("scrim",true);
            outside=o.optBoolean("outside",false);
            borderOnly=outside || o.optBoolean("border",true);
            background=o.optInt("base",art==null ? 3 : 0);
            thickness=dp(Math.max(1,Math.min(30,o.optInt("stroke",o.optInt("width",6)))));
            gap=dp(Math.max(0,Math.min(20,o.optInt("gap",2))));
            zoom=dp(Math.max(-40,Math.min(100,o.optInt("zoom",0))));
            if (Build.VERSION.SDK_INT>=29) {
                composite.setBlendMode(mode==2 ? BlendMode.OVERLAY : mode==3 ? BlendMode.MULTIPLY
                        : mode==4 ? BlendMode.SCREEN : BlendMode.SRC_OVER);
            } else {
                PorterDuff.Mode op=mode==2 ? PorterDuff.Mode.OVERLAY : mode==3 ? PorterDuff.Mode.MULTIPLY
                        : mode==4 ? PorterDuff.Mode.SCREEN : PorterDuff.Mode.SRC_OVER;
                composite.setXfermode(new PorterDuffXfermode(op));
            }
            resize();
        }
        Layer(View host, boolean ring) { this(host,ring,true,host); }
        private Layer(View host, boolean ring, boolean overlay,View surface) {
            this.overlay=overlay;
            this.host=host;
            this.surface=surface;
            this.ring=ring;
            cut.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.DST_OUT));
            if (ring) findRadius();
            host.addOnLayoutChangeListener(this);
            if (overlay) surface.getOverlay().add(this);
            if (surface!=host) {
                surface.addOnAttachStateChangeListener(this);
                if (surface.isAttachedToWindow()) onViewAttachedToWindow(surface);
            }
        }
        @Override public void onViewAttachedToWindow(View v) {
            v.getViewTreeObserver().addOnPreDrawListener(follow);
        }
        @Override public void onViewDetachedFromWindow(View v) {
            if (v.getViewTreeObserver().isAlive()) v.getViewTreeObserver().removeOnPreDrawListener(follow);
        }
        private float factor=1,visible=1;
        private boolean locate() {
            if (surface==host) return true;
            float scale=1,alpha=host.isShown() && !SofntConfig.isStreamerMode() ? 1 : 0;
            View v=host;
            while (v!=surface) {
                scale*=v.getScaleX();
                alpha*=v.getAlpha();
                if (!(v.getParent() instanceof View)) { alpha=0; break; }
                v=(View)v.getParent();
            }
            host.getLocationInWindow(pos);
            surface.getLocationInWindow(origin);
            float side=Math.min(host.getWidth(),host.getHeight())*scale;
            if (side>dp(170) || side<dp(30) || Math.abs(host.getWidth()-host.getHeight())>dp(4)) alpha=0;
            factor=Math.max(0,Math.min(1,side/dp(96f)));
            int extra=Math.round(ProfileGeometry.ringOuter(side,thickness*factor,gap*factor,outside)-side/2f);
            int left=pos[0]-origin[0],top=pos[1]-origin[1];
            bounds.set(left-extra,top-extra,left+Math.round(side)+extra,top+Math.round(side)+extra);
            if (!getBounds().equals(bounds) || visible!=alpha) {
                visible=alpha;
                setBounds(bounds);
                invalidateSelf();
            }
            return true;
        }
        void remove() {
            if (copy!=null) copy.rim=null;
            if (art!=null) art.release();
            host.removeCallbacks(tick);
            host.removeOnLayoutChangeListener(this);
            if (surface!=host) {
                surface.removeOnAttachStateChangeListener(this);
                if (surface.isAttachedToWindow()) onViewDetachedFromWindow(surface);
            }
            if (overlay) surface.getOverlay().remove(this);
        }
        void update(String a,String b,boolean motion) {
            first=Color.parseColor(a);
            last=Color.parseColor(b);
            moving=motion;
            resize();
        }
        @Override public void onLayoutChange(View v,int l,int t,int r,int b,int oldL,int oldT,int oldR,int oldB) {
            resize();
        }
        void resize() {
            int w=host.getWidth(),h=host.getHeight();
            if (surface==host) setBounds(0,0,w,h);
            else locate();
            if (w<=0 || h<=0) return;
            paint.setShader(ring ? new SweepGradient(w/2f,h/2f,new int[]{first,last,first},null)
                    : new LinearGradient(0,0,w,0,first,last,Shader.TileMode.MIRROR));
            redraw();
        }
        @Override public void draw(Canvas canvas) {
            Rect b=getBounds();
            if (visible<=0 || b.isEmpty() || SofntConfig.isStreamerMode()) return;
            int save=canvas.save();
            try {
                canvas.translate(b.left,b.top);
                canvas.clipRect(0,0,b.width(),b.height());
                int height=b.height();
                if (!ring && style!=null && preview) {
                    int full=dp(370);
                    int target=targetHeight(style,full);
                    height=ProfileGeometry.bannerClip(target,full,height);
                    canvas.clipRect(0,0,b.width(),height);
                }
                render(canvas,b.width(),height);
            } finally { canvas.restoreToCount(save); }
        }
        private void gradient(Canvas c,float w,float h) {
            boolean animate=moving && (Build.VERSION.SDK_INT<26 || ValueAnimator.areAnimatorsEnabled());
            float phase=animate ? SystemClock.uptimeMillis()%8000L/8000f : 0;
            if (ring) {
                matrix.setScale(w/host.getWidth(),h/host.getHeight());
                matrix.postRotate(360*phase,w/2,h/2);
            } else matrix.setTranslate(2*w*phase,0);
            paint.getShader().setLocalMatrix(matrix);
            c.drawRect(0,0,w,h,paint);
            if (moving) host.removeCallbacks(tick);
            if (animate && host.isShown()) host.postDelayed(tick,33);
        }
        private void ring(Canvas c,float w,float h) {
            float side=Math.min(w,h);
            float stroke=Math.min(side*.46f,thickness==0 ? side*.06f : thickness*factor);
            float extra=outside ? stroke+gap*factor : 0;
            float original=Math.min(host.getWidth(),host.getHeight());
            if (original<=0) return;
            float r=Math.min(side/2,radius(original)*Math.max(0,side-2*extra)/original+extra);
            int save=c.saveLayerAlpha(0,0,w,h,Math.round(opacity*visible));
            try {
                boolean tint=art!=null && background!=0;
                if (tint) {
                    // the colour goes into the picture itself, see tinted()
                } else if (background==1 && copy!=null && copy.opacity>0) {
                    int layer=c.save();
                    c.clipRect(0,0,w,h);
                    copy.host.getLocationInWindow(pos);
                    surface.getLocationInWindow(origin);
                    c.translate(pos[0]-origin[0]-getBounds().left,pos[1]-origin[1]-getBounds().top);
                    if (copy.paintedWidth>0 && copy.paintedHeight>0) {
                        c.clipRect(0,0,copy.paintedWidth,copy.paintedHeight);
                        copy.content(c,copy.paintedWidth,copy.paintedHeight);
                    }
                    c.restoreToCount(layer);
                }
                else if (background==2 || background==1) c.drawColor(Theme.getColor(Theme.key_actionBarDefault));
                else if (background==3 || art==null) gradient(c,w,h);
                if (art!=null) {
                    int move=c.save();
                    float pad=zoom*factor/2f;
                    c.translate(-pad,-pad);
                    if (tint) tinted(c,w+2*pad,h+2*pad);
                    else art.draw(c,w+2*pad,h+2*pad,1,255);
                    c.restoreToCount(move);
                }
                // Remove the exterior and central opening in a single antialiased pass.
                outline.reset();
                outline.setFillType(Path.FillType.EVEN_ODD);
                outline.addRect(-1,-1,w+1,h+1,Path.Direction.CW);
                box.set(.5f,.5f,w-.5f,h-.5f);
                outline.addRoundRect(box,r,r,Path.Direction.CW);
                if (borderOnly || art==null) {
                    box.set(stroke,stroke,w-stroke,h-stroke);
                    float inner=Math.max(0,r-stroke);
                    outline.addRoundRect(box,inner,inner,Path.Direction.CW);
                }
                c.drawPath(outline,cut);
            } finally { c.restoreToCount(save); }
        }
        /** Picture as light grey, then multiplied by the chosen colour: alpha and shading stay. */
        private void tinted(Canvas c,float w,float h) {
            if (lift==null) {
                ColorMatrix gray=new ColorMatrix();
                gray.setSaturation(0);
                ColorMatrix light=new ColorMatrix(new float[]{
                        .6f,0,0,0,102, 0,.6f,0,0,102, 0,0,.6f,0,102, 0,0,0,1,0});
                gray.postConcat(light);
                lift=new Paint();
                lift.setColorFilter(new ColorMatrixColorFilter(gray));
                tone.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.MULTIPLY));
                tintMask.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.DST_IN));
            }
            int layer=c.saveLayer(0,0,w,h,null);
            try {
                c.drawColor(Color.WHITE);
                int picture=c.saveLayer(0,0,w,h,lift);
                art.draw(c,w,h,1,255);
                c.restoreToCount(picture);
                if (background==3) {
                    paint.setXfermode(tone.getXfermode());
                    try { gradient(c,w,h); }
                    finally { paint.setXfermode(null); }
                } else {
                    tone.setColor(background==1 && copy!=null && copy.opacity>0 ? copy.color()
                            : Theme.getColor(Theme.key_actionBarDefault) | 0xff000000);
                    c.drawRect(0,0,w,h,tone);
                }
                // MULTIPLY may fill transparent pixels. Restore the original alpha mask.
                int mask=c.saveLayer(0,0,w,h,tintMask);
                try { art.draw(c,w,h,1,255); }
                finally { c.restoreToCount(mask); }
            } finally { c.restoreToCount(layer); }
        }
        /** One colour of this banner: average of its picture, or the middle of its gradient. */
        private int color() {
            if (average==0 && art!=null) average=art.average();
            if (average!=0) return average;
            return Color.rgb((Color.red(first)+Color.red(last))/2,
                    (Color.green(first)+Color.green(last))/2,(Color.blue(first)+Color.blue(last))/2);
        }
        private void content(Canvas c,float w,float h) {
            if (art!=null) art.draw(c,w,h,crop,255);
            else if (paint.getShader()!=null) gradient(c,w,h);
        }
        float textCenter=-1;
        void render(Canvas c,float w,float h) {
            if (paint.getShader()==null || w<=0 || h<=0 || opacity==0) return;
            if (ring) { ring(c,w,h); return; }
            paintedWidth=w;
            paintedHeight=h;
            // Pre-Q MULTIPLY modulates destination alpha too. An opaque white
            // backing is neutral and keeps translucent PNG edges from punching holes.
            boolean legacy=mode==3 && Build.VERSION.SDK_INT<29;
            composite.setAlpha(legacy ? 255 : opacity);
            int save=c.saveLayer(0,0,w,h,composite);
            try {
                if (mode==0) c.drawColor(Theme.getColor(Theme.key_actionBarDefault));
                if (legacy) c.drawColor(Color.WHITE);
                content(c,w,h);
                if (legacy) c.drawColor(Color.argb(255-opacity,255,255,255));
            } finally { c.restoreToCount(save); }
            if (scrim) {
                float center=textCenter>0 ? Math.min(.80f,Math.max(.32f,textCenter/h)) : .62f;
                if (lastHeight!=(int)h || Math.abs(center-lastCenter)>.01f) {
                    lastHeight=(int)h;
                    lastCenter=center;
                    shade.setShader(new LinearGradient(0,0,0,h,new int[]{
                            0x79000000,0x12000000,0x98000000,0x5c000000,0x38000000},
                            new float[]{0,center*.5f,center,center+(1-center)*.43f,1},Shader.TileMode.CLAMP));
                }
                shade.setAlpha(Math.min(255,opacity*2));
                c.drawRect(0,0,w,h,shade);
            }
        }
        @Override public void setAlpha(int alpha) { paint.setAlpha(alpha); invalidateSelf(); }
        @Override public void setColorFilter(ColorFilter filter) { paint.setColorFilter(filter); invalidateSelf(); }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    public static void edit(BaseFragment f, boolean ring) {
        Context context = f.getParentActivity();
        long id = owner(f);
        if (context == null || id <= 0) return;
        ProfileData data = ProfileDataStore.getOwn(id);
        JSONObject saved = read(ring ? data.frameJson : data.bannerJson);
        LinearLayout box = new LinearLayout(context);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(20), dp(8), dp(20), 0);
        View preview = new View(context);
        preview.setBackgroundColor(Theme.getColor(Theme.key_actionBarDefault));
        box.addView(preview, -1, dp(88));
        Layer layer = new Layer(preview, ring);
        LinearLayout colors = new LinearLayout(context);
        box.addView(colors);
        EditText a = color(colors, saved == null ? "#735CFF" : saved.optString("from"));
        EditText b = color(colors, saved == null ? "#20D9BA" : saved.optString("to"));
        CheckBox motion = new CheckBox(context);
        motion.setText(getString(R.string.SofntDecorMotion));
        motion.setChecked(saved != null && saved.optBoolean("motion"));
        box.addView(motion);
        Runnable refresh = () -> {
            String x = value(a), y = value(b);
            if (valid(x) && valid(y)) layer.update(x, y, motion.isChecked());
        };
        TextWatcher watcher = new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            public void onTextChanged(CharSequence s, int start, int before, int count) {}
            public void afterTextChanged(Editable s) { refresh.run(); }
        };
        a.addTextChangedListener(watcher);
        b.addTextChangedListener(watcher);
        motion.setOnCheckedChangeListener((v, checked) -> refresh.run());
        refresh.run();
        ProfileSheet dialog = new ProfileSheet.Builder(context)
                .setTitle(getString(ring ? R.string.SofntFrame : R.string.SofntBanner))
                .setMessage(getString(R.string.SofntDecorColors)).setView(box)
                .setNeutralButton(getString(R.string.SofntDecorRemove), (d, which) -> {
                    save(f,id,ring,"");
                    if (saved!=null) ProfileArt.discard(saved.optString("file"));
                })
                .setNegativeButton(getString(R.string.Cancel), null)
                .setPositiveButton(getString(R.string.Save), null).create();
        dialog.primaryAction().setOnClickListener(v -> {
            for (EditText field : new EditText[]{a,b}) {
                if (!valid(value(field))) {
                    field.requestFocus();
                    field.setError(getString(R.string.SofntDecorInvalid));
                    return;
                }
            }
            try {
                JSONObject o = (saved==null ? new JSONObject() : saved).put("from",value(a)).put("to",value(b))
                        .put("motion",motion.isChecked());
                save(f,id,ring,o.toString());
                dialog.dismiss();
            } catch (JSONException impossible) { throw new IllegalStateException(impossible); }
        });
        f.showDialog(dialog);
    }

    private static EditText color(LinearLayout parent, String initial) {
        EditText field = new EditText(parent.getContext());
        field.setSingleLine();
        field.setText(initial);
        field.setSelectAllOnFocus(true);
        parent.addView(field, new LinearLayout.LayoutParams(0, -2, 1));
        return field;
    }

    private static String value(EditText field) { return field.getText().toString().trim(); }

    private static void save(BaseFragment f, long id, boolean ring, String json) {
        if (owner(f) != id) return;
        ProfileDataStore.Editor editor = ProfileDataStore.edit(id);
        if (ring) editor.setFrameJson(json);
        else editor.setBannerJson(json);
        editor.apply();
        if (f instanceof LookActivity) ((LookActivity) f).refresh();
    }
}
