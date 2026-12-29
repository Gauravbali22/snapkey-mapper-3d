package io.github.damienllado.snapkeymapper;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.View;
import android.view.animation.LinearInterpolator;
import java.lang.ref.WeakReference;

/** The phone and its side key. The key is lit when the app listens; a press of the real one pushes it and sends out a wave. */
final class KeyView extends View {
    static final int STOPPED = 0, LISTENING = 1, BLOCKED = 2;
    static final String TAG = "phone";

    private static WeakReference<KeyView> shown = new WeakReference<>(null);

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF();
    private final Path path = new Path();
    private final float dp;
    private int state = -1;
    private ValueAnimator motion;
    /** From 0 to 1 while the wave leaves the key; how far the key is pushed in. */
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
            if (view != null) view.run();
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
        state = value;
        invalidate();
    }

    private void run() {
        if (motion != null) motion.cancel();
        if (!isShown() || !ValueAnimator.areAnimatorsEnabled()) return;
        motion = ValueAnimator.ofFloat(0, 1);
        motion.setDuration(620);
        motion.setInterpolator(new LinearInterpolator());
        motion.addUpdateListener(a -> {
            wave = (Float) a.getAnimatedValue();
            push = wave < 0.14f ? wave / 0.14f : Math.max(0, 1 - (wave - 0.14f) / 0.4f);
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
        return state == LISTENING ? Ui.night ? 0xFF6BE3B8 : 0xFF14B886 : state == BLOCKED ? Ui.night ? 0xFFFFB85C : 0xFFE07A10 : Ui.night ? 0xFF76828D : 0xFF9AA7B3;
    }

    @Override protected void onDraw(Canvas canvas) {
        float h = getHeight(), w = h * 70 / 132, x = getWidth() - w, round = 13 * dp;
        int light = light();
        float keyH = 22 * dp, keyW = 4 * dp, keyY = h * 0.24f, keyX = x - 3 * dp + push * 2.4f * dp;

        if (state != STOPPED) {
            float glow = keyX + keyW / 2;   // up to the edge of this view: more would be cut
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(Color.BLACK);
            paint.setShader(new RadialGradient(keyX + keyW / 2, keyY, glow, Glass.alpha(light, 0.42f), light & 0xFFFFFF, Shader.TileMode.CLAMP));
            canvas.drawCircle(keyX + keyW / 2, keyY, glow, paint);
            paint.setShader(null);
        }
        if (wave < 1) {
            float at = (8 + 14 * wave) * dp;
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(2 * dp);
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setColor(Glass.alpha(light, 0.9f * (1 - wave)));
            r.set(keyX - at, keyY - at - keyH * 0.2f, keyX + at, keyY + at + keyH * 0.2f);
            canvas.drawArc(r, 135, 90, false, paint);
        }
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(light);
        canvas.drawRoundRect(keyX, keyY - keyH / 2, keyX + keyW + 4 * dp, keyY + keyH / 2, 2 * dp, 2 * dp, paint);

        // The body, then its screen: the same shapes as the page behind.
        r.set(x, 0, x + w, h);
        paint.setColor(Color.BLACK);
        paint.setShader(new LinearGradient(x, 0, x + w, h, Ui.night ? 0xFF3A4856 : 0xFFDCE5EC, Ui.night ? 0xFF1B2530 : 0xFFB9C8D4, Shader.TileMode.CLAMP));
        canvas.drawRoundRect(r, round, round, paint);
        paint.setShader(null);
        r.inset(2.6f * dp, 2.6f * dp);
        float inner = round - 2.6f * dp;
        path.reset();
        path.addRoundRect(r, inner, inner, Path.Direction.CW);
        canvas.save();
        canvas.clipPath(path);
        canvas.translate(r.left, r.top);
        Glass.wall(canvas, r.width(), 1);
        canvas.restore();
        paint.setColor(0xFF05090D);
        canvas.drawCircle(r.centerX(), r.top + 7 * dp, 2.4f * dp, paint);
    }
}
