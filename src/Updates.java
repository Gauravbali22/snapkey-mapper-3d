package io.github.damienllado.snapkeymapper;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;

/** New versions, in words and on the pages: the work is done by {@link Updater}. */
final class Updates {
    private static final int ID = 5;

    private Updates() {
    }

    static boolean auto(Context context) {
        return context.getSharedPreferences("settings", 0).getBoolean("auto_update", true);
    }

    static void auto(Context context, boolean on) {
        context.getSharedPreferences("settings", 0).edit().putBoolean("auto_update", on).apply();
    }

    static String version(Context context) {
        try {
            return context.getPackageManager().getPackageInfo(context.getPackageName(), 0).versionName;
        } catch (android.content.pm.PackageManager.NameNotFoundException e) {
            return "";
        }
    }

    /** What is going on, for the row of the settings. */
    static String text(Context c, Updater.State now) {
        String name = now.info == null ? "" : now.info.name;
        switch (now.phase) {
            case CHECKING: return c.getString(R.string.upd_checking);
            case UP_TO_DATE: return c.getString(R.string.upd_ok, version(c));
            case AVAILABLE: return c.getString(R.string.upd_ready, name);
            case DOWNLOADING: return c.getString(R.string.upd_loading, name, now.percent);
            case INSTALLING: return c.getString(R.string.upd_installing, name);
            case FAILED: return c.getString(now.info == null ? R.string.upd_failed : now.reason == Updater.Reason.NO_SPACE ? R.string.upd_space
                    : now.reason == Updater.Reason.NOT_ALLOWED ? R.string.upd_allow : R.string.upd_not_installed);
            default: return c.getString(R.string.upd_check, version(c));
        }
    }

    static boolean busy(Updater.State now) {
        return now.phase == Updater.Phase.CHECKING || now.phase == Updater.Phase.DOWNLOADING || now.phase == Updater.Phase.INSTALLING;
    }

    /** The tap on that row: the next thing to do, whatever it is. */
    static void tap(android.app.Activity page) {
        Updater.State now = Updater.state();
        // The file announced is gone, or is not the one announced: ask which version is the last instead of trying it for ever.
        boolean stale = now.phase == Updater.Phase.FAILED && (now.reason == Updater.Reason.NOT_PUBLISHED
                || now.reason == Updater.Reason.DAMAGED || now.reason == Updater.Reason.NOT_OURS);
        if (now.info != null && !stale) Updater.install(page);
        else if (!busy(now)) Updater.check(page, true);
    }

    /** Once a day while the app listens: a version found in the meantime is told, once. */
    static void lookAround(Context context) {
        if (!auto(context)) return;
        Updater.check(context, false);
        Fast.MAIN.postDelayed(() -> {
            Updater.State now = Updater.state();
            if (now.phase != Updater.Phase.AVAILABLE || now.info == null) return;
            android.content.SharedPreferences settings = context.getSharedPreferences("settings", 0);
            if (settings.getInt("update_told", 0) >= now.info.code) return;
            settings.edit().putInt("update_told", now.info.code).apply();
            if (MainActivity.inFront()) return;
            Context c = Lang.wrap(context);
            NotificationManager manager = c.getSystemService(NotificationManager.class);
            manager.createNotificationChannel(new NotificationChannel("updates", c.getString(R.string.upd_channel), NotificationManager.IMPORTANCE_DEFAULT));
            manager.notify(ID, new Notification.Builder(c, "updates").setSmallIcon(R.drawable.ic_tile)
                    .setContentTitle("SnapKey Mapper").setContentText(c.getString(R.string.upd_ready, now.info.name))
                    .setContentIntent(PendingIntent.getActivity(c, ID, new Intent(c, MainActivity.class)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP),
                            PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE)).setAutoCancel(true).setGroup("updates").build());
        }, 60_000);
    }

    static void seen(Context context) {
        context.getSystemService(NotificationManager.class).cancel(ID);
    }
}
