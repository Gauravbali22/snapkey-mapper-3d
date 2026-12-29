package io.github.damienllado.snapkeymapper;

import android.app.NotificationManager;
import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.List;

/** What the island holds, in one or two rows. The same on the page where it is put together. */
final class IslandCard extends LinearLayout {
    static final int ON = 0xFF6BE3B8, ON_INK = 0xFF04261B, OFF = 0xFF26292D, NAME = 0xFFEBEFF2, QUIET = 0xFF9AA3AB, WRONG = 0xFFFFB3B3;

    interface Tapped {
        void tapped(Item item);
    }

    final List<Item> items = new ArrayList<>();
    final int rows;

    /** With wide, everything on one row: the phone lies on its side. Without a listener it is only a picture. */
    IslandCard(Context dark, boolean wide, Tapped tapped) {
        super(dark);
        setOrientation(VERTICAL);
        int count = Island.count(dark), columns = columns(count, wide);
        rows = count == 0 ? 0 : (count + columns - 1) / columns;
        float size = columns >= 5 ? 52 : 56;
        for (int i = 0; i < count; i += columns) {
            LinearLayout line = new LinearLayout(dark);
            line.setGravity(Gravity.CENTER_HORIZONTAL);
            line.setClipChildren(false);
            for (int k = i; k < Math.min(count, i + columns); k++) {
                Item item = new Item(dark, k, size, tapped);
                items.add(item);
                // A few stay close together, more share the width; a shorter second row stays in the middle.
                line.addView(item, new LayoutParams(columns < 4 ? Ui.dp(dark, 96) : 0, -2, columns < 4 ? 0 : 1));
            }
            int missing = i + columns - count;
            if (missing > 0 && columns >= 4) line.setWeightSum(columns);
            LayoutParams full = new LayoutParams(-1, -2);
            if (i > 0) full.topMargin = Ui.dp(dark, 14);
            addView(line, full);
        }
    }

    static int columns(int count, boolean wide) {
        if (wide) return count <= 4 ? Math.max(1, count) : (count + 1) / 2;
        return count <= 5 ? Math.max(1, count) : (count + 1) / 2;
    }

    /** Black like the camera it comes from, by day too: its things are drawn with the colours of the night. */
    static Context dark(Context context) {
        Configuration dark = new Configuration(context.getResources().getConfiguration());
        dark.uiMode = dark.uiMode & ~Configuration.UI_MODE_NIGHT_MASK | Configuration.UI_MODE_NIGHT_YES;
        // Larger letters are welcome, up to where the names still fit.
        dark.fontScale = Math.min(1.3f, dark.fontScale);
        return context.createConfigurationContext(dark);
    }

    /** Whether an action is a thing that can be on, and is; null for those that only happen. */
    static Boolean lit(Context context, Prefs.Step step) {
        if (step.app) return null;
        if (step.value.equals("snapkey:torch")) return Torch.lit();
        if (step.value.equals(Extra.DND)) {
            return context.getSystemService(NotificationManager.class).getCurrentInterruptionFilter() > NotificationManager.INTERRUPTION_FILTER_ALL;
        }
        return null;
    }

    /** A black pill with the first few: how the island looks in a list. */
    static View mini(Context context) {
        int count = Math.min(3, Island.count(context));
        LinearLayout pill = new LinearLayout(context);
        pill.setGravity(Gravity.CENTER_VERTICAL);
        pill.setBackground(Ui.shape(context, 0xFF000000, 18, Ui.night ? 0x24FFFFFF : 0));
        pill.setPadding(Ui.dp(context, 8), 0, Ui.dp(context, 8), 0);
        for (int i = 0; i < count; i++) {
            List<Prefs.Step> chain = Island.at(context, i);
            if (chain.isEmpty()) continue;
            LayoutParams size = new LayoutParams(Ui.dp(context, 24), Ui.dp(context, 24));
            if (i > 0) size.setMarginStart(Ui.dp(context, 6));
            pill.addView(picture(context, chain.get(0), 24), size);
        }
        pill.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        return pill;
    }

    private static ImageView picture(Context context, Prefs.Step step, float size) {
        ImageView icon = Ui.stepIcon(context, step, (int) size);
        int own = step.app ? 0 : Ui.actionIcon(step.value);
        if (own != 0) paint(icon, false, size);
        icon.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        return icon;
    }

    private static void paint(ImageView icon, boolean on, float size) {
        icon.setColorFilter(on ? ON_INK : 0xFFFFFFFF);
        icon.setBackground(Ui.shape(icon.getContext(), on ? ON : OFF, size * 0.3f, 0));
        int edge = Ui.dp(icon.getContext(), size * 0.27f);
        icon.setPadding(edge, edge, edge, edge);
    }

    /** One app or shortcut. An action that can be on shows it, like the switches of the phone. */
    static final class Item extends LinearLayout {
        final int index;
        final Prefs.Step step;
        private final Glass.Spring spring;
        private final ImageView icon;
        private final boolean own;
        private final float size;

        Item(Context context, int index, float size, Tapped tapped) {
            super(context);
            this.index = index;
            this.size = size;
            List<Prefs.Step> chain = Island.at(context, index);
            // The places close up, so this can only be one that was written by something else in the meantime.
            step = chain.isEmpty() ? new Prefs.Step(false, Extra.VOLUME) : chain.get(0);
            setOrientation(VERTICAL);
            setGravity(Gravity.CENTER_HORIZONTAL);
            own = !step.app && Ui.actionIcon(step.value) != 0;
            icon = picture(context, step, size);
            FrameLayout box = new FrameLayout(context);
            box.addView(icon, new FrameLayout.LayoutParams(-1, -1));
            addView(box, new LayoutParams(Ui.dp(context, size), Ui.dp(context, size)));
            String name = step.label(context);
            TextView label = new TextView(context);
            label.setText(Ui.brand(name));
            label.setTextColor(NAME);
            label.setTypeface(Ui.medium);
            label.setMaxLines(1);
            label.setEllipsize(TextUtils.TruncateAt.END);
            label.setGravity(Gravity.CENTER);
            label.setPadding(Ui.dp(context, 2), 0, Ui.dp(context, 2), 0);
            label.setAutoSizeTextTypeUniformWithConfiguration(11, 12, 1, android.util.TypedValue.COMPLEX_UNIT_SP);
            LayoutParams under = new LayoutParams(-1, Ui.dp(context, 16 * Math.max(1, Math.min(1.3f, getResources().getConfiguration().fontScale))));
            under.topMargin = Ui.dp(context, 6);
            addView(label, under);
            setContentDescription(name);
            spring = tapped == null ? null : new Glass.Spring(box, () -> { });
            if (tapped == null) return;
            if (!own && Actions.locked(context)) {
                // This one asks to unlock first.
                ImageView lock = Kit.icon(context, R.drawable.i_lock, 0xFFFFFFFF);
                int p = Ui.dp(context, 3);
                lock.setPadding(p, p, p, p);
                lock.setBackground(Ui.shape(context, 0xFF000000, 9, 0));
                box.addView(lock, new FrameLayout.LayoutParams(Ui.dp(context, 18), Ui.dp(context, 18), Gravity.BOTTOM | Gravity.END));
            }
            setClickable(true);
            setFocusable(true);
            show();
            setOnClickListener(v -> tapped.tapped(this));
        }

        void show() {
            Boolean on = lit(getContext(), step);
            if (own) paint(icon, Boolean.TRUE.equals(on), size);
            if (on != null) setStateDescription(getContext().getString(on ? R.string.tile_on : R.string.tile_off));
        }

        @Override protected void drawableStateChanged() {
            super.drawableStateChanged();
            if (spring != null) spring.follow(isPressed());
        }
    }
}
