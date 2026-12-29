package io.github.damienllado.snapkeymapper;

import android.app.AlertDialog;
import android.content.Intent;
import android.text.InputType;
import android.view.View;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.Toast;

/** The one place where an action is chosen, for a press and for the island: an app, a shortcut, the island, a link. */
final class Chooser {
    static final String PRESS = "gesture", PLACE = "place";
    static final int PICKED = 3;

    private Chooser() {
    }

    static Sheet show(PageActivity page, String gesture, int place) {
        boolean island = Island.isSlot(gesture);
        Sheet[] sheet = new Sheet[1];
        sheet[0] = new Sheet(page, list -> {
            Sheet.head(list, page.getString(R.string.choose));
            Sheet.row(list, page.getString(R.string.way_app)).icon(R.drawable.i_apps).more().tap(v -> pick(page, sheet[0], AppPickerActivity.class, gesture, place));
            Sheet.row(list, page.getString(R.string.shortcuts)).icon(R.drawable.i_library).more().tap(v -> pick(page, sheet[0], LibraryActivity.class, gesture, place));
            if (!island) {
                Sheet.row(list, page.getString(R.string.island_title)).icon(R.drawable.i_island).tap(v -> {
                    sheet[0].dismiss();
                    set(page, gesture, place, new Prefs.Step(false, Island.LINK));
                });
            }
            Sheet.row(list, page.getString(R.string.way_link)).icon(R.drawable.i_link).tap(v -> {
                sheet[0].dismiss();
                link(page, gesture, place);
            });
        });
        sheet[0].show();
        return sheet[0];
    }

    private static void pick(PageActivity page, Sheet sheet, Class<?> from, String gesture, int place) {
        sheet.dismiss();
        page.startActivityForResult(new Intent(page, from).putExtra(PRESS, gesture).putExtra(PLACE, place), PICKED);
    }

    static void set(PageActivity page, String gesture, int place, Prefs.Step what) {
        Home.assign(page, gesture, place, what);
        Home.listenIfReady(page);
        page.refresh();
    }

    static void link(PageActivity page, String gesture, int place) {
        java.util.List<Prefs.Step> chain = Prefs.chain(page, gesture);
        String now = place <= chain.size() && !chain.get(place - 1).app && !chain.get(place - 1).builtIn() ? chain.get(place - 1).value : "";
        EditText field = Ui.field(page, now, "https://…");
        field.setId(1);
        field.setSingleLine();
        field.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        FrameLayout box = new FrameLayout(page);
        int edge = Ui.dp(page, 24);
        box.setPadding(edge, Ui.dp(page, 8), edge, 0);
        box.addView(field);
        AlertDialog dialog = new AlertDialog.Builder(page).setTitle(R.string.way_link).setMessage(R.string.target_link_help).setView(box)
                .setPositiveButton(android.R.string.ok, null).setNegativeButton(android.R.string.cancel, null).create();
        dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE);
        dialog.show();
        // With a mistake in it the dialog stays, and what was typed with it.
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener((View v) -> {
            if (field.getText().toString().trim().isEmpty()) {
                dialog.dismiss();
                return;
            }
            String link = Home.address(page, field.getText().toString());
            if (link == null) {
                Toast.makeText(page, R.string.err_invalid_intent, Toast.LENGTH_LONG).show();
                return;
            }
            dialog.dismiss();
            set(page, gesture, place, new Prefs.Step(false, link));
        });
        field.requestFocus();
    }

    /** Silent and Do Not Disturb need one permission of Android: asked when they are chosen, not when the key is pressed. */
    static void askForSilence(android.app.Activity page, String link, Runnable then) {
        boolean needs = link.equals(Extra.DND) || link.startsWith("snapkey:silent") || link.equals("snapkey:ringer");
        if (!needs || page.getSystemService(android.app.NotificationManager.class).isNotificationPolicyAccessGranted()) {
            then.run();
            return;
        }
        new AlertDialog.Builder(page).setMessage(R.string.dnd_ask).setPositiveButton(android.R.string.ok, (d, w) -> {
            then.run();
            try {
                page.startActivity(new Intent("android.settings.NOTIFICATION_POLICY_ACCESS_SETTINGS"));
            } catch (RuntimeException none) {
                // A phone without that page: the failure of the press will say it.
            }
        }).setNegativeButton(android.R.string.cancel, (d, w) -> then.run()).show();
    }
}
