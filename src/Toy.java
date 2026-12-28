package io.github.damienllado.snapkeymapper;

import android.animation.TimeInterpolator;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.view.HapticFeedbackConstants;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;

/** The toy material everything is made of: a thick outline, a side you can see, a glossy face. */
final class Toy {
    static final int GREEN = 0xFF3BD98A, YELLOW = 0xFFFFD23F, INK = 0xFF10202B;

    private Toy() {
    }

    static int mix(int a, int b, float t) {
        return Color.argb(255, (int) (Color.red(a) + (Color.red(b) - Color.red(a)) * t),
                (int) (Color.green(a) + (Color.green(b) - Color.green(a)) * t),
                (int) (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * t));
    }

    /** Paints one block. press: 0 up, 1 pushed down to its base, below 0 while it springs back. */
    static final class Block {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF r = new RectF();
        private final float dp, radius, depth;
        private final boolean glossy;
        private int color;
        private Shader shade;
        private float shadeTop, shadeBottom;

        Block(Context context, int color, float radius, float depth, boolean glossy) {
            dp = context.getResources().getDisplayMetrics().density;
            this.radius = radius * dp;
            this.depth = depth * dp;
            this.glossy = glossy;
            this.color = color;
        }

        void color(int value) {
            if (value != color) shade = null;
            color = value;
        }

        void draw(Canvas canvas, float width, float height, float press) {
            float edge = 1.25f * dp, top = edge + press * depth, bottom = height - depth - edge + press * depth;
            // base and side
            paint.setShader(null);
            paint.setStyle(Paint.Style.FILL);
            r.set(edge, top, width - edge, height - edge);
            paint.setColor(mix(color, Ui.night ? 0xFF05071A : glossy ? 0xFF1F3A4D : 0xFF7A6A4A, glossy ? 0.38f : 0.36f));
            canvas.drawRoundRect(r, radius, radius, paint);
            outline(canvas);
            // face
            r.set(edge, top, width - edge, bottom);
            if (shade == null || shadeTop != top || shadeBottom != bottom) {
                shade = new LinearGradient(0, top, 0, bottom, mix(color, Color.WHITE, glossy ? 0.22f : Ui.night ? 0.06f : 0),
                        mix(color, glossy ? INK : Ui.night ? 0xFF05071A : 0xFFE9D9B4, glossy ? 0.09f : 0.22f), Shader.TileMode.CLAMP);
                shadeTop = top;
                shadeBottom = bottom;
            }
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(Color.WHITE);
            paint.setShader(shade);
            canvas.drawRoundRect(r, radius, radius, paint);
            paint.setShader(null);
            if (glossy) {
                float in = 5 * dp, tall = Math.min((bottom - top) * 0.36f, 16 * dp);
                r.set(edge + in, top + in * 0.8f, width - edge - in, top + in * 0.8f + tall);
                paint.setColor(0x52FFFFFF);
                canvas.drawRoundRect(r, Math.min(radius - in, tall / 2), Math.min(radius - in, tall / 2), paint);
            }
            r.set(edge, top, width - edge, bottom);
            outline(canvas);
        }

        private void outline(Canvas canvas) {
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth((glossy ? 2.2f : 1.8f) * dp);
            paint.setColor(glossy ? mix(color, INK, 0.62f) : Ui.outline);
            canvas.drawRoundRect(r, radius, radius, paint);
        }
    }

    /** A card in relief. Whoever sets its padding does not need to know about the side below. */
    static final class Card extends LinearLayout {
        private final Block block;
        private final int side;

        Card(Context context) {
            super(context);
            setOrientation(VERTICAL);
            setWillNotDraw(false);
            block = new Block(context, Ui.card, 24, 7, false);
            side = Ui.dp(context, 7);
        }

        @Override public void setPadding(int left, int top, int right, int bottom) {
            super.setPadding(left, top, right, bottom + side);
        }

        @Override protected void onDraw(Canvas canvas) {
            block.draw(canvas, getWidth(), getHeight(), 0);
        }
    }

    /** A button that goes down under the finger and springs back. */
    static final class Button extends TextView {
        private static final TimeInterpolator DOWN = new DecelerateInterpolator(), UP = new OvershootInterpolator(3.2f);
        private final Block block;
        private final int side;
        private ValueAnimator motion;
        private boolean down;
        private float press;

        Button(Context context, int color) {
            super(context);
            block = new Block(context, color, 18, 6, true);
            side = Ui.dp(context, 6);
            setClickable(true);
            setFocusable(true);
        }

        void color(int color) {
            block.color(color);
            invalidate();
        }

        @Override public void setPadding(int left, int top, int right, int bottom) {
            super.setPadding(left, top, right, bottom + side);
        }

        @Override protected void drawableStateChanged() {
            super.drawableStateChanged();
            if (block == null || down == isPressed()) return;
            down = isPressed();
            if (motion != null) motion.cancel();
            if (!ValueAnimator.areAnimatorsEnabled()) {
                press = down ? 1 : 0;
                invalidate();
                return;
            }
            motion = ValueAnimator.ofFloat(press, down ? 1 : 0);
            motion.setDuration(down ? 70 : 380);
            motion.setInterpolator(down ? DOWN : UP);
            motion.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
                @Override public void onAnimationUpdate(ValueAnimator animator) {
                    press = Math.max(-0.35f, (Float) animator.getAnimatedValue());
                    invalidate();
                }
            });
            motion.start();
        }

        @Override public boolean performClick() {
            performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
            return super.performClick();
        }

        @Override protected void onDraw(Canvas canvas) {
            // The top line leaves room for the rebound.
            block.draw(canvas, getWidth(), getHeight(), press * 0.8f);
            canvas.save();
            canvas.translate(0, press * 0.8f * side);
            super.onDraw(canvas);
            canvas.restore();
        }
    }

    /** Track and ball of a switch. */
    static final class Knob extends Drawable {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF r = new RectF();
        private final float dp;
        private final boolean ball;
        private boolean on, fixed;

        Knob(Context context, boolean ball) {
            dp = context.getResources().getDisplayMetrics().density;
            this.ball = ball;
        }

        /** A slider: a groove that fills up and a yellow ball. */
        static void dress(SeekBar s) {
            Knob ball = new Knob(s.getContext(), true);
            ball.on = true;
            ball.fixed = true;
            s.setThumb(ball);
            s.setThumbOffset(Ui.dp(s.getContext(), 16));
            s.setSplitTrack(false);
            s.setProgressDrawable(new Groove(s.getContext()));
            s.setBackground(null);
        }

        static void dress(Switch s) {
            s.setThumbTintList(null);
            s.setTrackTintList(null);
            s.setThumbDrawable(new Knob(s.getContext(), true));
            s.setTrackDrawable(new Knob(s.getContext(), false));
            s.setSwitchMinWidth(Ui.dp(s.getContext(), 58));
            s.setBackground(null);
        }

        @Override public int getIntrinsicWidth() {
            return (int) ((ball ? 32 : 58) * dp);
        }

        @Override public int getIntrinsicHeight() {
            return (int) (32 * dp);
        }

        @Override public boolean isStateful() {
            return true;
        }

        @Override protected boolean onStateChange(int[] state) {
            boolean now = false;
            for (int s : state) now |= s == android.R.attr.state_checked;
            if (fixed || now == on) return false;
            on = now;
            invalidateSelf();
            return true;
        }

        @Override public void draw(Canvas canvas) {
            Rect b = getBounds();
            float edge = 1.25f * dp;
            if (ball) {
                float radius = Math.min(b.width(), b.height()) / 2f - edge, cx = b.exactCenterX(), cy = b.exactCenterY();
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(Color.WHITE);
                paint.setShader(new RadialGradient(cx - radius * 0.35f, cy - radius * 0.45f, radius * 1.6f,
                        Color.WHITE, on ? YELLOW : 0xFF9FB2C8, Shader.TileMode.CLAMP));
                canvas.drawCircle(cx, cy, radius, paint);
                paint.setShader(null);
                stroke();
                canvas.drawCircle(cx, cy, radius, paint);
            } else {
                r.set(b.left + edge, b.centerY() - 13 * dp, b.right - edge, b.centerY() + 13 * dp);
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(on ? GREEN : Ui.night ? 0xFF3A4178 : 0xFFB9CDE0);
                canvas.drawRoundRect(r, 13 * dp, 13 * dp, paint);
                paint.setColor(0x33000000);
                canvas.drawRoundRect(r.left + 5 * dp, r.top + 2 * dp, r.right - 5 * dp, r.top + 7 * dp, 3 * dp, 3 * dp, paint);
                stroke();
                canvas.drawRoundRect(r, 13 * dp, 13 * dp, paint);
            }
        }

        private void stroke() {
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(2.5f * dp);
            paint.setColor(Ui.outline);
        }

        @Override public void setAlpha(int alpha) {
        }

        @Override public void setColorFilter(ColorFilter filter) {
        }

        @Override public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
        }
    }

    private static final class Groove extends Drawable {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF r = new RectF();
        private final float dp;

        Groove(Context context) {
            dp = context.getResources().getDisplayMetrics().density;
        }

        @Override protected boolean onLevelChange(int level) {
            invalidateSelf();
            return true;
        }

        @Override public void draw(Canvas canvas) {
            Rect b = getBounds();
            float half = 8 * dp, y = b.exactCenterY(), left = b.left - 4 * dp, right = b.right + 4 * dp;
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(Ui.night ? 0xFF3A4178 : 0xFFB9CDE0);
            r.set(left, y - half, right, y + half);
            canvas.drawRoundRect(r, half, half, paint);
            canvas.save();
            canvas.clipRect(left, y - half, b.left + b.width() * getLevel() / 10000f, y + half);
            paint.setColor(GREEN);
            canvas.drawRoundRect(r, half, half, paint);
            canvas.restore();
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(2 * dp);
            paint.setColor(Ui.outline);
            canvas.drawRoundRect(r, half, half, paint);
        }

        @Override public void setAlpha(int alpha) {
        }

        @Override public void setColorFilter(ColorFilter filter) {
        }

        @Override public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
        }
    }

    /** What the phone says: a speech bubble with its tail towards him. */
    static final class Bubble extends Drawable {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path(), tail = new Path();
        private final float dp;

        Bubble(Context context) {
            dp = context.getResources().getDisplayMetrics().density;
        }

        @Override public void draw(Canvas canvas) {
            Rect b = getBounds();
            float edge = 1.5f * dp, bottom = b.bottom - 17 * dp, x = b.left + Math.min(b.width() - 44 * dp, 168 * dp);
            path.reset();
            path.addRoundRect(b.left + edge, b.top + edge, b.right - edge, bottom, 22 * dp, 22 * dp, Path.Direction.CW);
            tail.reset();
            tail.moveTo(x - 12 * dp, bottom - 4 * dp);
            tail.quadTo(x - 2 * dp, bottom + 6 * dp, x + 10 * dp, bottom + 12 * dp);
            tail.quadTo(x + 9 * dp, bottom + 3 * dp, x + 12 * dp, bottom - 4 * dp);
            tail.close();
            path.op(tail, Path.Op.UNION);
            canvas.save();
            canvas.translate(0, 3.5f * dp);
            paint.setStyle(Paint.Style.FILL_AND_STROKE);
            paint.setStrokeWidth(1.8f * dp);
            paint.setColor(Ui.night ? 0xFF0A0B22 : 0xFFB9AE93);
            canvas.drawPath(path, paint);
            canvas.restore();
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(Color.WHITE);
            canvas.drawPath(path, paint);
            paint.setStyle(Paint.Style.STROKE);
            paint.setColor(Ui.outline);
            canvas.drawPath(path, paint);
        }

        @Override public void setAlpha(int alpha) {
        }

        @Override public void setColorFilter(ColorFilter filter) {
        }

        @Override public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
        }
    }
}
