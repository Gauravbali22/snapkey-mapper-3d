package io.github.damienllado.snapkeymapper;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.StateListDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.Switch;
import android.widget.TextView;
import java.util.function.Consumer;
import java.util.function.IntConsumer;

/** The few pieces every page is made of: a name above, a sheet of glass, rows on it, a note below. */
final class Kit {
    /** Where the words of a row begin, and the lines between two rows. */
    static final int EDGE = 16, SLOT = 36, TEXT = 64;

    private Kit() {
    }

    // ---- words

    static TextView header(LinearLayout list, String text) {
        TextView name = Ui.text(list.getContext(), text, 14, Ui.night ? Ui.muted : Ui.ink);
        name.setTypeface(Ui.display);
        name.setPadding(Ui.dp(list.getContext(), EDGE), 0, Ui.dp(list.getContext(), EDGE), 0);
        name.setAccessibilityHeading(true);
        Ui.add(list, name, 24);
        return name;
    }

    static TextView note(LinearLayout list, String text) {
        TextView note = Ui.text(list.getContext(), text, 14, Ui.night ? Ui.muted : Ui.ink);
        note.setLineSpacing(0, 1.12f);
        note.setPadding(Ui.dp(list.getContext(), EDGE), 0, Ui.dp(list.getContext(), EDGE), 0);
        Ui.add(list, note, 8);
        return note;
    }

    static Group group(LinearLayout list, float above) {
        Group group = new Group(list.getContext());
        Ui.add(list, group, above);
        return group;
    }

    /** Under a header. */
    static Group group(LinearLayout list) {
        return group(list, 8);
    }

    static ImageView icon(Context context, int drawable, int color) {
        ImageView icon = new ImageView(context);
        icon.setImageResource(drawable);
        icon.setColorFilter(color);
        icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        return icon;
    }

    // ---- glass with rows

    static final class Group extends LinearLayout {
        private final Glass.Pane pane;
        private final Paint line = new Paint();
        private final float dp;

        Group(Context context) {
            super(context);
            dp = getResources().getDisplayMetrics().density;
            setOrientation(VERTICAL);
            setWillNotDraw(false);
            pane = new Glass.Pane(context, 24, Ui.pane);
            line.setColor(Ui.line);
            // The colour of a pressed row must not stick out of the corners.
            setClipToOutline(true);
            setOutlineProvider(new ViewOutlineProvider() {
                @Override public void getOutline(View view, Outline outline) {
                    outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), Ui.dp(view.getContext(), 24));
                    outline.setAlpha(0);
                }
            });
        }

        Row row(CharSequence title) {
            Row row = new Row(getContext(), title);
            addView(row, new LayoutParams(-1, -2));
            return row;
        }

        /** Anything that is not a row, with the same space around. */
        <T extends View> T put(T view, float above, float below) {
            LayoutParams size = new LayoutParams(-1, -2);
            size.setMargins(Ui.dp(getContext(), EDGE), Ui.dp(getContext(), above), Ui.dp(getContext(), EDGE), Ui.dp(getContext(), below));
            addView(view, size);
            return view;
        }

        @Override protected void onDraw(Canvas canvas) {
            pane.draw(canvas, this, getWidth(), getHeight());
        }

        @Override protected void dispatchDraw(Canvas canvas) {
            super.dispatchDraw(canvas);
            View before = null;
            for (int i = 0; i < getChildCount(); i++) {
                View now = getChildAt(i);
                if (now.getVisibility() == GONE) continue;
                if (before != null && now instanceof Row && now.getTranslationY() == 0 && before.getTranslationY() == 0) {
                    float from = ((Row) now).lead != null && before instanceof Row && ((Row) before).lead != null ? TEXT : EDGE;
                    float y = now.getTop();
                    canvas.drawRect(from * dp, y - Math.max(1, dp / 2), getWidth() - EDGE * dp, y, line);
                }
                before = now;
            }
        }
    }

    /** What fills a row, a chip or a menu entry while the finger is on it. */
    static StateListDrawable touch(int still) {
        StateListDrawable touch = new StateListDrawable();
        touch.setExitFadeDuration(160);
        touch.addState(new int[]{android.R.attr.state_pressed}, new ColorDrawable(Glass.alpha(Ui.ink, 0.08f)));
        touch.addState(new int[]{android.R.attr.state_focused}, new ColorDrawable(Glass.alpha(Ui.ink, 0.08f)));
        touch.addState(new int[0], new ColorDrawable(still));
        return touch;
    }

    /** One thing: what it is, how it is now, and what can be done with it. */
    static class Row extends LinearLayout {
        final TextView title;
        TextView detail;
        View lead;
        private final LinearLayout words;
        private Switch knob;

        Row(Context context, CharSequence name) {
            super(context);
            setGravity(Gravity.CENTER_VERTICAL);
            setMinimumHeight(Ui.dp(context, 56));
            setPadding(Ui.dp(context, EDGE), Ui.dp(context, 8), Ui.dp(context, EDGE), Ui.dp(context, 8));
            words = new LinearLayout(context);
            words.setOrientation(VERTICAL);
            title = Ui.text(context, String.valueOf(name), 16, Ui.ink);
            title.setTypeface(Ui.medium);
            title.setMaxLines(2);
            title.setEllipsize(TextUtils.TruncateAt.END);
            words.addView(title);
            addView(words, new LayoutParams(0, -2, 1));
        }

        /** The first thing on the row, centred in its own column so that all the words start together. */
        Row lead(View view, float width, float height) {
            android.widget.FrameLayout slot = new android.widget.FrameLayout(getContext());
            slot.addView(view, new android.widget.FrameLayout.LayoutParams(Ui.dp(getContext(), width), Ui.dp(getContext(), height), Gravity.CENTER));
            lead = slot;
            LayoutParams size = new LayoutParams(Ui.dp(getContext(), SLOT), Ui.dp(getContext(), SLOT));
            size.setMarginEnd(Ui.dp(getContext(), TEXT - EDGE - SLOT));
            addView(slot, 0, size);
            return this;
        }

        Row icon(int drawable) {
            return lead(Kit.icon(getContext(), drawable, Ui.accent), 24, 24);
        }

        Row detail(CharSequence text) {
            if (text == null || text.length() == 0) return this;
            if (detail == null) {
                detail = Ui.text(getContext(), "", 14, Ui.muted);
                detail.setMaxLines(1);
                detail.setEllipsize(TextUtils.TruncateAt.END);
                words.addView(detail);
                setMinimumHeight(Ui.dp(getContext(), 64));
            }
            detail.setText(Ui.brand(text.toString()));
            return this;
        }

        /** A second line that must be read whole. */
        Row lines(int most) {
            detail.setMaxLines(most);
            return this;
        }

        Row tint(int color) {
            title.setTextColor(color);
            return this;
        }

        Row end(View view, float width, float height) {
            LayoutParams size = new LayoutParams(width < 0 ? -2 : Ui.dp(getContext(), width), height < 0 ? -2 : Ui.dp(getContext(), height));
            size.setMarginStart(Ui.dp(getContext(), 12));
            addView(view, size);
            return this;
        }

        Row value(String text) {
            TextView now = Ui.text(getContext(), text, 14, Ui.muted);
            now.setMaxLines(1);
            now.setMaxWidth(Ui.dp(getContext(), 150));
            now.setEllipsize(TextUtils.TruncateAt.END);
            return end(now, -1, -1);
        }

        Row more() {
            ImageView next = Kit.icon(getContext(), R.drawable.i_next, Ui.faint);
            end(next, 20, 20);
            ((LayoutParams) next.getLayoutParams()).setMarginStart(Ui.dp(getContext(), 8));
            next.setScaleX(getResources().getConfiguration().getLayoutDirection() == LAYOUT_DIRECTION_RTL ? -1 : 1);
            return this;
        }

        /** A small button at the end of the row, as large as a finger. */
        Row button(int drawable, String name, OnClickListener action) {
            ImageView button = Kit.icon(getContext(), drawable, Ui.faint);
            int p = Ui.dp(getContext(), 14);
            button.setPadding(p, p, p, p);
            button.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
            button.setContentDescription(name);
            button.setBackground(new android.graphics.drawable.RippleDrawable(ColorStateList.valueOf(Glass.alpha(Ui.ink, 0.12f)), null, null));
            button.setOnClickListener(action);
            end(button, 48, 48);
            ((LayoutParams) button.getLayoutParams()).setMarginEnd(-Ui.dp(getContext(), 14));
            return this;
        }

        Row tap(OnClickListener action) {
            setClickable(true);
            setFocusable(true);
            setBackground(touch(0));
            setOnClickListener(v -> {
                v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                action.onClick(v);
            });
            return this;
        }

        /** The whole row turns it on and off. */
        Row toggle(boolean on, Consumer<Boolean> save) {
            knob = new Switch(getContext());
            Glass.Knob.dress(knob);
            knob.setChecked(on);
            knob.setContentDescription(title.getText());
            knob.setOnCheckedChangeListener((view, now) -> save.accept(now));
            end(knob, -1, 48);
            setClickable(true);
            setBackground(touch(0));
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
            super.setOnClickListener(v -> knob.toggle());
            return this;
        }

        Switch knob() {
            return knob;
        }
    }

    // ---- one out of a few

    /** Names side by side on one bar; the chosen ones are filled. */
    static final class Segment extends LinearLayout {
        private final TextView[] cells;
        private final boolean many;

        /** With many, each one is on or off by itself. */
        Segment(Context context, String[] names, boolean many, IntConsumer chosen) {
            super(context);
            this.many = many;
            setBackground(new android.graphics.drawable.InsetDrawable(Ui.shape(context, Ui.soft, 12, 0), 0, Ui.dp(context, 6), 0, Ui.dp(context, 6)));
            setPadding(Ui.dp(context, 1.5f), 0, Ui.dp(context, 1.5f), 0);
            cells = new TextView[names.length];
            for (int i = 0; i < names.length; i++) {
                int index = i;
                TextView cell = new TextView(context) {
                    @Override public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info) {
                        super.onInitializeAccessibilityNodeInfo(info);
                        info.setClassName(many ? "android.widget.CheckBox" : "android.widget.RadioButton");
                        info.setCheckable(true);
                        info.setChecked(isSelected());
                    }
                };
                cell.setText(names[i]);
                cell.setTextSize(14);
                cell.setTypeface(Ui.display);
                cell.setGravity(Gravity.CENTER);
                cell.setMaxLines(1);
                cell.setEllipsize(TextUtils.TruncateAt.END);
                cell.setPadding(Ui.dp(context, 6), 0, Ui.dp(context, 6), 0);
                cell.setOnClickListener(v -> {
                    v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                    chosen.accept(index);
                });
                cells[i] = cell;
                addView(cell, new LayoutParams(0, Ui.dp(context, 48), 1));
                on(i, false);
            }
        }

        Segment on(int index, boolean on) {
            TextView cell = cells[index];
            cell.setSelected(on);
            cell.setTextColor(on ? Ui.accentInk : Ui.ink);
            cell.setBackground(on ? new android.graphics.drawable.InsetDrawable(Ui.shape(getContext(), Ui.accent, 9, 0), Ui.dp(getContext(), 1.5f), Ui.dp(getContext(), 9), Ui.dp(getContext(), 1.5f), Ui.dp(getContext(), 9)) : null);
            return this;
        }

        Segment only(int index) {
            for (int i = 0; i < cells.length; i++) on(i, i == index);
            return this;
        }
    }

    // ---- put in another order by hand

    /** The rows between two places of a group, each with a handle to drag it by. */
    static void drag(Group group, View handle, View row, int first, int count, Moved moved) {
        handle.setOnTouchListener(new Drag(group, row, first, count, moved));
    }

    interface Moved {
        void moved(int from, int to);
    }

    private static final class Drag implements View.OnTouchListener {
        private final Group group;
        private final View row;
        private final int first, count;
        private final Moved moved;
        private float start;
        private int from, to;
        private boolean on;

        Drag(Group group, View row, int first, int count, Moved moved) {
            this.group = group;
            this.row = row;
            this.first = first;
            this.count = count;
            this.moved = moved;
        }

        @Override public boolean onTouch(View handle, android.view.MotionEvent event) {
            switch (event.getActionMasked()) {
                case android.view.MotionEvent.ACTION_DOWN:
                    start = event.getRawY();
                    from = to = group.indexOfChild(row) - first;
                    on = true;
                    for (ViewGroup up = group; up.getParent() instanceof ViewGroup; up = (ViewGroup) up.getParent()) up.getParent().requestDisallowInterceptTouchEvent(true);
                    row.setTranslationZ(1);
                    row.setBackgroundColor(Glass.mix(Ui.bg, Ui.ink, 0.08f));
                    handle.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
                    return true;
                case android.view.MotionEvent.ACTION_MOVE:
                    if (!on) return true;
                    float tall = row.getHeight();
                    float by = Math.max(-from * tall, Math.min((count - 1 - from) * tall, event.getRawY() - start));
                    row.setTranslationY(by == 0 ? 0.01f : by);
                    int now = Math.max(0, Math.min(count - 1, from + Math.round(by / tall)));
                    if (now == to) return true;
                    to = now;
                    handle.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                    for (int i = 0; i < count; i++) {
                        View other = group.getChildAt(first + i);
                        if (other == row) continue;
                        float shift = i > from && i <= to ? -tall : i < from && i >= to ? tall : 0;
                        other.animate().translationY(shift).setDuration(140).start();
                    }
                    return true;
                case android.view.MotionEvent.ACTION_UP:
                case android.view.MotionEvent.ACTION_CANCEL:
                    if (!on) return true;
                    on = false;
                    boolean done = event.getActionMasked() == android.view.MotionEvent.ACTION_UP && to != from;
                    for (int i = 0; i < count; i++) {
                        View any = group.getChildAt(first + i);
                        any.animate().cancel();
                        any.setTranslationY(0);
                        any.setTranslationZ(0);
                    }
                    row.setBackground(touch(0));
                    group.invalidate();
                    if (done) moved.moved(from, to);
                    return true;
                default:
                    return true;
            }
        }
    }
}
