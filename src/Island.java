package io.github.damienllado.snapkeymapper;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** The island: the apps and shortcuts that come out of the front camera. What it holds, in order, and what opens it. */
final class Island {
    static final String LINK = "snapkey:island";
    static final int MAX = 8;

    private Island() {
    }

    private static SharedPreferences p(Context context) {
        return context.getSharedPreferences("settings", 0);
    }

    /** Each place keeps its action like a press does, under its own name. */
    static String slot(int index) {
        return "island" + (index + 1);
    }

    static boolean isSlot(String gesture) {
        return gesture.startsWith("island");
    }

    /** The places in use. Before 2.0 a person chose how many bubbles to show and some could be empty: those close up. */
    static int count(Context context) {
        if (!p(context).contains("island_size")) tidy(context);
        return Math.max(0, Math.min(MAX, p(context).getInt("island_size", 0)));
    }

    static List<Prefs.Step> at(Context context, int index) {
        return Prefs.chain(context, slot(index));
    }

    /** No holes: what is left moves up, in the same order. */
    static void tidy(Context context) {
        SharedPreferences settings = p(context);
        // Old bubbles past the chosen number were hidden: they stay out.
        int seen = settings.contains("island_size") ? MAX : Math.min(MAX, settings.getInt("bubbles", 5));
        List<List<Prefs.Step>> all = new ArrayList<>();
        for (int i = 0; i < seen; i++) {
            List<Prefs.Step> chain = at(context, i);
            if (!chain.isEmpty()) all.add(chain);
        }
        write(context, all);
        settings.edit().remove("bubbles").remove("bubbles_left").remove("bubbles_y").apply();
    }

    private static void write(Context context, List<List<Prefs.Step>> all) {
        for (int i = 0; i < MAX; i++) {
            List<Prefs.Step> now = i < all.size() ? all.get(i) : Collections.emptyList();
            if (!now.isEmpty() || !at(context, i).isEmpty()) Prefs.setChain(context, slot(i), now);
        }
        p(context).edit().putInt("island_size", Math.min(MAX, all.size())).apply();
    }

    static void remove(Context context, int index) {
        Prefs.setChain(context, slot(index), Collections.emptyList());
        tidy(context);
    }

    /** One place earlier or later. */
    static void move(Context context, int from, int to) {
        List<List<Prefs.Step>> all = new ArrayList<>();
        for (int i = 0; i < count(context); i++) all.add(at(context, i));
        if (from < 0 || to < 0 || from >= all.size() || to >= all.size()) return;
        all.add(to, all.remove(from));
        write(context, all);
    }

    static boolean opensWith(Context context, String gesture) {
        for (Prefs.Step step : Prefs.chain(context, gesture)) if (!step.app && LINK.equals(step.value)) return true;
        return false;
    }

    // ---- which one

    /** The capsule of the phone exists from Android 16; until then there is only the one of the app. */
    static boolean canBeSystem() {
        return android.os.Build.VERSION.SDK_INT >= 36;
    }

    static boolean system(Context context) {
        return canBeSystem() && p(context).getBoolean("island_system", false);
    }

    static void system(Context context, boolean on) {
        p(context).edit().putBoolean("island_system", on).apply();
        if (!on) Capsule.hide(context);
    }

    /** One more press of the key puts it away. */
    static void open(Context context, boolean unlockFirst) {
        if (IslandActivity.putAway()) return;
        // Nothing lights the screen for a capsule: with the screen off the app's own comes out.
        if (system(context) && count(context) > 0 && Capsule.possible(context)
                && context.getSystemService(android.os.PowerManager.class).isInteractive()) {
            if (Capsule.up(context)) {
                boolean drawn = Capsule.promoted(context);
                Capsule.hide(context);
                // Never drawn: this press is not to put it away.
                if (!drawn) own(context);
                return;
            }
            Capsule.show(context);
            // Not allowed, or switched off in the phone's settings: the press must open something all the same.
            Context later = context.getApplicationContext();
            Fast.MAIN.postDelayed(() -> {
                if (!Capsule.up(later) || Capsule.promoted(later)) return;
                Capsule.hide(later);
                own(later);
            }, 700);
            return;
        }
        own(context);
    }

    private static void own(Context context) {
        if (IslandActivity.closing()) {
            // Still going back into the camera: it comes out again right after.
            Context later = context.getApplicationContext();
            Fast.MAIN.postDelayed(() -> own(later), 240);
            return;
        }
        context.startActivity(new Intent(context, IslandActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                | Intent.FLAG_ACTIVITY_NO_ANIMATION | Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS));
    }
}
