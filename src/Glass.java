package io.github.damienllado.snapkeymapper;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.view.ViewParent;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;

/** Frosted glass: what lies behind, out of focus, under a veil of light with a bright rim. */
final class Glass {
    static final int GREEN = 0xFF17B07F, PRIMARY = 0xFF0B7A5E, ORANGE = 0xFFC46A08;

    private static Bitmap blurred;
    private static boolean blurredNight;

    private Glass() {
    }

    static int mix(int a, int b, float t) {
        return Color.argb((int) (Color.alpha(a) + (Color.alpha(b) - Color.alpha(a)) * t),
                (int) (Color.red(a) + (Color.red(b) - Color.red(a)) * t),
                (int) (Color.green(a) + (Color.green(b) - Color.green(a)) * t),
                (int) (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * t));
    }

    static int alpha(int color, float alpha) {
        return color & 0xFFFFFF | (int) (255 * alpha) << 24;
    }

    /** How tall the wallpaper is, for a width of 1. Below, its last colour goes on. */
    static final float WALL = 2.4f;

    /** What dims the wallpaper on the pages that are only read. */
    static int veil() {
        return Ui.night ? 0x66060A10 : 0x80F4F8FA;
    }

    /**
     * The wallpaper: side keys, huge and lying across the page. Position, length, thickness, then the colour at each end.
     * Drawn, not a picture: it weighs nothing and is sharp on any screen.
     */
    private static final float[][] KEYS = {{0.98f, 0.20f, 1.55f, 0.50f}, {0.02f, 0.86f, 1.50f, 0.42f}, {1.02f, 1.34f, 1.60f, 0.54f}, {0.10f, 2.02f, 1.50f, 0.46f}};
    private static final int[][] DAY = {{0xFF9CC4F2, 0xFFCFE3F8}, {0xFF86D3C0, 0xFFD3F0E6}, {0xFFA9C6F5, 0xFFBFEBE6}, {0xFF9BDCC9, 0xFFDCE9F8}};
    private static final int[][] NIGHT = {{0xFF1B3F7A, 0xFF10233F}, {0xFF0F5C55, 0xFF0C2A33}, {0xFF1A3A74, 0xFF0E3B45}, {0xFF0E5249, 0xFF10233F}};

    static void wall(Canvas canvas, float w, float strength) {
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        boolean night = Ui.night;
        paint.setShader(new LinearGradient(0, 0, 0, w * WALL, night ? 0xFF0B1420 : 0xFFEFF5F9, night ? 0xFF070C13 : 0xFFE3EDF3, Shader.TileMode.CLAMP));
        canvas.drawPaint(paint);
        for (int i = 0; i < KEYS.length; i++) {
            float[] k = KEYS[i];
            int[] color = (night ? NIGHT : DAY)[i];
            float half = k[2] * w / 2, thick = k[3] * w / 2;
            canvas.save();
            canvas.translate(k[0] * w, k[1] * w);
            canvas.rotate(-36);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(alpha(0xFF000000, strength));
            boolean right = k[0] > 0.5f;
            paint.setShader(new LinearGradient(right ? half * 0.4f : -half * 0.4f, 0, right ? -half : half, 0, color[0], color[1], Shader.TileMode.CLAMP));
            canvas.drawRoundRect(-half, -thick, half, thick, thick, thick, paint);
            // Light comes from above and runs along the edge.
            paint.setShader(new LinearGradient(0, -thick, 0, thick, new int[]{night ? 0x2EFFFFFF : 0x8CFFFFFF, 0x00FFFFFF, night ? 0x40000000 : 0x14163A5C}, new float[]{0, 0.45f, 1}, Shader.TileMode.CLAMP));
            canvas.drawRoundRect(-half, -thick, half, thick, thick, thick, paint);
            canvas.restore();
        }
    }

    /** The wallpaper out of focus: tiny, made once, so frosting costs nothing. */
    static Bitmap blurred() {
        if (blurred == null || blurredNight != Ui.night) {
            int w = 72, h = Math.round(w * WALL);
            Bitmap small = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            wall(new Canvas(small), w, 1);
            int[] from = new int[w * h], to = new int[w * h];
            small.getPixels(from, 0, w, 0, 0, w, h);
            for (int pass = 0; pass < 3; pass++) {
                soften(from, to, w, h, 1, w, 4);
                soften(to, from, h, w, w, 1, 4);
            }
            small.setPixels(from, 0, w, 0, 0, w, h);
            blurred = small;
            blurredNight = Ui.night;
        }
        return blurred;
    }

    /** Each point becomes the mean of its neighbours along one direction. */
    private static void soften(int[] from, int[] to, int length, int lines, int step, int line, int reach) {
        for (int n = 0; n < lines; n++) {
            for (int i = 0; i < length; i++) {
                int red = 0, green = 0, blue = 0;
                for (int k = -reach; k <= reach; k++) {
                    int c = from[n * line + Math.max(0, Math.min(length - 1, i + k)) * step];
                    red += c >> 16 & 255;
                    green += c >> 8 & 255;
                    blue += c & 255;
                }
                int all = 2 * reach + 1;
                to[n * line + i * step] = 0xFF000000 | red / all << 16 | green / all << 8 | blue / all;
            }
        }
    }

    /** A page that has something behind its glass. */
    interface Behind {
        /** Where the blurred wallpaper lies in this page, not counting the scroll; false when there is none. */
        boolean behind(Matrix matrix);
    }

    /** Paints one piece of glass. */
    static final class Pane {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private final RectF r = new RectF();
        private final Matrix matrix = new Matrix();
        private final float dp;
        private final float radius;
        private BitmapShader frost;
        private Bitmap of;
        private LinearGradient rim, sheen;
        private float rimW, rimH;
        int tint;
        float light;
        /** Where it is drawn inside its view. */
        float left, top;

        Pane(Context context, float radius, int tint) {
            dp = context.getResources().getDisplayMetrics().density;
            this.radius = radius * dp;
            this.tint = tint;
        }

        void draw(Canvas canvas, View view, float w, float h) {
            float round = Math.min(radius, Math.min(w, h) / 2);
            r.set(0, 0, w, h);
            paint.setStyle(Paint.Style.FILL);
            if (view != null && find(view)) {
                Bitmap bitmap = blurred();
                if (of != bitmap) {
                    of = bitmap;
                    frost = new BitmapShader(bitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
                }
                matrix.postTranslate(-left, -top);
                frost.setLocalMatrix(matrix);
                paint.setColor(Color.BLACK);
                paint.setShader(frost);
                canvas.drawRoundRect(r, round, round, paint);
                paint.setShader(null);
            }
            paint.setColor(light == 0 ? tint : mix(tint, 0xFFFFFFFF, light * 0.35f));
            canvas.drawRoundRect(r, round, round, paint);
            if (rim == null || rimW != w || rimH != h) {
                rimW = w;
                rimH = h;
                boolean night = Ui.night;
                rim = new LinearGradient(0, 0, w * 0.7f, h, new int[]{night ? 0x66FFFFFF : 0xF2FFFFFF, night ? 0x1FFFFFFF : 0x66FFFFFF,
                        night ? 0x14FFFFFF : 0x59FFFFFF, night ? 0x33FFFFFF : 0xB3FFFFFF}, new float[]{0, 0.38f, 0.66f, 1}, Shader.TileMode.CLAMP);
                sheen = new LinearGradient(0, 0, 0, Math.min(h, 120 * dp), night ? 0x14FFFFFF : 0x33FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP);
            }
            paint.setColor(Color.BLACK);
            if (tint >>> 24 < 0xE0) {
                // A full colour is not glass: it stays flat.
                paint.setShader(sheen);
                canvas.drawRoundRect(r, round, round, paint);
            }
            paint.setStyle(Paint.Style.STROKE);
            float line = dp;
            paint.setStrokeWidth(line);
            paint.setShader(rim);
            r.inset(line / 2, line / 2);
            canvas.drawRoundRect(r, round - line / 2, round - line / 2, paint);
            paint.setShader(null);
        }

        /** The place of the view on its page. Moves and turns of an animation are left out: they come after. */
        private boolean find(View view) {
            float x = 0, y = 0;
            View at = view;
            while (true) {
                x += at.getLeft();
                y += at.getTop();
                ViewParent parent = at.getParent();
                if (parent instanceof Behind) {
                    if (!((Behind) parent).behind(matrix)) return false;
                    matrix.postTranslate(-x, -y);
                    return true;
                }
                if (!(parent instanceof View)) return false;
                at = (View) parent;
            }
        }
    }

    /** Shrinks a little under the finger and comes back with a spring. */
    static final class Spring {
        private final View view;
        private final Runnable changed;
        private ValueAnimator motion;
        private boolean down;
        float press;

        Spring(View view, Runnable changed) {
            this.view = view;
            this.changed = changed;
        }

        void follow() {
            if (down == view.isPressed()) return;
            down = view.isPressed();
            go(press, down ? 1 : 0, down ? 90 : 320);
        }

        /** Pushed by the real key. */
        void pop() {
            if (ValueAnimator.areAnimatorsEnabled()) go(2.2f, 0, 700);
        }

        private void go(float from, float to, long time) {
            if (motion != null) motion.cancel();
            if (!ValueAnimator.areAnimatorsEnabled()) {
                set(to);
                return;
            }
            motion = ValueAnimator.ofFloat(from, to);
            motion.setDuration(time);
            motion.setInterpolator(to > 0 ? new DecelerateInterpolator() : new OvershootInterpolator(1.4f));
            motion.addUpdateListener(a -> set((Float) a.getAnimatedValue()));
            motion.start();
        }

        private void set(float value) {
            press = value;
            float scale = 1 - 0.035f * value;
            view.setScaleX(scale);
            view.setScaleY(scale);
            changed.run();
        }
    }

    /** A sheet of glass with things on it. */
    static final class Card extends LinearLayout {
        private final Pane pane;

        Card(Context context) {
            super(context);
            setOrientation(VERTICAL);
            setWillNotDraw(false);
            pane = new Pane(context, 26, Ui.pane);
        }

        @Override protected void onDraw(Canvas canvas) {
            pane.draw(canvas, this, getWidth(), getHeight());
        }
    }

    /** A capsule or a disc of glass. A colour makes it stand out. */
    static final class Button extends TextView {
        private final Pane pane;
        private final Spring spring = new Spring(this, this::lit);
        private Drawable icon;
        private int iconSize;

        Button(Context context, int color, float radius) {
            super(context);
            pane = new Pane(context, radius, color);
            setClickable(true);
            setFocusable(true);
        }

        private void lit() {
            pane.light = Math.max(0, Math.min(1, spring.press));
            invalidate();
        }

        void color(int color) {
            pane.tint = color;
            invalidate();
        }

        void icon(int drawable, float size, int color) {
            icon = getContext().getDrawable(drawable).mutate();
            icon.setTint(color);
            iconSize = Ui.dp(getContext(), size);
            invalidate();
        }

        @Override protected void drawableStateChanged() {
            super.drawableStateChanged();
            if (spring != null) spring.follow();
        }

        @Override public boolean performClick() {
            performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
            return super.performClick();
        }

        @Override protected void onDraw(Canvas canvas) {
            pane.draw(canvas, this, getWidth(), getHeight());
            super.onDraw(canvas);
            if (icon == null) return;
            int x = (getWidth() - iconSize) / 2, y = (getHeight() - iconSize) / 2;
            icon.setBounds(x, y, x + iconSize, y + iconSize);
            icon.draw(canvas);
        }
    }

    /** Glass that is pushed as a whole, whatever is on it. */
    static final class Tile extends LinearLayout {
        private final Pane pane;
        private final Spring spring = new Spring(this, this::lit);

        Tile(Context context, int color, float radius) {
            super(context);
            setOrientation(VERTICAL);
            setWillNotDraw(false);
            setClickable(true);
            setFocusable(true);
            pane = new Pane(context, radius, color);
        }

        private void lit() {
            pane.light = Math.max(0, Math.min(1, spring.press));
            invalidate();
        }

        void pop() {
            spring.pop();
        }

        @Override protected void drawableStateChanged() {
            super.drawableStateChanged();
            if (spring != null) spring.follow();
        }

        @Override protected void dispatchSetPressed(boolean pressed) {
            // The tile moves, not each thing on it.
        }

        @Override public boolean performClick() {
            performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
            return super.performClick();
        }

        @Override protected void onDraw(Canvas canvas) {
            pane.draw(canvas, this, getWidth(), getHeight());
        }
    }

    /** One, two, three dots or a bar: the press itself, drawn. */
    static final class Glyph extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final int presses, color;
        private final float dp;

        Glyph(Context context, String gesture, int color) {
            super(context);
            this.color = color;
            dp = context.getResources().getDisplayMetrics().density;
            presses = gesture.equals("single") ? 1 : gesture.equals("double") ? 2 : gesture.equals("triple") ? 3 : 0;
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        }

        static float width(String gesture) {
            return gesture.equals("single") ? 10 : gesture.equals("double") ? 23 : gesture.equals("triple") ? 36 : 30;
        }

        @Override protected void onDraw(Canvas canvas) {
            float y = getHeight() / 2f, r = 5 * dp;
            paint.setColor(color);
            if (presses == 0) canvas.drawRoundRect(0, y - r, 30 * dp, y + r, r, r, paint);
            for (int i = 0; i < presses; i++) canvas.drawCircle(r + i * 13 * dp, y, r, paint);
        }
    }

    /** Track and ball of a switch or of a slider. */
    static final class Knob extends Drawable {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF r = new RectF();
        private final float dp;
        private final boolean ball;
        private boolean on;

        Knob(Context context, boolean ball) {
            dp = context.getResources().getDisplayMetrics().density;
            this.ball = ball;
        }

        static void dress(Switch s) {
            s.setThumbTintList(null);
            s.setTrackTintList(null);
            s.setThumbDrawable(new Knob(s.getContext(), true));
            s.setTrackDrawable(new Knob(s.getContext(), false));
            s.setSwitchMinWidth(Ui.dp(s.getContext(), 54));
            s.setMinimumHeight(Ui.dp(s.getContext(), 48));
            s.setBackground(null);
        }

        static void dress(SeekBar s) {
            s.setThumb(new Knob(s.getContext(), true));
            s.setThumbOffset(Ui.dp(s.getContext(), 16));
            s.setSplitTrack(false);
            s.setProgressDrawable(new Groove(s.getContext()));
            s.setBackground(null);
        }

        @Override public int getIntrinsicWidth() {
            return (int) ((ball ? 32 : 54) * dp);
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
            if (now == on) return false;
            on = now;
            invalidateSelf();
            return true;
        }

        @Override public void draw(Canvas canvas) {
            Rect b = getBounds();
            float cx = b.exactCenterX(), cy = b.exactCenterY();
            paint.setStyle(Paint.Style.FILL);
            if (ball) {
                float radius = 13.5f * dp;
                for (int i = 3; i > 0; i--) {
                    paint.setColor(0x12000000);
                    canvas.drawCircle(cx, cy + 1.2f * dp, radius + i * 0.8f * dp, paint);
                }
                paint.setColor(Color.WHITE);
                canvas.drawCircle(cx, cy, radius, paint);
            } else {
                r.set(b.left, cy - 15.5f * dp, b.right, cy + 15.5f * dp);
                paint.setColor(on ? GREEN : Ui.night ? 0x59FFFFFF : 0x40566070);
                canvas.drawRoundRect(r, 15.5f * dp, 15.5f * dp, paint);
            }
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
            float half = 3 * dp, y = b.exactCenterY(), end = b.left + b.width() * getLevel() / 10000f;
            paint.setColor(Ui.night ? 0x59FFFFFF : 0x40566070);
            canvas.drawRoundRect(b.left, y - half, b.right, y + half, half, half, paint);
            paint.setColor(GREEN);
            canvas.drawRoundRect(b.left, y - half, end, y + half, half, half, paint);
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
