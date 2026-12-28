package io.github.damienllado.snapkeymapper;

import android.Manifest;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.NotificationManager;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.Bundle;
import android.text.TextUtils;
import android.text.format.DateFormat;
import android.text.format.DateUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.view.Window;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;
import java.lang.ref.WeakReference;
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

/**
 * Home: the scene with the button that starts and stops, and one coloured tile per press. A tile opens the drawer where
 * its action is chosen; everything else is in the menu drawer.
 */
public class MainActivity extends Activity {
    static final String POWER = "power", HOLD = "hold-time", KEYS = "keys";
    private static final String[] GESTURES = Prefs.GESTURES;
    /** From BUBBLE on: which bubble was being filled. */
    private static final int PICKED = 3, IMPORTED = 4, BUBBLE = 100;

    private static WeakReference<MainActivity> shown = new WeakReference<>(null);

    private final Glass.Tile[] tiles = new Glass.Tile[GESTURES.length];
    private TextView words, which;
    private String said = "";
    private KeyView phone;
    private Glass.Button power;
    private View stage, setupCard, grid;
    private LinearLayout last, island;
    private Sheet sheet;
    private String sheetName = "";
    private Runnable watching;

    @Override protected void attachBaseContext(Context base) {
        super.attachBaseContext(Lang.wrap(base));
    }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        // A page rebuilt by a rotation or a new theme must not obey again the tap that first opened it; a web link gives no order.
        if (state != null || Intent.ACTION_VIEW.equals(getIntent().getAction())) getIntent().replaceExtras((Bundle) null);
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 1);
        }
        restoreGesture();
        boolean asked = showGesture(getIntent());
        LinearLayout root = Ui.page(this);
        root.addView(topBar());
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        int side = Ui.dp(this, 16);
        content.setPadding(side, Ui.dp(this, 4), side, Ui.dp(this, 28));
        scene(content);
        setup(content);
        grid(content);
        island = new LinearLayout(this);
        island.setClipChildren(false);
        Ui.add(content, island, 12);
        last = new LinearLayout(this);
        last.setOrientation(LinearLayout.VERTICAL);
        Ui.add(content, last, 12);
        ScrollView scroll = new ScrollView(this);
        scroll.addView(content);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        setContentView(root);
        Ui.barsAppearance(this);
        Torch.watch(this);
        if (SetupActivity.done(this) < SetupActivity.TOTAL) {
            // Not again when only the theme or the language has changed.
            if (state == null) startActivity(new Intent(this, SetupActivity.class));
        } else if (getIntent().getBooleanExtra("restart", false)) startListening();
        if (state == null) importLink(getIntent());
        String open = state != null ? state.getString("sheet", "") : getIntent().getBooleanExtra("island", false) ? "island" : asked ? "gesture" : "";
        boolean ready = SetupActivity.done(this) == SetupActivity.TOTAL;
        if (open.equals("menu")) root.post(this::openMenu);
        else if (open.equals("gesture") && ready) root.post(this::openGesture);
        else if (open.equals("island") && ready) root.post(this::openIsland);
        else if (open.equals("key") && ready) root.post(this::openKey);
    }

    @Override protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        if (sheet != null && sheet.isShowing()) state.putString("sheet", sheetName);
    }

    @Override protected void onDestroy() {
        if (sheet != null) sheet.close();
        super.onDestroy();
    }

    // ---- the page

    private View topBar() {
        LinearLayout bar = new LinearLayout(this);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(Ui.dp(this, 16), Ui.dp(this, 8), Ui.dp(this, 14), Ui.dp(this, 8));
        TextView name = Ui.text(this, "SnapKey Mapper", 20, Ui.ink);
        name.setTypeface(Ui.display);
        name.setGravity(Gravity.CENTER_VERTICAL);
        name.setMaxLines(1);
        name.setAutoSizeTextTypeUniformWithConfiguration(12, 20, 1, TypedValue.COMPLEX_UNIT_SP);
        Drawable logo = getDrawable(R.mipmap.ic_launcher);
        logo.setBounds(0, 0, Ui.dp(this, 34), Ui.dp(this, 34));
        name.setCompoundDrawables(logo, null, null, null);
        name.setCompoundDrawablePadding(Ui.dp(this, 9));
        bar.addView(name, new LinearLayout.LayoutParams(0, Ui.dp(this, 40), 1));
        String theme = Home.theme(this);
        bar.addView(round(Home.themeIcon(theme), getString(Home.themeName(theme)), Ui.pane, v -> Home.nextTheme(this)), around());
        bar.addView(round(R.drawable.i_menu, getString(R.string.menu), Ui.pane, v -> openMenu()), around());
        return bar;
    }

    private Glass.Button round(int icon, String name, int color, View.OnClickListener action) {
        Glass.Button button = new Glass.Button(this, color, 23);
        button.icon(icon, 22, Ui.ink);
        button.setContentDescription(name);
        button.setOnClickListener(action);
        return button;
    }

    private LinearLayout.LayoutParams around() {
        LinearLayout.LayoutParams size = new LinearLayout.LayoutParams(Ui.dp(this, 46), Ui.dp(this, 46));
        size.leftMargin = Ui.dp(this, 10);
        return size;
    }

    /** The phone with its key, what the app is doing, and the button that starts and stops it. */
    private void scene(LinearLayout content) {
        LinearLayout card = Ui.card(this);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setPadding(Ui.dp(this, 4), Ui.dp(this, 18), Ui.dp(this, 18), Ui.dp(this, 18));
        phone = new KeyView(this);
        card.addView(phone, new LinearLayout.LayoutParams(Ui.dp(this, 124), Ui.dp(this, 172)));
        LinearLayout side = new LinearLayout(this);
        side.setOrientation(LinearLayout.VERTICAL);
        words = Ui.text(this, "", 21, Ui.ink);
        words.setTypeface(Ui.display);
        words.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        side.addView(words);
        which = Ui.text(this, "", 14, Ui.muted);
        Ui.add(side, which, 4);
        power = new Glass.Button(this, Glass.PRIMARY, 16);
        power.setTag(POWER);
        power.setTextSize(15);
        power.setTypeface(Ui.display);
        power.setGravity(Gravity.CENTER);
        power.setMinHeight(Ui.dp(this, 48));
        power.setPadding(Ui.dp(this, 10), Ui.dp(this, 4), Ui.dp(this, 10), Ui.dp(this, 4));
        power.setOnClickListener(v -> power());
        Ui.add(side, power, 16);
        LinearLayout.LayoutParams rest = new LinearLayout.LayoutParams(0, -2, 1);
        rest.leftMargin = Ui.dp(this, 18);
        card.addView(side, rest);
        stage = Ui.add(content, card, 4);
    }

    private void setup(LinearLayout content) {
        LinearLayout card = Ui.card(this);
        card.addView(Ui.title(this, getString(R.string.home_setup_title)));
        Ui.add(card, Ui.body(this, getString(R.string.home_setup_text)), 4);
        Ui.add(card, Ui.button(this, getString(R.string.setup_continue), true, v -> startActivity(new Intent(this, SetupActivity.class))), 14);
        setupCard = Ui.add(content, card, 4);
    }

    private void grid(LinearLayout content) {
        LinearLayout all = new LinearLayout(this);
        all.setOrientation(LinearLayout.VERTICAL);
        all.setClipChildren(false);
        for (int row = 0; row < 2; row++) {
            LinearLayout line = new LinearLayout(this);
            line.setClipChildren(false);
            for (int n = row * 2; n < row * 2 + 2; n++) {
                String gesture = GESTURES[n];
                Glass.Tile tile = new Glass.Tile(this, Ui.pane, 26);
                tile.setPadding(Ui.dp(this, 16), Ui.dp(this, 14), Ui.dp(this, 14), Ui.dp(this, 12));
                tile.setTag("tile-" + gesture);
                tile.setOnClickListener(v -> {
                    Prefs.gesture(this, gesture);
                    openGesture();
                });
                tiles[n] = tile;
                tile.setMinimumHeight(Ui.dp(this, 122));
                LinearLayout.LayoutParams size = new LinearLayout.LayoutParams(0, -1, 1);
                if (n % 2 == 1) size.leftMargin = Ui.dp(this, 12);
                line.addView(tile, size);
            }
            Ui.add(all, line, row == 0 ? 0 : 12);
        }
        grid = Ui.add(content, all, 14);
    }

    private void fillTile(int index) {
        String gesture = GESTURES[index];
        Glass.Tile tile = tiles[index];
        List<Prefs.Step> chain = Prefs.chain(this, gesture);
        tile.removeAllViews();
        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.addView(new Glass.Glyph(this, gesture, Ui.accent), new LinearLayout.LayoutParams(0, Ui.dp(this, 40), 1));
        ImageView icon;
        if (chain.isEmpty()) {
            icon = icon(R.drawable.i_add, Ui.muted);
            int p = Ui.dp(this, 10);
            icon.setPadding(p, p, p, p);
            icon.setBackground(Ui.shape(this, Ui.soft, 12, Ui.line));
        } else {
            icon = Ui.stepIcon(this, chain.get(0), 40);
        }
        icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        top.addView(icon, new LinearLayout.LayoutParams(Ui.dp(this, 40), Ui.dp(this, 40)));
        tile.addView(top, new LinearLayout.LayoutParams(-1, -2));
        View gap = new View(this);
        tile.addView(gap, new LinearLayout.LayoutParams(1, 0, 1));
        TextView name = Ui.text(this, Prefs.gestureLabel(this, gesture), 19, Ui.ink);
        name.setTypeface(Ui.display);
        name.setMaxLines(1);
        tile.addView(name);
        TextView does = Ui.text(this, summary(chain), 13, Ui.muted);
        does.setMaxLines(2);
        does.setEllipsize(TextUtils.TruncateAt.END);
        tile.addView(does);
        tile.setContentDescription(Prefs.gestureLabel(this, gesture) + ": " + summary(chain));
    }

    private String summary(List<Prefs.Step> chain) {
        if (chain.isEmpty()) return getString(R.string.target_none);
        StringBuilder all = new StringBuilder();
        for (Prefs.Step step : chain) all.append(all.length() > 0 ? " + " : "").append(step.label(this));
        return all.toString();
    }

    /** Snap Island: what its bubbles hold, at a glance. */
    private void fillIsland() {
        island.removeAllViews();
        Glass.Tile card = new Glass.Tile(this, Ui.pane, 26);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setPadding(Ui.dp(this, 16), Ui.dp(this, 13), Ui.dp(this, 14), Ui.dp(this, 13));
        TextView name = Ui.text(this, "Snap Island", 17, Ui.ink);
        name.setTypeface(Ui.display);
        card.addView(name, new LinearLayout.LayoutParams(0, -2, 1));
        int count = Island.count(this), shown = Math.min(count, 5);
        for (int i = 0; i < shown; i++) {
            LinearLayout.LayoutParams size = new LinearLayout.LayoutParams(Ui.dp(this, 32), Ui.dp(this, 32));
            size.leftMargin = Ui.dp(this, 6);
            card.addView(disc(Prefs.chain(this, Island.slot(i)), 32), size);
        }
        card.addView(icon(R.drawable.i_next, Ui.muted), new LinearLayout.LayoutParams(Ui.dp(this, 26), Ui.dp(this, 22)));
        card.setContentDescription("Snap Island");
        card.setOnClickListener(v -> openIsland());
        island.addView(card, new LinearLayout.LayoutParams(-1, -2));
    }

    /** The icon of an action, or a plus on an empty circle. */
    private ImageView disc(List<Prefs.Step> chain, int size) {
        ImageView icon;
        if (chain.isEmpty()) {
            icon = icon(R.drawable.i_add, Ui.muted);
            int p = Ui.dp(this, size * 0.26f);
            icon.setPadding(p, p, p, p);
            icon.setBackground(Ui.shape(this, Ui.soft, size * 0.3f, Ui.line));
        } else {
            icon = Ui.stepIcon(this, chain.get(0), size);
        }
        icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        return icon;
    }

    /** The last press, and the way to the others. */
    private void fillLast() {
        last.removeAllViews();
        List<History.Entry> all = History.list(this);
        LinearLayout card = Ui.card(this);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setPadding(Ui.dp(this, 14), Ui.dp(this, 10), Ui.dp(this, 12), Ui.dp(this, 10));
        ImageView clock = icon(R.drawable.i_history, Ui.accent);
        card.addView(clock, new LinearLayout.LayoutParams(Ui.dp(this, 24), Ui.dp(this, 24)));
        LinearLayout text = new LinearLayout(this);
        text.setOrientation(LinearLayout.VERTICAL);
        TextView title = Ui.text(this, getString(R.string.history_title), 15, Ui.ink);
        title.setTypeface(Ui.display);
        text.addView(title);
        String now = getString(R.string.history_empty);
        boolean failed = false;
        if (!all.isEmpty()) {
            History.Entry entry = all.get(0);
            failed = entry.error != null;
            now = (DateUtils.isToday(entry.time) ? DateFormat.getTimeFormat(this) : DateFormat.getDateFormat(this)).format(new Date(entry.time))
                    + "  " + Prefs.gestureLabel(this, entry.gesture) + ", " + (failed ? entry.error : entry.step.label(this));
        }
        TextView line = Ui.text(this, now, 13, failed ? (Ui.night ? 0xFFFFB3B3 : 0xFFB3261E) : Ui.muted);
        line.setMaxLines(2);
        line.setEllipsize(TextUtils.TruncateAt.END);
        text.addView(line);
        LinearLayout.LayoutParams wide = new LinearLayout.LayoutParams(0, -2, 1);
        wide.leftMargin = Ui.dp(this, 12);
        card.addView(text, wide);
        card.addView(icon(R.drawable.i_next, Ui.muted), new LinearLayout.LayoutParams(Ui.dp(this, 22), Ui.dp(this, 22)));
        card.setOnClickListener(v -> startActivity(new Intent(this, HistoryActivity.class)));
        last.addView(card, new LinearLayout.LayoutParams(-1, -2));
    }

    private ImageView icon(int drawable, int color) {
        ImageView view = new ImageView(this);
        view.setImageResource(drawable);
        view.setColorFilter(color);
        return view;
    }

    // ---- the state

    /** Running, but Android withholds the log. */
    private static boolean deaf() {
        return ListenService.running && ListenService.access == ListenService.NO_ACCESS;
    }

    private void refresh() {
        int done = SetupActivity.done(this), total = SetupActivity.TOTAL;
        boolean on = ListenService.running, ready = done == total, target = Prefs.hasAnyTarget(this);
        say(deaf() ? getString(R.string.log_denied) : on ? getString(R.string.state_listening)
                : Prefs.paused(this) ? getString(R.string.state_paused)
                : !ready ? getString(R.string.state_setup, done, total)
                : target ? getString(R.string.notif_stopped_title) : getString(R.string.state_choose));
        phone.state(deaf() ? KeyView.BLOCKED : on ? KeyView.LISTENING : KeyView.STOPPED);
        // The bubbles may have been dragged to the other side.
        phone.invalidate();
        which.setText(Ui.brand(keyName(Prefs.pattern(this))));
        which.setVisibility(deaf() ? View.GONE : View.VISIBLE);
        String action = getString(deaf() ? R.string.listen_restart : on ? R.string.btn_stop : R.string.btn_start);
        // Starting is the one thing to do; stopping stays quiet.
        boolean quiet = on && !deaf();
        power.color(quiet ? Ui.night ? 0x33FFFFFF : 0xBFFFFFFF : deaf() ? Glass.ORANGE : Glass.PRIMARY);
        power.setTextColor(quiet ? Ui.ink : 0xFFFFFFFF);
        power.setText(action);
        power.setContentDescription(action);
        power.setVisibility(on || target ? View.VISIBLE : View.GONE);
        setupCard.setVisibility(ready ? View.GONE : View.VISIBLE);
        for (View view : new View[]{stage, grid, island, last}) view.setVisibility(ready ? View.VISIBLE : View.GONE);
        for (int i = 0; i < tiles.length; i++) fillTile(i);
        fillIsland();
        fillLast();
        if (on && ListenService.access != ListenService.HEARD) watch();
    }

    private void say(String text) {
        text = Ui.brand(text);
        if (text.equals(said)) return;
        boolean first = said.isEmpty();
        said = text;
        words.setText(text);
        words.setTextSize(text.length() > 60 ? 15 : 21);
        if (first || !words.isShown() || !ValueAnimator.areAnimatorsEnabled()) return;
        words.setAlpha(0);
        words.animate().alpha(1).setDuration(220).start();
    }

    /** Waits for the log without building the page again: only a change does that. */
    private void watch() {
        int access = ListenService.access;
        if (watching != null) Fast.MAIN.removeCallbacks(watching);
        watching = new Runnable() {
            @Override public void run() {
                if (isDestroyed() || !hasWindowFocus()) return;
                if (ListenService.access != access || !ListenService.running) refresh();
                else if (access != ListenService.HEARD) Fast.MAIN.postDelayed(this, 700);
            }
        };
        Fast.MAIN.postDelayed(watching, 700);
    }

    private void soon() {
        Fast.MAIN.postDelayed(() -> {
            if (!isDestroyed()) refresh();
        }, 300);
    }

    private void power() {
        if (deaf()) {
            ListenService.restart(this, this::soon);
            return;
        }
        if (ListenService.running) {
            Prefs.pause(this);
            stopService(new Intent(this, ListenService.class));
        } else {
            startListening();
        }
        soon();
    }

    /** The real key was pressed: its tile goes down by itself. */
    static void pressed(String gesture) {
        MainActivity page = shown.get();
        if (page == null || page.isDestroyed()) return;
        int index = Arrays.asList(GESTURES).indexOf(gesture);
        if (index >= 0) page.tiles[index].pop();
        page.soon();
    }

    // ---- the drawer of one press

    private void openGesture() {
        show("gesture", this::fillGesture);
    }

    private void show(String name, Sheet.Content content) {
        if (sheet != null) sheet.close();
        sheetName = name;
        sheet = new Sheet(this, content);
        sheet.setOnDismissListener(d -> {
            if (!isDestroyed()) refresh();
        });
        sheet.show();
    }

    private void changed() {
        refresh();
        if (sheet != null && sheet.isShowing()) sheet.refresh();
    }

    private void fillGesture(LinearLayout list) {
        String gesture = Prefs.gesture(this);
        List<Prefs.Step> chain = Prefs.chain(this, gesture);

        LinearLayout head = new LinearLayout(this);
        head.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout badge = new LinearLayout(this);
        badge.setGravity(Gravity.CENTER);
        badge.setBackground(Ui.shape(this, Ui.soft, 14, Ui.line));
        float wide = Glass.Glyph.width(gesture);
        badge.addView(new Glass.Glyph(this, gesture, Ui.accent), new LinearLayout.LayoutParams(Ui.dp(this, wide), Ui.dp(this, 44)));
        head.addView(badge, new LinearLayout.LayoutParams(Ui.dp(this, 62), Ui.dp(this, 46)));
        LinearLayout names = new LinearLayout(this);
        names.setOrientation(LinearLayout.VERTICAL);
        TextView title = Ui.text(this, Prefs.gestureLabel(this, gesture), 25, Ui.ink);
        title.setTypeface(Ui.display);
        names.addView(title);
        names.addView(Ui.text(this, getString(R.string.target_title), 14, Ui.muted));
        LinearLayout.LayoutParams rest = new LinearLayout.LayoutParams(0, -2, 1);
        rest.leftMargin = Ui.dp(this, 14);
        head.addView(names, rest);
        list.addView(head);

        steps(list, gesture, chain);
        if (gesture.equals("long") && Prefs.nativeLongPress(this)) {
            TextView warning = Ui.body(this, getString(R.string.native_long_used));
            warning.setTextColor(Ui.night ? 0xFFFFC98A : 0xFF9A4A05);
            Ui.add(list, warning, 10);
        }

        if (Island.opensWith(this, gesture)) {
            Ui.add(list, Ui.button(this, getString(R.string.island_edit), true, v -> openIsland()), 12);
        }
        LinearLayout ways = new LinearLayout(this);
        ways.addView(way(R.drawable.i_library, getString(R.string.library_title),
                v -> startActivityForResult(new Intent(this, LibraryActivity.class), PICKED)), column(0));
        ways.addView(way(R.drawable.i_apps, getString(R.string.app_choose),
                v -> startActivityForResult(new Intent(this, AppPickerActivity.class), PICKED)), column(1));
        Ui.add(list, ways, 16);
        LinearLayout others = new LinearLayout(this);
        others.addView(way(R.drawable.i_island, "Snap Island", v -> {
            Prefs.setChain(this, gesture, islandStep());
            listenIfReady();
            openIsland();
        }), column(0));
        others.addView(way(R.drawable.i_link, getString(R.string.target_link_enter), v -> enterLink(1)), column(1));
        Ui.add(list, others, 10);

        boolean more = !chain.isEmpty() && chain.size() < Prefs.MAX_STEPS && chain.get(chain.size() - 1).builtIn();
        if (more) {
            Ui.add(list, Ui.button(this, getString(R.string.step_add), false, v -> addStep()), 12);
            Ui.add(list, Ui.body(this, getString(R.string.step_add_help)), 6);
        }
        if (!chain.isEmpty()) {
            LinearLayout two = new LinearLayout(this);
            two.addView(Ui.button(this, getString(R.string.target_test), true, v -> {
                String failed = History.run(this, gesture, false);
                if (failed != null) Toast.makeText(this, getString(R.string.toast_cannot_open, failed), Toast.LENGTH_LONG).show();
            }), new LinearLayout.LayoutParams(0, -2, 1.35f));
            LinearLayout.LayoutParams second = new LinearLayout.LayoutParams(0, -2, 1);
            second.leftMargin = Ui.dp(this, 10);
            two.addView(Ui.button(this, getString(R.string.target_clear), false, v -> {
                Prefs.clearTarget(this);
                changed();
            }), second);
            Ui.add(list, two, 12);
        }
        if (gesture.equals("long")) hold(list);
        toggle(list, R.string.buzz_title, R.string.buzz_help, Prefs.buzz(this, gesture), on -> Prefs.buzz(this, gesture, on));
        toggle(list, R.string.unlock_title, R.string.unlock_help, Prefs.unlockFirst(this, gesture), on -> Prefs.unlockFirst(this, gesture, on));
        LinearLayout copy = new LinearLayout(this);
        copy.setOrientation(LinearLayout.VERTICAL);
        if (!chain.isEmpty()) row(copy, R.drawable.i_copy, getString(R.string.share_copy), null, v -> copyShortcut());
        row(copy, R.drawable.i_paste, getString(R.string.share_paste), null, v -> pasteShortcut());
        Ui.add(list, copy, 14);
    }

    private LinearLayout.LayoutParams column(int index) {
        LinearLayout.LayoutParams size = new LinearLayout.LayoutParams(0, -1, 1);
        if (index > 0) size.leftMargin = Ui.dp(this, 10);
        return size;
    }

    private View way(int icon, String name, View.OnClickListener action) {
        Glass.Tile tile = new Glass.Tile(this, Ui.night ? 0x24FFFFFF : 0xA6FFFFFF, 20);
        tile.setGravity(Gravity.CENTER);
        tile.setMinimumHeight(Ui.dp(this, 88));
        tile.setPadding(Ui.dp(this, 6), Ui.dp(this, 10), Ui.dp(this, 6), Ui.dp(this, 8));
        tile.addView(icon(icon, Ui.accent), new LinearLayout.LayoutParams(Ui.dp(this, 26), Ui.dp(this, 26)));
        TextView label = Ui.text(this, name, 14, Ui.ink);
        label.setTypeface(Ui.display);
        label.setGravity(Gravity.CENTER);
        label.setMaxLines(2);
        label.setEllipsize(TextUtils.TruncateAt.END);
        Ui.add(tile, label, 6);
        tile.setContentDescription(name);
        tile.setOnClickListener(action);
        return tile;
    }

    private void steps(LinearLayout list, String gesture, List<Prefs.Step> chain) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackground(Ui.shape(this, Ui.soft, 20, Ui.line));
        box.setPadding(Ui.dp(this, 14), Ui.dp(this, 12), Ui.dp(this, 8), Ui.dp(this, 12));
        if (chain.isEmpty()) box.addView(Ui.text(this, getString(R.string.target_none), 16, Ui.muted));
        for (int i = 0; i < chain.size(); i++) {
            int number = i + 1;
            Prefs.Step step = chain.get(i);
            LinearLayout row = new LinearLayout(this);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.addView(Ui.stepIcon(this, step, 44), new LinearLayout.LayoutParams(Ui.dp(this, 44), Ui.dp(this, 44)));
            TextView name = Ui.text(this, (chain.size() > 1 ? number + ". " : "") + step.label(this), 16, Ui.ink);
            name.setMaxLines(2);
            name.setEllipsize(TextUtils.TruncateAt.END);
            LinearLayout.LayoutParams wide = new LinearLayout.LayoutParams(0, -2, 1);
            wide.leftMargin = Ui.dp(this, 12);
            row.addView(name, wide);
            if (chain.size() > 1) {
                ImageView remove = icon(R.drawable.i_close, Ui.muted);
                int p = Ui.dp(this, 11);
                remove.setPadding(p, p, p, p);
                remove.setContentDescription(getString(R.string.step_remove));
                remove.setOnClickListener(v -> {
                    Prefs.removeStep(this, gesture, number);
                    changed();
                });
                row.addView(remove, new LinearLayout.LayoutParams(Ui.dp(this, 44), Ui.dp(this, 44)));
            }
            Ui.add(box, row, i == 0 ? 0 : 8);
        }
        Ui.add(list, box, 16);
    }

    /** How long is long: the person decides. */
    private void hold(LinearLayout list) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setTag(HOLD);
        TextView title = Ui.text(this, "", 16, Ui.ink);
        title.setTypeface(Ui.display);
        box.addView(title);
        SeekBar bar = new SeekBar(this);
        bar.setMinimumHeight(Ui.dp(this, 48));
        bar.setPadding(Ui.dp(this, 20), Ui.dp(this, 8), Ui.dp(this, 20), Ui.dp(this, 8));
        Glass.Knob.dress(bar);
        bar.setMax((Keys.HOLD_MAX - Keys.HOLD_MIN) / Keys.HOLD_STEP);
        bar.setProgress((Keys.holdMs(this) - Keys.HOLD_MIN) / Keys.HOLD_STEP);
        holdTitle(title, bar);
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar seek, int progress, boolean byHand) {
                Keys.holdMs(MainActivity.this, Keys.HOLD_MIN + progress * Keys.HOLD_STEP);
                holdTitle(title, bar);
                if (byHand) seek.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
            }

            @Override public void onStartTrackingTouch(SeekBar seek) {
            }

            @Override public void onStopTrackingTouch(SeekBar seek) {
            }
        });
        box.addView(bar, new LinearLayout.LayoutParams(-1, -2));
        box.addView(Ui.body(this, getString(R.string.hold_help)));
        Ui.add(list, box, 18);
    }

    private void holdTitle(TextView title, SeekBar bar) {
        title.setText(getString(R.string.hold_title, String.format(getResources().getConfiguration().getLocales().get(0), "%.1f", Keys.holdMs(this) / 1000f)));
        bar.setContentDescription(title.getText());
    }

    private void toggle(LinearLayout list, int title, int help, boolean value, Consumer<Boolean> save) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout text = new LinearLayout(this);
        text.setOrientation(LinearLayout.VERTICAL);
        TextView name = Ui.text(this, getString(title), 16, Ui.ink);
        name.setTypeface(Ui.display);
        text.addView(name);
        Ui.add(text, Ui.body(this, getString(help)), 2);
        row.addView(text, new LinearLayout.LayoutParams(0, -2, 1));
        Switch knob = new Switch(this);
        Glass.Knob.dress(knob);
        knob.setChecked(value);
        knob.setContentDescription(getString(title));
        knob.setOnCheckedChangeListener((view, on) -> save.accept(on));
        LinearLayout.LayoutParams end = new LinearLayout.LayoutParams(-2, -2);
        end.leftMargin = Ui.dp(this, 14);
        row.addView(knob, end);
        text.setOnClickListener(v -> knob.toggle());
        Ui.add(list, row, 18);
    }

    // ---- the menu drawer

    private void openMenu() {
        show("menu", this::fillMenu);
    }

    private void fillMenu(LinearLayout list) {
        TextView title = Ui.text(this, getString(R.string.menu), 25, Ui.ink);
        title.setTypeface(Ui.display);
        list.addView(title);
        String theme = Home.theme(this), language = "";
        for (String[] one : Lang.ALL) if (one[0].equals(Lang.current(this))) language = one[2];
        LinearLayout first = new LinearLayout(this);
        first.setOrientation(LinearLayout.VERTICAL);
        row(first, Home.themeIcon(theme), getString(Home.themeName(theme)), null, v -> Home.nextTheme(this));
        row(first, R.drawable.i_key, getString(R.string.key_title), keyName(Prefs.pattern(this)), v -> openKey());
        row(first, R.drawable.i_island, "Snap Island", getString(R.string.island_help), v -> openIsland());
        row(first, R.drawable.i_lang, getString(R.string.lang_title), language, v -> chooseLanguage());
        row(first, R.drawable.i_setup, getString(R.string.setup_title), null, v -> startActivity(new Intent(this, SetupActivity.class)));
        row(first, R.drawable.i_restart, getString(R.string.listen_restart), getString(R.string.listen_restart_help), v -> {
            if (SetupActivity.done(this) == SetupActivity.TOTAL) ListenService.restart(this, this::soon);
            sheet.dismiss();
        });
        Ui.add(list, first, 10);
        LinearLayout second = new LinearLayout(this);
        second.setOrientation(LinearLayout.VERTICAL);
        row(second, R.drawable.i_bug, getString(R.string.report_entry), null, v -> startActivity(new Intent(this, ReportActivity.class)));
        row(second, R.drawable.i_copy, getString(R.string.menu_diag), null, v -> Diagnostic.copy(this));
        row(second, R.drawable.i_help, getString(R.string.menu_help), null, v -> web(getString(R.string.help_url)));
        row(second, R.drawable.i_heart, getString(R.string.menu_support), null, v -> web("https://github.com/sponsors/Damien-llado"));
        Ui.add(list, second, 14);
    }

    private void web(String address) {
        Ui.open(this, new Intent(Intent.ACTION_VIEW, Uri.parse(address)));
    }

    private void row(LinearLayout list, int icon, String name, String detail, View.OnClickListener action) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(Ui.dp(this, 54));
        row.setPadding(0, Ui.dp(this, 6), 0, Ui.dp(this, 6));
        Ui.ripple(row, Ui.shape(this, 0, 14, 0));
        ImageView image = icon(icon, Ui.accent);
        int p = Ui.dp(this, 9);
        image.setPadding(p, p, p, p);
        image.setBackground(Ui.shape(this, Ui.night ? 0x33FFFFFF : 0x9EFFFFFF, 13, 0));
        row.addView(image, new LinearLayout.LayoutParams(Ui.dp(this, 40), Ui.dp(this, 40)));
        LinearLayout text = new LinearLayout(this);
        text.setOrientation(LinearLayout.VERTICAL);
        text.addView(Ui.text(this, name, 16, Ui.ink));
        if (detail != null && !detail.isEmpty()) text.addView(Ui.text(this, detail, 13, Ui.muted));
        LinearLayout.LayoutParams wide = new LinearLayout.LayoutParams(0, -2, 1);
        wide.leftMargin = Ui.dp(this, 14);
        row.addView(text, wide);
        row.setOnClickListener(action);
        list.addView(row, new LinearLayout.LayoutParams(-1, -2));
    }

    // ---- the drawer of the bubbles

    private static List<Prefs.Step> islandStep() {
        return Collections.singletonList(new Prefs.Step(false, Island.LINK));
    }

    private void openIsland() {
        show("island", this::fillIslandSheet);
    }

    private TextView head(LinearLayout list, String title, String help) {
        TextView name = Ui.text(this, title, 25, Ui.ink);
        name.setTypeface(Ui.display);
        list.addView(name);
        TextView text = Ui.body(this, help);
        Ui.add(list, text, 4);
        return text;
    }

    private void label(LinearLayout list, String text) {
        TextView name = Ui.text(this, text, 16, Ui.ink);
        name.setTypeface(Ui.display);
        Ui.add(list, name, 18);
    }

    private void fillIslandSheet(LinearLayout list) {
        head(list, "Snap Island", getString(R.string.island_help));
        int count = Island.count(this);

        label(list, getString(R.string.island_count));
        LinearLayout numbers = new LinearLayout(this);
        for (int n = Island.MIN; n <= Island.MAX; n++) {
            int chosen = n;
            Glass.Button number = new Glass.Button(this, n == count ? Glass.PRIMARY : Ui.soft, 22);
            number.setText(String.valueOf(n));
            number.setTextSize(17);
            number.setTypeface(Ui.display);
            number.setGravity(Gravity.CENTER);
            number.setTextColor(n == count ? 0xFFFFFFFF : Ui.ink);
            number.setSelected(n == count);
            number.setOnClickListener(v -> {
                Island.count(this, chosen);
                changed();
            });
            LinearLayout.LayoutParams size = new LinearLayout.LayoutParams(0, Ui.dp(this, 46), 1);
            if (n > Island.MIN) size.leftMargin = Ui.dp(this, 7);
            numbers.addView(number, size);
        }
        Ui.add(list, numbers, 8);

        LinearLayout line = null;
        for (int i = 0; i < (count + 3) / 4 * 4; i++) {
            if (i % 4 == 0) {
                line = new LinearLayout(this);
                Ui.add(list, line, i == 0 ? 16 : 10);
            }
            line.addView(i < count ? slot(i) : new View(this), new LinearLayout.LayoutParams(0, -2, 1));
        }

        label(list, getString(R.string.island_on));
        LinearLayout presses = new LinearLayout(this);
        for (int i = 0; i < GESTURES.length; i++) {
            String gesture = GESTURES[i];
            boolean on = Island.opensWith(this, gesture);
            Glass.Tile press = new Glass.Tile(this, on ? Glass.PRIMARY : Ui.soft, 18);
            press.setGravity(Gravity.CENTER);
            press.setPadding(Ui.dp(this, 4), Ui.dp(this, 6), Ui.dp(this, 4), Ui.dp(this, 8));
            press.addView(new Glass.Glyph(this, gesture, on ? 0xFFFFFFFF : Ui.accent), new LinearLayout.LayoutParams(Ui.dp(this, Glass.Glyph.width(gesture)), Ui.dp(this, 22)));
            TextView name = Ui.text(this, Prefs.gestureLabel(this, gesture), 13, on ? 0xFFFFFFFF : Ui.ink);
            name.setTypeface(Ui.display);
            name.setMaxLines(1);
            name.setEllipsize(TextUtils.TruncateAt.END);
            press.addView(name, new LinearLayout.LayoutParams(-2, -2));
            press.setTag("opens-" + gesture);
            press.setSelected(on);
            press.setContentDescription(Prefs.gestureLabel(this, gesture));
            press.setOnClickListener(v -> opensWith(gesture, on));
            LinearLayout.LayoutParams size = new LinearLayout.LayoutParams(0, Ui.dp(this, 60), 1);
            if (i > 0) size.leftMargin = Ui.dp(this, 8);
            presses.addView(press, size);
        }
        Ui.add(list, presses, 8);
        Ui.add(list, Ui.button(this, getString(R.string.target_test), true, v -> Island.open(this, false)), 18);
        Ui.add(list, Ui.body(this, getString(R.string.island_move)), 8);
    }

    private void opensWith(String gesture, boolean on) {
        List<Prefs.Step> now = Prefs.chain(this, gesture);
        if (!on && !now.isEmpty()) {
            new AlertDialog.Builder(this).setMessage(getString(R.string.share_confirm, Prefs.gestureLabel(this, gesture)) + " Snap Island\n\n" + summary(now))
                    .setPositiveButton(android.R.string.ok, (d, w) -> {
                        Prefs.setChain(this, gesture, islandStep());
                        changed();
                    }).setNegativeButton(android.R.string.cancel, null).show();
            return;
        }
        List<Prefs.Step> rest = new java.util.ArrayList<>(now);
        rest.removeIf(step -> !step.app && Island.LINK.equals(step.value));
        Prefs.setChain(this, gesture, on ? rest : islandStep());
        listenIfReady();
        changed();
    }

    private View slot(int index) {
        List<Prefs.Step> chain = Prefs.chain(this, Island.slot(index));
        LinearLayout all = new LinearLayout(this);
        all.setOrientation(LinearLayout.VERTICAL);
        all.setGravity(Gravity.CENTER_HORIZONTAL);
        all.setTag("bubble-" + index);
        all.addView(disc(chain, 54), new LinearLayout.LayoutParams(Ui.dp(this, 54), Ui.dp(this, 54)));
        String now = chain.isEmpty() ? String.valueOf(index + 1) : chain.get(0).label(this);
        TextView name = Ui.text(this, now, 12, chain.isEmpty() ? Ui.muted : Ui.ink);
        name.setGravity(Gravity.CENTER);
        name.setPadding(Ui.dp(this, 3), 0, Ui.dp(this, 3), 0);
        name.setMaxLines(2);
        name.setEllipsize(TextUtils.TruncateAt.END);
        Ui.add(all, name, 4);
        all.setContentDescription((index + 1) + ": " + (chain.isEmpty() ? getString(R.string.target_none) : now));
        all.setOnClickListener(v -> {
            String[] ways = new String[chain.isEmpty() ? 3 : 4];
            ways[0] = getString(R.string.app_choose);
            ways[1] = getString(R.string.library_title);
            ways[2] = getString(R.string.target_link_enter);
            if (!chain.isEmpty()) ways[3] = getString(R.string.target_clear);
            new AlertDialog.Builder(this).setItems(ways, (d, which) -> {
                if (which == 3) {
                    Prefs.setChain(this, Island.slot(index), Collections.emptyList());
                    changed();
                    return;
                }
                borrowGesture(Island.slot(index));
                if (which == 2) enterLink(1);
                else startActivityForResult(new Intent(this, which == 0 ? AppPickerActivity.class : LibraryActivity.class), BUBBLE + index);
            }).show();
        });
        return all;
    }

    /** The pages that choose something write it on the press being shown: for a while, that is the bubble. */
    private void borrowGesture(String slot) {
        SharedPreferences settings = getSharedPreferences("settings", 0);
        if (!Island.isSlot(Prefs.gesture(this))) settings.edit().putString("gesture_before", Prefs.gesture(this)).apply();
        Prefs.gesture(this, slot);
    }

    private void restoreGesture() {
        if (Island.isSlot(Prefs.gesture(this))) Prefs.gesture(this, getSharedPreferences("settings", 0).getString("gesture_before", GESTURES[0]));
    }

    // ---- the drawer of the key

    private static final String[] USUAL = {Prefs.DEFAULT_PATTERN, "KEYCODE_VOLUME_UP", "KEYCODE_VOLUME_DOWN"};

    /** What the keys did while this drawer is open: name of the key, and what to say about it. */
    private final Map<String, String> tried = new LinkedHashMap<>();
    private final Map<String, Long> since = new HashMap<>();
    private final Set<String> onlyRelease = new HashSet<>();

    private String keyName(String key) {
        if (key.equals(Prefs.DEFAULT_PATTERN)) return "Snap Key";
        if (key.equals("KEYCODE_VOLUME_UP")) return getString(R.string.key_volume_up);
        if (key.equals("KEYCODE_VOLUME_DOWN")) return getString(R.string.key_volume_down);
        return key.replace("KEYCODE_", "").replace('_', ' ');
    }

    private void openKey() {
        tried.clear();
        since.clear();
        onlyRelease.clear();
        boolean stopped = !ListenService.running && Prefs.paused(this);
        if (!ListenService.running) startListening();
        show("key", this::fillKey);
        listenToKeys(true);
        sheet.setOnDismissListener(d -> {
            listenToKeys(false);
            if (isDestroyed()) return;
            if (stopped) {
                Prefs.pause(this);
                stopService(new Intent(this, ListenService.class));
            }
            refresh();
        });
    }

    private final ListenService.Tester tester = this::tried;

    /** Only while the drawer is in front: anywhere else the key must open what was chosen. */
    private void listenToKeys(boolean on) {
        if (on) ListenService.tester = tester;
        else if (ListenService.tester == tester) ListenService.tester = null;
    }

    @Override protected void onPause() {
        listenToKeys(false);
        super.onPause();
    }

    /** A key moved: says so at once, and how long it was held. */
    private void tried(String key, Keys.Edge edge, long now) {
        if (isDestroyed() || sheet == null || !sheet.isShowing()) return;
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
        sheet.refresh();
    }

    private void fillKey(LinearLayout list) {
        head(list, getString(R.string.key_title), getString(R.string.key_help));
        String used = Prefs.pattern(this);
        Set<String> keys = new LinkedHashSet<>(Arrays.asList(USUAL));
        keys.add(used);
        keys.addAll(tried.keySet());
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setTag(KEYS);
        for (String key : keys) {
            boolean on = key.equals(used), held = since.containsKey(key);
            Glass.Tile row = new Glass.Tile(this, held ? Glass.alpha(Glass.GREEN, 0.6f) : on ? Glass.alpha(Glass.GREEN, Ui.night ? 0.34f : 0.3f) : Ui.soft, 20);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(Ui.dp(this, 16), Ui.dp(this, 10), Ui.dp(this, 14), Ui.dp(this, 10));
            row.setMinimumHeight(Ui.dp(this, 62));
            LinearLayout text = new LinearLayout(this);
            text.setOrientation(LinearLayout.VERTICAL);
            TextView name = Ui.text(this, keyName(key), 17, Ui.ink);
            name.setTypeface(Ui.display);
            text.addView(name);
            String did = tried.get(key);
            text.addView(Ui.text(this, did == null ? getString(R.string.key_unseen) : did, 13, Ui.muted));
            row.addView(text, new LinearLayout.LayoutParams(0, -2, 1));
            if (on) row.addView(icon(R.drawable.ic_check, Ui.accent), new LinearLayout.LayoutParams(Ui.dp(this, 26), Ui.dp(this, 26)));
            row.setSelected(on);
            row.setTag(key);
            row.setContentDescription(Ui.brand(keyName(key)) + ". " + (did == null ? getString(R.string.key_unseen) : did));
            row.setOnClickListener(v -> {
                if (!key.equals(Prefs.pattern(this))) Keys.use(this, key);
                changed();
            });
            Ui.add(box, row, box.getChildCount() == 0 ? 0 : 8);
        }
        Ui.add(list, box, 16);
        if (deaf()) Ui.add(list, Ui.body(this, getString(R.string.log_denied)), 12);
        if (onlyRelease.contains(used)) Ui.add(list, Ui.body(this, getString(R.string.key_release)), 12);
        if (!used.equals(Prefs.DEFAULT_PATTERN)) Ui.add(list, Ui.body(this, getString(R.string.key_both)), 12);
        LinearLayout more = new LinearLayout(this);
        more.setOrientation(LinearLayout.VERTICAL);
        row(more, R.drawable.i_find, getString(R.string.finder_title), null, v -> startActivity(new Intent(this, FinderActivity.class)));
        Ui.add(list, more, 12);
    }

    private void chooseLanguage() {
        String[] names = new String[Lang.ALL.length];
        for (int i = 0; i < names.length; i++) names[i] = Lang.ALL[i][1] + "   " + Lang.ALL[i][2];
        new AlertDialog.Builder(this).setTitle(R.string.lang_title).setItems(names, (d, which) -> {
            Lang.set(this, Lang.ALL[which][0]);
            recreate();
        }).show();
    }

    // ---- what a press does

    private void addStep() {
        int next = Prefs.chain(this, Prefs.gesture(this)).size() + 1;
        String[] ways = {getString(R.string.library_open), getString(R.string.app_choose), getString(R.string.target_link_enter)};
        new AlertDialog.Builder(this).setTitle(R.string.step_add).setItems(ways, (d, which) -> {
            Prefs.slot = next;
            if (which == 0) startActivityForResult(new Intent(this, LibraryActivity.class), PICKED);
            else if (which == 1) startActivityForResult(new Intent(this, AppPickerActivity.class), PICKED);
            else enterLink(next);
        }).show();
    }

    /** An app or a link ends the series: whatever was kept after it goes. */
    private void trimChain() {
        String gesture = Prefs.gesture(this);
        Prefs.setChain(this, gesture, Prefs.chain(this, gesture));
    }

    private FrameLayout boxed(View view) {
        FrameLayout box = new FrameLayout(this);
        int p = Ui.dp(this, 20);
        box.setPadding(p, Ui.dp(this, 8), p, 0);
        box.addView(view);
        return box;
    }

    private void enterLink(int step) {
        Prefs.slot = step;
        String gesture = Prefs.gesture(this);
        EditText field = Ui.field(this, Prefs.link(this), "https://…");
        new AlertDialog.Builder(this).setTitle(R.string.target_link_enter).setMessage(R.string.target_link_help).setView(boxed(field))
                .setPositiveButton(android.R.string.ok, (d, w) -> {
                    String link = field.getText().toString().trim();
                    if (link.startsWith(Actions.SCHEME) && !Actions.known(link)) {
                        Toast.makeText(this, R.string.err_invalid_intent, Toast.LENGTH_LONG).show();
                        return;
                    }
                    Prefs.slot = step;
                    Prefs.gesture(this, gesture);
                    Prefs.save(this, link, Prefs.pattern(this));
                    Prefs.targetType(this, "link");
                    trimChain();
                    listenIfReady();
                    changed();
                }).setNegativeButton(android.R.string.cancel, null).setOnDismissListener(d -> {
                    Prefs.slot = 1;
                    restoreGesture();
                }).show();
    }

    private void copyShortcut() {
        List<Prefs.Step> steps = Prefs.chain(this, Prefs.gesture(this));
        if (steps.isEmpty()) {
            Toast.makeText(this, R.string.share_nothing, Toast.LENGTH_SHORT).show();
            return;
        }
        getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("shortcut", Share.export(steps)));
        Toast.makeText(this, R.string.share_copied, Toast.LENGTH_LONG).show();
    }

    private void pasteShortcut() {
        ClipData clip = getSystemService(ClipboardManager.class).getPrimaryClip();
        String text = clip != null && clip.getItemCount() > 0 ? String.valueOf(clip.getItemAt(0).coerceToText(this)) : "";
        EditText field = Ui.field(this, text.contains("SKM") ? text.trim() : "", "SKM1 …");
        field.setSingleLine(false);
        new AlertDialog.Builder(this).setTitle(R.string.share_paste).setMessage(R.string.share_paste_help).setView(boxed(field))
                .setPositiveButton(android.R.string.ok, (d, w) -> confirmShortcut(field.getText().toString()))
                .setNegativeButton(android.R.string.cancel, null).show();
    }

    /** Shows what the pasted shortcut does before it replaces the press; a refused one says why. */
    private void confirmShortcut(String text) {
        List<Prefs.Step> steps;
        try {
            steps = Share.parse(this, text);
        } catch (IllegalArgumentException e) {
            new AlertDialog.Builder(this).setMessage(e.getMessage()).setPositiveButton(android.R.string.ok, null).show();
            return;
        }
        StringBuilder list = new StringBuilder();
        for (int i = 0; i < steps.size(); i++) {
            Prefs.Step step = steps.get(i);
            list.append(i + 1).append(". ").append(step.label(this));
            if (!step.app && !step.builtIn() && !step.label(this).equals(step.value)) {
                list.append("\n    ").append(step.value.length() > 120 ? step.value.substring(0, 120) + "…" : step.value);
            }
            list.append('\n');
        }
        String gesture = Prefs.gesture(this);
        new AlertDialog.Builder(this).setMessage(getString(R.string.share_confirm, Prefs.gestureLabel(this, gesture)) + "\n\n" + list + "\n" + getString(R.string.share_trust))
                .setPositiveButton(R.string.share_use, (d, w) -> {
                    Prefs.setChain(this, gesture, steps);
                    listenIfReady();
                    changed();
                }).setNegativeButton(android.R.string.cancel, null).show();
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
        String[] rows = new String[GESTURES.length];
        for (int i = 0; i < rows.length; i++) rows[i] = Prefs.gestureLabel(this, GESTURES[i]) + ": " + summary(Prefs.chain(this, GESTURES[i]));
        new AlertDialog.Builder(this).setTitle(getString(R.string.import_title) + ": " + recipe.title).setItems(rows, (d, which) -> {
            Prefs.gesture(this, GESTURES[which]);
            startActivityForResult(new Intent(this, RecipeActivity.class).putExtra("recipe", recipe.id).putExtra("replace", true), IMPORTED);
        }).setNegativeButton(android.R.string.cancel, null).show();
    }

    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        if (Intent.ACTION_VIEW.equals(intent.getAction())) intent.replaceExtras((Bundle) null);
        setIntent(intent);
        importLink(intent);
        boolean ready = SetupActivity.done(this) == SetupActivity.TOTAL;
        restoreGesture();
        if (intent.getBooleanExtra("island", false) && ready) openIsland();
        else if (showGesture(intent) && ready) openGesture();
        if (intent.getBooleanExtra("restart", false) && ready) startListening();
    }

    /** True when the intent asks for a press (a failure notification): it becomes the one shown. */
    private boolean showGesture(Intent intent) {
        String gesture = intent.getStringExtra("gesture");
        if (gesture == null || !Arrays.asList(GESTURES).contains(gesture)) return false;
        Prefs.gesture(this, gesture);
        return true;
    }

    @Override public void onWindowFocusChanged(boolean focus) {
        super.onWindowFocusChanged(focus);
        if (focus) refresh();
    }

    @Override protected void onResume() {
        super.onResume();
        shown = new WeakReference<>(this);
        if (checkSelfPermission(Manifest.permission.READ_LOGS) == PackageManager.PERMISSION_GRANTED) {
            getSystemService(NotificationManager.class).cancel(2);
        }
        Prefs.slot = 1;
        restoreGesture();
        Keys.forgetSwap(this);
        Timed.check(this, false);
        listenIfReady();
        refresh();
        if (sheet != null && sheet.isShowing() && sheetName.equals("key")) {
            sheet.refresh();
            listenToKeys(true);
        }
    }

    @Override protected void onActivityResult(int code, int result, Intent data) {
        if (code == PICKED || code >= BUBBLE) {
            trimChain();
            restoreGesture();
            changed();
        }
        if (code == IMPORTED) changed();
    }

    private void listenIfReady() {
        if (SetupActivity.done(this) == SetupActivity.TOTAL && Prefs.hasAnyTarget(this) && !ListenService.running && !Prefs.paused(this)) startListening();
    }

    private void startListening() {
        startForegroundService(new Intent(this, ListenService.class));
        Prefs.active(this, true);
        soon();
    }
}
