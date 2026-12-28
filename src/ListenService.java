package io.github.damienllado.snapkeymapper;

import android.app.*;
import android.content.*;
import android.os.*;
import android.os.Process;
import java.io.IOException;

public class ListenService extends Service {
    static final int WAITING = 0, HEARD = 1, NO_ACCESS = 2;
    /** Without a single line from another app after this delay, Android is withholding the log. */
    static final long ACCESS_MS = 10000;
    private static final String[] SERIES = {"", "single", "double", "triple"};

    static volatile boolean running;
    static volatile int access;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private java.lang.Process log;
    private volatile boolean stopRequested;
    private long lastUp = -1;
    private long lastRelease;
    private long lastDown = -1;
    private long heldDown = -1;
    private long heldAt;
    private long startedAt;
    private boolean isDown, timedUp;
    private long releasedAt, done;
    private PowerManager.WakeLock awake;
    private int count;
    private int presses;
    private String blockedText = "";
    private final Keys.Loose loose = new Keys.Loose();

    private final Runnable pending = new Runnable() {
        @Override public void run() {
            int n = count;
            count = 0;
            if (n > 0) fire(SERIES[n]);
        }
    };

    /** Still down after the chosen time: a long press, at once and not when the finger leaves. */
    private final Runnable hold = new Runnable() {
        @Override public void run() {
            if (stopRequested) return;
            handler.removeCallbacks(pending);
            count = 0;
            heldDown = lastDown;
            heldAt = SystemClock.uptimeMillis();
            fire("long");
        }
    };

    private final Runnable accessCheck = new Runnable() {
        @Override public void run() {
            if (access != WAITING || stopRequested) return;
            access = NO_ACCESS;
            show(getString(R.string.log_denied_title), getString(R.string.log_denied));
        }
    };

    @Override protected void attachBaseContext(Context context) {
        super.attachBaseContext(Lang.wrap(context));
    }

    @Override public IBinder onBind(Intent intent) {
        return null;
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        startForeground(1, notification(this, getString(R.string.notif_listening_title),
                getString(R.string.notif_listening_text), 0), 1073741824);
        Timed.check(this, false);
        Torch.watch(this);
        if (log == null) {
            access = WAITING;
            startedAt = SystemClock.uptimeMillis();
            Keys.forgetSwap(this);
            try {
                log = Prefs.readLog(new Prefs.Line() {
                    @Override public void received(String line) {
                        line(line);
                    }
                }, new Runnable() {
                    @Override public void run() {
                        if (stopRequested) return;
                        warnStopped(ListenService.this);
                        stopSelf();
                    }
                });
                handler.postDelayed(accessCheck, ACCESS_MS);
            } catch (IOException e) {
                warnStopped(this);
                stopSelf();
                return START_NOT_STICKY;
            }
        }
        running = true;
        return START_NOT_STICKY;
    }

    /** Called on the log thread for every line: only filters, the work happens on the main thread. */
    void line(final String text) {
        if (access != HEARD && Keys.foreign(text)) {
            handler.post(new Runnable() {
                @Override public void run() {
                    heard();
                }
            });
        }
        if (text.contains(getPackageName()) && text.toLowerCase().contains("background activity")) {
            blockedText = getString(R.string.diag_blocked);
            handler.post(new Runnable() {
                @Override public void run() {
                    diagnostic(blockedText);
                }
            });
            return;
        }
        final String pattern = Prefs.pattern(this);
        final Tester test = tester;
        boolean mine = Keys.matches(text, pattern);
        if (!mine && test == null || !Keys.fromSystem(text)) return;
        final long now = SystemClock.uptimeMillis();
        final Keys.Edge edge = Keys.edge(text, now);
        if (test != null) {
            // The person is trying keys: say what the phone says, open nothing.
            final String name = edge == null ? null : Keys.name(text);
            if (name == null) return;
            Keys.remember(text);
            handler.post(new Runnable() {
                @Override public void run() {
                    test.edge(name, edge, now);
                }
            });
            return;
        }
        if (Keys.isLoose(this, pattern)) {
            // A key read in the simple way: what comes first counts, there is no release to wait for.
            if (text.contains("ACTION_DOWN")) return;
            handler.post(new Runnable() {
                @Override public void run() {
                    if (stopRequested) return;
                    if (edge != null && edge.time > 0) release(edge, now);
                    else if (loose.isPress(text, now)) press(now, now);
                }
            });
            return;
        }
        if (edge == null) return;
        Keys.remember(text);
        handler.post(new Runnable() {
            @Override public void run() {
                if (stopRequested) return;
                if (edge.down) down(edge, now);
                else release(edge, now);
            }
        });
    }

    /** Someone who wants to see the keys instead of using them. */
    interface Tester {
        void edge(String name, Keys.Edge edge, long now);
    }

    static volatile Tester tester;

    private void heard() {
        if (access == HEARD || stopRequested) return;
        boolean warned = access == NO_ACCESS;
        access = HEARD;
        handler.removeCallbacks(accessCheck);
        if (warned) {
            show(getString(R.string.notif_listening_title), getString(R.string.notif_listening_text));
        }
    }

    /** The key goes down. Phones that do not write this line still get their long press on release. */
    private void down(Keys.Edge edge, long now) {
        long down = edge.pressed > 0 ? edge.pressed : edge.time;
        long since = now - down;
        if (down <= 0 || since < -1000 || since > 60000) {
            // No time to trust in the line: it is happening now, unless it is the last line of before the listening.
            if (now - startedAt < 1500) return;
            // The same line comes from several places, and again while the key is held.
            if (isDown && now - lastDown < 10000) return;
            down = now;
            since = 0;
        }
        if (down == lastDown) return;
        lastDown = down;
        isDown = true;
        heldDown = -1;
        handler.removeCallbacks(hold);
        // An old line, read when the listening starts.
        if (since > 2000) return;
        Keys.sawDown(this);
        stayAwake();
        boolean longSet = Prefs.hasTarget(this, "long");
        long time = Keys.holdMs(this);
        if (count > 0 && down - lastRelease <= 600) {
            // One more press of the series is under way: wait for it before counting.
            handler.removeCallbacks(pending);
            handler.postDelayed(pending, time + (longSet ? 800 : 50));
        }
        if (!longSet) return;
        // A line read late may have its release right behind: leave it the time to arrive.
        handler.postDelayed(hold, Math.max(150, down + time + Math.max(0, Math.min(150, since)) - SystemClock.uptimeMillis()));
    }

    private void release(Keys.Edge edge, long now) {
        // A press counts once, whatever the phone writes about its end: its beginning says which press it is.
        if (!isDown && edge.pressed > 0 && edge.pressed == done) return;
        done = edge.pressed;
        long up = edge.time > 0 ? edge.time : now;
        // The same release, written twice in a line without times.
        if (!isDown && (edge.time <= 0 || !timedUp) && now - releasedAt < 60) return;
        releasedAt = now;
        timedUp = edge.time > 0;
        // Without a real press time the length is unknown: a short press, not an endless one.
        long down = edge.pressed > 0 && edge.pressed <= up ? edge.pressed : edge.time <= 0 && isDown && lastDown <= up ? lastDown : up;
        isDown = false;
        press(down, up);
    }

    /** With the screen off the phone could fall asleep again before the time is over. */
    private void stayAwake() {
        try {
            if (awake == null) {
                awake = getSystemService(PowerManager.class).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "snapkey:press");
                awake.setReferenceCounted(false);
            }
            awake.acquire(Keys.holdMs(this) + 1500);
        } catch (RuntimeException ignored) {
        }
    }

    private void press(long down, long up) {
        if (up == lastUp) return;
        lastUp = up;
        handler.removeCallbacks(hold);
        if (heldDown >= 0) {
            // A new press can only begin after the long one was recognised.
            boolean same = down <= heldAt || up - down < 30;
            heldDown = -1;
            if (same) {
                // Already opened while it was held.
                lastRelease = up;
                return;
            }
        }
        long before = lastRelease;
        lastRelease = up;
        handler.removeCallbacks(pending);
        boolean held = up - down >= Keys.holdMs(this);
        if (held) {
            count = 0;
            fire("long");
            return;
        }
        boolean follows = down - before <= 600;
        if (count > 0 && !follows) fire(SERIES[Math.min(count, 3)]);
        count = count <= 0 || !follows ? 1 : Math.min(count + 1, 3);
        boolean more = false;
        for (int i = count + 1; i <= 3; i++) more |= Prefs.hasTarget(this, SERIES[i]);
        if (more) {
            handler.postDelayed(pending, 700);
        } else {
            pending.run();
        }
    }

    private void fire(String gesture) {
        KeyView.poke();
        MainActivity.pressed(gesture);
        if (!Prefs.hasTarget(this, gesture)) return;
        presses++;
        if (Prefs.buzz(this, gesture)) buzz();
        String result;
        try {
            result = History.run(this, gesture, true);
        } catch (RuntimeException e) {
            result = getString(R.string.fail_other, e.getClass().getSimpleName());
        }
        diagnostic(result == null ? getString(R.string.diag_requested) : result);
    }

    private void buzz() {
        try {
            Vibrator vibrator = Build.VERSION.SDK_INT >= 31
                    ? getSystemService(VibratorManager.class).getDefaultVibrator()
                    : getSystemService(Vibrator.class);
            if (vibrator != null && vibrator.hasVibrator()) {
                vibrator.vibrate(VibrationEffect.createOneShot(60, VibrationEffect.DEFAULT_AMPLITUDE));
            }
        } catch (RuntimeException ignored) {
        }
    }

    private void diagnostic(String text) {
        show(getString(R.string.notif_count, presses), text);
    }

    private void show(String title, String text) {
        getSystemService(NotificationManager.class).notify(1, notification(this, title, text, 0));
    }

    @Override public void onDestroy() {
        running = false;
        access = WAITING;
        stopRequested = true;
        handler.removeCallbacksAndMessages(null);
        if (log != null) log.destroy();
        if (awake != null && awake.isHeld()) awake.release();
        super.onDestroy();
    }

    static void restart(final Activity activity, final Runnable then) {
        activity.stopService(new Intent(activity, ListenService.class));
        new Handler(Looper.getMainLooper()).postDelayed(new Runnable() {
            @Override public void run() {
                activity.startForegroundService(new Intent(activity, ListenService.class));
                Prefs.active(activity, true);
                then.run();
            }
        }, 500);
    }

    static void warnStopped(Context context) {
        Context c = Lang.wrap(context);
        c.getSystemService(NotificationManager.class).notify(2, notification(c,
                c.getString(R.string.notif_stopped_title), c.getString(R.string.notif_stopped_text), 16));
    }

    /** kind 0: the ongoing, silent one. Anything else: a visible warning that the key does nothing. */
    static Notification notification(Context context, String title, String text, int kind) {
        boolean ongoing = kind == 0;
        String channel = ongoing ? "listen_quiet" : "stopped";
        context.getSystemService(NotificationManager.class).createNotificationChannel(new NotificationChannel(
                channel, context.getString(ongoing ? R.string.channel_listen : R.string.notif_stopped_title),
                ongoing ? NotificationManager.IMPORTANCE_MIN : NotificationManager.IMPORTANCE_HIGH));
        return new Notification.Builder(context, channel)
                .setSmallIcon(R.drawable.ic_tile)
                .setContentTitle(title)
                .setContentText(text)
                .setStyle(new Notification.BigTextStyle().bigText(text))
                .setContentIntent(PendingIntent.getActivity(context, kind,
                        new Intent(context, MainActivity.class).putExtra("restart", !ongoing)
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP
                                        | Intent.FLAG_ACTIVITY_SINGLE_TOP),
                        PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE))
                .setAutoCancel(!ongoing)
                .setOngoing(ongoing)
                .build();
    }
}
