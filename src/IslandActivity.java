package io.github.damienllado.snapkeymapper;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ArgbEvaluator;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.res.Configuration;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Insets;
import android.graphics.LinearGradient;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.Build;
import android.os.Bundle;
import android.os.SystemClock;
import android.text.TextUtils;
import android.view.DisplayCutout;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.view.animation.LinearInterpolator;
import android.view.animation.PathInterpolator;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.lang.ref.WeakReference;

/** The island: grows out of the front camera, over whatever is on the screen, and goes back into it. */
public class IslandActivity extends Activity {
    private static final long OPENING = 560, CLOSING = 220, READY = 120, ALONE = 6000;
    private static final ArgbEvaluator MIX = new ArgbEvaluator();
    private static WeakReference<IslandActivity> open = new WeakReference<>(null);

    private Stage stage;
    private boolean leaving, seen;
    private long since;
    private float fromX, fromY;
    private final Runnable alone = this::leave;

    /** True when the island was out: it goes back. */
    static boolean putAway() {
        IslandActivity page = open.get();
        if (page == null || page.leaving || page.isFinishing() || page.isDestroyed()) return false;
        page.leave();
        return true;
    }

    static boolean closing() {
        IslandActivity page = open.get();
        return page != null && page.leaving && !page.isFinishing() && !page.isDestroyed();
    }

    @Override protected void attachBaseContext(Context base) {
        super.attachBaseContext(Lang.wrap(base));
    }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        open = new WeakReference<>(this);
        since = SystemClock.uptimeMillis();
        setShowWhenLocked(true);
        setTurnScreenOn(true);
        setTitle(R.string.island_title);
        Window window = getWindow();
        window.setDecorFitsSystemWindows(false);
        window.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS | WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        window.setStatusBarColor(0);
        window.setNavigationBarColor(0);
        window.setNavigationBarContrastEnforced(false);
        window.setDimAmount(0.2f);
        WindowManager.LayoutParams look = window.getAttributes();
        look.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS;
        // Frosted glass: the phone blurs what is behind, unless it saves battery.
        boolean blur = Build.VERSION.SDK_INT >= 31 && getWindowManager().isCrossWindowBlurEnabled();
        if (blur) {
            window.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND);
            look.setBlurBehindRadius(Ui.dp(this, 22));
        }
        window.setAttributes(look);
        Context dark = IslandCard.scaled(this);
        Ui.init(dark);
        stage = new Stage(dark, state == null && ValueAnimator.areAnimatorsEnabled(), blur);
        Ui.init(this);
        setContentView(stage, new ViewGroup.LayoutParams(-1, -1));
        window.getInsetsController().setSystemBarsAppearance(0, 24);
        if (state == null) stage.post(() -> stage.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK));
        if (Build.VERSION.SDK_INT >= 33) {
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT, this::leave);
        }
        alone();
    }

    /** Over the lock screen nobody may be there to put it away. */
    private void alone() {
        stage.removeCallbacks(alone);
        if (Actions.locked(this)) stage.postDelayed(alone, ALONE);
    }

    @Override public boolean dispatchTouchEvent(MotionEvent event) {
        if (leaving || SystemClock.uptimeMillis() - since < READY) return true;
        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            fromX = event.getX();
            fromY = event.getY();
            alone();
        } else if (action == MotionEvent.ACTION_MOVE && fromY - event.getY() > Ui.dp(this, 24) && fromY - event.getY() > 1.5f * Math.abs(event.getX() - fromX)) {
            // Pushed back up, where it came from.
            MotionEvent cancel = MotionEvent.obtain(event);
            cancel.setAction(MotionEvent.ACTION_CANCEL);
            super.dispatchTouchEvent(cancel);
            cancel.recycle();
            leave();
            return true;
        }
        return super.dispatchTouchEvent(event);
    }

    @Override public void onWindowFocusChanged(boolean focused) {
        super.onWindowFocusChanged(focused);
        seen |= focused;
    }

    /** Something else took the screen: the island is over. */
    @Override protected void onStop() {
        super.onStop();
        // Not yet seen: the screen is still waking up.
        if (seen && !isChangingConfigurations()) finish();
    }

    @Override public void onBackPressed() {
        leave();
    }

    @Override public void finish() {
        super.finish();
        overridePendingTransition(0, 0);
    }

    private void leave() {
        if (leaving) return;
        leaving = true;
        stage.removeCallbacks(alone);
        if (!ValueAnimator.areAnimatorsEnabled() || !stage.isAttachedToWindow() || stage.getWidth() == 0) finish();
        else {
            stage.close(this::finish);
            // The key waits for this page to be gone: it must go even if its motion stops half way.
            Fast.MAIN.postDelayed(this::finish, CLOSING + 400);
        }
    }

    private void edit() {
        Intent page = new Intent(this, IslandPageActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        if (Actions.locked(this)) UnlockActivity.open(this, page);
        else startActivities(new Intent[]{new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                | Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP), page});
        leave();
    }

    private void press(IslandCard.Item item) {
        if (leaving) return;
        item.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
        alone();
        // Not as this page: with the phone locked an app must wait for the unlock.
        Context outside = Lang.wrap(getApplicationContext());
        try {
            Prefs.run(outside, item.step, true);
        } catch (RuntimeException e) {
            item.performHapticFeedback(HapticFeedbackConstants.REJECT);
            stage.wrong(Home.reason(this, item.step, e), e instanceof Actions.Failed ? ((Actions.Failed) e).screen : null);
            return;
        }
        if (IslandCard.lit(this, item.step) == null) {
            leave();
            return;
        }
        // Long enough to see it change; one more tap starts the time again.
        item.postDelayed(() -> {
            item.show();
            stage.told(item.step);
        }, 90);
        stage.removeCallbacks(alone);
        stage.postDelayed(alone, 900);
    }

    // ---- its shape and its motion

    /** The whole screen; only what is inside the moving outline is drawn. */
    private final class Stage extends FrameLayout {
        private final Context dark;
        private final FrameLayout body;
        private final LinearLayout inside;
        private final IslandCard card;
        private LinearLayout foot;
        private TextView said, change;
        private final boolean wide = getResources().getConfiguration().orientation == Configuration.ORIENTATION_LANDSCAPE;
        private final float dp = getResources().getDisplayMetrics().density;
        /** The camera; the capsule around it; the open island; and what is drawn now. */
        private final RectF hole = new RectF(), whole = new RectF(), now = new RectF();
        private final Paint rim = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final int glass;
        private final Paint face = new Paint(Paint.ANTI_ALIAS_FLAG);
        /** How much of it is glass: none around the camera, all when it is open. */
        private float clear;
        private float round;
        private final Rect safe = new Rect();
        /** On its side the phone has the camera to the left or to the right. */
        private int side;
        private boolean enter;
        private ValueAnimator motion;

        Stage(Context dark, boolean enter, boolean blur) {
            super(dark);
            glass = IslandCard.glass(blur);
            this.dark = dark;
            this.enter = enter;
            setWillNotDraw(false);
            rim.setStyle(Paint.Style.STROKE);
            rim.setStrokeWidth(dp);
            body = new FrameLayout(dark);
            body.setClipToOutline(true);
            body.setOutlineProvider(new ViewOutlineProvider() {
                @Override public void getOutline(View view, Outline outline) {
                    outline.setRoundRect(Math.round(now.left), Math.round(now.top), Math.round(now.right), Math.round(now.bottom), round);
                }
            });
            inside = new LinearLayout(dark);
            inside.setOrientation(LinearLayout.VERTICAL);
            inside.setGravity(Gravity.CENTER_VERTICAL);
            card = new IslandCard(dark, wide, IslandActivity.this::press);
            if (card.items.isEmpty()) empty();
            else inside.addView(card, new LinearLayout.LayoutParams(-1, -2));
            if (!wide && !card.items.isEmpty()) foot();
            body.addView(inside);
            addView(body, new LayoutParams(-1, -1));
            setAccessibilityPaneTitle(getString(R.string.island_title));
            setOnApplyWindowInsetsListener((v, insets) -> {
                Insets bars = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                safe.set(bars.left, bars.top, bars.right, bars.bottom);
                camera(insets.getDisplayCutout());
                requestLayout();
                return insets;
            });
        }

        private void empty() {
            TextView text = Ui.text(dark, getString(R.string.island_empty), 16, Ui.ink);
            text.setTypeface(Ui.medium);
            text.setGravity(Gravity.CENTER);
            text.setPadding(0, Ui.dp(dark, 12), 0, Ui.dp(dark, 16));
            inside.addView(text, new LinearLayout.LayoutParams(-1, -2));
            TextView go = Ui.button(dark, getString(R.string.island_add), true, v -> edit());
            inside.addView(go, new LinearLayout.LayoutParams(-1, -2));
        }

        /** What just happened, and the way to change what is here. */
        private void foot() {
            foot = new LinearLayout(dark);
            foot.setGravity(Gravity.CENTER_VERTICAL);
            said = Ui.text(dark, "", 14, Ui.muted);
            said.setMaxLines(2);
            said.setEllipsize(TextUtils.TruncateAt.END);
            said.setAccessibilityLiveRegion(ACCESSIBILITY_LIVE_REGION_POLITE);
            foot.addView(said, new LinearLayout.LayoutParams(0, -2, 1));
            change = Ui.text(dark, getString(R.string.island_edit), 14, Ui.ink);
            change.setTypeface(Ui.display);
            change.setGravity(Gravity.CENTER_VERTICAL | Gravity.END);
            change.setMinHeight(Ui.dp(dark, 48));
            change.setMinWidth(Ui.dp(dark, 64));
            change.setOnClickListener(v -> edit());
            foot.addView(change, new LinearLayout.LayoutParams(-2, -2));
            LinearLayout.LayoutParams full = new LinearLayout.LayoutParams(-1, Ui.dp(dark, 48));
            full.topMargin = Ui.dp(dark, 6);
            full.leftMargin = full.rightMargin = Ui.dp(dark, 8);
            inside.addView(foot, full);
        }

        /** On or off, now that it was tapped. */
        void told(Prefs.Step step) {
            Boolean lit = IslandCard.lit(IslandActivity.this, step);
            if (said == null || lit == null) return;
            said.setTextColor(lit ? Ui.accent : Ui.muted);
            said.setText(step.label(dark) + ": " + getString(lit ? R.string.tile_on : R.string.tile_off));
        }

        /** It did not work: why, and where to put it right. */
        void wrong(String why, String screen) {
            if (said == null) {
                android.widget.Toast.makeText(IslandActivity.this, why, android.widget.Toast.LENGTH_LONG).show();
                leave();
                return;
            }
            said.setText(Ui.brand(why));
            said.setTextColor(Ui.error);
            if (screen == null) {
                said.setOnClickListener(null);
                said.setClickable(false);
                change.setText(R.string.island_edit);
                change.setOnClickListener(v -> edit());
                return;
            }
            change.setText(R.string.perm_allow);
            OnClickListener right = v -> {
                try {
                    startActivity(new Intent(screen).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                } catch (RuntimeException none) {
                    // A phone without that page: the words stay.
                    return;
                }
                leave();
            };
            change.setOnClickListener(right);
            said.setOnClickListener(right);
        }

        /** Where the front camera is; the middle of the top edge when there is none. */
        private void camera(DisplayCutout cutout) {
            hole.setEmpty();
            side = 0;
            if (cutout == null) return;
            Rect rough = cutout.getBoundingRectTop();
            if (rough.isEmpty() && wide) {
                side = cutout.getBoundingRectLeft().isEmpty() ? 1 : -1;
                rough = side < 0 ? cutout.getBoundingRectLeft() : cutout.getBoundingRectRight();
            }
            if (rough.isEmpty()) {
                side = 0;
                return;
            }
            RectF exact = new RectF(rough);
            Path path = Build.VERSION.SDK_INT >= 31 ? cutout.getCutoutPath() : null;
            if (path != null && !path.isEmpty()) {
                RectF drawn = new RectF();
                path.computeBounds(drawn, true);
                if (!drawn.isEmpty() && exact.contains(drawn.centerX(), drawn.centerY())) exact = drawn;
            }
            // Often given as a strip that starts at the edge of the screen: the camera is at its inner end.
            if (side == 0 && exact.height() > exact.width()) exact.top = exact.bottom - exact.width();
            if (side < 0 && exact.width() > exact.height()) exact.left = exact.right - exact.height();
            if (side > 0 && exact.width() > exact.height()) exact.right = exact.left + exact.height();
            hole.set(exact);
        }

        private float width(int screen) {
            float room = screen - 24 * dp;
            if (!wide) return Math.min(room, 440 * dp);
            int columns = card.items.isEmpty() ? 3 : IslandCard.columns(card.items.size(), true);
            return Math.min(room, (64 + 89 * columns) * dp);
        }

        @Override protected void onMeasure(int width, int height) {
            super.onMeasure(width, height);
            float edge = side != 0 ? 80 * dp : 32 * dp;
            inside.measure(MeasureSpec.makeMeasureSpec((int) (width(MeasureSpec.getSize(width)) - edge), MeasureSpec.EXACTLY),
                    MeasureSpec.makeMeasureSpec(MeasureSpec.getSize(height), MeasureSpec.AT_MOST));
        }

        @Override protected void onLayout(boolean changed, int l, int t, int r, int b) {
            super.onLayout(changed, l, t, r, b);
            int w = r - l;
            if (hole.isEmpty()) hole.set(w / 2f - 11 * dp, 10 * dp, w / 2f + 11 * dp, 32 * dp);
            float all = width(w);
            if (side == 0) {
                float left = (w - all) / 2, top = Math.min(12 * dp, Math.max(4 * dp, hole.centerY() - 20 * dp));
                int from = (int) (Math.max(wide ? 0 : safe.top, hole.bottom + 6 * dp) + 8 * dp), x = (int) (left + 16 * dp);
                inside.layout(x, from, x + inside.getMeasuredWidth(), from + inside.getMeasuredHeight());
                whole.set(left, top, left + all, inside.getBottom() + (foot == null ? 16 : 4) * dp);
            } else {
                float tall = inside.getMeasuredHeight() + 32 * dp;
                float left = side < 0 ? Math.max(8 * dp, hole.left - 12 * dp) : Math.min(w - 8 * dp, hole.right + 12 * dp) - all;
                float top = Math.max(8 * dp, Math.min(b - t - tall - 8 * dp, hole.centerY() - tall / 2));
                int x = (int) (left + (side < 0 ? 64 : 16) * dp), y = (int) (top + 16 * dp);
                inside.layout(x, y, x + inside.getMeasuredWidth(), y + inside.getMeasuredHeight());
                whole.set(left, top, left + all, top + tall);
            }
            if (motion != null && motion.isRunning()) return;
            if (enter && getWidth() > 0) {
                enter = false;
                out();
            } else if (!enter && !leaving) {
                shape(1, 1, 1);
            }
        }

        /** First a capsule around the camera, then as wide as it gets, then as tall. */
        private void shape(float born, float across, float down) {
            float capsule = Math.max(hole.height() + 12 * dp, 38 * dp), small = 28 * dp + (capsule - 28 * dp) * born;
            float x = hole.centerX(), y = hole.centerY();
            now.left = x - small / 2 + (whole.left - x + small / 2) * across;
            now.right = x + small / 2 + (whole.right - x - small / 2) * across;
            now.top = y - small / 2 + (whole.top - y + small / 2) * Math.min(1, down);
            now.bottom = y + small / 2 + (whole.bottom - y - small / 2) * down;
            clear(down * 1.6f);
            outline();
        }

        private void clear(float part) {
            clear = Math.max(0, Math.min(1, part));
            face.setColor((Integer) MIX.evaluate(clear, Color.BLACK, glass));
        }

        private void outline() {
            round = Math.min(32 * dp, Math.min(now.width(), now.height()) / 2);
            body.invalidateOutline();
            invalidate();
        }

        @Override protected void dispatchDraw(Canvas canvas) {
            canvas.drawRoundRect(now, round, round, face);
            super.dispatchDraw(canvas);
            // Light falls on the upper edge of the glass.
            float half = dp / 2;
            rim.setShader(new LinearGradient(0, now.top, 0, now.bottom, Ui.night ? 0x66FFFFFF : 0xFFFFFFFF, Ui.night ? 0x1FFFFFFF : 0x66FFFFFF, Shader.TileMode.CLAMP));
            rim.setAlpha((int) (255 * (0.2f + 0.8f * clear)));
            canvas.drawRoundRect(now.left + half, now.top + half, now.right - half, now.bottom - half, round - half, round - half, rim);
        }

        private void out() {
            shape(0, 0, 0);
            fade(0);
            motion = ValueAnimator.ofFloat(0, OPENING / 1000f);
            motion.setDuration(OPENING);
            motion.setInterpolator(new LinearInterpolator());
            motion.addUpdateListener(a -> {
                float time = (Float) a.getAnimatedValue();
                shape(Math.min(1, time / 0.09f), spring(time, 0.84f, 20), spring(time - 0.09f, 0.82f, 18));
                fade(time);
            });
            motion.start();
        }

        /** Things appear once there is room for them, from the camera outwards. */
        private void fade(float time) {
            for (IslandCard.Item item : card.items) {
                View line = (View) item.getParent();
                float away = Math.abs(item.getLeft() + item.getWidth() / 2f - line.getWidth() / 2f) / (88 * dp);
                float soft = soft((time - 0.13f - 0.018f * away) / 0.20f);
                item.setAlpha(soft);
                item.setTranslationY(-8 * dp * (1 - soft));
                item.setScaleX(0.8f + 0.2f * soft);
                item.setScaleY(0.8f + 0.2f * soft);
            }
            float last = soft((time - 0.25f) / 0.10f);
            if (foot != null) foot.setAlpha(last);
            if (card.items.isEmpty()) inside.setAlpha(last);
        }

        private float soft(float at) {
            at = Math.max(0, Math.min(1, at));
            return 1 - (1 - at) * (1 - at) * (1 - at);
        }

        void close(Runnable end) {
            if (motion != null) motion.cancel();
            RectF from = new RectF(now);
            float small = 28 * dp;
            RectF to = new RectF(hole.centerX() - small / 2, hole.centerY() - small / 2, hole.centerX() + small / 2, hole.centerY() + small / 2);
            PathInterpolator away = new PathInterpolator(0.3f, 0, 0.8f, 0.15f);
            motion = ValueAnimator.ofFloat(0, CLOSING);
            motion.setDuration(CLOSING);
            motion.setInterpolator(new LinearInterpolator());
            motion.addUpdateListener(a -> {
                float time = (Float) a.getAnimatedValue();
                inside.setAlpha(Math.max(0, 1 - time / 80));
                clear(1 - time / 150);
                float up = away.getInterpolation(Math.min(1, time / 160)), in = away.getInterpolation(Math.max(0, Math.min(1, (time - 60) / 160)));
                now.set(from.left + (to.left - from.left) * in, from.top + (to.top - from.top) * up,
                        from.right + (to.right - from.right) * in, from.bottom + (to.bottom - from.bottom) * up);
                outline();
            });
            motion.addListener(new AnimatorListenerAdapter() {
                @Override public void onAnimationEnd(Animator animation) {
                    end.run();
                }
            });
            motion.start();
            IslandActivity.this.getWindow().setDimAmount(0f);
            if (Build.VERSION.SDK_INT >= 31) IslandActivity.this.getWindow().clearFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND);
        }

        @Override public boolean onTouchEvent(MotionEvent event) {
            // Outside the island: it goes away.
            if (event.getActionMasked() == MotionEvent.ACTION_UP && !whole.contains(event.getX(), event.getY())) leave();
            return true;
        }
    }

    /** A weight on a spring let go at time 0: goes a little past 1 and settles there. */
    static float spring(float time, float damping, float speed) {
        if (time <= 0) return 0;
        double turn = speed * Math.sqrt(1 - damping * damping);
        return (float) (1 - Math.exp(-damping * speed * time) * (Math.cos(turn * time) + damping * speed / turn * Math.sin(turn * time)));
    }
}
