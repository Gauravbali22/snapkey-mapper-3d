package io.github.damienllado.snapkeymapper;

import android.Manifest;
import android.content.pm.PackageManager;
import android.text.TextUtils;
import android.widget.Toast;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** For a key that is not in the list: records what the phone writes while it is pressed, and keeps the line picked. */
public class FinderActivity extends PageActivity {
    private static final Pattern HINT = Pattern.compile("key|snap|button|gpio|trigger|shortcut|quick|hotkey", Pattern.CASE_INSENSITIVE);
    private static final int MOST = 3000, SHOWN = 60;
    /** A recording forgotten would go on reading everything the phone writes. */
    private static final long LONGEST = 120_000, AWAY = 60_000;

    private final List<String> captured = new ArrayList<>();
    private java.lang.Process log;
    private boolean all, done;
    private final Runnable end = this::stop;

    @Override String heading() {
        return getString(R.string.finder_title);
    }

    @Override void fill() {
        String[] steps = getResources().getStringArray(R.array.steps_finder);
        Kit.Group how = Kit.group(list, 8);
        for (int i = 0; i < steps.length; i++) {
            android.widget.TextView number = Ui.text(this, String.valueOf(i + 1), 14, Ui.accent);
            number.setTypeface(Ui.display);
            number.setGravity(android.view.Gravity.CENTER);
            number.setBackground(Ui.shape(this, Ui.soft, 12, 0));
            Kit.Row row = how.row(Ui.brand(steps[i])).lead(number, 24, 24);
            row.title.setTypeface(android.graphics.Typeface.DEFAULT);
        }
        if (done) results();
        main(getString(log == null ? R.string.capture_start : R.string.capture_stop), v -> {
            if (log == null) start();
            else stop();
        });
    }

    /** The lines about keys, the same one only once. */
    private void results() {
        Map<String, String> found = new LinkedHashMap<>();
        synchronized (captured) {
            for (String line : captured) {
                int text = line.indexOf("): ");
                // Nothing written, nothing to pick.
                if (text < 0 || line.substring(text + 3).trim().isEmpty()) continue;
                String key = Keys.suggestion(line);
                // An empty key would be in every line.
                if (!key.isEmpty() && (all || HINT.matcher(line).find())) found.putIfAbsent(key, line);
            }
        }
        Kit.header(list, getString(R.string.finder_tap_hint));
        Kit.Group group = Kit.group(list);
        String now = Prefs.pattern(this);
        int left = SHOWN;
        for (Map.Entry<String, String> one : found.entrySet()) {
            if (left-- == 0) break;
            String key = one.getKey(), line = one.getValue();
            Kit.Row row = group.row(key).detail(line.substring(Math.max(0, line.indexOf("): ") + 3)).trim()).lines(2);
            row.title.setMaxLines(2);
            row.title.setEllipsize(TextUtils.TruncateAt.END);
            row.detail.setTypeface(Ui.mono);
            row.detail.setTextSize(12);
            if (key.equals(now)) row.end(Kit.icon(this, R.drawable.i_check, Ui.accent), 24, 24);
            row.tap(v -> pick(line, key));
        }
        if (found.isEmpty()) group.row(getString(R.string.toast_no_lines)).tint(Ui.muted);
        group.row(getString(R.string.finder_all)).toggle(all, on -> {
            all = on;
            refresh();
        });
    }

    private void pick(String line, String key) {
        String now = Prefs.pattern(this);
        if (key.equals(now)) {
            finish();
            return;
        }
        // A tap must not silently replace a key that works.
        new android.app.AlertDialog.Builder(this).setTitle(R.string.finder_replace_title)
                .setMessage(getString(R.string.finder_replace_text, Home.keyName(this, now), Home.keyName(this, key)))
                .setPositiveButton(R.string.finder_replace, (d, w) -> {
                    if (Home.accept(this, captured, key)) finish();
                }).setNegativeButton(android.R.string.cancel, null).show();
    }

    private void start() {
        if (checkSelfPermission(Manifest.permission.READ_LOGS) != PackageManager.PERMISSION_GRANTED) {
            Toast.makeText(this, R.string.finder_need_log, Toast.LENGTH_LONG).show();
            go(SetupActivity.class);
            return;
        }
        synchronized (captured) {
            captured.clear();
        }
        try {
            log = Prefs.readLog(line -> {
                synchronized (captured) {
                    captured.add(line);
                    if (captured.size() > MOST) captured.remove(0);
                }
            }, null);
        } catch (IOException e) {
            Toast.makeText(this, getString(R.string.toast_cannot_read, e.getMessage()), Toast.LENGTH_LONG).show();
            return;
        }
        done = false;
        Fast.MAIN.postDelayed(end, LONGEST);
        refresh();
    }

    private void stop() {
        Fast.MAIN.removeCallbacks(end);
        if (log == null) return;
        log.destroy();
        log = null;
        done = true;
        if (!isDestroyed()) refresh();
    }

    @Override protected void onStart() {
        super.onStart();
        if (log == null) return;
        Fast.MAIN.removeCallbacks(end);
        Fast.MAIN.postDelayed(end, LONGEST);
    }

    /** The key may well open its own app in front of this page: what it writes then is what is wanted. */
    @Override protected void onStop() {
        super.onStop();
        if (log == null) return;
        Fast.MAIN.removeCallbacks(end);
        Fast.MAIN.postDelayed(end, AWAY);
    }

    @Override protected void onDestroy() {
        Fast.MAIN.removeCallbacks(end);
        if (log != null) log.destroy();
        log = null;
        super.onDestroy();
    }
}
