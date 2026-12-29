package io.github.damienllado.snapkeymapper;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.res.Configuration;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import java.util.List;

/** What the screens of the original app gained: theme, guide of the setup, checks of the finder, links and the lock. */
final class Home {
    static final String[] THEMES = {"auto", "day", "night"};

    private Home() {
    }

    // ---- day and night

    static String theme(Context context) {
        return context.getSharedPreferences("settings", 0).getString("theme", "auto");
    }

    /** Applied to every screen before it is built. "auto" leaves the phone's own choice. */
    static void applyTheme(Context context, Configuration configuration) {
        String theme = theme(context);
        if (theme.equals("auto")) return;
        configuration.uiMode = configuration.uiMode & ~Configuration.UI_MODE_NIGHT_MASK
                | (theme.equals("night") ? Configuration.UI_MODE_NIGHT_YES : Configuration.UI_MODE_NIGHT_NO);
    }

    static void theme(Context context, String theme) {
        context.getSharedPreferences("settings", 0).edit().putString("theme", theme).apply();
        tell(context);
    }

    /** The phone draws the first instant of the app by itself: it must know which colours to use. */
    static void tell(Context context) {
        if (android.os.Build.VERSION.SDK_INT < 31) return;
        String theme = theme(context);
        try {
            context.getSystemService(android.app.UiModeManager.class).setApplicationNightMode(theme.equals("night") ? android.app.UiModeManager.MODE_NIGHT_YES
                    : theme.equals("day") ? android.app.UiModeManager.MODE_NIGHT_NO : android.app.UiModeManager.MODE_NIGHT_AUTO);
        } catch (RuntimeException ignored) {
        }
    }

    // ---- the setup

    /** The setup begins with how much of it is done. */
    static void addGuide(Activity activity, final LinearLayout page) {
        Fast.MAIN.post(() -> rename(page));
        boolean first = page.getTag() == null;
        LinearLayout bar = new LinearLayout(activity);
        int done = SetupActivity.done(activity);
        for (int i = 0; i < SetupActivity.TOTAL; i++) {
            View part = new View(activity);
            part.setBackground(Ui.shape(activity, i < done ? Ui.accent : Ui.night ? 0x40FFFFFF : 0x33143A52, 3, 0));
            LinearLayout.LayoutParams size = new LinearLayout.LayoutParams(0, Ui.dp(activity, 6), 1);
            if (i > 0) size.leftMargin = Ui.dp(activity, 6);
            bar.addView(part, size);
        }
        bar.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        LinearLayout.LayoutParams wide = new LinearLayout.LayoutParams(-1, -2);
        wide.topMargin = Ui.dp(activity, 20);
        wide.bottomMargin = Ui.dp(activity, 36);
        page.addView(bar, wide);
        page.setTag("setup");
        page.setBackground(new Sheet.Under(page, bar));
        if (!first) return;
        int side = Ui.dp(activity, 32);
        page.setPadding(side, page.getPaddingTop(), side, page.getPaddingBottom() + Ui.dp(activity, 24));
    }

    private static void rename(ViewGroup group) {
        for (int i = 0; i < group.getChildCount(); i++) {
            View child = group.getChildAt(i);
            if (child instanceof ViewGroup) {
                rename((ViewGroup) child);
            } else if (child instanceof TextView) {
                String now = ((TextView) child).getText().toString(), own = Ui.brand(now);
                if (!own.equals(now)) ((TextView) child).setText(own);
            }
        }
    }

    // ---- the finder and the actions

    private static Runnable end;

    /** Nobody typed the code: the search on the network must not go on. Counted again at every step of the setup. */
    static void endSetup(android.app.Service setup) {
        if (end != null) Fast.MAIN.removeCallbacks(end);
        end = () -> {
            setup.stopForeground(android.app.Service.STOP_FOREGROUND_REMOVE);
            setup.stopSelf();
        };
        Fast.MAIN.postDelayed(end, 600_000);
    }

    /** False when the picked line can never work: says why instead of pretending it is saved. */
    static boolean accept(Activity activity, List<String> captured, String pattern) {
        int result = Keys.learn(activity, captured, pattern);
        if (result == Keys.REFUSED) {
            new AlertDialog.Builder(activity).setMessage(R.string.finder_unusable)
                    .setPositiveButton(android.R.string.ok, null).show();
            return false;
        }
        if (result == Keys.SIMPLE) Toast.makeText(activity, R.string.finder_simple, Toast.LENGTH_LONG).show();
        return true;
    }

    /** Links wait for the unlock like apps do; a timer, an alarm and the assistant do not need it, and the camera has its own way. */
    static void openLink(Context context, String link, boolean unlockFirst) {
        if (Island.LINK.equals(link)) {
            Island.open(context, unlockFirst);
            return;
        }
        if (unlockFirst && !(context instanceof Activity) && !link.startsWith(Actions.SCHEME) && Actions.locked(context)) {
            Intent intent = Prefs.intent(context, link).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            String action = String.valueOf(intent.getAction());
            if (action.equals("android.media.action.STILL_IMAGE_CAMERA")) {
                CameraActivity.open(context);
                return;
            }
            if (!FREE.contains(action)) {
                UnlockActivity.open(context, intent);
                return;
            }
        }
        Prefs.open(context, link);
    }

    private static final List<String> FREE = java.util.Arrays.asList("android.intent.action.SET_TIMER", "android.intent.action.SET_ALARM",
            Intent.ACTION_ASSIST, Intent.ACTION_VOICE_COMMAND);

    /** Why an action did not work, in words. */
    static String reason(Context c, Prefs.Step step, RuntimeException e) {
        if (e instanceof Actions.Failed) return c.getString(((Actions.Failed) e).reason);
        if (e instanceof android.content.ActivityNotFoundException) return c.getString(step.app ? R.string.fail_app_missing : R.string.fail_no_handler);
        if (e instanceof IllegalArgumentException) return c.getString(R.string.err_invalid_intent);
        if (e instanceof SecurityException) return c.getString(R.string.fail_denied);
        return c.getString(R.string.fail_other, e.getClass().getSimpleName());
    }

    // ---- what a press does

    /** Only actions of the app itself can be followed by another one: an app, a link or the island end the series. */
    static boolean goesOn(Prefs.Step step) {
        return step.builtIn() && !Island.LINK.equals(step.value);
    }

    /** Puts one action in its place: the first, or one of those after it. */
    static void assign(Context context, String gesture, int place, Prefs.Step what) {
        List<Prefs.Step> all = new java.util.ArrayList<>();
        if (!Island.isSlot(gesture)) all.addAll(Prefs.chain(context, gesture));
        if (place - 1 < all.size()) all.set(place - 1, what);
        else all.add(what);
        for (int i = 0; i < all.size(); i++) {
            if (goesOn(all.get(i)) && i < Prefs.MAX_STEPS - 1) continue;
            all = new java.util.ArrayList<>(all.subList(0, i + 1));
        }
        Prefs.setChain(context, gesture, all);
        if (Island.isSlot(gesture)) Island.tidy(context);
    }

    static String summary(Context context, List<Prefs.Step> chain) {
        StringBuilder all = new StringBuilder();
        for (Prefs.Step step : chain) all.append(all.length() > 0 ? " + " : "").append(step.label(context));
        return all.toString();
    }

    /** What was typed as a link, made complete; null when it cannot be one. */
    static String address(Context context, String typed) {
        String link = typed.trim();
        if (link.startsWith(Actions.SCHEME)) return Actions.known(link) ? link : null;
        boolean port = link.matches("[^\\s/:]+\\.[^\\s/:]+:\\d{1,5}([/?#].*)?");
        if (port || !link.matches("[a-zA-Z][a-zA-Z0-9+.-]*:.+")) {
            if (!link.matches("[^\\s/:]+\\.[^\\s/:]+.*")) return null;
            link = "https://" + link;
        }
        try {
            Prefs.intent(context, link);
        } catch (RuntimeException broken) {
            return null;
        }
        return link;
    }

    static String keyName(Context context, String key) {
        if (key.equals(Prefs.DEFAULT_PATTERN)) return Ui.brand("Snap Key");
        if (key.equals("KEYCODE_VOLUME_UP")) return context.getString(R.string.key_volume_up);
        if (key.equals("KEYCODE_VOLUME_DOWN")) return context.getString(R.string.key_volume_down);
        return key.replace("KEYCODE_", "").replace('_', ' ');
    }

    static boolean ready(Context context) {
        return SetupActivity.done(context) == SetupActivity.TOTAL;
    }

    /** Starts listening when nothing speaks against it: set up, something to open, not stopped by hand. */
    static void listenIfReady(Activity activity) {
        if (ready(activity) && Prefs.hasAnyTarget(activity) && !ListenService.running && !Prefs.paused(activity)) listen(activity);
    }

    static void listen(Activity activity) {
        activity.startForegroundService(new Intent(activity, ListenService.class));
        Prefs.active(activity, true);
    }
}
