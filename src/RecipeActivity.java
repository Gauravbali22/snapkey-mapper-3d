package io.github.damienllado.snapkeymapper;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;
import java.util.ArrayList;
import java.util.List;

/** One shortcut that needs something filled in: a field for each value, where to find it, and the buttons to try and to use it. */
public class RecipeActivity extends PageActivity {
    private Recipes.Recipe recipe;
    private final List<EditText> fields = new ArrayList<>();

    @Override protected void onCreate(Bundle state) {
        recipe = Recipes.find(this, getIntent().getStringExtra("recipe"));
        super.onCreate(state);
        if (recipe == null) {
            finish();
            return;
        }
        // Before Android puts back what was typed.
        refresh();
        if (state == null && replace() && !recipe.app.installed(this)) Toast.makeText(this, R.string.fail_app_missing, Toast.LENGTH_LONG).show();
    }

    @Override String heading() {
        return recipe == null ? "" : recipe.title;
    }

    private String gesture() {
        String gesture = getIntent().getStringExtra(Chooser.PRESS);
        return gesture == null ? Prefs.GESTURES[0] : gesture;
    }

    /** Came by a link of the website: it becomes all this press does. */
    private boolean replace() {
        return getIntent().getBooleanExtra("replace", false);
    }

    /** Built once: what is being typed must not be lost. */
    @Override void refresh() {
        if (fields.isEmpty()) super.refresh();
    }

    @Override void fill() {
        if (recipe == null) return;
        if (replace()) Kit.note(list, getString(R.string.share_confirm, Prefs.gestureLabel(this, gesture())) + " " + recipe.title).setTextColor(Ui.ink);
        Kit.Group group = Kit.group(list, 8);
        int own = Ui.actionIcon(recipe.link);
        View icon = own != 0 ? Ui.badge(this, own, 36) : Ui.logo(this, recipe.app, 36);
        icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        group.row(recipe.app.name).lead(icon, 36, 36).detail(recipe.desc).lines(6);
        if (!recipe.vars.isEmpty()) {
            Kit.header(list, getString(R.string.recipe_fields));
            Kit.Group card = Kit.group(list);
            for (Recipes.Var one : recipe.vars) {
                int number = recipe.vars.indexOf(one);
                TextView label = card.put(Ui.text(this, one.label, 16, Ui.ink), 16, 0);
                label.setTypeface(Ui.medium);
                card.put(Ui.text(this, one.where, 14, Ui.muted), 2, 0);
                EditText field = Ui.field(this, "", one.example);
                // With a number, what was typed survives a rotation.
                field.setId(number + 1);
                field.setSingleLine();
                label.setLabelFor(number + 1);
                fields.add(field);
                card.put(field, 8, number == recipe.vars.size() - 1 ? 16 : 0);
            }
        }
        if (!recipe.note.isEmpty()) Kit.note(list, recipe.note);
        // Alone it does nothing: a test would look broken.
        if (!Actions.UNLOCKED_ONLY.equals(recipe.link)) Ui.add(list, Ui.button(this, getString(R.string.target_test), false, v -> test()), 24);
        main(getString(R.string.recipe_use), v -> use());
    }

    /** The link made with what was typed; null, with the reason said, while something is missing or wrong. */
    private String filled() {
        List<String> values = new ArrayList<>();
        for (EditText field : fields) values.add(field.getText().toString());
        String link = Recipes.fill(recipe, values);
        if (link == null) {
            Toast.makeText(this, R.string.recipe_fill_all, Toast.LENGTH_SHORT).show();
            for (EditText field : fields) {
                if (field.getText().toString().trim().isEmpty()) {
                    field.requestFocus();
                    break;
                }
            }
            return null;
        }
        String whole = Home.address(this, link);
        if (whole == null) Toast.makeText(this, R.string.err_invalid_intent, Toast.LENGTH_LONG).show();
        return whole;
    }

    private void test() {
        String link = filled();
        if (link == null) return;
        Prefs.Step step = new Prefs.Step(false, link);
        try {
            Prefs.open(this, link);
        } catch (RuntimeException e) {
            Toast.makeText(this, Ui.brand(getString(R.string.toast_cannot_open, Home.reason(this, step, e))), Toast.LENGTH_LONG).show();
            if (!(e instanceof Actions.Failed) || ((Actions.Failed) e).screen == null) return;
            try {
                startActivity(new Intent(((Actions.Failed) e).screen));
            } catch (RuntimeException none) {
                // A phone without that page: the words stay.
            }
        }
    }

    private void use() {
        String link = filled();
        if (link == null) return;
        Chooser.askForSilence(this, link, () -> {
            Prefs.Step step = new Prefs.Step(false, link);
            if (replace()) Prefs.setChain(this, gesture(), java.util.Collections.singletonList(step));
            else Home.assign(this, gesture(), getIntent().getIntExtra(Chooser.PLACE, 1), step);
            setResult(RESULT_OK);
            finish();
        });
    }
}
