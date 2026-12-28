package io.github.damienllado.snapkeymapper;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.View;
import android.view.animation.LinearInterpolator;
import java.lang.ref.WeakReference;

/** The phone and its side key. The key is lit when the app listens, and goes down when the real one does. */
final class KeyView extends View {
    static final int STOPPED = 0, LISTENING = 1, BLOCKED = 2;
    static final String TAG = "phone";

    private static WeakReference<KeyView> shown = new WeakReference<>(null);

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF();
    private final float dp;
    private int state = -1;
    private ValueAnimator motion;
    /** From 0 to 1 while a wave leaves the key; how far the key is pushed in. */
    private float wave = 1, push;

    KeyView(Context context) {
        super(context);
        dp = getResources().getDisplayMetrics().density;
        setTag(TAG);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    /** The real key was pressed. */
    static void poke() {
        Fast.MAIN.post(() -> {
            KeyView view = shown.get();
            if (view != null) view.run(true, 1);
        });
    }

    int state() {
        return state;
    }

    boolean moving() {
        return motion != null && motion.isRunning();
    }

    void state(int value) {
        if (value == state) return;
        boolean first = state < 0;
        state = value;
        invalidate();
        // Three waves say that it has begun to listen, then everything is still.
        if (value == LISTENING && !first) run(false, 3);
    }

    private void run(boolean pressed, int times) {
        if (motion != null) motion.cancel();
        if (!isShown() || !ValueAnimator.areAnimatorsEnabled()) return;
        motion = ValueAnimator.ofFloat(0, 1);
        motion.setDuration(pressed ? 720 : 1100);
        motion.setRepeatCount(times - 1);
        motion.setInterpolator(new LinearInterpolator());
        motion.addUpdateListener(a -> {
            wave = (Float) a.getAnimatedValue();
            push = pressed ? wave < 0.12f ? wave / 0.12f : Math.max(0, 1 - (wave - 0.12f) / 0.4f) : 0;
            invalidate();
        });
        motion.addListener(new AnimatorListenerAdapter() {
            @Override public void onAnimationEnd(Animator animation) {
                wave = 1;
                push = 0;
                invalidate();
            }
        });
        motion.start();
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        shown = new WeakReference<>(this);
    }

    @Override public void onVisibilityAggregated(boolean visible) {
        super.onVisibilityAggregated(visible);
        if (visible) shown = new WeakReference<>(this);
        else if (motion != null) motion.cancel();
    }

    @Override protected void onDetachedFromWindow() {
        if (motion != null) motion.cancel();
        super.onDetachedFromWindow();
    }

    private int light() {
        return state == LISTENING ? Ui.night ? 0xFF5FE3B0 : 0xFF14B886 : state == BLOCKED ? 0xFFFF9F2E : Ui.night ? 0xFF7C8B9C : 0xFF8FA0B0;
    }

    @Override protected void onDraw(Canvas canvas) {
        boolean left = Island.left(getContext());
        canvas.save();
        if (!left) canvas.scale(-1, 1, getWidth() / 2f, 0);
        float h = getHeight() - 4 * dp, w = h * 0.485f, x = getWidth() - w - 3 * dp, y = 2 * dp, round = w * 0.2f;
        int light = light();
        float keyH = h * 0.17f, keyW = 5 * dp, keyY = y + h * Math.max(0.16f, Math.min(0.8f, Island.height(getContext()))), keyX = x - 3.4f * dp + push * 3 * dp;

        // What the key gives off.
        if (state != STOPPED) {
            paint.setStyle(Paint.Style.FILL);
            float glow = (30 + 12 * push) * dp;
            paint.setColor(Color.BLACK);
            paint.setShader(new RadialGradient(keyX + keyW / 2, keyY, glow, light & 0xFFFFFF | 0x73000000, light & 0xFFFFFF, Shader.TileMode.CLAMP));
            canvas.drawCircle(keyX + keyW / 2, keyY, glow, paint);
            paint.setShader(null);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setStrokeWidth(2 * dp);
            for (int i = 0; i < 3; i++) {
                float at = (11 + 9 * i) * dp, near = Math.max(0, 1 - Math.abs(wave * 1.5f - 0.2f - i * 0.34f) * 3.2f);
                float strength = Math.min(1, 0.5f - 0.14f * i + (wave < 1 ? near * 0.65f : 0));
                paint.setColor(Glass.alpha(light, strength));
                r.set(keyX - at, keyY - at - keyH * 0.2f, keyX + at, keyY + at + keyH * 0.2f);
                canvas.drawArc(r, 138, 84, false, paint);
            }
        }
        r.set(keyX, keyY - keyH / 2, keyX + keyW + 4 * dp, keyY + keyH / 2);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(light);
        canvas.drawRoundRect(r, 2.6f * dp, 2.6f * dp, paint);

        // The body, then the screen: glass on the same shapes as the page behind.
        r.set(x, y, x + w, y + h);
        paint.setColor(Color.BLACK);
        paint.setShader(new LinearGradient(x, y, x + w, y + h, Ui.night ? 0xFF33414F : 0xFFFFFFFF, Ui.night ? 0xFF141D27 : 0xFFC9D6E0, Shader.TileMode.CLAMP));
        canvas.drawRoundRect(r, round, round, paint);
        paint.setShader(null);
        float bezel = 3.6f * dp;
        r.inset(bezel, bezel);
        float inner = round - bezel;
        canvas.save();
        path.reset();
        path.addRoundRect(r, inner, inner, android.graphics.Path.Direction.CW);
        canvas.clipPath(path);
        canvas.translate(r.left, r.top);
        Glass.wall(canvas, r.width() , 0.86f);
        canvas.restore();
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(dp);
        paint.setColor(Ui.night ? 0x40FFFFFF : 0x99FFFFFF);
        canvas.drawRoundRect(r, inner, inner, paint);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0xE60B1218);
        canvas.drawCircle(r.centerX(), r.top + 8 * dp, 2.6f * dp, paint);

        // On the screen, what the key does: three small panes.
        for (int i = 0; i < 3; i++) {
            float half = r.width() * 0.36f, top = r.top + r.height() * (0.30f + 0.17f * i), tall = r.height() * 0.115f;
            boolean lit = i == 0 && state == LISTENING;
            paint.setColor(lit ? Glass.alpha(0xFFFFFFFF, Math.min(1, 0.86f + push)) : Ui.night ? 0x33FFFFFF : 0x80FFFFFF);
            canvas.drawRoundRect(r.centerX() - half, top, r.centerX() + half, top + tall, tall * 0.36f, tall * 0.36f, paint);
            paint.setColor(lit ? light : Ui.night ? 0x59FFFFFF : 0xB3FFFFFF);
            canvas.drawCircle(r.centerX() - half + tall * 0.5f, top + tall / 2, tall * 0.22f, paint);
        }
        canvas.restore();
    }

    private final android.graphics.Path path = new android.graphics.Path();
}
