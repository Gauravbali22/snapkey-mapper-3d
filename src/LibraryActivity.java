package io.github.damienllado.snapkeymapper;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** The ready shortcuts: first those of the phone, then the apps with theirs in a drawer; a search shows the shortcuts themselves. */
public class LibraryActivity extends PageActivity {
    private static final int MOST = 30, RECIPE = 4;
    private String query = "";
    private Sheet sheet;
    private final Runnable search = () -> {
        // Other results: from the first one.
        scroll.scrollTo(0, 0);
        refresh();
    };
    private boolean leaving;

    @Override String heading() {
        return getString(R.string.shortcuts);
    }

    private String gesture() {
        String gesture = getIntent().getStringExtra(Chooser.PRESS);
        return gesture == null ? Prefs.GESTURES[0] : gesture;
    }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        LinearLayout page = (LinearLayout) scroll.getParent();
        EditText field = search(getString(R.string.library_search));
        page.addView(field, 1);
        page.setFocusableInTouchMode(true); // the search field must not open the keyboard by itself
        page.requestFocus();
        field.addTextChangedListener(new AppPickerActivity.Typed() {
            @Override void typed(String text) {
                if (text.equals(query)) return;
                query = text;
                // Not at every letter: the page is built again.
                Fast.MAIN.removeCallbacks(search);
                Fast.MAIN.postDelayed(search, 120);
            }
        });
    }

    @Override protected void onDestroy() {
        Fast.MAIN.removeCallbacks(search);
        if (sheet != null) sheet.close();
        super.onDestroy();
    }

    @Override void fill() {
        List<Recipes.App> own = new ArrayList<>(), here = new ArrayList<>(), missing = new ArrayList<>();
        for (Recipes.App app : Recipes.load(this)) {
            if (app.id.equals("actions")) own.add(0, app);
            else (app.system ? own : app.installed(this) ? here : missing).add(app);
        }
        if (!query.isEmpty()) {
            found(own, here, missing);
            return;
        }
        // What this phone does by itself needs no further page.
        Kit.Group actions = Kit.group(list, 12);
        for (Recipes.Recipe recipe : own.get(0).recipes) if (allowed(recipe)) add(actions, recipe, false);
        own.remove(0);
        own.addAll(here);
        Kit.Group apps = Kit.group(list, 16);
        for (Recipes.App app : own) app(apps, app);
        if (missing.isEmpty()) return;
        Kit.header(list, getString(R.string.library_not_installed));
        Kit.Group rest = Kit.group(list);
        for (Recipes.App app : missing) app(rest, app);
    }

    /** By name first, then by description. */
    private void found(List<Recipes.App> own, List<Recipes.App> here, List<Recipes.App> missing) {
        List<Recipes.Recipe> named = new ArrayList<>(), told = new ArrayList<>();
        own.addAll(here);
        own.addAll(missing);
        for (Recipes.App app : own) {
            boolean whole = app.name.toLowerCase(Locale.ROOT).contains(query);
            for (Recipes.Recipe recipe : app.recipes) {
                if (!allowed(recipe)) continue;
                if (whole || recipe.title.toLowerCase(Locale.ROOT).contains(query)) named.add(recipe);
                else if (recipe.desc.toLowerCase(Locale.ROOT).contains(query)) told.add(recipe);
            }
        }
        named.addAll(told);
        if (named.isEmpty()) {
            Kit.note(list, getString(R.string.library_empty));
            return;
        }
        Kit.Group group = Kit.group(list, 12);
        for (Recipes.Recipe recipe : named.subList(0, Math.min(MOST, named.size()))) add(group, recipe, true);
    }

    private void app(Kit.Group group, Recipes.App app) {
        ImageView logo = Ui.logo(this, app, 36);
        logo.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        long count = app.recipes.stream().filter(this::allowed).count();
        if (count == 0) return;
        Kit.Row row = group.row(app.name).lead(logo, 36, 36).value(String.valueOf(count));
        row.setTag("app-" + app.id);
        row.more().tap(v -> open(app));
    }

    private void open(Recipes.App app) {
        if (sheet != null) sheet.close();
        sheet = new Sheet(this, drawer -> {
            Sheet.head(drawer, app.name);
            for (Recipes.Recipe one : app.recipes) if (allowed(one)) dress(Sheet.row(drawer, one.title), one, false);
        });
        sheet.show();
    }

    /** The island is chosen elsewhere; on it there is no place for a condition on what follows. */
    private boolean allowed(Recipes.Recipe recipe) {
        if (Island.LINK.equals(recipe.link) || recipe.id.equals("actions-silent-access")) return false;
        return !Actions.UNLOCKED_ONLY.equals(recipe.link) || !Island.isSlot(gesture());
    }

    private void add(Kit.Group group, Recipes.Recipe recipe, boolean logo) {
        dress(group.row(recipe.title), recipe, logo);
    }

    private void dress(Kit.Row row, Recipes.Recipe recipe, boolean logo) {
        int own = Ui.actionIcon(recipe.link);
        if (logo || own != 0) {
            ImageView icon = own != 0 ? Ui.badge(this, own, 36) : Ui.logo(this, recipe.app, 36);
            icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            row.lead(icon, 36, 36);
        }
        row.detail(recipe.desc).lines(8);
        row.setTag("recipe-" + recipe.id);
        if (!recipe.vars.isEmpty()) row.more();
        row.tap(v -> {
            // With nothing to fill in it is chosen at once.
            if (recipe.vars.isEmpty()) use(recipe.link);
            else startActivityForResult(new Intent(this, RecipeActivity.class).putExtra("recipe", recipe.id)
                    .putExtra(Chooser.PRESS, gesture()).putExtra(Chooser.PLACE, getIntent().getIntExtra(Chooser.PLACE, 1)), RECIPE);
        });
    }

    private void use(String link) {
        if (leaving) return;
        Chooser.askForSilence(this, link, () -> {
            if (leaving) return;
            leaving = true;
            Home.assign(this, gesture(), getIntent().getIntExtra(Chooser.PLACE, 1), new Prefs.Step(false, link));
            setResult(RESULT_OK);
            finish();
        });
    }

    @Override protected void onActivityResult(int code, int result, Intent data) {
        if (code == RECIPE && result == RESULT_OK) {
            setResult(RESULT_OK);
            finish();
        }
    }
}
