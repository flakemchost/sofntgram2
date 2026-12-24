package com.sofnt.messenger.ui;

import android.animation.ValueAnimator;
import android.app.AlertDialog;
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
import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.LocaleController.getString;

/** Local, per-owner decoration. Never modifies Telegram's image or gift drawables. */
public final class ProfileDecor {
    private Layer frame, banner;

    private static long owner(BaseFragment f) {
        return UserConfig.getInstance(f.getCurrentAccount()).getClientUserId();
    }

    public void bind(BaseFragment f, long user, long dialog, View avatar, View header) {
        if (frame != null) frame.remove();
        if (banner != null) banner.remove();
        frame = banner = null;
        long id = owner(f);
        if (id <= 0 || SofntConfig.isStreamerMode() || (user != 0 && user != id)
                || (dialog != 0 && dialog != id)) return;
        ProfileData data = ProfileDataStore.getOwn(id);
        if (avatar != null) frame = Layer.attach(avatar, true, read(data.frameJson));
        if (header != null) banner = Layer.attach(header, false, read(data.bannerJson));
    }

    private static boolean valid(String s) {
        return s.matches("#[0-9a-fA-F]{6}");
    }

    private static JSONObject read(String raw) {
        if (raw == null || raw.isEmpty()) return null;
        try {
            JSONObject o = new JSONObject(raw);
            if (valid(o.optString("from")) && valid(o.optString("to"))) return o;
        } catch (JSONException ignored) { }
        return null;
    }

    private static final class Layer extends Drawable implements View.OnLayoutChangeListener {
        final View host;
        final boolean ring;
        final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Matrix matrix = new Matrix();
        final Runnable tick = this::invalidateSelf;
        boolean moving;
        int first, last;

        static Layer attach(View host, boolean ring, JSONObject style) {
            if (style == null) return null;
            Layer layer = new Layer(host, ring);
            layer.update(style.optString("from"), style.optString("to"), style.optBoolean("motion"));
            return layer;
        }

        Layer(View host, boolean ring) {
            this.host = host;
            this.ring = ring;
            if (ring) paint.setStyle(Paint.Style.STROKE);
            else paint.setAlpha(132);
            host.addOnLayoutChangeListener(this);
            host.getOverlay().add(this);
        }

        void remove() {
            host.removeCallbacks(tick);
            host.removeOnLayoutChangeListener(this);
            host.getOverlay().remove(this);
        }

        void update(String a, String b, boolean motion) {
            first = Color.parseColor(a);
            last = Color.parseColor(b);
            moving = motion;
            resize();
        }

        @Override public void onLayoutChange(View v, int l, int t, int r, int b,
                int oldL, int oldT, int oldR, int oldB) {
            resize();
        }

        void resize() {
            int w = host.getWidth(), h = host.getHeight();
            setBounds(0, 0, w, h);
            if (w <= 0 || h <= 0) return;
            paint.setStrokeWidth(Math.max(1f, Math.min(w,h) * .055f));
            paint.setShader(ring
                    ? new SweepGradient(w/2f, h/2f, new int[]{first,last,first}, null)
                    : new LinearGradient(0, 0, w, 0, first, last, Shader.TileMode.MIRROR));
            invalidateSelf();
        }

        @Override public void draw(Canvas canvas) {
            if (getBounds().isEmpty() || paint.getShader() == null) return;
            float w = getBounds().width(), h = getBounds().height();
            boolean animate = moving && (Build.VERSION.SDK_INT < 26 || ValueAnimator.areAnimatorsEnabled());
            float phase = animate ? SystemClock.uptimeMillis() % 8000L / 8000f : 0;
            if (ring) matrix.setRotate(360 * phase, w/2, h/2);
            else matrix.setTranslate(2 * w * phase, 0);
            paint.getShader().setLocalMatrix(matrix);
            if (ring) canvas.drawCircle(w/2, h/2, Math.max(0, (Math.min(w,h)-paint.getStrokeWidth())/2), paint);
            else canvas.drawRect(0, 0, w, h, paint);
            if (moving) host.removeCallbacks(tick);
            if (animate && host.isShown()) host.postDelayed(tick, 33);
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
        preview.setBackgroundColor(0xff24334a);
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
        ScrollView scroll = new ScrollView(context);
        scroll.addView(box);
        AlertDialog dialog = new AlertDialog.Builder(context)
                .setTitle(getString(ring ? R.string.SofntFrame : R.string.SofntBanner))
                .setMessage(getString(R.string.SofntDecorColors)).setView(scroll)
                .setNeutralButton(getString(R.string.SofntDecorRemove), (d, which) -> save(f,id,ring,""))
                .setNegativeButton(getString(R.string.Cancel), null)
                .setPositiveButton(getString(R.string.Save), null).create();
        dialog.setOnShowListener(d -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            for (EditText field : new EditText[]{a,b}) {
                if (!valid(value(field))) {
                    field.requestFocus();
                    field.setError(getString(R.string.SofntDecorInvalid));
                    return;
                }
            }
            try {
                JSONObject o = new JSONObject().put("from",value(a)).put("to",value(b))
                        .put("motion",motion.isChecked());
                save(f,id,ring,o.toString());
                dialog.dismiss();
            } catch (JSONException impossible) { throw new IllegalStateException(impossible); }
        }));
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
    }
}
