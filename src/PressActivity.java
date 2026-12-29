package io.github.damienllado.snapkeymapper;

import android.content.Intent;
import android.os.Bundle;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;
import java.util.List;

/** One press of the key: what it opens, and for the long one after how long. */
public class PressActivity extends PageActivity {
    static final String HOLD = "hold-time";
    private String gesture = "single";
    private Sheet sheet;

    @Override protected void onCreate(Bundle state) {
        String asked = getIntent().getStringExtra(Chooser.PRESS);
        if (java.util.Arrays.asList(Prefs.GESTURES).contains(asked)) gesture = asked;
        Prefs.gesture(this, gesture);
        super.onCreate(state);
    }

    @Override String heading() {
        return Prefs.gestureLabel(this, gesture);
    }

    @Override void fill() {
        List<Prefs.Step> chain = Prefs.chain(this, gesture);
        Kit.Group group = Kit.group(list, 8);
        for (int i = 0; i < chain.size(); i++) {
            int place = i + 1;
            Prefs.Step step = chain.get(i);
            boolean island = !step.app && Island.LINK.equals(step.value);
            Kit.Row row = group.row(step.label(this)).lead(icon(step), 36, 36);
            if (island) row.detail(getString(R.string.items_count, Island.count(this)));
            row.button(R.drawable.i_close, getString(R.string.step_remove) + ": " + step.label(this), v -> {
                Prefs.removeStep(this, gesture, place);
                refresh();
            });
            row.tap(v -> {
                if (island) go(IslandPageActivity.class);
                else choose(place);
            });
        }
        if (chain.isEmpty()) group.row(getString(R.string.choose)).icon(R.drawable.i_add).tint(Ui.accent).tap(v -> choose(1));
        else if (chain.size() < Prefs.MAX_STEPS && Home.goesOn(chain.get(chain.size() - 1))) {
            group.row(getString(R.string.step_add)).icon(R.drawable.i_add).tint(Ui.accent).tap(v -> choose(chain.size() + 1));
        }
        String wrong = lastError(this, gesture);
        if (wrong != null) {
            TextView note = Kit.note(list, getString(R.string.press_failed, wrong));
            note.setTextColor(Ui.error);
            View.OnClickListener right = right(this, wrong);
            if (right != null) note.setOnClickListener(right);
        }
        if (gesture.equals("long") && !chain.isEmpty()) {
            if (Prefs.nativeLongPress(this)) Kit.note(list, getString(R.string.native_long_used)).setTextColor(Ui.warning);
            hold();
        }
        if (chain.isEmpty()) foot.setVisibility(View.GONE);
        else main(getString(R.string.target_test), v -> test());
    }

    private android.widget.ImageView icon(Prefs.Step step) {
        android.widget.ImageView icon = Ui.stepIcon(this, step, 36);
        icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        return icon;
    }

    private void choose(int place) {
        if (sheet != null) sheet.close();
        sheet = Chooser.show(this, gesture, place);
    }

    /** What went wrong the last time, only while that is still the last thing that happened. */
    static String lastError(android.content.Context context, String gesture) {
        List<Prefs.Step> chain = Prefs.chain(context, gesture);
        for (History.Entry entry : History.list(context)) {
            if (!entry.gesture.equals(gesture)) continue;
            if (entry.error == null || entry.error.equals(context.getString(R.string.skip_locked))) return null;
            // Another action was chosen since.
            for (Prefs.Step step : chain) if (step.app == entry.step.app && step.value.equals(entry.step.value)) {
                // Allowed since: nothing left to ask for.
                boolean given = entry.error.equals(context.getString(R.string.fail_dnd))
                        && context.getSystemService(android.app.NotificationManager.class).isNotificationPolicyAccessGranted();
                return given ? null : entry.error;
            }
            return null;
        }
        return null;
    }

    /** Two reasons say "tap to...": where that tap leads. */
    static View.OnClickListener right(android.app.Activity page, String wrong) {
        String screen = wrong.equals(page.getString(R.string.fail_dnd)) ? "android.settings.NOTIFICATION_POLICY_ACCESS_SETTINGS"
                : wrong.equals(page.getString(R.string.fail_dnd_other)) ? "android.settings.ZEN_MODE_SETTINGS" : null;
        return screen == null ? null : v -> {
            try {
                page.startActivity(new Intent(screen));
            } catch (RuntimeException none) {
                // A phone without that page: the words stay.
            }
        };
    }

    private void test() {
        for (Prefs.Step step : Prefs.chain(this, gesture)) {
            if (step.value.equals(Actions.UNLOCKED_ONLY)) continue;
            try {
                Prefs.run(this, step, false);
            } catch (RuntimeException e) {
                Toast.makeText(this, Ui.brand(getString(R.string.toast_cannot_open, Home.reason(this, step, e))), Toast.LENGTH_LONG).show();
                if (e instanceof Actions.Failed && ((Actions.Failed) e).screen != null) {
                    try {
                        startActivity(new Intent(((Actions.Failed) e).screen));
                    } catch (RuntimeException none) {
                        // A phone without that page: the words stay.
                    }
                }
                return;
            }
        }
    }

    /** How long is long: the person decides. */
    private void hold() {
        Kit.Group group = Kit.group(list, 24);
        group.setTag(HOLD);
        TextView title = Ui.text(this, "", 16, Ui.ink);
        title.setTypeface(Ui.medium);
        group.put(title, 16, 0);
        SeekBar bar = new SeekBar(this);
        bar.setMinimumHeight(Ui.dp(this, 48));
        bar.setPadding(Ui.dp(this, 14), Ui.dp(this, 8), Ui.dp(this, 14), Ui.dp(this, 8));
        Glass.Knob.dress(bar);
        bar.setMax((Keys.HOLD_MAX - Keys.HOLD_MIN) / Keys.HOLD_STEP);
        bar.setProgress((Keys.holdMs(this) - Keys.HOLD_MIN) / Keys.HOLD_STEP);
        name(title, bar);
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar seek, int progress, boolean byHand) {
                Keys.holdMs(PressActivity.this, Keys.HOLD_MIN + progress * Keys.HOLD_STEP);
                name(title, bar);
                if (byHand) seek.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
            }

            @Override public void onStartTrackingTouch(SeekBar seek) {
            }

            @Override public void onStopTrackingTouch(SeekBar seek) {
            }
        });
        group.addView(bar, new LinearLayout.LayoutParams(-1, -2));
        ((LinearLayout.LayoutParams) bar.getLayoutParams()).setMargins(Ui.dp(this, 2), 0, Ui.dp(this, 2), Ui.dp(this, 8));
        Kit.note(list, getString(R.string.hold_help));
    }

    private void name(TextView title, SeekBar bar) {
        title.setText(getString(R.string.hold_title, String.format(getResources().getConfiguration().getLocales().get(0), "%.1f", Keys.holdMs(this) / 1000f)));
        bar.setContentDescription(title.getText());
    }

    @Override protected void onActivityResult(int code, int result, Intent data) {
        if (code == Chooser.PICKED && result == RESULT_OK) Home.listenIfReady(this);
    }

    @Override protected void onDestroy() {
        if (sheet != null) sheet.close();
        super.onDestroy();
    }
}
