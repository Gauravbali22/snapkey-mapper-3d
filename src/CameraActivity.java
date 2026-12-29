package io.github.damienllado.snapkeymapper;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;

/** The camera with the phone locked: turns the screen on and opens the one that shows only the pictures taken from there, without a code. */
public class CameraActivity extends Activity {
    private boolean gone;

    static void open(Context context) {
        context.startActivity(new Intent(context, CameraActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                | Intent.FLAG_ACTIVITY_NO_ANIMATION | Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS));
    }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        setShowWhenLocked(true);
        setTurnScreenOn(true);
        // With the focus the screen is on; some phones never give it to an empty page.
        Fast.MAIN.postDelayed(this::go, 1200);
    }

    @Override public void onWindowFocusChanged(boolean focused) {
        super.onWindowFocusChanged(focused);
        if (focused) go();
    }

    private void go() {
        if (gone || isDestroyed()) return;
        gone = true;
        try {
            startActivity(new Intent("android.media.action.STILL_IMAGE_CAMERA_SECURE"));
        } catch (RuntimeException none) {
            UnlockActivity.open(this, new Intent("android.media.action.STILL_IMAGE_CAMERA").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        }
        finish();
        overridePendingTransition(0, 0);
    }
}
