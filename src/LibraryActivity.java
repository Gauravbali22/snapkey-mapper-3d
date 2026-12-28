package io.github.damienllado.snapkeymapper;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.Typeface;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** The ready shortcuts: a grid of apps, each with its shortcuts in a drawer; a search shows the shortcuts themselves. */
public class LibraryActivity extends Activity {
    private static final int COLUMNS = 3;
    private LinearLayout list;
    private Sheet sheet;

    @Override protected void attachBaseContext(Context base) {
        super.attachBaseContext(Lang.wrap(base));
    }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout root = Ui.page(this);
        int side = Ui.dp(this, 16);
        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.VERTICAL);
        head.setPadding(side, Ui.dp(this, 12), side, Ui.dp(this, 10));
        head.addView(Ui.title(this, getString(R.string.library_title)));
        EditText search = Ui.field(this, "", getString(R.string.library_search));
        search.setTypeface(Typeface.DEFAULT);
        search.setSingleLine();
        search.setId(1);
        Ui.add(head, search, 10);
        root.addView(head);
        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(side, Ui.dp(this, 4), side, Ui.dp(this, 32));
        ScrollView scroll = new ScrollView(this);
        scroll.setClipToPadding(false);
        scroll.addView(list);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        setContentView(root);
        Ui.barsAppearance(this);
        root.setFocusableInTouchMode(true); // the search field must not open the keyboard by itself
        root.requestFocus();
        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override public void afterTextChanged(Editable s) {
                show(s.toString().trim().toLowerCase(Locale.ROOT));
            }
        });
        show("");
    }

    @Override protected void onDestroy() {
        if (sheet != null) sheet.close();
        super.onDestroy();
    }

    /** What this phone can do comes first: its own actions, then the apps it has, then the others. */
    private List<Recipes.App> apps() {
        List<Recipes.App> own = new ArrayList<>(), rest = new ArrayList<>();
        for (Recipes.App app : Recipes.load(this)) {
            if (app.id.equals("actions")) own.add(0, app);
            else (app.system ? own : rest).add(app);
        }
        own.addAll(rest);
        return own;
    }

    private void show(String query) {
        list.removeAllViews();
        if (query.isEmpty()) {
            LinearLayout line = null;
            List<Recipes.App> all = apps();
            for (int i = 0; i < all.size(); i++) {
                if (i % COLUMNS == 0) {
                    line = new LinearLayout(this);
                    line.setClipChildren(false);
                    Ui.add(list, line, i == 0 ? 0 : 10);
                }
                line.addView(tile(all.get(i)), column(i % COLUMNS));
            }
            for (int i = all.size(); i % COLUMNS != 0; i++) line.addView(new View(this), column(i % COLUMNS));
            return;
        }
        boolean any = false;
        for (Recipes.App app : apps()) {
            boolean whole = app.name.toLowerCase(Locale.ROOT).contains(query);
            for (Recipes.Recipe recipe : app.recipes) {
                if (!allowed(recipe)) continue;
                if (!whole && !recipe.title.toLowerCase(Locale.ROOT).contains(query) && !recipe.desc.toLowerCase(Locale.ROOT).contains(query)) continue;
                LinearLayout card = Ui.card(this);
                card.setPadding(Ui.dp(this, 12), Ui.dp(this, 8), Ui.dp(this, 12), Ui.dp(this, 8));
                card.addView(recipe(recipe, true));
                Ui.add(list, card, any ? 10 : 0);
                any = true;
            }
        }
        if (!any) Ui.add(list, Ui.body(this, getString(R.string.library_empty)), 24);
    }

    private LinearLayout.LayoutParams column(int index) {
        LinearLayout.LayoutParams size = new LinearLayout.LayoutParams(0, Ui.dp(this, 122), 1);
        if (index > 0) size.leftMargin = Ui.dp(this, 10);
        return size;
    }

    private View tile(Recipes.App app) {
        boolean missing = !app.installed(this);
        Glass.Tile tile = new Glass.Tile(this, Ui.pane, 22);
        tile.setGravity(Gravity.CENTER);
        tile.setPadding(Ui.dp(this, 6), Ui.dp(this, 10), Ui.dp(this, 6), Ui.dp(this, 8));
        ImageView logo = Ui.logo(this, app, 48);
        tile.addView(logo, new LinearLayout.LayoutParams(Ui.dp(this, 48), Ui.dp(this, 48)));
        TextView name = Ui.text(this, app.name, 13, missing ? Ui.muted : Ui.ink);
        name.setTypeface(Ui.display);
        name.setGravity(Gravity.CENTER);
        name.setMaxLines(2);
        name.setEllipsize(TextUtils.TruncateAt.END);
        Ui.add(tile, name, 6);
        if (missing) logo.setAlpha(0.45f);
        tile.setContentDescription(app.name + ", " + count(app, missing));
        tile.setOnClickListener(v -> open(app));
        return tile;
    }

    private String count(Recipes.App app, boolean missing) {
        return getString(R.string.library_count, (int) app.recipes.stream().filter(this::allowed).count()) + (missing ? ". " + getString(R.string.library_not_installed) : "");
    }

    private void open(Recipes.App app) {
        if (sheet != null) sheet.close();
        sheet = new Sheet(this, drawer -> {
            LinearLayout head = new LinearLayout(this);
            head.setGravity(Gravity.CENTER_VERTICAL);
            head.addView(Ui.logo(this, app, 52), new LinearLayout.LayoutParams(Ui.dp(this, 52), Ui.dp(this, 52)));
            LinearLayout names = new LinearLayout(this);
            names.setOrientation(LinearLayout.VERTICAL);
            TextView title = Ui.text(this, app.name, 23, Ui.ink);
            title.setTypeface(Ui.display);
            names.addView(title);
            names.addView(Ui.text(this, count(app, !app.installed(this)), 14, Ui.muted));
            LinearLayout.LayoutParams rest = new LinearLayout.LayoutParams(0, -2, 1);
            rest.leftMargin = Ui.dp(this, 14);
            head.addView(names, rest);
            drawer.addView(head);
            for (Recipes.Recipe one : app.recipes) if (allowed(one)) Ui.add(drawer, recipe(one, false), 0);
        });
        sheet.show();
    }

    /** In a bubble there is no place for more bubbles, nor for a condition on what follows. */
    private boolean allowed(Recipes.Recipe recipe) {
        return !Island.isSlot(Prefs.gesture(this)) || !Island.LINK.equals(recipe.link) && !Actions.UNLOCKED_ONLY.equals(recipe.link);
    }

    private View recipe(Recipes.Recipe recipe, boolean logo) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, Ui.dp(this, 10), 0, Ui.dp(this, 10));
        Ui.ripple(row, Ui.shape(this, 0, 14, 0));
        LinearLayout.LayoutParams wide = new LinearLayout.LayoutParams(0, -2, 1);
        int own = Ui.actionIcon(recipe.link);
        if (logo || own != 0) {
            row.addView(own != 0 ? Ui.badge(this, own, 40) : Ui.logo(this, recipe.app, 40), new LinearLayout.LayoutParams(Ui.dp(this, 40), Ui.dp(this, 40)));
            wide.leftMargin = Ui.dp(this, 12);
        }
        LinearLayout text = new LinearLayout(this);
        text.setOrientation(LinearLayout.VERTICAL);
        TextView title = Ui.text(this, recipe.title, 16, Ui.ink);
        title.setTypeface(Ui.display);
        text.addView(title);
        text.addView(Ui.body(this, recipe.desc));
        row.addView(text, wide);
        ImageView next = new ImageView(this);
        next.setImageResource(R.drawable.i_next);
        next.setColorFilter(Ui.muted);
        LinearLayout.LayoutParams end = new LinearLayout.LayoutParams(Ui.dp(this, 22), Ui.dp(this, 22));
        end.leftMargin = Ui.dp(this, 8);
        row.addView(next, end);
        row.setOnClickListener(v -> startActivityForResult(new Intent(this, RecipeActivity.class).putExtra("recipe", recipe.id), 4));
        return row;
    }

    @Override protected void onActivityResult(int code, int result, Intent data) {
        if (code == 4 && result == RESULT_OK) {
            setResult(RESULT_OK);
            finish();
        }
    }
}
