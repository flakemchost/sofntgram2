package com.sofnt.messenger.ping;

import android.app.Activity;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;

import com.sofnt.messenger.SofntConfig;
import com.sofnt.messenger.SofntKeys;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.UserConfig;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.LaunchActivity;

/**
 * Ping indicator (FR-49). Reads the round-trip time the network layer already measures for the
 * current account, so it sends nothing and costs nothing. Runs only while the app is on screen.
 * The place is separate for every window (see SofntPingPositions); holding the indicator for 5 s opens the editor.
 */
public final class SofntPing {

    private static final long TICK_MS = 300;   // place follows the window quickly
    private static final int PING_EVERY = 5;   // the number is refreshed every 5th tick (1.5 s)

    private static Activity host;
    private static SofntPingView view;
    private static SofntPingEditor editor;
    private static boolean running;
    private static int ticks;

    private static String placedKey;
    private static float[] placedFraction;
    private static boolean dirty = true;
    private static boolean animateNext;        // the next change of place is shown with the move animation
    private static boolean placed;             // the indicator already has a place on screen

    private static final Runnable tick = new Runnable() {
        @Override
        public void run() {
            running = false;
            place();
            if (++ticks % PING_EVERY == 0) {
                update();
            }
            schedule();
        }
    };

    private SofntPing() {}

    public static void onResume(Activity activity) {
        host = activity;
        refresh();
    }

    public static void onPause() {
        AndroidUtilities.cancelRunOnUIThread(tick);
        running = false;
        if (editor != null) {
            closeEditor();
        }
    }

    /** Back button / gesture: the editor takes it first. Returns true when it was handled here. */
    public static boolean onBack(boolean invoked) {
        if (editor == null) {
            return false;
        }
        if (invoked) {
            editor.cancel();
        }
        return true;
    }

    /** Call after the setting changed, or when the screen came back. */
    public static void refresh() {
        if (host == null) {
            return;
        }
        if (!SofntConfig.getBoolean(SofntKeys.PING_INDICATOR)) {
            AndroidUtilities.cancelRunOnUIThread(tick);
            running = false;
            if (editor != null) {
                closeEditor();
            }
            remove();
            return;
        }
        dirty = true;
        ensureView();
        update();
        place();
        schedule();
    }

    private static void schedule() {
        if (running || host == null || !SofntConfig.getBoolean(SofntKeys.PING_INDICATOR)) {
            return;
        }
        running = true;
        AndroidUtilities.runOnUIThread(tick, TICK_MS);
    }

    private static ViewGroup decor() {
        return (ViewGroup) host.getWindow().getDecorView();
    }

    private static void ensureView() {
        final ViewGroup decor = decor();
        if (view == null || view.getContext() != host) {
            remove();
            view = new SofntPingView(host);
            view.setOnHold(SofntPing::openEditor);
            dirty = true;
            placed = false;
        }
        if (view.getParent() != decor) {
            if (view.getParent() instanceof ViewGroup) {
                ((ViewGroup) view.getParent()).removeView(view);
            }
            decor.addView(view, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.LEFT));
        }
        if (editor == null && decor.getChildAt(decor.getChildCount() - 1) != view) {
            view.bringToFront();
        }
    }

    private static java.lang.ref.WeakReference<BaseFragment> hiddenBy;
    private static final int[] titleXY=new int[2],pingXY=new int[2];

    public static void avoidProfileTitle(BaseFragment fragment, View title) {
        if (view==null || editor!=null) return;
        boolean overlap=false;
        if (title!=null && title.getWindowToken()==view.getWindowToken()) {
            title.getLocationInWindow(titleXY);
            view.getLocationInWindow(pingXY);
            overlap=pingXY[0]<titleXY[0]+title.getWidth() && pingXY[0]+view.getWidth()>titleXY[0]
                    && pingXY[1]<titleXY[1]+title.getHeight()+AndroidUtilities.dp(20)
                    && pingXY[1]+view.getHeight()>titleXY[1];
        }
        if (overlap) {
            if (hiddenBy==null || hiddenBy.get()!=fragment) hiddenBy=new java.lang.ref.WeakReference<>(fragment);
            view.setVisibility(View.INVISIBLE);
        } else if (hiddenBy!=null && hiddenBy.get()==fragment) {
            hiddenBy=null;
            view.setVisibility(View.VISIBLE);
        }
    }

    private static BaseFragment currentFragment() {
        try {
            return LaunchActivity.getLastFragmentIncludeMainTabs();
        } catch (Throwable e) {
            return null;
        }
    }

    /** Puts the indicator to the place saved for the window that is on screen now. */
    private static void place() {
        if (view == null || host == null) {
            return;
        }
        ensureView();
        final ViewGroup decor = decor();
        if (decor.getWidth() <= 0 || decor.getHeight() <= 0) {
            return;
        }
        final BaseFragment screen=currentFragment();
        if (editor==null && hiddenBy!=null && hiddenBy.get()!=screen) {
            hiddenBy=null;
            view.setVisibility(View.VISIBLE);
        }
        final String key = SofntPingPositions.key(screen);
        if (dirty || placedFraction == null || !key.equals(placedKey)) {
            if (placedKey != null && !key.equals(placedKey)) {
                animateNext = true; // another window: the indicator travels to its place there
            }
            placedKey = key;
            placedFraction = SofntPingPositions.get(key);
            dirty = false;
        }
        view.measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED);
        final int[] px = SofntPingPositions.toPx(placedFraction[0], placedFraction[1], decor.getWidth(), decor.getHeight(), view.getMeasuredWidth(), view.getMeasuredHeight());
        // the view is laid out at 0,0 and placed by its translation, so the move can be animated
        if (!placed) {
            placed = true;
            animateNext = false;
            view.cancelMotion();
            view.setTranslationX(px[0]);
            view.setTranslationY(px[1]);
        } else if (animateNext) {
            animateNext = false;
            SofntPingMotion.move(view, px[0], px[1], SofntConfig.getInt(SofntKeys.PING_ANIM), SofntConfig.getInt(SofntKeys.PING_ANIM_MS));
        } else if (view.motion == null && (view.getTranslationX() != px[0] || view.getTranslationY() != px[1])) {
            // the window was resized or turned: no animation
            view.setTranslationX(px[0]);
            view.setTranslationY(px[1]);
        }
    }

    /** The look (opacity, background) changed in the settings. */
    public static void restyle() {
        if (view != null) {
            view.applyStyle(false);
        }
    }

    private static void openEditor() {
        if (host == null || editor != null) {
            return;
        }
        final BaseFragment fragment = currentFragment();
        final String key = SofntPingPositions.key(fragment);
        editor = new SofntPingEditor(host, key, SofntPingPositions.title(host, fragment), saved -> closeEditor(saved));
        decor().addView(editor, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        if (view != null) {
            view.setVisibility(View.INVISIBLE);
        }
    }

    private static void closeEditor() {
        closeEditor(false);
    }

    private static void closeEditor(boolean saved) {
        if (editor != null && editor.getParent() instanceof ViewGroup) {
            ((ViewGroup) editor.getParent()).removeView(editor);
        }
        editor = null;
        dirty = true;
        animateNext = saved; // a new saved place: the indicator moves there with the chosen animation
        if (view != null) {
            view.setVisibility(View.VISIBLE);
        }
        place();
    }

    private static void remove() {
        if (view != null && view.getParent() instanceof ViewGroup) {
            ((ViewGroup) view.getParent()).removeView(view);
        }
        view = null;
    }

    private static void update() {
        if (view == null || host == null) {
            return;
        }
        final int account = UserConfig.selectedAccount;
        final int connection = ConnectionsManager.getInstance(account).getConnectionState();
        if (connection == ConnectionsManager.ConnectionStateWaitingForNetwork) {
            view.set(SofntPingView.STATE_OFFLINE, 0);
            return;
        }
        final int ms = ConnectionsManager.native_getCurrentPingTime(account);
        if (connection == ConnectionsManager.ConnectionStateConnected || connection == ConnectionsManager.ConnectionStateUpdating) {
            if (ms > 0) {
                view.set(SofntPingView.STATE_PING, Math.min(ms, 9999));
                return;
            }
        }
        view.set(SofntPingView.STATE_UNKNOWN, 0);
    }
}
