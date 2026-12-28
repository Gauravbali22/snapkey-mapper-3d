package io.github.damienllado.snapkeymapper;

import android.app.NotificationManager;
import android.content.Context;
import android.media.AudioManager;
import android.os.Build;
import android.os.SystemClock;

/** Built-in actions added to the original ones. */
final class Extra {
    static final String DND = "snapkey:dnd", VOLUME = "snapkey:volume";

    private Extra() {
    }

    static boolean known(String action) {
        return DND.equals(action) || VOLUME.equals(action) || Island.LINK.equals(action);
    }

    /** False when the action is one of the original app. */
    static boolean run(Context context, String action) {
        if (Island.LINK.equals(action)) {
            Island.open(context, true);
            return true;
        }
        if (VOLUME.equals(action)) {
            context.getSystemService(AudioManager.class).adjustSuggestedStreamVolume(AudioManager.ADJUST_SAME,
                    AudioManager.USE_DEFAULT_STREAM_TYPE, AudioManager.FLAG_SHOW_UI);
            return true;
        }
        if (!DND.equals(action)) return false;
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        if (!manager.isNotificationPolicyAccessGranted()) {
            throw new Actions.Failed(R.string.fail_dnd, "android.settings.NOTIFICATION_POLICY_ACCESS_SETTINGS");
        }
        boolean off = manager.getCurrentInterruptionFilter() == NotificationManager.INTERRUPTION_FILTER_ALL;
        manager.setInterruptionFilter(off ? NotificationManager.INTERRUPTION_FILTER_PRIORITY
                : NotificationManager.INTERRUPTION_FILTER_ALL);
        if (off || Build.VERSION.SDK_INT < 35) return true;
        // Android 15 lets an app turn off only the Do Not Disturb it turned on itself.
        for (int i = 0; i < 10; i++) {
            if (manager.getCurrentInterruptionFilter() == NotificationManager.INTERRUPTION_FILTER_ALL) return true;
            SystemClock.sleep(40);
        }
        throw new Actions.Failed(R.string.fail_dnd_other, "android.settings.ZEN_MODE_SETTINGS");
    }
}
