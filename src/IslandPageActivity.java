package io.github.damienllado.snapkeymapper;

import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.view.Gravity;
import android.view.View;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.List;

/** The island put together: how it looks, what is on it and in which order, which press opens it. */
public class IslandPageActivity extends PageActivity {
    private Sheet sheet;

    @Override String heading() {
        return getString(R.string.island_title);
    }

    @Override void fill() {
        int count = Island.count(this);
        list.addView(preview(count));
        TextView help = Kit.note(list, getString(R.string.island_help));
        ((LinearLayout.LayoutParams) help.getLayoutParams()).topMargin = Ui.dp(this, 12);

        TextView header = Kit.header(list, getString(R.string.island_items));
        header.setText(getString(R.string.island_items) + "  " + getString(R.string.items_of, count, Island.MAX));
        Kit.Group items = Kit.group(list);
        for (int i = 0; i < count; i++) items.addView(item(items, i, count), new LinearLayout.LayoutParams(-1, -2));
        if (count < Island.MAX) items.row(getString(R.string.island_add)).icon(R.drawable.i_add).tint(Ui.accent).tap(v -> choose(count));

        Kit.header(list, getString(R.string.island_on));
        String[] names = new String[Prefs.GESTURES.length];
        for (int i = 0; i < names.length; i++) names[i] = Prefs.gestureLabel(this, Prefs.GESTURES[i]);
        Kit.Segment presses = new Kit.Segment(this, names, true, i -> opens(Prefs.GESTURES[i]));
        boolean any = false;
        for (int i = 0; i < names.length; i++) {
            boolean on = Island.opensWith(this, Prefs.GESTURES[i]);
            presses.on(i, on);
            any |= on;
        }
        presses.setTag("opens");
        Kit.group(list).put(presses, 8, 8);
        if (!any) Kit.note(list, getString(R.string.island_unset)).setTextColor(Ui.warning);

        if (Island.canBeSystem()) style();
        if (count > 0) main(getString(R.string.target_test), v -> Island.open(this, false));
        else foot.setVisibility(View.GONE);
    }

    /** The island as it will be, at the top of a small screen. */
    private View preview(int count) {
        Context dark = IslandCard.dark(this);
        Ui.init(dark);
        LinearLayout card = new LinearLayout(dark);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(Ui.shape(dark, 0xFF000000, 32, Ui.night && (getResources().getConfiguration().uiMode & 48) == 32 ? 0x1FFFFFFF : 0));
        card.setPadding(Ui.dp(dark, 16), Ui.dp(dark, 14), Ui.dp(dark, 16), Ui.dp(dark, 18));
        View camera = new View(dark);
        camera.setBackground(Ui.shape(dark, 0xFF16191C, 8, 0xFF24282C));
        LinearLayout.LayoutParams dot = new LinearLayout.LayoutParams(Ui.dp(dark, 16), Ui.dp(dark, 16));
        dot.gravity = Gravity.CENTER_HORIZONTAL;
        dot.bottomMargin = Ui.dp(dark, 12);
        card.addView(camera, dot);
        if (count == 0) {
            TextView text = Ui.text(dark, getString(R.string.island_empty), 16, IslandCard.NAME);
            text.setGravity(Gravity.CENTER);
            text.setPadding(0, Ui.dp(dark, 8), 0, Ui.dp(dark, 12));
            card.addView(text, new LinearLayout.LayoutParams(-1, -2));
        } else {
            card.addView(new IslandCard(dark, false, null), new LinearLayout.LayoutParams(-1, -2));
        }
        Ui.init(this);
        card.setTag("preview");
        card.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        LinearLayout.LayoutParams full = new LinearLayout.LayoutParams(-1, -2);
        full.topMargin = Ui.dp(this, 8);
        card.setLayoutParams(full);
        return card;
    }

    private Kit.Row item(Kit.Group group, int index, int count) {
        List<Prefs.Step> chain = Island.at(this, index);
        Prefs.Step step = chain.isEmpty() ? new Prefs.Step(false, Extra.VOLUME) : chain.get(0);
        Kit.Row row = new Kit.Row(this, step.label(this)) {
            // Without a finger to drag: the same two moves by name.
            @Override public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info) {
                super.onInitializeAccessibilityNodeInfo(info);
                if (index > 0) info.addAction(new AccessibilityNodeInfo.AccessibilityAction(R.drawable.i_add, getString(R.string.move_up)));
                if (index < count - 1) info.addAction(new AccessibilityNodeInfo.AccessibilityAction(R.drawable.i_close, getString(R.string.move_down)));
            }

            @Override public boolean performAccessibilityAction(int action, android.os.Bundle arguments) {
                if (action != R.drawable.i_add && action != R.drawable.i_close) return super.performAccessibilityAction(action, arguments);
                move(index, action == R.drawable.i_add ? index - 1 : index + 1);
                return true;
            }
        };
        ImageView icon = Ui.stepIcon(this, step, 36);
        icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        row.lead(icon, 36, 36);
        row.setTag("item-" + index);
        row.button(R.drawable.i_close, getString(R.string.target_clear) + ": " + step.label(this), v -> {
            Island.remove(this, index);
            refresh();
        });
        if (count > 1) {
            ImageView handle = Kit.icon(this, R.drawable.i_drag, Ui.faint);
            int p = Ui.dp(this, 12);
            handle.setPadding(p, p, p, p);
            row.end(handle, 44, 48);
            ((LinearLayout.LayoutParams) handle.getLayoutParams()).setMarginEnd(-Ui.dp(this, 10));
            Kit.drag(group, handle, row, 0, count, this::move);
        }
        row.tap(v -> choose(index));
        return row;
    }

    private void move(int from, int to) {
        Island.move(this, from, to);
        refresh();
    }

    private void choose(int index) {
        if (sheet != null) sheet.close();
        sheet = Chooser.show(this, Island.slot(index), 1);
    }

    private void opens(String gesture) {
        List<Prefs.Step> now = Prefs.chain(this, gesture);
        if (Island.opensWith(this, gesture)) {
            List<Prefs.Step> rest = new ArrayList<>(now);
            rest.removeIf(step -> !step.app && Island.LINK.equals(step.value));
            Prefs.setChain(this, gesture, rest);
            refresh();
            return;
        }
        Runnable set = () -> {
            Prefs.setChain(this, gesture, java.util.Collections.singletonList(new Prefs.Step(false, Island.LINK)));
            Home.listenIfReady(this);
            refresh();
        };
        if (now.isEmpty()) {
            set.run();
            return;
        }
        new AlertDialog.Builder(this).setMessage(getString(R.string.share_confirm, Prefs.gestureLabel(this, gesture)) + " " + getString(R.string.island_title)
                        + "\n\n" + getString(R.string.target_title) + ": " + Home.summary(this, now))
                .setPositiveButton(android.R.string.ok, (d, w) -> set.run()).setNegativeButton(android.R.string.cancel, null).show();
    }

    /** From Android 16 the phone can show its own capsule, for apps it allows. */
    private void style() {
        boolean system = Island.system(this);
        Kit.header(list, getString(R.string.island_style));
        Kit.Group group = Kit.group(list);
        radio(group, getString(R.string.island_own), getString(R.string.island_own_help), !system, v -> {
            Island.system(this, false);
            refresh();
        });
        radio(group, getString(R.string.island_system), getString(R.string.island_system_help), system, v -> {
            Island.system(this, true);
            refresh();
        });
        if (!system) return;
        if (Capsule.allowed(this) && Capsule.possible(this)) {
            if (Island.count(this) > 3) Kit.note(list, getString(R.string.island_first3));
            return;
        }
        Kit.note(list, getString(R.string.island_allow)).setTextColor(Ui.warning);
        Ui.add(list, Ui.button(this, getString(R.string.perm_allow), false, v -> Capsule.openSwitch(this)), 12);
    }

    static Kit.Row radio(Kit.Group group, String name, String detail, boolean on, View.OnClickListener action) {
        Kit.Row row = group.row(name).detail(detail);
        FrameLayout mark = new FrameLayout(group.getContext());
        if (on) mark.addView(Kit.icon(group.getContext(), R.drawable.i_check, Ui.accent));
        row.end(mark, 24, 24);
        row.setSelected(on);
        row.tap(action);
        return row;
    }

    @Override protected void onActivityResult(int code, int result, Intent data) {
        if (code == Chooser.PICKED && result == RESULT_OK) Home.listenIfReady(this);
    }

    @Override protected void onDestroy() {
        if (sheet != null) sheet.close();
        super.onDestroy();
    }
}
