package io.github.damienllado.snapkeymapper;

import android.content.BroadcastReceiver;
import java.util.List;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.graphics.drawable.Icon;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.service.notification.StatusBarNotification;

/**
 * The island of the phone itself (Live Alerts on OxygenOS and ColorOS 16): a notification that asks to be shown as a
 * capsule at the camera. The phone draws it, with at most three buttons, and opens it when it is tapped.
 */
final class Capsule {
    /** 1 is the listener, 2 "stopped", 3 a failure, 4 the timed silence. */
    static final int ID = 6;
    static final String CHANNEL = "capsule";
    /** Left alone it goes away by itself. */
    private static final long TIME = 15000;
    private static final int FLAG_PROMOTED_ONGOING = 0x00040000;   // API 36

    /** The first three of the island. */
    static void show(Context context) {
        Context c = Lang.wrap(context);
        int count = Math.min(3, Island.count(c));
        Notification.Action[] actions = new Notification.Action[count];
        StringBuilder names = new StringBuilder();
        for (int i = 0; i < count; i++) {
            Prefs.Step step = Island.at(c, i).get(0);
            String name = Ui.brand(step.label(c));
            names.append(i > 0 ? ", " : "").append(name);
            int icon = step.app ? 0 : Ui.actionIcon(step.value);
            actions[i] = new Notification.Action.Builder(Icon.createWithResource(c, icon == 0 ? R.drawable.i_apps : icon), name, tap(c, i, step)).build();
        }
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        NotificationChannel ch = new NotificationChannel(CHANNEL, c.getString(R.string.island_title), NotificationManager.IMPORTANCE_LOW);
        ch.setShowBadge(false);
        nm.createNotificationChannel(ch);
        PendingIntent whole = PendingIntent.getActivity(c, 310, new Intent(c, IslandActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_NO_ANIMATION), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        String title = c.getString(R.string.island_title);
        Notification n = build(c, R.drawable.ic_island, title, names.toString(), String.valueOf(count), whole, TIME, false, actions);
        if (Build.VERSION.SDK_INT >= 36 && !promotable(n)) {
            // The first Android 16 wants it coloured.
            Notification old = build(c, R.drawable.ic_island, title, names.toString(), String.valueOf(count), whole, TIME, true, actions);
            if (promotable(old)) n = old;
        }
        nm.notify(ID, n);
    }

    /** An app is opened by the phone itself, which asks to unlock when needed; an action of ours comes back here. */
    private static PendingIntent tap(Context c, int index, Prefs.Step step) {
        int flags = PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE;
        Intent open = null;
        try {
            if (step.app) open = c.getPackageManager().getLaunchIntentForPackage(step.value);
            else if (!step.builtIn()) open = Prefs.intent(c, step.value);
        } catch (RuntimeException broken) {
            // Told when it is tapped.
        }
        // Through a page of ours that is never seen: the phone does not say which button was tapped, and the capsule must go.
        if (open != null) return PendingIntent.getActivity(c, 300 + index, new Intent(c, Open.class).setData(Uri.parse("island:" + index))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_NO_ANIMATION), flags);
        return PendingIntent.getBroadcast(c, 300 + index, new Intent(c, Tap.class).setData(Uri.parse("island:" + index)), flags);
    }

    public static final class Tap extends BroadcastReceiver {
        @Override public void onReceive(Context context, Intent intent) {
            chosen(context, intent);
        }
    }

    public static final class Open extends android.app.Activity {
        @Override protected void onCreate(Bundle state) {
            super.onCreate(state);
            chosen(getApplicationContext(), getIntent());
            finish();
        }
    }

    private static void chosen(Context context, Intent intent) {
        hide(context);
        Context c = Lang.wrap(context);
        List<Prefs.Step> chain = Island.at(c, Integer.parseInt(intent.getData().getSchemeSpecificPart()));
        if (chain.isEmpty()) return;
        try {
            Prefs.run(c, chain.get(0), true);
        } catch (RuntimeException e) {
            History.failed(c, chain.get(0), e);
        }
    }

    /** False when the person has silenced the app or this channel: the phone would throw the capsule away without a word. */
    static boolean possible(Context c) {
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        NotificationChannel ch = nm.getNotificationChannel(CHANNEL);
        return nm.areNotificationsEnabled() && (ch == null || ch.getImportance() != NotificationManager.IMPORTANCE_NONE);
    }

    static boolean up(Context c) {
        for (StatusBarNotification s : c.getSystemService(NotificationManager.class).getActiveNotifications()) if (s.getId() == ID) return true;
        return false;
    }

    static void hide(Context c) {
        c.getSystemService(NotificationManager.class).cancel(ID);
    }

    private static Notification build(Context c, int smallIcon, String title, String text, String chip,
                                      PendingIntent open, long timeoutMs,
                                      boolean colorized, Notification.Action... actions) {
        Bundle x = new Bundle();
        x.putBoolean("android.requestPromotedOngoing", true);
        x.putString("android.shortCriticalText", chip);             // about 6-7 characters
        Notification.Builder b = new Notification.Builder(c, CHANNEL)
                .setSmallIcon(smallIcon)
                .setContentTitle(title)                             // mandatory for promotion
                .setContentText(text)
                .setContentIntent(open)
                                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setShowWhen(false)
                .setCategory(Notification.CATEGORY_STATUS)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .setAllowSystemGeneratedContextualActions(false)
                .addExtras(x);
        if (colorized) b.setColorized(true).setColor(0xFF202124);
        if (timeoutMs > 0) b.setTimeoutAfter(timeoutMs);
        for (int i = 0; i < actions.length && i < 3; i++) b.addAction(actions[i]);
        return b.build();
    }

    private static boolean promotable(Notification n) {
        try {
            return (Boolean) Notification.class.getMethod("hasPromotableCharacteristics").invoke(n);
        } catch (ReflectiveOperationException | RuntimeException e) {
            return true;
        }
    }

    /** Hint only, never a gate: can be false on a phone that does draw the capsule. */
    static boolean allowed(Context c) {
        if (Build.VERSION.SDK_INT < 36) return false;
        try {
            return (Boolean) NotificationManager.class.getMethod("canPostPromotedNotifications")
                    .invoke(c.getSystemService(NotificationManager.class));
        } catch (ReflectiveOperationException | RuntimeException e) {
            return true;
        }
    }

    /** The real check, about 1.5 s after show(). */
    static boolean promoted(Context c) {
        for (StatusBarNotification s : c.getSystemService(NotificationManager.class).getActiveNotifications())
            if (s.getId() == ID) return (s.getNotification().flags & FLAG_PROMOTED_ONGOING) != 0;
        return false;
    }

    /** Opens the per-app Live Alerts switch, highlighted; falls back to wider pages. */
    static void openSwitch(Context c) {
        String p = c.getPackageName();
        Intent[] tries = {
                new Intent(possible(c) ? "android.settings.APP_NOTIFICATION_PROMOTION_SETTINGS" : Settings.ACTION_APP_NOTIFICATION_SETTINGS),
                new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS),
                new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", p, null))
        };
        for (Intent i : tries) {
            i.putExtra(Settings.EXTRA_APP_PACKAGE, p)
                    .putExtra(":settings:fragment_args_key", "shown_as_live_alert_enable_key")
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            try {
                c.startActivity(i);
                return;
            } catch (RuntimeException e) {                          // not found or not exported: next one
            }
        }
    }
}
