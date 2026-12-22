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

import com.sofnt.messenger.bubbles.SofntResvg;
import com.sofnt.messenger.gifts.LocalGiftRepository;
import com.sofnt.messenger.gifts.SkinInfo;
import com.sofnt.messenger.gifts.app.SofntGifts;
import com.sofnt.messenger.gifts.wasm.DrawablePlan;
import com.sofnt.messenger.gifts.wasm.GiftCommands;
import com.sofnt.messenger.gifts.wasm.GiftScene;
import com.sofnt.messenger.gifts.wasm.GiftScript;
import com.sofnt.messenger.gifts.wasm.GiftSkinFiles;
import com.sofnt.messenger.gifts.wasm.app.SofntWasmClient;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.messenger.Utilities;

import java.io.File;
import java.nio.charset.StandardCharsets;

/**
 * The only thing that draws a programmable skin. Everything is clipped to its own square; the module only sends
 * numbers, which GiftCommands checks. Without a module (none, broken, no sandbox) the scene still plays by itself,
 * and without a scene the card picture is shown.
 */
public class SofntSceneView extends View {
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

    // main thread only
    private SofntWasmClient.Module module;
    private GiftCommands.Frame frame;
    private int session;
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
        if (info == null || running) return;
        running = true;
        final int mine = ++session;
        final String gift = giftId, dir = directory;
        final SkinInfo skin = info;
        final File cardFile = card;
        Utilities.globalQueue.postRunnable(() -> {
            GiftScript sc = null;
            GiftScene sn = null;
            Bitmap[] bm = null;
            byte[] src = null;
            int kind = 0;
            try {
                LocalGiftRepository repo = SofntGifts.repo();
                sc = GiftScript.parse(skin.extras);
                sn = GiftScene.parse(new String(repo.readSkinExtra(gift, dir, sc.scene), StandardCharsets.UTF_8));
                bm = decode(sn, name -> repo.readSkinExtra(gift, dir, name));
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

    /** One bitmap per file, within the budget of DrawablePlan; elements share it. */
    private static Bitmap[] decode(GiftScene scene, DrawablePlan.Source source) {
        DrawablePlan.Plan plan = DrawablePlan.of(scene, source);
        java.util.Map<String, Bitmap> done = new java.util.HashMap<>();
        for (java.util.Map.Entry<String, int[]> x : plan.sizes.entrySet()) {
            byte[] data = source.get(x.getKey());
            if (data == null) continue;
            if (x.getKey().endsWith(".svg")) {
                done.put(x.getKey(), SofntResvg.render(new String(data, StandardCharsets.UTF_8), x.getValue()[0], x.getValue()[1]));
                continue;
            }
            // the file may not be the one that was imported: ask the decoder for the size before it allocates
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            BitmapFactory.decodeByteArray(data, 0, data.length, o);
            if (o.outWidth != x.getValue()[0] || o.outHeight != x.getValue()[1]) continue;
            done.put(x.getKey(), BitmapFactory.decodeByteArray(data, 0, data.length));
        }
        Bitmap[] out = new Bitmap[scene.elements.size()];
        for (int i = 0; i < out.length; i++) {
            out[i] = done.get(scene.elements.get(i).drawable);
        }
        return out;
    }

    private void openModule(int mine) {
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

    private void stopScene() {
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
        startScene();
    }

    @Override
    protected void onDetachedFromWindow() {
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
    public boolean onTouchEvent(MotionEvent event) {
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
