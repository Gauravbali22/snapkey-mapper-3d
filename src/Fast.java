package io.github.damienllado.snapkeymapper;

import android.content.Context;
import android.content.pm.PackageManager;
import android.graphics.drawable.Drawable;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Looper;
import android.os.SystemClock;
import android.util.LruCache;
import android.widget.ImageView;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Keeps slow work off the main thread, and remembers what Android was already asked. */
final class Fast {
    static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final long FRESH_MS = 20000;
    private static final Map<String, Boolean> installed = new HashMap<String, Boolean>();
    /** Enough for the library and one screen of apps: the service stays in memory all day. */
    private static final LruCache<String, Drawable.ConstantState> icons = new LruCache<String, Drawable.ConstantState>(40);
    private static long asked;
    private static Handler worker;

    private Fast() {
    }

    static synchronized Handler worker() {
        if (worker == null) {
            HandlerThread thread = new HandlerThread("scene", android.os.Process.THREAD_PRIORITY_DEFAULT);
            thread.start();
            worker = new Handler(thread.getLooper());
        }
        return worker;
    }

    static synchronized boolean installed(Context context, String pkg, List<String> also) {
        long now = SystemClock.uptimeMillis();
        if (now - asked > FRESH_MS) {
            installed.clear();
            asked = now;
        }
        if (has(context, pkg)) return true;
        for (String other : also) if (has(context, other)) return true;
        return false;
    }

    private static boolean has(Context context, String pkg) {
        Boolean known = installed.get(pkg);
        if (known == null) {
            try {
                context.getPackageManager().getPackageInfo(pkg, 0);
                known = true;
            } catch (PackageManager.NameNotFoundException e) {
                known = false;
            }
            installed.put(pkg, known);
        }
        return known;
    }

    interface Loader {
        Drawable load();
    }

    interface Shown {
        void shown();
    }

    /** Shows an icon at once when it is known, otherwise as soon as it is read. */
    static void icon(final ImageView view, final String key, final Loader loader, final Shown shown) {
        Drawable.ConstantState known;
        synchronized (icons) {
            known = icons.get(key);
        }
        view.setTag(key);
        if (known != null) {
            view.setImageDrawable(known.newDrawable(view.getResources()));
            if (shown != null) shown.shown();
            return;
        }
        worker().post(new Runnable() {
            @Override public void run() {
                // Scrolled past meanwhile: the rows on screen come first.
                if (!key.equals(view.getTag())) return;
                Drawable loaded = null;
                try {
                    loaded = loader.load();
                } catch (RuntimeException ignored) {
                }
                if (loaded == null) return;
                final Drawable icon = loaded;
                if (icon.getConstantState() != null) {
                    synchronized (icons) {
                        icons.put(key, icon.getConstantState());
                    }
                }
                MAIN.post(new Runnable() {
                    @Override public void run() {
                        if (!key.equals(view.getTag())) return;
                        view.setImageDrawable(icon);
                        if (shown != null) shown.shown();
                    }
                });
            }
        });
    }
}
