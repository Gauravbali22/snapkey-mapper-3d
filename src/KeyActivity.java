package io.github.damienllado.snapkeymapper;

import android.content.Intent;
import android.os.Bundle;
import android.widget.TextView;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/** Which key opens things. While this page is in front the keys say here what the phone tells about them, and open nothing. */
public class KeyActivity extends PageActivity {
    private static final String[] USUAL = {Prefs.DEFAULT_PATTERN, "KEYCODE_VOLUME_UP", "KEYCODE_VOLUME_DOWN"};

    private final Map<String, String> tried = new LinkedHashMap<>();
    private final Map<String, Long> since = new HashMap<>();
    private final Set<String> onlyRelease = new HashSet<>();
    private final ListenService.Tester tester = this::tried;
    /** The listening was started only for this page. */
    private boolean trying;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        trying = state != null && state.getBoolean("trying");
    }

    @Override protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putBoolean("trying", trying);
    }

    @Override String heading() {
        return getString(R.string.key_title);
    }

    @Override protected void onResume() {
        super.onResume();
        ListenService.tester = tester;
        if (!ListenService.running && Home.ready(this)) {
            // Without a word in the settings: what was stopped by hand stays stopped.
            trying = Prefs.paused(this) || !Prefs.hasAnyTarget(this);
            startForegroundService(new Intent(this, ListenService.class));
        }
    }

    @Override protected void onPause() {
        // Only here: anywhere else the key must open what was chosen.
        if (ListenService.tester == tester) ListenService.tester = null;
        super.onPause();
    }

    /** However the page is left: what was stopped by hand must stay stopped. */
    @Override protected void onStop() {
        if (trying && !isChangingConfigurations()) {
            trying = false;
            // Unless it was really switched on meanwhile, by the tile or a notification.
            if (Prefs.paused(this) || !Prefs.hasAnyTarget(this)) stopService(new Intent(this, ListenService.class));
        }
        super.onStop();
    }

    @Override void fill() {
        String now = Prefs.pattern(this);
        TextView help = Kit.note(list, getString(R.string.key_help));
        help.setTag("key-help");
        Set<String> all = new LinkedHashSet<>(java.util.Arrays.asList(USUAL));
        all.add(now);
        all.addAll(tried.keySet());
        Kit.Group group = Kit.group(list, 16);
        for (String key : all) {
            boolean on = key.equals(now);
            String said = tried.get(key);
            Kit.Row row = IslandPageActivity.radio(group, Home.keyName(this, key), said != null ? said : on ? getString(R.string.key_unseen) : null, on, v -> {
                // Chosen again it would lose what the finder learnt about it.
                if (on) return;
                Keys.use(this, key);
                refresh();
            });
            row.setTag("key-" + key);
            if (row.detail != null && said != null) row.detail.setTextColor(Ui.accent);
        }
        if (now.startsWith("KEYCODE_VOLUME")) Kit.note(list, getString(R.string.key_both));
        if (onlyRelease.contains(now)) Kit.note(list, getString(R.string.key_release)).setTextColor(Ui.warning);
        Kit.group(list, 24).row(getString(R.string.finder_title)).icon(R.drawable.i_find).more().tap(v -> go(FinderActivity.class));
    }

    /** A key moved: says so at once, and how long it was held. */
    private void tried(String key, Keys.Edge edge, long now) {
        if (isDestroyed() || !front) return;
        if (edge.down) {
            if (since.containsKey(key)) return;
            since.put(key, edge.pressed > 0 && Math.abs(now - edge.pressed) < 2000 ? edge.pressed : now);
            tried.put(key, getString(R.string.key_down));
            onlyRelease.remove(key);
            if (key.equals(Prefs.pattern(this))) Keys.sawDown(this);
        } else {
            Long down = since.remove(key);
            long up = edge.time > 0 ? edge.time : now;
            if (down == null) {
                // Written twice, or a phone that only tells the release.
                if (tried.containsKey(key) && !onlyRelease.contains(key)) return;
                onlyRelease.add(key);
                down = edge.pressed > 0 && edge.pressed <= up ? edge.pressed : up;
            }
            tried.put(key, getString(R.string.key_up, String.format(getResources().getConfiguration().getLocales().get(0), "%.1f", Math.max(0, up - down) / 1000f)));
        }
        refresh();
    }
}
