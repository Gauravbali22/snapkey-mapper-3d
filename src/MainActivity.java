package io.github.damienllado.snapkeymapper;

import android.Manifest;
import android.app.AlertDialog;
import android.app.NotificationManager;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;
import java.lang.ref.WeakReference;
import java.util.Arrays;
import java.util.List;

/** Home: whether the key is being listened to, what each press does, and the island. Everything else is one page further. */
public class MainActivity extends PageActivity {
    static final String POWER = "power";
    private static final int IMPORTED = 4;
    private static WeakReference<MainActivity> shown = new WeakReference<>(null);

    private KeyView phone;
    private Runnable watching;
    /** Just refreshed by onResume: the window coming into focus has nothing to add. */
    private boolean fresh;
    private final Updater.Listener news = this::updated;
    private Updater.Phase drawn;
    /** The listening waits for an update that is about to close the app. */
    private boolean held;

    static boolean inFront() {
        MainActivity page = shown.get();
        return page != null && page.front;
    }

    @Override protected void onCreate(Bundle state) {
        // A page rebuilt by a rotation or a new theme must not obey again the tap that first opened it; a web link gives no order.
        if (state != null || Intent.ACTION_VIEW.equals(getIntent().getAction())) getIntent().replaceExtras((Bundle) null);
        super.onCreate(state);
        Island.forgetCapsule(this);
        if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED && state == null && android.os.Build.VERSION.SDK_INT >= 33) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 1);
        }
        Torch.watch(this);
        if (state != null) return;
        Fast.worker().post(() -> Home.tell(getApplicationContext()));
        if (!Home.ready(this)) startActivity(new Intent(this, SetupActivity.class));
        obey(getIntent());
        importLink(getIntent());
        if (Updater.justUpdated(this)) Toast.makeText(this, getString(R.string.upd_done, Updates.version(this)), Toast.LENGTH_LONG).show();
    }

    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        if (Intent.ACTION_VIEW.equals(intent.getAction())) intent.replaceExtras((Bundle) null);
        setIntent(intent);
        obey(intent);
        importLink(intent);
    }

    /** What a notification or the tile asked for, once. */
    private void obey(Intent intent) {
        String gesture = intent.getStringExtra("gesture");
        boolean restart = intent.getBooleanExtra("restart", false), island = intent.getBooleanExtra("island", false);
        intent.removeExtra("restart");
        intent.removeExtra("gesture");
        intent.removeExtra("island");
        if (!Home.ready(this)) return;
        if (restart) {
            if (deaf()) ListenService.restart(this, this::soon);
            else Home.listen(this);
        }
        if (island) go(IslandPageActivity.class);
        else if (gesture != null && Arrays.asList(Prefs.GESTURES).contains(gesture)) press(gesture);
    }

    private void press(String gesture) {
        startActivity(new Intent(this, PressActivity.class).putExtra(Chooser.PRESS, gesture));
    }

    // ---- the page

    @Override String heading() {
        return "SnapKey Mapper";
    }

    @Override View bar() {
        LinearLayout bar = new LinearLayout(this);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setMinimumHeight(Ui.dp(this, 72));
        bar.setPadding(Ui.dp(this, 20), Ui.dp(this, 12), Ui.dp(this, 8), Ui.dp(this, 8));
        TextView name = Ui.text(this, heading(), 28, Ui.ink);
        name.setTypeface(Ui.display);
        name.setAccessibilityHeading(true);
        name.setMaxLines(1);
        name.setAutoSizeTextTypeUniformWithConfiguration(16, 28, 1, android.util.TypedValue.COMPLEX_UNIT_SP);
        name.setGravity(Gravity.CENTER_VERTICAL);
        bar.addView(name, new LinearLayout.LayoutParams(0, Ui.dp(this, 48), 1));
        bar.addView(round(R.drawable.i_menu, getString(R.string.settings_title), v -> go(SettingsActivity.class)), new LinearLayout.LayoutParams(Ui.dp(this, 48), Ui.dp(this, 48)));
        return bar;
    }

    /** Running, but Android withholds the log. */
    private static boolean deaf() {
        return ListenService.running && ListenService.access == ListenService.NO_ACCESS;
    }

    @Override void fill() {
        boolean ready = Home.ready(this);
        if (!ready) {
            setup();
            return;
        }
        state();
        Updater.State update = Updater.state();
        drawn = update.phase;
        if (update.info != null) {
            Kit.Row row = Kit.group(list, 12).row(getString(R.string.upd_title)).icon(R.drawable.i_update).detail(Updates.text(this, update)).lines(3);
            row.setTag("update");
            row.detail.setTextColor(update.phase == Updater.Phase.FAILED ? Ui.error : Ui.accent);
            row.tap(v -> Updates.tap(this));
        }
        Kit.header(list, getString(R.string.presses));
        Kit.Group presses = Kit.group(list);
        for (String gesture : Prefs.GESTURES) presses.addView(row(gesture), new LinearLayout.LayoutParams(-1, -2));
        island();
        if (ListenService.running && ListenService.access != ListenService.HEARD) watch();
    }

    private void setup() {
        Kit.Group card = Kit.group(list, 8);
        TextView title = card.put(Ui.text(this, getString(R.string.setup_title), 22, Ui.ink), 20, 0);
        title.setTypeface(Ui.display);
        card.put(Ui.text(this, getString(R.string.setup_progress, Math.min(SetupActivity.TOTAL, SetupActivity.done(this) + 1), SetupActivity.TOTAL), 14, Ui.accent), 2, 0);
        card.put(Ui.body(this, getString(R.string.home_setup_text)), 8, 16);
        main(getString(R.string.setup_continue), v -> go(SetupActivity.class));
    }

    /** The phone with its key, what the app is doing, and the switch. */
    private void state() {
        foot.setVisibility(View.GONE);
        boolean on = ListenService.running, deaf = deaf(), any = Prefs.hasAnyTarget(this);
        Kit.Group group = Kit.group(list, 8);
        LinearLayout card = new LinearLayout(this);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setPadding(Ui.dp(this, 20), Ui.dp(this, 16), Ui.dp(this, 16), Ui.dp(this, 16));
        if (phone == null) phone = new KeyView(this);
        else if (phone.getParent() != null) ((ViewGroup) phone.getParent()).removeView(phone);
        phone.state(deaf ? KeyView.BLOCKED : on ? KeyView.LISTENING : KeyView.STOPPED);
        // To the left of the phone there is room for the light of the key.
        card.addView(phone, new LinearLayout.LayoutParams(Ui.dp(this, 96), Ui.dp(this, 132)));
        LinearLayout words = new LinearLayout(this);
        words.setOrientation(LinearLayout.VERTICAL);
        TextView now = Ui.text(this, getString(deaf ? R.string.state_deaf : on ? R.string.state_on : R.string.state_off), 22, deaf ? Ui.warning : Ui.ink);
        now.setTypeface(Ui.display);
        now.setTag("state");
        now.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        words.addView(now);
        TextView which = Ui.text(this, Home.keyName(this, Prefs.pattern(this)), 14, Ui.muted);
        which.setMaxLines(2);
        words.addView(which);
        Switch power = new Switch(this);
        Glass.Knob.dress(power);
        power.setTag(POWER);
        power.setChecked(on);
        power.setEnabled(on || any);
        power.setAlpha(on || any ? 1 : 0.4f);
        power.setContentDescription(getString(on ? R.string.btn_stop : R.string.btn_start));
        power.setOnCheckedChangeListener((v, wanted) -> power(wanted));
        LinearLayout.LayoutParams rest = new LinearLayout.LayoutParams(0, -2, 1);
        rest.setMarginStart(Ui.dp(this, 16));
        card.addView(words, rest);
        LinearLayout.LayoutParams end = new LinearLayout.LayoutParams(-2, -2);
        end.setMarginStart(Ui.dp(this, 12));
        card.addView(power, end);
        group.addView(card, new LinearLayout.LayoutParams(-1, -2));
        if (deaf) {
            Kit.Row why = group.row(getString(R.string.listen_restart)).icon(R.drawable.i_restart).tint(Ui.accent).detail(getString(R.string.log_denied)).lines(4);
            why.setTag("restart");
            why.tap(v -> ListenService.restart(this, this::soon));
        } else if (!getSystemService(NotificationManager.class).areNotificationsEnabled()) {
            // Without them nobody would say that the key has stopped working.
            group.row(getString(R.string.wiz_notif_title)).icon(R.drawable.i_warn).more().tap(v -> startActivity(
                    new Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, getPackageName())));
        }
    }

    private View row(String gesture) {
        List<Prefs.Step> chain = Prefs.chain(this, gesture);
        String wrong = PressActivity.lastError(this, gesture);
        Kit.Row row = new Kit.Row(this, Prefs.gestureLabel(this, gesture));
        row.lead(new Glass.Glyph(this, gesture, Ui.accent), Glass.Glyph.width(gesture), 24);
        row.detail(wrong != null ? wrong : chain.isEmpty() ? getString(R.string.press_empty) : Home.summary(this, chain));
        if (wrong != null) row.lines(3);
        row.detail.setTextColor(wrong != null ? Ui.error : chain.isEmpty() ? Ui.accent : Ui.muted);
        View icon = chain.isEmpty() ? Kit.icon(this, R.drawable.i_add, Ui.accent) : Ui.stepIcon(this, chain.get(0), 36);
        icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        if (chain.isEmpty()) row.end(icon, 24, 24);
        else row.end(icon, 36, 36);
        if (chain.isEmpty()) ((LinearLayout.LayoutParams) icon.getLayoutParams()).setMarginEnd(Ui.dp(this, 6));
        row.setTag("press-" + gesture);
        row.tap(v -> press(gesture));
        return row;
    }

    private void island() {
        int count = Island.count(this);
        Kit.Row row = Kit.group(list, 24).row(getString(R.string.island_title)).icon(R.drawable.i_island)
                .detail(count == 0 ? getString(R.string.island_empty) : getString(R.string.items_count, count));
        if (count > 0) row.end(IslandCard.mini(this), -1, 36);
        row.setTag("island");
        row.more().tap(v -> go(IslandPageActivity.class));
    }

    // ---- the state

    private void power(boolean on) {
        if (on == ListenService.running) return;
        if (on) {
            Home.listen(this);
        } else {
            Prefs.pause(this);
            stopService(new Intent(this, ListenService.class));
        }
        soon();
    }

    /** Waits for the log without building the page again: only a change does that. */
    private void watch() {
        int access = ListenService.access;
        if (watching != null) Fast.MAIN.removeCallbacks(watching);
        watching = new Runnable() {
            @Override public void run() {
                if (isDestroyed() || !front) return;
                if (ListenService.access != access || !ListenService.running) refresh();
                else if (access != ListenService.HEARD) Fast.MAIN.postDelayed(this, 700);
            }
        };
        Fast.MAIN.postDelayed(watching, 700);
    }

    private void soon() {
        Fast.MAIN.postDelayed(() -> {
            if (!isDestroyed() && front) refresh();
        }, 300);
    }

    /** The real key was pressed: its row lights up. */
    static void pressed(String gesture) {
        MainActivity page = shown.get();
        if (page == null || page.isDestroyed() || !page.front) return;
        View row = page.list.findViewWithTag("press-" + gesture);
        if (row != null) {
            row.setPressed(true);
            Fast.MAIN.postDelayed(() -> row.setPressed(false), 400);
        }
        Fast.MAIN.postDelayed(() -> {
            if (!page.isDestroyed() && page.front) page.refresh();
        }, 700);
    }

    private void updated(Updater.State now) {
        if (held && front && !Updates.busy(now)) {
            // It is over and this is still the same app: back to listening.
            held = false;
            if (Home.ready(this) && !ListenService.running) {
                Home.listenIfReady(this);
                soon();
            }
        }
        if (now.phase != drawn && (now.info != null || drawn != null && list.findViewWithTag("update") != null)) {
            refresh();
            return;
        }
        Kit.Row row = list.findViewWithTag("update");
        if (row != null) row.detail.setText(Updates.text(this, now));
    }

    // ---- coming and going

    /** An "Add to my key" link of the website: asks which press gets the shortcut, then opens it in the library. */
    private void importLink(Intent intent) {
        if (!Intent.ACTION_VIEW.equals(intent.getAction()) || intent.getData() == null) return;
        String id = Share.linkRecipe(intent.getDataString());
        setIntent(new Intent(this, MainActivity.class));
        Recipes.Recipe recipe = id == null || id.isEmpty() ? null : Recipes.find(this, id);
        if (recipe == null) {
            new AlertDialog.Builder(this).setMessage(id == null ? R.string.share_invalid : R.string.share_newer)
                    .setPositiveButton(android.R.string.ok, null).show();
            return;
        }
        String[] rows = new String[Prefs.GESTURES.length];
        for (int i = 0; i < rows.length; i++) {
            List<Prefs.Step> chain = Prefs.chain(this, Prefs.GESTURES[i]);
            rows[i] = Prefs.gestureLabel(this, Prefs.GESTURES[i]) + ": " + (chain.isEmpty() ? getString(R.string.target_none) : Home.summary(this, chain));
        }
        new AlertDialog.Builder(this).setTitle(getString(R.string.import_title) + ": " + recipe.title).setItems(rows, (d, which) ->
                startActivityForResult(new Intent(this, RecipeActivity.class).putExtra("recipe", recipe.id).putExtra("replace", true)
                        .putExtra(Chooser.PRESS, Prefs.GESTURES[which]).putExtra(Chooser.PLACE, 1), IMPORTED)).setNegativeButton(android.R.string.cancel, null).show();
    }

    @Override public void onWindowFocusChanged(boolean focus) {
        super.onWindowFocusChanged(focus);
        if (focus && !fresh) refresh();
        fresh = false;
    }

    @Override protected void onResume() {
        shown = new WeakReference<>(this);
        Keys.forgetSwap(this);
        fresh = true;
        super.onResume();
        Timed.check(this, false);
        Updates.seen(this);
        // An update closes the app in a moment: not the time to ask for the log.
        held = Updater.resume(this);
        if (!held) {
            ListenService.askAgain(this, this::soon);
            if (Home.ready(this) && !ListenService.running) {
                Home.listenIfReady(this);
                soon();
            }
        }
        if (checkSelfPermission(Manifest.permission.READ_LOGS) == PackageManager.PERMISSION_GRANTED && ListenService.running && !deaf()) {
            getSystemService(NotificationManager.class).cancel(2);
        }
        Updater.listen(news);
        if (Updates.auto(this)) Updater.check(this, false);
    }

    @Override protected void onPause() {
        Updater.forget(news);
        super.onPause();
    }

    @Override protected void onActivityResult(int code, int result, Intent data) {
        if (code == IMPORTED) Home.listenIfReady(this);
    }
}
