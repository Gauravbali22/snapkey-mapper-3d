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
    private static final String[] THEMES = {"auto", "day", "night"};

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

    static int themeName(String theme) {
        return theme.equals("day") ? R.string.theme_day : theme.equals("night") ? R.string.theme_night : R.string.theme_auto;
    }

    static int themeIcon(String theme) {
        return theme.equals("day") ? R.drawable.i_day : theme.equals("night") ? R.drawable.i_night : R.drawable.i_auto;
    }

    static void nextTheme(Activity activity) {
        String now = theme(activity), next = THEMES[now.equals("auto") ? 1 : now.equals("day") ? 2 : 0];
        activity.getSharedPreferences("settings", 0).edit().putString("theme", next).apply();
        Toast.makeText(activity, themeName(next), Toast.LENGTH_SHORT).show();
        activity.recreate();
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
            part.setBackground(Ui.shape(activity, i < done ? Glass.GREEN : Ui.night ? 0x40FFFFFF : 0x33143A52, 3, 0));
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

    /** Links that show a page wait for the unlock like apps do; timers, camera and the rest do not need it. */
    static void openLink(Context context, String link, boolean unlockFirst) {
        if (Island.LINK.equals(link)) {
            Island.open(context, unlockFirst);
            return;
        }
        if (unlockFirst && !(context instanceof Activity) && !link.startsWith("snapkey:")
                && Actions.locked(context)) {
            Intent intent = Prefs.intent(context, link).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            if (Intent.ACTION_VIEW.equals(intent.getAction())) {
                UnlockActivity.open(context, intent);
                return;
            }
        }
        Prefs.open(context, link);
    }
}
