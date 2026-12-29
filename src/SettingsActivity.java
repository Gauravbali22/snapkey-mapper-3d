package io.github.damienllado.snapkeymapper;

import android.app.AlertDialog;
import android.content.Intent;
import android.widget.TextView;
import android.widget.Toast;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.Predicate;

/** Everything that is set once: the key, the look, the updates, the help. */
public class SettingsActivity extends PageActivity {
    private static final int SAVE = 1, LOAD = 2;
    private Kit.Row update;
    private final Updater.Listener listener = this::updated;

    @Override String heading() {
        return getString(R.string.settings_title);
    }

    @Override void fill() {
        Kit.header(list, getString(R.string.sec_key));
        Kit.Group key = Kit.group(list);
        key.row(getString(R.string.key_title)).icon(R.drawable.i_key).value(Home.keyName(this, Prefs.pattern(this))).more().tap(v -> go(KeyActivity.class));
        presses(key, R.string.buzz_title, R.drawable.i_buzz, g -> Prefs.buzz(this, g), (g, on) -> Prefs.buzz(this, g, on));
        presses(key, R.string.unlock_title, R.drawable.i_lock, g -> Prefs.unlockFirst(this, g), (g, on) -> Prefs.unlockFirst(this, g, on));
        Kit.note(list, getString(R.string.unlock_help));

        Kit.header(list, getString(R.string.sec_look));
        Kit.Group look = Kit.group(list);
        look.row(getString(R.string.theme_title)).icon(R.drawable.i_auto);
        Kit.Segment theme = new Kit.Segment(this, new String[]{getString(R.string.theme_auto), getString(R.string.theme_day), getString(R.string.theme_night)}, false, this::theme);
        theme.only(java.util.Arrays.asList(Home.THEMES).indexOf(Home.theme(this)));
        theme.setTag("theme");
        attach(look, theme);
        String language = "";
        for (String[] one : Lang.ALL) if (one[0].equals(Lang.current(this))) language = one[2];
        look.row(getString(R.string.lang_title)).icon(R.drawable.i_lang).value(language).more().tap(v -> language());

        Kit.header(list, getString(R.string.sec_data));
        Kit.Group data = Kit.group(list);
        update = data.row(getString(R.string.upd_title)).icon(R.drawable.i_update).detail(Updates.text(this, Updater.state())).lines(3);
        update.setTag("update");
        update.tap(v -> Updates.tap(this));
        data.row(getString(R.string.upd_auto)).icon(R.drawable.i_auto_update).detail(getString(R.string.upd_auto_help)).lines(3)
                .toggle(Updates.auto(this), on -> Updates.auto(this, on));
        data.row(getString(R.string.backup_save)).icon(R.drawable.i_save).detail(getString(R.string.backup_save_help)).tap(v -> save());
        data.row(getString(R.string.backup_load)).icon(R.drawable.i_load).tap(v -> load());

        Kit.header(list, getString(R.string.sec_help));
        Kit.Group help = Kit.group(list);
        help.row(getString(R.string.report_entry)).icon(R.drawable.i_help).more().tap(v -> go(ReportActivity.class));
        help.row(getString(R.string.about_title)).icon(R.drawable.i_info).more().tap(v -> go(AboutActivity.class));
    }

    /** One choice for each press, side by side. */
    private void presses(Kit.Group group, int name, int icon, Predicate<String> read, BiConsumer<String, Boolean> write) {
        group.row(getString(name)).icon(icon);
        String[] names = new String[Prefs.GESTURES.length];
        for (int i = 0; i < names.length; i++) names[i] = Prefs.gestureLabel(this, Prefs.GESTURES[i]);
        Kit.Segment[] bar = new Kit.Segment[1];
        bar[0] = new Kit.Segment(this, names, true, i -> {
            boolean on = !read.test(Prefs.GESTURES[i]);
            write.accept(Prefs.GESTURES[i], on);
            bar[0].on(i, on);
        });
        for (int i = 0; i < names.length; i++) bar[0].on(i, read.test(Prefs.GESTURES[i]));
        bar[0].setTag(getResources().getResourceEntryName(name));
        attach(group, bar[0]);
    }

    /** Belongs to the row above it: no line between them. */
    private void attach(Kit.Group group, Kit.Segment bar) {
        group.put(bar, 0, 8);
    }

    private void theme(int index) {
        String theme = Home.THEMES[index];
        if (theme.equals(Home.theme(this))) return;
        Home.theme(this, theme);
        recreate();
    }

    private void language() {
        String[] names = new String[Lang.ALL.length];
        int now = -1;
        for (int i = 0; i < names.length; i++) {
            names[i] = Lang.ALL[i][2];
            if (Lang.ALL[i][0].equals(Lang.current(this))) now = i;
        }
        new AlertDialog.Builder(this).setTitle(R.string.lang_title).setSingleChoiceItems(names, now, (d, which) -> {
            d.dismiss();
            Lang.set(this, Lang.ALL[which][0]);
            recreate();
        }).setNegativeButton(android.R.string.cancel, null).show();
    }

    // ---- updates

    private void updated(Updater.State now) {
        if (update == null || isDestroyed()) return;
        TextView line = update.detail;
        line.setText(Updates.text(this, now));
        line.setTextColor(now.phase == Updater.Phase.FAILED ? Ui.error : now.phase == Updater.Phase.AVAILABLE ? Ui.accent : Ui.muted);
    }

    @Override protected void onResume() {
        super.onResume();
        Updater.resume(this);
        Updater.listen(listener);
    }

    @Override protected void onPause() {
        Updater.forget(listener);
        super.onPause();
    }

    // ---- a copy of everything chosen

    private void save() {
        try {
            startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                    .setType("application/json").putExtra(Intent.EXTRA_TITLE, Backup.NAME), SAVE);
        } catch (RuntimeException none) {
            failed(none);
        }
    }

    private void load() {
        try {
            // Some file managers do not know what a json is.
            startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"), LOAD);
        } catch (RuntimeException none) {
            failed(none);
        }
    }

    private void failed(Exception e) {
        String why = e.getMessage();
        Toast.makeText(this, getString(R.string.toast_failed, why == null ? e.getClass().getSimpleName() : why), Toast.LENGTH_LONG).show();
    }

    @Override protected void onActivityResult(int code, int result, Intent data) {
        if (result != RESULT_OK || data == null || data.getData() == null) return;
        if (code == SAVE) {
            try (OutputStream out = getContentResolver().openOutputStream(data.getData(), "wt")) {
                out.write(Backup.write(this).getBytes(StandardCharsets.UTF_8));
                Toast.makeText(this, R.string.backup_saved, Toast.LENGTH_SHORT).show();
            } catch (IOException | RuntimeException e) {
                failed(e);
            }
        } else if (code == LOAD) {
            String text;
            try (InputStream in = getContentResolver().openInputStream(data.getData())) {
                text = Backup.read(in);
            } catch (IOException | RuntimeException e) {
                failed(e);
                return;
            }
            restore(text);
        }
    }

    void restore(String text) {
        Map<String, Object> all = Backup.parse(text);
        if (all == null) {
            new AlertDialog.Builder(this).setMessage(Backup.newer(text) ? R.string.backup_newer : R.string.backup_bad).setPositiveButton(android.R.string.ok, null).show();
            return;
        }
        new AlertDialog.Builder(this).setMessage(R.string.backup_confirm).setPositiveButton(R.string.backup_use, (d, w) -> {
            Backup.restore(this, all);
            Home.tell(this);
            Home.listenIfReady(this);
            Toast.makeText(this, R.string.backup_loaded, Toast.LENGTH_SHORT).show();
            recreate();
        }).setNegativeButton(android.R.string.cancel, null).show();
    }
}
