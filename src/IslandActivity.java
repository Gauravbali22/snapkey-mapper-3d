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
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.Build;
import android.os.Bundle;
import android.os.SystemClock;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.view.WindowMetrics;
import android.view.animation.LinearInterpolator;
import android.view.animation.PathInterpolator;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.lang.ref.WeakReference;

/** The island: a card of dark glass that opens just below the front camera, over whatever is on the screen. */
public class IslandActivity extends Activity {
    private static final long OPENING = 560, CLOSING = 220, READY = 120, ALONE = 6000;
    private static final int BLUR = 30;
    private static final ArgbEvaluator MIX = new ArgbEvaluator();
    private static WeakReference<IslandActivity> open = new WeakReference<>(null);

    private Stage stage;
    private boolean leaving, seen, outside;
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
        window.addFlags(WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN);
        Context dark = IslandCard.dark(this);
        Ui.init(dark);
        boolean blur = Build.VERSION.SDK_INT >= 31 && getWindowManager().isCrossWindowBlurEnabled(), moves = state == null && ValueAnimator.areAnimatorsEnabled();
        stage = new Stage(dark, moves, blur);
        Ui.init(this);
        // The phone blurs only what is behind this window, in the shape of its background: the rest of the screen stays as it is.
        window.setBackgroundDrawable(Ui.shape(this, 0, IslandCard.ROUND, 0));
        WindowMetrics screen = getWindowManager().getMaximumWindowMetrics();
        Insets bars = screen.getWindowInsets().getInsetsIgnoringVisibility(WindowInsets.Type.statusBars() | WindowInsets.Type.displayCutout());
        int width = Math.min(screen.getBounds().width() - bars.left - bars.right - 2 * Ui.dp(this, 18), Ui.dp(this, stage.most()));
        WindowManager.LayoutParams look = window.getAttributes();
        look.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS;
        look.setFitInsetsTypes(0);
        look.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
        look.y = Math.max(bars.top, Ui.dp(this, 24)) + Ui.dp(this, stage.wide ? 4 : 8);
        look.width = width;
        look.height = stage.tall(width, screen.getBounds().height() - look.y - Ui.dp(this, 8));
        window.setAttributes(look);
        setContentView(stage, new FrameLayout.LayoutParams(look.width, look.height, Gravity.TOP | Gravity.CENTER_HORIZONTAL));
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
        // This window gets the touches around it too: there, it goes away.
        if (action == MotionEvent.ACTION_DOWN) outside = !stage.holds(event.getX(), event.getY());
        if (outside) {
            if (action == MotionEvent.ACTION_UP) leave();
            return true;
        }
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

    /** As large as the open card; only what is inside the moving outline is drawn. */
    private final class Stage extends FrameLayout {
        private final Context dark;
        private final FrameLayout body;
        private final LinearLayout inside;
        private final IslandCard card;
        private LinearLayout foot;
        private TextView said, change;
        private final boolean wide = getResources().getConfiguration().orientation == Configuration.ORIENTATION_LANDSCAPE;
        private final float dp = getResources().getDisplayMetrics().density;
        /** The open card, and what is drawn now. */
        private final RectF whole = new RectF(), now = new RectF();
        private final Paint rim = new Paint(Paint.ANTI_ALIAS_FLAG), face = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG);
        private final int[] glass, mixed = new int[3];
        private final boolean blur;
        private int blurred;
        /** How much of it is glass: none when it starts, all when it is open. */
        private float clear = -1;
        private float round;
        private boolean enter;
        private ValueAnimator motion;

        Stage(Context dark, boolean enter, boolean blur) {
            super(dark);
            this.dark = dark;
            this.enter = enter;
            this.blur = blur;
            glass = IslandCard.glass(blur);
            setWillNotDraw(false);
            rim.setStyle(Paint.Style.STROKE);
            rim.setStrokeWidth(dp);
            rim.setColor(IslandCard.RIM);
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
        }

        private void empty() {
            TextView text = Ui.text(dark, getString(R.string.island_empty), 16, IslandCard.NAME);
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
            said = Ui.text(dark, "", 14, IslandCard.QUIET);
            said.setMaxLines(2);
            said.setEllipsize(TextUtils.TruncateAt.END);
            said.setAccessibilityLiveRegion(ACCESSIBILITY_LIVE_REGION_POLITE);
            foot.addView(said, new LinearLayout.LayoutParams(0, -2, 1));
            change = Ui.text(dark, getString(R.string.island_edit), 14, IslandCard.NAME);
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
            said.setTextColor(lit ? IslandCard.ON : IslandCard.QUIET);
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
            said.setTextColor(IslandCard.WRONG);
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

        /** How wide it may get, in dp. */
        int most() {
            return wide ? 64 + 89 * (card.items.isEmpty() ? 3 : IslandCard.columns(card.items.size(), true)) : 440;
        }

        private int side() {
            return Ui.dp(dark, 16);
        }

        private int above() {
            return Ui.dp(dark, 18);
        }

        /** How tall the card is when it is this wide. */
        int tall(int width, int room) {
            inside.measure(MeasureSpec.makeMeasureSpec(width - 2 * side(), MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED));
            return Math.min(room, above() + inside.getMeasuredHeight() + Ui.dp(dark, foot == null ? 18 : 6));
        }

        boolean holds(float x, float y) {
            return whole.contains(x - getLeft(), y - getTop());
        }

        @Override protected void onMeasure(int width, int height) {
            super.onMeasure(width, height);
            inside.measure(MeasureSpec.makeMeasureSpec(getMeasuredWidth() - 2 * side(), MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(getMeasuredHeight(), MeasureSpec.AT_MOST));
        }

        @Override protected void onLayout(boolean changed, int l, int t, int r, int b) {
            super.onLayout(changed, l, t, r, b);
            inside.layout(side(), above(), side() + inside.getMeasuredWidth(), above() + inside.getMeasuredHeight());
            whole.set(0, 0, r - l, b - t);
            if (motion != null && motion.isRunning()) return;
            if (enter && getWidth() > 0) {
                enter = false;
                out();
            } else if (!enter && !leaving) {
                shape(1, 1);
            }
        }

        /** From a small pill under the camera, first as wide as it gets, then as tall. */
        private void shape(float across, float down) {
            across = Math.min(1, across);
            down = Math.min(1, down);
            float half = 44 * dp + (whole.width() / 2 - 44 * dp) * across, low = 30 * dp + (whole.height() - 30 * dp) * down;
            now.set(whole.centerX() - half, 0, whole.centerX() + half, low);
            clear((down - 0.7f) / 0.3f);
            outline();
        }

        /** Black while it moves, glass once there is something blurred to see through it. */
        private void clear(float part) {
            clear = Math.max(0, Math.min(1, part));
            for (int i = 0; i < 3; i++) mixed[i] = (Integer) MIX.evaluate(clear, Color.BLACK, glass[i]);
            face.setShader(new LinearGradient(0, 0, 0, whole.height(), mixed, IslandCard.AT, Shader.TileMode.CLAMP));
            int radius = blur ? (int) (Ui.dp(dark, BLUR) * clear) : 0;
            if (radius == blurred || Build.VERSION.SDK_INT < 31) return;
            blurred = radius;
            IslandActivity.this.getWindow().setBackgroundBlurRadius(radius);
        }

        private void outline() {
            round = Math.min(Ui.dp(dark, IslandCard.ROUND), Math.min(now.width(), now.height()) / 2);
            body.invalidateOutline();
            invalidate();
        }

        @Override protected void dispatchDraw(Canvas canvas) {
            canvas.drawRoundRect(now, round, round, face);
            super.dispatchDraw(canvas);
            float half = dp / 2;
            canvas.drawRoundRect(now.left + half, now.top + half, now.right - half, now.bottom - half, round - half, round - half, rim);
        }

        private void out() {
            shape(0, 0);
            fade(0);
            motion = ValueAnimator.ofFloat(0, OPENING / 1000f);
            motion.setDuration(OPENING);
            motion.setInterpolator(new LinearInterpolator());
            motion.addUpdateListener(a -> {
                float time = (Float) a.getAnimatedValue();
                shape(spring(time, 0.95f, 20), spring(time - 0.06f, 0.95f, 18));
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
            RectF to = new RectF(whole.centerX() - 44 * dp, 0, whole.centerX() + 44 * dp, 30 * dp);
            PathInterpolator away = new PathInterpolator(0.3f, 0, 0.8f, 0.15f);
            motion = ValueAnimator.ofFloat(0, CLOSING);
            motion.setDuration(CLOSING);
            motion.setInterpolator(new LinearInterpolator());
            motion.addUpdateListener(a -> {
                float time = (Float) a.getAnimatedValue();
                inside.setAlpha(Math.max(0, 1 - time / 80));
                clear(1 - time / 60);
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
        }
    }

    /** A weight on a spring let go at time 0: goes a little past 1 and settles there. */
    static float spring(float time, float damping, float speed) {
        if (time <= 0) return 0;
        double turn = speed * Math.sqrt(1 - damping * damping);
        return (float) (1 - Math.exp(-damping * speed * time) * (Math.cos(turn * time) + damping * speed / turn * Math.sin(turn * time)));
    }
}
