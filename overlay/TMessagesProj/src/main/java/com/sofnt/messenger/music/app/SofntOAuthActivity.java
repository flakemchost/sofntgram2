package com.sofnt.messenger.music.app;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;

import org.telegram.ui.LaunchActivity;

/**
 * Receives sofntgram://spotify-callback and sofntgram://yandex-callback (the redirect addresses registered in the Spotify and Yandex apps),
 * hands the address to SofntMusicAuth, and brings SoFntGram back in front of the browser. Has no screen of its own.
 */
public class SofntOAuthActivity extends Activity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        handle(getIntent());
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handle(intent);
    }

    private void handle(Intent intent) {
        Uri data = intent == null ? null : intent.getData();
        if (data != null) {
            SofntMusicAuth.handleCallback(getApplicationContext(), data.toString());
        }
        Intent back = new Intent(this, LaunchActivity.class);
        back.setAction(Intent.ACTION_MAIN);
        back.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        startActivity(back);
        finish();
    }
}
