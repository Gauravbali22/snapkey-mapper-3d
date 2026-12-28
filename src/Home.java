package io.github.damienllado.snapkeymapper;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.animation.ValueAnimator;
import android.content.res.Configuration;
import android.graphics.drawable.Drawable;
import android.text.Editable;
import android.util.TypedValue;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.ViewGroup;
import android.view.animation.OvershootInterpolator;
import android.view.View;
import android.widget.CompoundButton;
import android.view.HapticFeedbackConstants;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import java.util.List;

/** What the home screen, the finder and the actions gained on top of the original app. */
final class Home {
    private static final String TOGGLE = "listen-toggle", HOLD = "hold-time";

    private Home() {
    }

    /** The start/stop button, under the state card. */
    static void addToggle(final Activity activity, LinearLayout page) {
        Torch.watch(activity);
        TextView button = Ui.button(activity, "", true, new View.OnClickListener() {
            @Override public void onClick(final View view) {
                if (deaf()) {
                    ListenService.restart(activity, new Runnable() {
                        @Override public void run() {
                            refreshLater(activity, view, 300);
                        }
                    });
                    return;
                }
                if (ListenService.running) {
                    Prefs.pause(activity);
                    activity.stopService(new Intent(activity, ListenService.class));
                } else {
                    activity.startForegroundService(new Intent(activity, ListenService.class));
                    Prefs.active(activity, true);
                    PhoneView.poke();
                }
                refreshLater(activity, view, 300);
            }
        });
        dressHero(activity, (LinearLayout) page.getChildAt(page.getChildCount() - 1));
        button.setTag(TOGGLE);
        button.setVisibility(View.GONE);
        Ui.add(page, button, 10);
    }

    /** The phone stands on the scene itself and speaks through a bubble. */
    private static void dressHero(Activity activity, LinearLayout hero) {
        hero.setBackground(null);
        hero.setElevation(0);
        hero.setClipChildren(false);
        hero.setClipToPadding(false);
        hero.setOrientation(LinearLayout.VERTICAL);
        hero.setGravity(Gravity.START);
        hero.setPadding(0, Ui.dp(activity, 2), 0, 0);
        View words = hero.getChildAt(0), actor = hero.getChildAt(1);
        words.setLayoutParams(new LinearLayout.LayoutParams(-2, -2));
        actor.setLayoutParams(stage(activity));
        TextView state = (TextView) ((LinearLayout) words).getChildAt(0);
        state.setBackground(new Toy.Bubble(activity));
        state.setTextColor(Toy.INK);
        state.setTextSize(17);
        state.setGravity(Gravity.CENTER);
        state.setMinWidth(Ui.dp(activity, 210));
        state.setMaxWidth(Ui.dp(activity, 330));
        state.setPadding(Ui.dp(activity, 18), Ui.dp(activity, 13), Ui.dp(activity, 18), Ui.dp(activity, 30));
        state.addTextChangedListener(new Pop(state));
    }

    private static LinearLayout.LayoutParams stage(Activity activity) {
        LinearLayout.LayoutParams size = new LinearLayout.LayoutParams(Ui.dp(activity, 270), Ui.dp(activity, 228));
        size.gravity = Gravity.END;
        size.topMargin = -Ui.dp(activity, 20);
        return size;
    }

    /** The bubble bounces when the phone has something new to say. */
    private static final class Pop implements TextWatcher, Runnable {
        private final TextView view;
        private String last = "";

        Pop(TextView view) {
            this.view = view;
        }

        @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {
        }

        @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
        }

        @Override public void afterTextChanged(Editable s) {
            Fast.MAIN.post(this);
        }

        /** Once per refresh, on the final text. */
        @Override public void run() {
            String now = view.getText().toString();
            if (now.equals(last)) return;
            boolean first = last.isEmpty();
            last = now;
            if (first || !view.isShown() || !ValueAnimator.areAnimatorsEnabled()) return;
            view.setPivotX(view.getWidth() * 0.6f);
            view.setPivotY(view.getHeight());
            view.setScaleX(0.8f);
            view.setScaleY(0.8f);
            view.animate().scaleX(1).scaleY(1).setDuration(420).setInterpolator(new OvershootInterpolator(2.6f)).start();
        }
    }

    // ---- day and night

    private static final String[] THEMES = {"auto", "day", "night"};

    private static String theme(Context context) {
        return context.getSharedPreferences("settings", 0).getString("theme", "auto");
    }

    /** Applied to every screen before it is built. "auto" leaves the phone's own choice. */
    static void applyTheme(Context context, Configuration configuration) {
        String theme = theme(context);
        if (theme.equals("auto")) return;
        configuration.uiMode = configuration.uiMode & ~Configuration.UI_MODE_NIGHT_MASK
                | (theme.equals("night") ? Configuration.UI_MODE_NIGHT_YES : Configuration.UI_MODE_NIGHT_NO);
    }

    private static int themeName(String theme) {
        return theme.equals("day") ? R.string.theme_day : theme.equals("night") ? R.string.theme_night : R.string.theme_auto;
    }

    /** The theme button of the top bar, before the language one. */
    static void addTheme(final Activity activity, View topBar) {
        LinearLayout bar = (LinearLayout) topBar;
        TextView name = (TextView) bar.getChildAt(0);
        Drawable logo = activity.getDrawable(R.mipmap.ic_launcher);
        logo.setBounds(0, 0, Ui.dp(activity, 34), Ui.dp(activity, 34));
        name.setCompoundDrawables(logo, null, null, null);
        name.setCompoundDrawablePadding(Ui.dp(activity, 9));
        name.setGravity(Gravity.CENTER_VERTICAL);
        name.setMaxLines(1);
        name.setAutoSizeTextTypeUniformWithConfiguration(12, 20, 1, TypedValue.COMPLEX_UNIT_SP);
        name.getLayoutParams().height = Ui.dp(activity, 40);
        bar.setPadding(Ui.dp(activity, 16), Ui.dp(activity, 8), Ui.dp(activity, 8), Ui.dp(activity, 8));
        final String now = theme(activity);
        TextView button = new Toy.Button(activity, Ui.night ? 0xFF8F7BFF : Toy.YELLOW);
        button.setText(now.equals("auto") ? "◐\uFE0E" : now.equals("day") ? "☀\uFE0E" : "☾\uFE0E");
        button.setTextSize(now.equals("auto") ? 27 : 18);
        button.setIncludeFontPadding(false);
        button.setTypeface(Ui.display);
        button.setGravity(Gravity.CENTER);
        button.setTextColor(Toy.INK);
        button.setPadding(0, 0, 0, 0);
        button.setContentDescription(activity.getString(themeName(now)));
        button.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View view) {
                String next = THEMES[now.equals("auto") ? 1 : now.equals("day") ? 2 : 0];
                activity.getSharedPreferences("settings", 0).edit().putString("theme", next).apply();
                Toast.makeText(activity, themeName(next), Toast.LENGTH_SHORT).show();
                activity.recreate();
            }
        });
        LinearLayout.LayoutParams size = new LinearLayout.LayoutParams(Ui.dp(activity, 48), Ui.dp(activity, 48));
        size.rightMargin = Ui.dp(activity, 8);
        bar.addView(button, 1, size);
        for (int i = 2; i < bar.getChildCount(); i++) {
            TextView old = (TextView) bar.getChildAt(i);
            boolean menu = i == bar.getChildCount() - 1;
            old.setBackground(Ui.shape(activity, Ui.card, 16, Ui.outline));
            old.setTypeface(Ui.display);
            old.setMinHeight(Ui.dp(activity, menu ? 44 : 42));
            old.setGravity(Gravity.CENTER);
            old.setTextColor(Ui.ink);
            old.setOnTouchListener(SQUEEZE);
        }
    }

    /** Small controls shrink a little under the finger. */
    static final View.OnTouchListener SQUEEZE = new View.OnTouchListener() {
        @Override public boolean onTouch(View view, MotionEvent event) {
            int action = event.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN) {
                view.animate().scaleX(0.88f).scaleY(0.88f).setDuration(70).start();
            } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                view.animate().scaleX(1).scaleY(1).setDuration(320).setInterpolator(new OvershootInterpolator(3)).start();
            }
            return false;
        }
    };

    /** The same phone walks through the setup with the person. */
    static void addGuide(Activity activity, final LinearLayout page) {
        Fast.MAIN.post(new Runnable() {
            @Override public void run() {
                rename(page);
            }
        });
        Object kept = page.getTag();
        PhoneView phone = kept instanceof PhoneView ? (PhoneView) kept : new PhoneView(activity);
        page.setTag(phone);
        phone.setMood(PhoneView.HAPPY);
        LinearLayout.LayoutParams size = stage(activity);
        size.topMargin = Ui.dp(activity, 34);
        size.bottomMargin = Ui.dp(activity, 18);
        page.addView(phone, size);
        // He jumps for a step just completed.
        int done = SetupActivity.done(activity);
        Object before = phone.getTag(R.string.btn_start);
        phone.setTag(R.string.btn_start, done);
        if (before instanceof Integer && done > (Integer) before) PhoneView.poke();
    }

    /** A page rebuilt by a rotation or a new theme must not obey again the tap that first opened it. */
    static void fresh(Activity activity, android.os.Bundle state) {
        if (state != null) activity.getIntent().replaceExtras((android.os.Bundle) null);
    }

    private static void rename(ViewGroup group) {
        for (int i = 0; i < group.getChildCount(); i++) {
            View child = group.getChildAt(i);
            if (child instanceof ViewGroup) {
                rename((ViewGroup) child);
            } else if (child instanceof TextView) {
                String now = ((TextView) child).getText().toString(), own = Ui.brand(now);
                if (!own.equals(now)) ((TextView) child).setText(own);
            }
        }
    }

    /** Running, but Android withholds the log. */
    private static boolean deaf() {
        return ListenService.running && ListenService.access == ListenService.NO_ACCESS;
    }

    /** How long is long: the person decides. Shown with the long press chosen. */
    private static void addHold(final Activity activity, LinearLayout card) {
        LinearLayout box = new LinearLayout(activity);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setTag(HOLD);
        final TextView title = Ui.text(activity, "", 15, Ui.ink);
        title.setTypeface(Ui.display);
        box.addView(title);
        final SeekBar bar = new SeekBar(activity);
        bar.setMinimumHeight(Ui.dp(activity, 48));
        bar.setPadding(Ui.dp(activity, 20), Ui.dp(activity, 8), Ui.dp(activity, 20), Ui.dp(activity, 8));
        Toy.Knob.dress(bar);
        bar.setMax((Keys.HOLD_MAX - Keys.HOLD_MIN) / Keys.HOLD_STEP);
        bar.setProgress((Keys.holdMs(activity) - Keys.HOLD_MIN) / Keys.HOLD_STEP);
        holdTitle(activity, title, bar);
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar seek, int progress, boolean byHand) {
                Keys.holdMs(activity, Keys.HOLD_MIN + progress * Keys.HOLD_STEP);
                holdTitle(activity, title, bar);
                if (byHand) seek.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
            }

            @Override public void onStartTrackingTouch(SeekBar seek) {
            }

            @Override public void onStopTrackingTouch(SeekBar seek) {
            }
        });
        box.addView(bar, new LinearLayout.LayoutParams(-1, -2));
        box.addView(Ui.body(activity, activity.getString(R.string.hold_help)));
        Ui.add(card, box, 16);
    }

    private static void holdTitle(Activity activity, TextView title, SeekBar bar) {
        String seconds = String.format(activity.getResources().getConfiguration().getLocales().get(0), "%.1f",
                Keys.holdMs(activity) / 1000f);
        title.setText(activity.getString(R.string.hold_title, seconds));
        bar.setContentDescription(title.getText());
    }

    /** For phones that report a short press as a long one, and the other way round. */
    static void addSwap(final Activity activity, LinearLayout card) {
        addHold(activity, card);
        Switch swap = new Switch(activity);
        swap.setText(R.string.swap_title);
        swap.setTextSize(15);
        swap.setTextColor(Ui.ink);
        Toy.Knob.dress(swap);
        swap.setMinHeight(Ui.dp(activity, 48));
        swap.setChecked(Keys.swapped(activity));
        swap.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override public void onCheckedChanged(CompoundButton button, boolean on) {
                Keys.swapped(activity, on);
            }
        });
        Ui.add(card, swap, 12);
        Ui.add(card, Ui.body(activity, activity.getString(R.string.swap_help)), 0);
    }

    /** Runs at the end of every refresh of the home screen. */
    static void refresh(Activity activity, TextView state) {
        boolean ready = SetupActivity.done(activity) == SetupActivity.TOTAL;
        boolean running = ListenService.running;
        boolean target = Prefs.hasAnyTarget(activity);
        if (deaf()) {
            state.setText(R.string.log_denied);
        } else if (!running && ready && target && !Prefs.paused(activity)) {
            state.setText(R.string.notif_stopped_title);
        }
        View phone = activity.getWindow().getDecorView().findViewWithTag(PhoneView.TAG);
        if (phone != null && deaf()) {
            ((PhoneView) phone).setMood(PhoneView.WORRIED);
        }
        View hold = activity.getWindow().getDecorView().findViewWithTag(HOLD);
        if (hold != null) hold.setVisibility(Prefs.gesture(activity).equals("long") ? View.VISIBLE : View.GONE);
        View toggle = activity.getWindow().getDecorView().findViewWithTag(TOGGLE);
        if (toggle != null) {
            ((TextView) toggle).setText(deaf() ? R.string.listen_restart : running ? R.string.btn_stop : R.string.btn_start);
            ((Toy.Button) toggle).color(running && !deaf() ? 0xFFFF8FA3 : Toy.GREEN);
            toggle.setVisibility(ready && (running || target) ? View.VISIBLE : View.GONE);
        }
        if (running && ListenService.access != ListenService.HEARD) watch(activity, state);
    }

    private static void refreshLater(final Activity activity, View view, long delay) {
        Object old = view.getTag(R.string.btn_start);
        if (old instanceof Runnable) view.removeCallbacks((Runnable) old);
        Runnable next = new Runnable() {
            @Override public void run() {
                if (activity.hasWindowFocus()) activity.onWindowFocusChanged(true);
            }
        };
        view.setTag(R.string.btn_start, next);
        view.postDelayed(next, delay);
    }

    /** Waits for the log without building the page again: only a change does that. */
    private static void watch(final Activity activity, final View view) {
        final int access = ListenService.access;
        final boolean running = ListenService.running;
        Object old = view.getTag(R.string.btn_stop);
        if (old instanceof Runnable) view.removeCallbacks((Runnable) old);
        Runnable next = new Runnable() {
            @Override public void run() {
                if (!view.isAttachedToWindow() || !activity.hasWindowFocus()) return;
                if (ListenService.access != access || ListenService.running != running) activity.onWindowFocusChanged(true);
                else if (running && access != ListenService.HEARD) view.postDelayed(this, 700);
            }
        };
        view.setTag(R.string.btn_stop, next);
        view.postDelayed(next, 700);
    }

    /** False when the picked line can never work: says why instead of pretending it is saved. */
    static boolean accept(Activity activity, List<String> captured, String pattern) {
        int result = Keys.learn(activity, captured, pattern);
        if (result == Keys.REFUSED) {
            new AlertDialog.Builder(activity).setMessage(R.string.finder_unusable)
                    .setPositiveButton(android.R.string.ok, null).show();
            return false;
        }
        if (result == Keys.SIMPLE) Toast.makeText(activity, R.string.finder_simple, Toast.LENGTH_LONG).show();
        return true;
    }

    /** Links that show a page wait for the unlock like apps do; timers, camera and the rest do not need it. */
    static void openLink(Context context, String link, boolean unlockFirst) {
        if (unlockFirst && !(context instanceof Activity) && !link.startsWith("snapkey:")
                && Actions.locked(context)) {
            Intent intent = Prefs.intent(context, link).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            if (Intent.ACTION_VIEW.equals(intent.getAction())) {
                UnlockActivity.open(context, intent);
                return;
            }
        }
        Prefs.open(context, link);
    }
}
