package io.github.damienllado.snapkeymapper;

import android.app.NotificationManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** After a restart of the phone or an update the listening is over, and Android gives the log back only to a page in front. */
public class BootReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context c, Intent intent) {
        boolean updated = Intent.ACTION_MY_PACKAGE_REPLACED.equals(intent.getAction());
        if (!updated && !Intent.ACTION_BOOT_COMPLETED.equals(intent.getAction())) return;
        Timed.check(c, false);
        Island.forgetCapsule(c);
        if (!Prefs.active(c) || ListenService.running) return;
        ListenService.warnStopped(c);
        // After an update the updater opens the app. After a restart the notification is enough, unless it cannot be seen.
        if (updated || c.getSystemService(NotificationManager.class).areNotificationsEnabled() || !Home.ready(c) || Actions.locked(c)) return;
        try {
            c.startActivity(new Intent(c, MainActivity.class).putExtra("restart", true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                    | Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP));
        } catch (RuntimeException ignored) {
            // Not allowed from here: the person will find it stopped in the app.
        }
    }
}
