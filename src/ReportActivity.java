package io.github.damienllado.snapkeymapper;

import android.Manifest;
import android.app.NotificationManager;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.provider.Settings;
import android.text.format.DateFormat;
import android.text.format.DateUtils;
import android.view.View;
import java.util.Date;
import java.util.List;

/** Something does not work: what is missing, what happened at the last presses, and what to send to who helps. */
public class ReportActivity extends PageActivity {
    private final SharedPreferences.OnSharedPreferenceChangeListener news = (settings, key) -> {
        if ("history".equals(key)) Fast.MAIN.post(this::refresh);
    };

    @Override String heading() {
        return getString(R.string.report_entry);
    }

    @Override void fill() {
        boolean[] steps = SetupActivity.steps(this);
        boolean notes = getSystemService(NotificationManager.class).areNotificationsEnabled(), log = steps[0] && !(ListenService.running && ListenService.access == ListenService.NO_ACCESS);
        boolean on = ListenService.running, any = Prefs.hasAnyTarget(this);
        boolean good = (on || !any) && log && steps[1] && steps[2] && steps[3] && notes;
        android.widget.TextView state = Kit.header(list, getString(good ? R.string.check_ok : R.string.check_bad));
        ((android.widget.LinearLayout.LayoutParams) state.getLayoutParams()).topMargin = Ui.dp(this, 8);
        if (!good) state.setTextColor(Ui.warning);
        Kit.Group checks = Kit.group(list);
        View.OnClickListener setup = v -> go(SetupActivity.class);
        if (any) check(checks, on ? R.string.state_on : R.string.state_off, on, Home.ready(this) ? v -> restart() : setup);
        check(checks, R.string.check_log, log, steps[0] ? v -> restart() : setup);
        check(checks, R.string.perm_overlay, steps[1], setup);
        check(checks, R.string.perm_battery, steps[2], setup);
        check(checks, R.string.setup_native_title, steps[3], setup);
        check(checks, R.string.check_notif, notes, v -> startActivity(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName())));

        List<History.Entry> all = History.list(this);
        Kit.header(list, getString(R.string.history_title));
        Kit.Group last = Kit.group(list);
        last.setTag("history");
        for (History.Entry entry : all) {
            String when = (DateUtils.isToday(entry.time) ? DateFormat.getTimeFormat(this) : DateFormat.getDateFormat(this)).format(new Date(entry.time));
            Kit.Row row = last.row(entry.step.label(this)).detail(entry.error != null ? entry.error : Prefs.gestureLabel(this, entry.gesture)).value(when);
            if (entry.error != null) {
                row.lines(3);
                row.detail.setTextColor(Ui.error);
                View.OnClickListener right = PressActivity.right(this, entry.error);
                if (right != null) row.tap(right);
            }
        }
        if (all.isEmpty()) last.row(getString(R.string.history_empty)).tint(Ui.muted);
        else last.row(getString(R.string.history_clear)).tint(Ui.accent).tap(v -> {
            History.clear(this);
            refresh();
        });
        Kit.note(list, getString(R.string.history_intro));

        Kit.group(list, 24).row(getString(R.string.menu_diag)).icon(R.drawable.i_copy).tap(v -> Diagnostic.copy(this));
        Kit.note(list, getString(R.string.diag_help));
        if (Home.ready(this)) main(getString(R.string.listen_restart), v -> restart());
        else main(getString(R.string.setup_continue), setup);
    }

    private void check(Kit.Group group, int name, boolean good, View.OnClickListener fix) {
        Kit.Row row = group.row(getString(name)).lead(Kit.icon(this, good ? R.drawable.i_check : R.drawable.i_warn, good ? Ui.accent : Ui.warning), 24, 24);
        if (good) return;
        row.detail(getString(R.string.check_missing));
        row.detail.setTextColor(Ui.warning);
        row.more().tap(fix);
    }

    private void restart() {
        ListenService.restart(this, () -> {
            android.widget.Toast.makeText(this, R.string.report_restarted, android.widget.Toast.LENGTH_LONG).show();
            finish();
        });
    }

    @Override protected void onResume() {
        super.onResume();
        getSharedPreferences("settings", 0).registerOnSharedPreferenceChangeListener(news);
    }

    @Override protected void onPause() {
        getSharedPreferences("settings", 0).unregisterOnSharedPreferenceChangeListener(news);
        super.onPause();
    }
}
