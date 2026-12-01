package com.sofnt.messenger.ping;

import android.app.Activity;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.FrameLayout;

import com.sofnt.messenger.SofntConfig;
import com.sofnt.messenger.SofntKeys;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.UserConfig;
import org.telegram.tgnet.ConnectionsManager;

/**
 * Ping indicator (FR-49). Reads the round-trip time the network layer already measures for the
 * current account, so it sends nothing and costs nothing. Runs only while the app is on screen.
 */
public final class SofntPing {

    private static final long PERIOD_MS = 1500;

    private static Activity host;
    private static SofntPingView view;
    private static boolean running;

    private static final Runnable tick = new Runnable() {
        @Override
        public void run() {
            running = false;
            update();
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
    }

    /** Call after the setting changed, or when the screen came back. */
    public static void refresh() {
        if (host == null) {
            return;
        }
        if (!SofntConfig.getBoolean(SofntKeys.PING_INDICATOR)) {
            AndroidUtilities.cancelRunOnUIThread(tick);
            running = false;
            remove();
            return;
        }
        ensureView();
        update();
        schedule();
    }

    private static void schedule() {
        if (running || host == null || !SofntConfig.getBoolean(SofntKeys.PING_INDICATOR)) {
            return;
        }
        running = true;
        AndroidUtilities.runOnUIThread(tick, PERIOD_MS);
    }

    private static void ensureView() {
        final ViewGroup decor = (ViewGroup) host.getWindow().getDecorView();
        if (view == null || view.getContext() != host) {
            remove();
            view = new SofntPingView(host);
        }
        if (view.getParent() != decor) {
            if (view.getParent() instanceof ViewGroup) {
                ((ViewGroup) view.getParent()).removeView(view);
            }
            FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.END);
            lp.rightMargin = AndroidUtilities.dp(6);
            decor.addView(view, lp);
        }
        view.bringToFront();
        FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) view.getLayoutParams();
        int top = AndroidUtilities.statusBarHeight;
        if (lp.topMargin != top) {
            lp.topMargin = top;
            view.setLayoutParams(lp);
        }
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
        ensureView();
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
