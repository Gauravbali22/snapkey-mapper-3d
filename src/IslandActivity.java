package io.github.damienllado.snapkeymapper;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.Rect;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.Surface;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.view.animation.AccelerateInterpolator;
import android.view.animation.OvershootInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import java.lang.ref.WeakReference;
import java.util.List;

/** The bubbles, over whatever is on the screen. */
public class IslandActivity extends Activity {
    private static WeakReference<IslandActivity> open = new WeakReference<>(null);

    private Field field;
    private boolean leaving;

    /** True when the bubbles were out: they go back. */
    static boolean putAway() {
        IslandActivity page = open.get();
        if (page == null || page.leaving || page.isFinishing() || page.isDestroyed()) return false;
        page.leave(null);
        return true;
    }

    @Override protected void attachBaseContext(Context base) {
        super.attachBaseContext(Lang.wrap(base));
    }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        open = new WeakReference<>(this);
        setShowWhenLocked(true);
        setTurnScreenOn(true);
        Ui.init(this);
        Window window = getWindow();
        window.setDecorFitsSystemWindows(false);
        window.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS);
        window.setStatusBarColor(0);
        window.setNavigationBarColor(0);
        window.setNavigationBarContrastEnforced(false);
        WindowManager.LayoutParams look = window.getAttributes();
        look.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS;
        look.dimAmount = 0.45f;
        look.flags |= WindowManager.LayoutParams.FLAG_DIM_BEHIND;
        if (Sheet.blur(this)) {
            look.flags |= WindowManager.LayoutParams.FLAG_BLUR_BEHIND;
            look.setBlurBehindRadius(Ui.dp(this, 20));
            look.dimAmount = 0.28f;
        }
        window.setAttributes(look);
        field = new Field();
        for (int i = 0; i < Island.count(this); i++) field.addView(bubble(i));
        setContentView(field, new ViewGroup.LayoutParams(-1, -1));
        window.getInsetsController().setSystemBarsAppearance(0, 24);
        field.enter = state == null && ValueAnimator.areAnimatorsEnabled();
        if (state == null) field.post(() -> field.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK));
    }

    private boolean seen;

    @Override public void onWindowFocusChanged(boolean focused) {
        super.onWindowFocusChanged(focused);
        seen |= focused;
    }

    /** Something else took the screen: the bubbles are over. */
    @Override protected void onStop() {
        super.onStop();
        // Not yet seen: the screen is still waking up.
        if (seen && !isChangingConfigurations()) finish();
    }

    @Override public void onBackPressed() {
        leave(null);
    }

    @Override public void finish() {
        super.finish();
        overridePendingTransition(0, 0);
    }

    private View bubble(int index) {
        String slot = Island.slot(index);
        List<Prefs.Step> chain = Prefs.chain(this, slot);
        LinearLayout all = new LinearLayout(this);
        all.setOrientation(LinearLayout.VERTICAL);
        all.setGravity(Gravity.CENTER_HORIZONTAL);
        Glass.Tile disc = new Glass.Tile(this, Ui.night ? 0x80263747 : 0xB3FFFFFF, 31);
        disc.setGravity(Gravity.CENTER);
        ImageView icon;
        int plain = R.drawable.i_add;
        if (chain.isEmpty()) {
            icon = new ImageView(this);
            icon.setImageResource(R.drawable.i_add);
            icon.setColorFilter(Ui.ink);
        } else {
            Prefs.Step step = chain.get(0);
            plain = step.app ? 0 : Ui.actionIcon(step.value);
            icon = plain == 0 ? Ui.stepIcon(this, step, 42) : new ImageView(this);
            if (plain != 0) {
                icon.setImageResource(plain);
                icon.setColorFilter(Ui.ink);
            }
        }
        icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        int size = Ui.dp(this, plain != 0 ? 28 : 42);
        disc.addView(icon, new LinearLayout.LayoutParams(size, size));
        String name = chain.isEmpty() ? getString(R.string.target_none) : chain.get(0).label(this);
        disc.setContentDescription(name);
        all.addView(disc, new LinearLayout.LayoutParams(Ui.dp(this, 62), Ui.dp(this, 62)));
        TextView label = Ui.text(this, chain.isEmpty() ? "" : name, 11, 0xFFFFFFFF);
        label.setLineSpacing(0, 0.92f);
        label.setShadowLayer(Ui.dp(this, 3), 0, Ui.dp(this, 1), 0xB3000000);
        label.setTypeface(Ui.display);
        label.setMaxLines(2);
        label.setEllipsize(TextUtils.TruncateAt.END);
        label.setGravity(Gravity.CENTER);
        label.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        LinearLayout.LayoutParams under = new LinearLayout.LayoutParams(-1, -2);
        under.topMargin = Ui.dp(this, 2);
        all.addView(label, under);
        disc.setOnClickListener(v -> {
            if (leaving) return;
            if (chain.isEmpty()) {
                startActivity(new Intent(this, MainActivity.class).putExtra("island", true)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP));
                leave(null);
                return;
            }
            // Not as this page: with the phone locked the app must wait for the unlock.
            Context outside = Lang.wrap(getApplicationContext());
            String failed = History.run(outside, slot, false);
            if (failed != null) Toast.makeText(this, getString(R.string.toast_cannot_open, failed), Toast.LENGTH_LONG).show();
            leave(all);
        });
        return all;
    }

    private void leave(View chosen) {
        if (leaving) return;
        leaving = true;
        if (!ValueAnimator.areAnimatorsEnabled() || !field.isAttachedToWindow()) {
            finish();
            return;
        }
        field.back(chosen, this::finish);
    }

    /** Puts the bubbles in an arc around the key, in two rings when they are many. */
    private final class Field extends FrameLayout {
        private final Glass.Button hub;
        private final Rect safe = new Rect();
        private final float dp = getResources().getDisplayMetrics().density;
        private float hubX, hubY, facing;
        private boolean left = Island.left(IslandActivity.this);
        private float height = Island.height(IslandActivity.this);
        private float fromX, fromY;
        private boolean dragged;
        boolean enter;

        Field() {
            super(IslandActivity.this);
            setClipChildren(false);
            hub = new Glass.Button(getContext(), Ui.night ? 0x99263747 : 0xCCFFFFFF, 26);
            hub.icon(R.drawable.i_close, 22, Ui.ink);
            hub.setContentDescription(getString(android.R.string.cancel));
            hub.setOnClickListener(v -> leave(null));
            hub.setOnTouchListener((v, event) -> drag(event));
            addView(hub, new LayoutParams(Ui.dp(getContext(), 52), Ui.dp(getContext(), 52)));
            setOnClickListener(v -> leave(null));
            setOnApplyWindowInsetsListener((v, insets) -> {
                android.graphics.Insets bars = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                safe.set(bars.left, bars.top, bars.right, bars.bottom);
                requestLayout();
                return insets;
            });
        }

        private int turned() {
            return getDisplay() == null ? Surface.ROTATION_0 : getDisplay().getRotation();
        }

        @Override protected void onLayout(boolean changed, int l, int t, int r, int b) {
            int w = r - l, h = b - t;
            // The edge of the key, wherever turning the phone has put it.
            int turn = turned();
            float x, y;
            if (turn == Surface.ROTATION_90) {
                x = height * w;
                y = left ? h : 0;
                facing = left ? -90 : 90;
            } else if (turn == Surface.ROTATION_270) {
                x = (1 - height) * w;
                y = left ? 0 : h;
                facing = left ? 90 : -90;
            } else {
                boolean flipped = turn == Surface.ROTATION_180;
                x = left != flipped ? 0 : w;
                y = (flipped ? 1 - height : height) * h;
                facing = x == 0 ? 0 : 180;
            }
            float half = 26 * dp, edge = half + 6 * dp;
            hubX = Math.max(safe.left + edge, Math.min(w - safe.right - edge, x));
            hubY = Math.max(safe.top + edge, Math.min(h - safe.bottom - edge, y));
            put(hub, hubX, hubY, half);
            int count = getChildCount() - 1;
            Rect room = new Rect(safe.left + (int) (44 * dp), safe.top + (int) (36 * dp), w - safe.right - (int) (44 * dp), h - safe.bottom - (int) (54 * dp));
            for (float radius = 112; radius <= 172; radius += 6) {
                if (fits(radius, room) >= count) {
                    ring(radius, room, 0, count);
                    first();
                    return;
                }
            }
            // Too many for one arc: as many rings as it takes, each with the share that fits.
            int[] most = new int[4], share = new int[4];
            int rings = 1, places = most[0] = fits(96, room);
            while (places < count && rings < most.length) places += most[rings] = fits(96 + 92 * rings++, room);
            int left = count;
            for (int i = 0; i < rings; i++) left -= share[i] = places == 0 ? 0 : Math.min(most[i], count * most[i] / places);
            // What is left goes near the key first.
            for (int i = 0; i < rings; i++) {
                int more = Math.min(left, most[i] - share[i]);
                share[i] += more;
                left -= more;
            }
            share[rings - 1] += left;
            for (int i = 0, from = 0; i < rings; from += share[i++]) ring(96 + 92 * i, room, from, from + share[i]);
            first();
        }

        private void first() {
            if (!enter) return;
            enter = false;
            out();
        }

        private void put(View view, float x, float y, float up) {
            int half = view.getMeasuredWidth() / 2;
            view.layout((int) x - half, (int) (y - up), (int) x - half + view.getMeasuredWidth(), (int) (y - up) + view.getMeasuredHeight());
        }

        /** The widest piece of the arc that stays on the screen, in degrees from the direction the key faces. */
        private int[] arc(float radius, Rect room) {
            int[] longest = null;
            int start = 0;
            boolean inside = false;
            for (int a = -84; a <= 85; a++) {
                double turn = Math.toRadians(facing + a);
                boolean in = a <= 84 && room.contains((int) (hubX + radius * dp * Math.cos(turn)), (int) (hubY + radius * dp * Math.sin(turn)));
                if (in && !inside) start = a;
                if (!in && inside && (longest == null || a - 1 - start > longest[1] - longest[0])) longest = new int[]{start, a - 1};
                inside = in;
            }
            return longest;
        }

        private int fits(float radius, Rect room) {
            int[] arc = arc(radius, room);
            return arc == null ? 0 : (int) (Math.toRadians(arc[1] - arc[0]) * radius / 98) + 1;
        }

        private void ring(float radius, Rect room, int from, int to) {
            int count = to - from;
            if (count <= 0) return;
            int[] arc = arc(radius, room);
            if (arc == null) arc = new int[]{-60, 60};
            float step = count == 1 ? 0 : Math.min((float) Math.toDegrees(104 / radius), (arc[1] - arc[0]) / (count - 1f));
            float half = step * (count - 1) / 2, middle = Math.max(arc[0] + half, Math.min(arc[1] - half, 0));
            // The first bubble is always the highest one.
            boolean upwards = facing == 180;
            for (int i = 0; i < count; i++) {
                double turn = Math.toRadians(facing + middle + (upwards ? half - i * step : i * step - half));
                put(getChildAt(1 + from + i), (float) (hubX + radius * dp * Math.cos(turn)), (float) (hubY + radius * dp * Math.sin(turn)), 31 * dp);
            }
        }

        @Override protected void onMeasure(int width, int height) {
            super.onMeasure(width, height);
            for (int i = 1; i < getChildCount(); i++) {
                getChildAt(i).measure(MeasureSpec.makeMeasureSpec((int) (84 * dp), MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED));
            }
        }

        private float homeX(View view) {
            return hubX - (view.getLeft() + view.getWidth() / 2f);
        }

        private float homeY(View view) {
            return hubY - (view.getTop() + 31 * dp);
        }

        private void out() {
            hub.setAlpha(0);
            hub.setTranslationX((float) (-60 * dp * Math.cos(Math.toRadians(facing))));
            hub.setTranslationY((float) (-60 * dp * Math.sin(Math.toRadians(facing))));
            hub.animate().alpha(1).translationX(0).translationY(0).setDuration(320).setInterpolator(new OvershootInterpolator(1.6f)).start();
            for (int i = 1; i < getChildCount(); i++) {
                View view = getChildAt(i);
                view.setPivotX(view.getWidth() / 2f);
                view.setPivotY(31 * dp);
                view.setTranslationX(homeX(view));
                view.setTranslationY(homeY(view));
                view.setScaleX(0.2f);
                view.setScaleY(0.2f);
                view.setAlpha(0);
                view.animate().alpha(1).scaleX(1).scaleY(1).translationX(0).translationY(0).setStartDelay(40 + 32L * i)
                        .setDuration(430).setInterpolator(new OvershootInterpolator(1.5f)).start();
            }
        }

        /** Back into the key; the chosen one grows and fades instead. */
        void back(View chosen, Runnable end) {
            hub.animate().alpha(0).scaleX(0.4f).scaleY(0.4f).setStartDelay(60).setDuration(130).start();
            for (int i = 1; i < getChildCount(); i++) {
                View view = getChildAt(i);
                view.animate().cancel();
                if (view == chosen) view.animate().alpha(0).scaleX(1.5f).scaleY(1.5f).setStartDelay(0).setDuration(200).start();
                else view.animate().alpha(0).scaleX(0.2f).scaleY(0.2f).translationX(homeX(view)).translationY(homeY(view)).setStartDelay(0)
                        .setDuration(170).setInterpolator(new AccelerateInterpolator()).start();
            }
            postDelayed(end, 210);
        }

        /** Dragging the circle puts everything beside the key of this phone. */
        private boolean drag(MotionEvent event) {
            if (turned() != Surface.ROTATION_0) return false;
            float x = event.getRawX(), y = event.getRawY();
            int action = event.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN) {
                fromX = x;
                fromY = y;
                dragged = false;
            } else if (action == MotionEvent.ACTION_MOVE) {
                int slop = ViewConfiguration.get(getContext()).getScaledTouchSlop();
                if (!dragged && Math.hypot(x - fromX, y - fromY) < slop) return false;
                dragged = true;
                hub.setPressed(false);
                left = x < getWidth() / 2f;
                height = Math.max(0.05f, Math.min(0.95f, y / Math.max(1, getHeight())));
                requestLayout();
            } else if (dragged && (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL)) {
                Island.place(getContext(), left, height);
                hub.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                hub.setPressed(false);
                return true;
            }
            return dragged;
        }
    }
}
