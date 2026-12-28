package io.github.damienllado.snapkeymapper;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;

/** Snap Island: bubbles that come out beside the key, each with an app or a shortcut. What is chosen, and where. */
final class Island {
    static final String LINK = "snapkey:island";
    static final int MIN = 3, MAX = 8;

    private Island() {
    }

    private static SharedPreferences p(Context context) {
        return context.getSharedPreferences("settings", 0);
    }

    /** Each bubble keeps its action like a press does, under its own name. */
    static String slot(int index) {
        return "island" + (index + 1);
    }

    static boolean isSlot(String gesture) {
        return gesture.startsWith("island");
    }

    static int count(Context context) {
        return Math.max(MIN, Math.min(MAX, p(context).getInt("bubbles", 5)));
    }

    static void count(Context context, int count) {
        p(context).edit().putInt("bubbles", count).apply();
    }

    /** The key is on the left edge of the OnePlus and OPPO phones that have it; the bubbles can be dragged elsewhere. */
    static boolean left(Context context) {
        return p(context).getBoolean("bubbles_left", true);
    }

    /** How far down the edge, from 0 to 1. */
    static float height(Context context) {
        return Math.max(0.05f, Math.min(0.95f, p(context).getFloat("bubbles_y", 0.24f)));
    }

    static void place(Context context, boolean left, float height) {
        p(context).edit().putBoolean("bubbles_left", left).putFloat("bubbles_y", height).apply();
    }

    static boolean opensWith(Context context, String gesture) {
        for (Prefs.Step step : Prefs.chain(context, gesture)) if (!step.app && LINK.equals(step.value)) return true;
        return false;
    }

    /** One more press of the key puts the bubbles away. */
    static void open(Context context, boolean unlockFirst) {
        if (IslandActivity.putAway()) return;
        Intent intent = new Intent(context, IslandActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                | Intent.FLAG_ACTIVITY_NO_ANIMATION | Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS);
        if (unlockFirst && !(context instanceof Activity) && Actions.locked(context)) UnlockActivity.open(context, intent);
        else context.startActivity(intent);
    }
}
