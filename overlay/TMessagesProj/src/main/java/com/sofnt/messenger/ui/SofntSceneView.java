package com.sofnt.messenger.ui;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;

import com.sofnt.messenger.gifts.LocalGiftRepository;
import com.sofnt.messenger.gifts.SkinInfo;
import com.sofnt.messenger.gifts.app.SofntGifts;
import com.sofnt.messenger.gifts.wasm.GiftCommands;
import com.sofnt.messenger.gifts.wasm.GiftScene;
import com.sofnt.messenger.gifts.wasm.GiftScript;
import com.sofnt.messenger.gifts.wasm.GiftSkinFiles;
import com.sofnt.messenger.gifts.wasm.SvgRender;
import com.sofnt.messenger.gifts.wasm.app.SofntSvgClient;
import com.sofnt.messenger.gifts.wasm.app.SofntWasmClient;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * The only thing that draws a programmable skin. Everything is clipped to its own square; the module only sends
 * numbers, which GiftCommands checks. Without a module (none, broken, no sandbox) the scene still plays by itself,
 * and without a scene the card picture is shown.
 */
public class SofntSceneView extends View {
    private boolean miniature, reserved;
    // Keep two of the eight native slots available for the sheet and its editor.
    private static int thumbnails;
    private final android.content.SharedPreferences.OnSharedPreferenceChangeListener settings =
            (prefs, changed) -> {
                if (this.key != null && (changed == null || changed.startsWith(this.key + "/"))) reloadSettings();
            };

    public static SofntSceneView thumbnail(Context context, String id, String dir, SkinInfo info, File card) {
        if (info == null || dir == null || id == null) return null;
        try {
            GiftScript parsed = GiftScript.parse(info.extras);
            if (parsed == null || parsed.scene == null) return null;
        } catch (Exception ignored) {
            return null;
        }
        SofntSceneView view = new SofntSceneView(context);
        view.miniature = true;
        view.bind(id, dir, info, card);
        return view;
    }

    public boolean ready() {
        return scene != null || cardBitmap != null;
    }

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final RectF rect = new RectF();

    private String giftId, directory, key;
    private SkinInfo info;
    private File card;
    private GiftScript script;
    private GiftScene scene;
    private Bitmap[] bitmaps;
    private Bitmap cardBitmap;
    private byte[] source;
    private int sourceKind;
    private float[] pendingTap;

    private static final ExecutorService LOAD = Executors.newSingleThreadExecutor();
    private volatile int session;

    // main thread only
    private SofntWasmClient.Module module;
    private GiftCommands.Frame frame;
    private boolean busy, running;
    private boolean again;
    private int[] colors;
    private float[] params;
    private final long start = SystemClock.uptimeMillis();
    private String status = "";
    private Runnable statusListener;

    private final Runnable request = () -> ask(-1, 0, 0);

    public SofntSceneView(Context context) {
        super(context);
    }

    public void bind(String giftId, String directory, SkinInfo info, File card) {
        this.giftId = giftId;
        this.directory = directory;
        this.info = info;
        this.card = card;
        this.key = giftId + "/" + info.id;
        if (isAttachedToWindow()) startScene();
    }

    void setStatusListener(Runnable r) {
        statusListener = r;
    }

    String status() {
        return status;
    }

    /** Colors or params were changed. */
    void reloadSettings() {
        if (script == null) return;
        colors = SofntSkinSettings.colors(key, script);
        params = SofntSkinSettings.params(key, script);
        ask(-1, 0, 0);
        invalidate();
    }

    private void setStatus(String s) {
        status = s;
        if (statusListener != null) statusListener.run();
    }

    private static String s(int res) {
        return LocaleController.getString(res);
    }

    private void startScene() {
        if (info == null || running || (miniature && (!isShown() || getWindowVisibility() != VISIBLE))) return;
        running = true;
        final int mine = ++session;
        final String gift = giftId, dir = directory;
        final SkinInfo skin = info;
        final File cardFile = card;
        Context context = getContext().getApplicationContext();
        final int resolution = miniature ? 192 : SvgRender.SIDE;
        LOAD.execute(() -> {
            if (mine != session) return;
            SofntSvgClient svg = new SofntSvgClient(context);
            GiftScript sc = null;
            GiftScene sn = null;
            Bitmap[] bm = null;
            byte[] src = null;
            int kind = 0;
            try {
                LocalGiftRepository repo = SofntGifts.repo();
                sc = GiftScript.parse(skin.extras);
                sn = GiftScene.parse(new String(repo.readSkinExtra(gift, dir, sc.scene), StandardCharsets.UTF_8));
                bm = new Bitmap[sn.elements.size()];
                long pixels = 0;
                for (int i = 0; i < bm.length; i++) {
                    if (mine != session) return;
                    GiftScene.Element e = sn.elements.get(i);
                    if (e.drawable == null) continue;
                    byte[] data = repo.readSkinExtra(gift, dir, e.drawable);
                    int w = Math.max(1, Math.min(resolution, Math.round(e.w * resolution / 1024f))), h = Math.max(1, Math.min(resolution, Math.round(e.h * resolution / 1024f)));
                    pixels += (long) w * h;
                    if (pixels > 4_000_000 || data == null) continue; // at most 16 MB of bitmaps for one gift
                    if (miniature && !e.drawable.endsWith(".svg")) {
                        BitmapFactory.Options opts = new BitmapFactory.Options();
                        opts.inSampleSize = 2;
                        bm[i] = BitmapFactory.decodeByteArray(data, 0, data.length, opts);
                        continue;
                    }
                    bm[i] = e.drawable.endsWith(".svg")
                            ? svg.render(data, w, h)
                            : BitmapFactory.decodeByteArray(data, 0, data.length);
                }
                if (sc.hasRuntime() && sc.apiSupported()) {
                    String file = sc.moduleFile();
                    src = repo.readSkinExtra(gift, dir, file);
                    if (src == null && sc.entry != null) {
                        file = sc.entry; // a zip with only the binary
                        src = repo.readSkinExtra(gift, dir, file);
                    }
                    kind = GiftSkinFiles.kindOf(file);
                }
            } catch (Exception e) {
                sn = null;
            } finally {
                svg.finish();
            }
            Bitmap fallback = null;
            if (sn == null && cardFile != null) {
                fallback = BitmapFactory.decodeFile(cardFile.getAbsolutePath());
            }
            final GiftScript fsc = sc;
            final GiftScene fsn = sn;
            final Bitmap[] fbm = bm;
            final byte[] fsrc = src;
            final int fkind = kind;
            final Bitmap fcard = fallback;
            AndroidUtilities.runOnUIThread(() -> {
                if (mine != session) return;
                script = fsc;
                scene = fsn;
                bitmaps = fbm;
                source = fsrc;
                sourceKind = fkind;
                cardBitmap = fcard;
                if (miniature && statusListener != null) statusListener.run();
                if (scene == null) {
                    setStatus(s(R.string.SofntSkinStatusBroken));
                } else {
                    frame = new GiftCommands.Frame(scene.elements.size());
                    colors = SofntSkinSettings.colors(key, script);
                    params = SofntSkinSettings.params(key, script);
                    if (!script.hasRuntime()) setStatus(s(R.string.SofntSkinStatusNone));
                    else if (!script.apiSupported()) setStatus(s(R.string.SofntSkinStatusUnsupported) + " " + script.apiVersion);
                    else if (source != null) openModule(mine);
                    else setStatus(s(R.string.SofntSkinStatusBroken));
                }
                invalidate();
            });
        });
    }

    private final Runnable retryOpen = () -> {
        if (running && module == null && source != null) openModule(session);
    };

    private void openModule(int mine) {
        if (miniature) {
            if (thumbnails >= 6) {
                postDelayed(retryOpen, 1000);
                return;
            }
            thumbnails++;
            reserved = true;
        }
        final byte[] src = source;
        final int kind = sourceKind;
        SofntWasmClient.EXECUTOR.execute(() -> {
            SofntWasmClient.Module m = SofntWasmClient.open(src, kind);
            AndroidUtilities.runOnUIThread(() -> {
                if (mine != session) {
                    SofntWasmClient.EXECUTOR.execute(() -> SofntWasmClient.close(m));
                    return;
                }
                module = m;
                if (m.ok()) {
                    setStatus(s(R.string.SofntSkinStatusRunning) + " · Gift API " + script.apiVersion);
                    ask(-1, 0, 0);
                } else {
                    releaseSlot();
                    setStatus(s(R.string.SofntSkinStatusStopped) + ": " + m.error);
                }
            });
        });
    }

    private void ask(int event, float x, float y) {
        final SofntWasmClient.Module m = module;
        if (m == null || !m.ok() || !running) return;
        removeCallbacks(request);
        if (busy) {
            if (event >= 0) pendingTap = new float[]{x, y};
            again = true;
            return;
        }
        busy = true;
        final int mine = session;
        final int[] c = colors.clone();
        final float[] p = params.clone();
        final int time = (int) (SystemClock.uptimeMillis() - start);
        SofntWasmClient.EXECUTOR.execute(() -> {
            int[] raw = SofntWasmClient.frame(m, time, c, p, event, x, y);
            AndroidUtilities.runOnUIThread(() -> {
                if (mine != session) return;
                busy = false;
                GiftCommands.Frame next = raw == null ? null : GiftCommands.decode(raw, scene.elements.size(), frame);
                if (next == null) {
                    frame = new GiftCommands.Frame(scene.elements.size());
                    setStatus(s(R.string.SofntSkinStatusStopped) + ": " + m.error);
                } else {
                    frame = next;
                    if (pendingTap != null) {
                        float[] tap = pendingTap;
                        pendingTap = null;
                        again = false;
                        ask(1, tap[0], tap[1]);
                    } else if (again) {
                        again = false;
                        postDelayed(request, 33);
                    } else if (next.nextMs > 0) {
                        postDelayed(request, next.nextMs);
                    }
                }
                invalidate();
            });
        });
    }

    private void releaseSlot() {
        if (reserved) {
            reserved = false;
            thumbnails--;
        }
    }

    private void stopScene() {
        removeCallbacks(retryOpen);
        releaseSlot();
        session++;
        running = false;
        busy = false;
        again = false;
        pendingTap = null;
        removeCallbacks(request);
        final SofntWasmClient.Module m = module;
        module = null;
        if (m != null) SofntWasmClient.EXECUTOR.execute(() -> SofntWasmClient.close(m));
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        SofntSkinSettings.prefs().registerOnSharedPreferenceChangeListener(settings);
        startScene();
    }

    @Override
    protected void onDetachedFromWindow() {
        SofntSkinSettings.prefs().unregisterOnSharedPreferenceChangeListener(settings);
        stopScene();
        super.onDetachedFromWindow();
    }

    @Override
    protected void onWindowVisibilityChanged(int visibility) {
        super.onWindowVisibilityChanged(visibility);
        if (visibility != VISIBLE) stopScene();
        else if (isAttachedToWindow()) startScene();
    }

    @Override
    public void onVisibilityAggregated(boolean visible) {
        super.onVisibilityAggregated(visible);
        if (miniature && isAttachedToWindow()) {
            if (visible) startScene();
            else stopScene();
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (miniature) return false;
        if (module == null || getWidth() == 0) return super.onTouchEvent(event);
        if (event.getAction() == MotionEvent.ACTION_UP) {
            float side = Math.min(getWidth(), getHeight());
            ask(1, Math.max(0, Math.min(1000, (event.getX() - (getWidth() - side) / 2) * 1000 / side)),
                    Math.max(0, Math.min(1000, (event.getY() - (getHeight() - side) / 2) * 1000 / side)));
            performClick();
        }
        return true;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        final float side = Math.min(getWidth(), getHeight());
        canvas.save();
        canvas.translate((getWidth() - side) / 2, (getHeight() - side) / 2);
        canvas.clipRect(0, 0, side, side);
        if (scene == null) {
            if (cardBitmap != null) {
                rect.set(0, 0, side, side);
                canvas.drawBitmap(cardBitmap, null, rect, paint);
            }
            canvas.restore();
            return;
        }
        canvas.scale(side / GiftScene.SIZE, side / GiftScene.SIZE);
        final float t = (SystemClock.uptimeMillis() - start) / 1000f;
        for (int i = 0; i < scene.elements.size(); i++) {
            GiftScene.Element e = scene.elements.get(i);
            GiftCommands.State st = frame.elements[i];
            if (!st.visible) continue;
            float scale = st.scale * (1 + e.pulse * (float) Math.sin(t * Math.PI * 2));
            float cx = e.x + e.w / 2 + st.x, cy = e.y + e.h / 2 + st.y;
            int slot = e.color == null ? -1 : script.colorSlot(e.color);
            Integer tint = st.tint != null ? st.tint : slot >= 0 ? (Integer) colors[slot] : null;
            int alpha = Math.round(255 * e.alpha * st.alpha * (tint == null ? 1f : (tint >>> 24) / 255f));
            canvas.save();
            canvas.rotate(e.spin * t + st.rotation, cx, cy);
            canvas.scale(scale, scale, cx, cy);
            rect.set(cx - e.w / 2, cy - e.h / 2, cx + e.w / 2, cy + e.h / 2);
            paint.reset();
            paint.setFlags(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
            if (e.text != null) {
                paint.setTypeface(Typeface.MONOSPACE);
                paint.setTextSize(e.h * 0.8f);
                paint.setColor(tint == null ? 0xFFFFFFFF : tint | 0xFF000000);
                paint.setAlpha(alpha);
                canvas.clipRect(rect);
                canvas.drawText(e.text, rect.left, rect.bottom - e.h * 0.2f, paint);
            } else if (bitmaps[i] != null) {
                if (tint != null) paint.setColorFilter(new PorterDuffColorFilter(tint | 0xFF000000, PorterDuff.Mode.SRC_IN));
                paint.setAlpha(alpha);
                canvas.drawBitmap(bitmaps[i], null, rect, paint);
            }
            canvas.restore();
        }
        paint.reset();
        paint.setAntiAlias(true);
        for (GiftCommands.Shape sh : frame.shapes) {
            paint.setColor(sh.argb);
            if (sh.circle) canvas.drawCircle(sh.x, sh.y, sh.w, paint);
            else canvas.drawRect(sh.x, sh.y, sh.x + sh.w, sh.y + sh.h, paint);
        }
        canvas.restore();
        if (running && scene.moves()) postInvalidateDelayed(33);
    }
}
