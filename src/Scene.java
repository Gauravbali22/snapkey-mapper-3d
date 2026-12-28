package io.github.damienllado.snapkeymapper;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.view.Choreographer;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.view.animation.OvershootInterpolator;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import java.util.ArrayList;
import java.util.List;

/**
 * The page of every screen: a painted river town behind, by day or by night, and cards that pop in and tilt while
 * scrolling. While scrolling nothing is drawn again: the painting and the cards are only moved.
 */
final class Scene extends LinearLayout {
    private static final int SKY_DAY = 0xFF75BDEC, SKY_NIGHT = 0xFF1A285F;
    /** Width and height of the painting, in the units its details are placed in. */
    private static final float LAND_W = 1000, LAND_H = 900, FEET = 805;

    private final float dp;
    private final boolean home;
    private final Paint paint = new Paint();
    private final int[] air;
    private LinearGradient veil;
    private int veilHeight;
    private ScrollView scroller;
    private View actor;
    private Painting painting;
    private Life life;
    private GradientDrawable mist;
    private int mistAlpha = -1;
    private int mistColor;
    private boolean arranged;
    private int inset;

    Scene(Activity activity) {
        super(activity);
        setOrientation(VERTICAL);
        setWillNotDraw(false);
        setClipToPadding(false);
        dp = getResources().getDisplayMetrics().density;
        home = activity instanceof MainActivity;
        boolean stage = home || activity instanceof SetupActivity;
        int ground = Ui.night ? 0xFF1F2B4F : 0xFFDFF0C6;
        air = stage ? new int[]{ground, ground, Ui.night ? 0xFF171F3D : 0xFFC9E6B4}
                : new int[]{Ui.night ? 0xFF1A2050 : 0xFFA9DAF6, Ui.night ? 0xFF2B2F66 : 0xFFDDF1F5, ground};
        if (stage) {
            painting = new Painting(activity);
            life = new Life(activity);
            int width = getResources().getDisplayMetrics().widthPixels;
            behind(painting, (int) (width * LAND_H / LAND_W + painting.above()));
            // Only the band where something moves is drawn again.
            behind(life, (int) (width * 0.80f));
        }
        getViewTreeObserver().addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() {
            @Override public boolean onPreDraw() {
                getViewTreeObserver().removeOnPreDrawListener(this);
                enter();
                return true;
            }
        });
    }

    /** Takes its own room but leaves none: what follows is laid out as if it were not there. */
    private void behind(View view, int height) {
        LayoutParams params = new LayoutParams(LayoutParams.MATCH_PARENT, height);
        params.bottomMargin = -height;
        addView(view, params);
    }

    // ---- layout

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        if (arranged) return;
        arranged = true;
        View bar = null;
        for (int i = 0; i < getChildCount(); i++) {
            View child = getChildAt(i);
            if (child instanceof ScrollView) scroller = (ScrollView) child;
            else if (child != painting && child != life) bar = child;
        }
        if (scroller == null) return;
        ViewGroup content = (ViewGroup) scroller.getChildAt(0);
        content.setClipChildren(false);
        content.setClipToPadding(false);
        scroller.setVerticalScrollBarEnabled(false);
        if (home && bar != null) {
            // The title belongs to the picture: it scrolls away with it instead of cutting it.
            removeView(bar);
            LayoutParams params = new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
            params.setMargins(-content.getPaddingLeft(), -content.getPaddingTop(), -content.getPaddingRight(), Ui.dp(getContext(), 4));
            content.addView(bar, 0, params);
        }
        scroller.setOnScrollChangeListener(new OnScrollChangeListener() {
            @Override public void onScrollChange(View view, int x, int y, int oldX, int oldY) {
                place();
                tilt(y);
            }
        });
        mist = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{0, 0});
        getOverlay().add(mist);
    }

    /** On the pages with the picture the content goes up to the edge of the screen, under the clock. */
    @Override public void setPadding(int left, int top, int right, int bottom) {
        if (painting == null || scroller == null && !arranged) {
            super.setPadding(left, top, right, bottom);
            return;
        }
        super.setPadding(0, 0, 0, bottom);
        if (scroller == null) return;
        // Beside a camera hole or side buttons only the content moves, the picture stays full width.
        LayoutParams room = (LayoutParams) scroller.getLayoutParams();
        if (room.leftMargin != left || room.rightMargin != right) {
            room.leftMargin = left;
            room.rightMargin = right;
            scroller.setLayoutParams(room);
        }
        View content = scroller.getChildAt(0);
        content.setPadding(content.getPaddingLeft(), content.getPaddingTop() - inset + top, content.getPaddingRight(),
                content.getPaddingBottom());
        inset = top;
    }

    @Override protected void onMeasure(int widthSpec, int heightSpec) {
        if (painting != null) {
            int width = MeasureSpec.getSize(widthSpec);
            fit(painting, (int) (width * LAND_H / LAND_W + painting.above()));
            fit(life, (int) (width * 0.80f));
        }
        super.onMeasure(widthSpec, heightSpec);
    }

    private static void fit(View view, int height) {
        LayoutParams params = (LayoutParams) view.getLayoutParams();
        params.height = height;
        params.bottomMargin = -height;
    }

    @Override protected void onLayout(boolean changed, int l, int t, int r, int b) {
        super.onLayout(changed, l, t, r, b);
        actor = painting == null ? null : findViewWithTag(PhoneView.TAG);
        if (mist != null && scroller != null) {
            int top = painting != null ? 0 : scroller.getTop();
            if (painting == null) {
                int color = airAt(top);
                mist.setColors(new int[]{color, color & 0xFFFFFF});
            }
            mistColor = 0;
            mist.setBounds(0, top, getWidth(), top + (painting != null ? inset : 0) + (int) (18 * dp));
        }
        place();
    }

    private int airAt(int y) {
        float at = 2f * y / Math.max(1, getHeight());
        return at < 1 ? Toy.mix(air[0], air[1], at) : Toy.mix(air[1], air[2], Math.min(1, at - 1));
    }

    /** Puts the ground of the painting where his feet are. */
    private void place() {
        int scroll = scroller == null ? 0 : scroller.getScrollY();
        int alpha = (int) (255 * Math.min(1, scroll / (40 * dp)));
        if (mist != null && alpha != mistAlpha) {
            mistAlpha = alpha;
            mist.setAlpha(alpha);
        }
        if (painting == null) return;
        // The setup replaces its views at every step: never follow one that is gone.
        if (actor == null || !actor.isAttachedToWindow()) actor = findViewWithTag(PhoneView.TAG);
        boolean there = actor != null && actor.getHeight() > 0;
        painting.setVisibility(there ? VISIBLE : INVISIBLE);
        life.setVisibility(there ? VISIBLE : INVISIBLE);
        if (!there) return;
        float y = actor.getHeight() * 0.905f - FEET * getWidth() / LAND_W;
        for (View v = actor; v != this; v = (View) v.getParent()) y += v.getTop() - v.getScrollY();
        painting.setTranslationY(y - painting.getTop() - painting.above());
        life.setTranslationY(y - life.getTop());
        // The veil under the clock has the colour of what passes behind it.
        float land = (inset - y) * LAND_W / Math.max(1, getWidth());
        int color = Toy.mix(Ui.night ? SKY_NIGHT : SKY_DAY, air[0], Math.max(0, Math.min(1, (land - 540) / 260f)));
        if (mist != null && color != mistColor) {
            mistColor = color;
            mist.setColors(new int[]{color, color & 0xFFFFFF | 0xC0000000, color & 0xFFFFFF});
        }
    }

    // ---- the cards

    private void enter() {
        if (!ValueAnimator.areAnimatorsEnabled()) return;
        List<View> views = new ArrayList<View>();
        for (int i = 0; i < getChildCount(); i++) {
            View child = getChildAt(i);
            if (child == painting || child == life) continue;
            if (child == scroller) {
                ViewGroup content = (ViewGroup) scroller.getChildAt(0);
                for (int j = 0; j < content.getChildCount(); j++) views.add(content.getChildAt(j));
            } else {
                views.add(child);
            }
        }
        int order = 0;
        for (View view : views) {
            if (view.getVisibility() != VISIBLE || view.getTop() > getHeight()) continue;
            view.setCameraDistance(2600 * dp);
            view.setAlpha(0);
            view.setScaleX(0.86f);
            view.setScaleY(0.86f);
            view.setRotationX(-24);
            view.setTranslationY(56 * dp);
            view.animate().alpha(1).scaleX(1).scaleY(1).rotationX(0).translationY(0).setStartDelay(40L * order)
                    .setDuration(440).setInterpolator(new OvershootInterpolator(1.6f)).withLayer().start();
            if (order < 6) order++;
        }
    }

    /** Cards stand up as they come from below, like the pages of a pop-up book. */
    private void tilt(int scroll) {
        if (!ValueAnimator.areAnimatorsEnabled()) return;
        ViewGroup content = (ViewGroup) scroller.getChildAt(0);
        float height = scroller.getHeight(), ease = Math.min(1, scroll / (90 * dp));
        for (int i = 0; i < content.getChildCount(); i++) {
            View view = content.getChildAt(i);
            if (view.getHeight() == 0 || view.getAlpha() < 1) continue;
            float t = (view.getTop() - scroll - height * 0.70f) / (height * 0.34f);
            t = Math.max(0, Math.min(1, t)) * ease;
            boolean flat = t == 0;
            if (flat && view.getRotationX() == 0) continue;
            // Turned as one image: text and curves are not computed again at every angle.
            boolean seen = view.getTop() - scroll < height && view.getBottom() - scroll > 0;
            view.setLayerType(flat || !seen ? LAYER_TYPE_NONE : LAYER_TYPE_HARDWARE, null);
            view.setCameraDistance(2600 * dp);
            view.setPivotX(view.getWidth() / 2f);
            view.setPivotY(0);
            view.setRotationX(-34 * t);
            view.setScaleX(1 - 0.07f * t);
            view.setScaleY(1 - 0.07f * t);
        }
    }

    @Override protected void onDraw(Canvas canvas) {
        if (veil == null || veilHeight != getHeight()) {
            veil = new LinearGradient(0, 0, 0, getHeight(), air, painting == null ? null : new float[]{0, 0.68f, 1},
                    Shader.TileMode.CLAMP);
            veilHeight = getHeight();
        }
        paint.setShader(veil);
        canvas.drawRect(0, 0, getWidth(), getHeight(), paint);
    }

    // ---- the world behind

    /** Sky, town and meadow. Drawn once. */
    private static final class Painting extends View {
        private static Bitmap land;
        private static boolean landNight;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private final RectF r = new RectF();
        private final float dp;
        private final boolean night = Ui.night;

        Painting(Context context) {
            super(context);
            dp = getResources().getDisplayMetrics().density;
            if (land == null || landNight != night) {
                land = null;
                final android.content.res.AssetManager assets = context.getAssets();
                Fast.worker().post(new Runnable() {
                    @Override public void run() {
                        try {
                            final Bitmap read = ImageDecoder.decodeBitmap(ImageDecoder.createSource(assets,
                                    "scene/" + (night ? "night" : "day") + ".webp"));
                            Fast.MAIN.post(new Runnable() {
                                @Override public void run() {
                                    land = read;
                                    landNight = night;
                                    invalidate();
                                }
                            });
                        } catch (java.io.IOException ignored) {
                        }
                    }
                });
            }
        }

        /** The plain sky painted over the picture, for tall screens and long messages. */
        float above() {
            return 260 * dp;
        }

        @Override protected void onDraw(Canvas canvas) {
            float w = getWidth(), top = above();
            int sky = night ? SKY_NIGHT : SKY_DAY;
            paint.setShader(null);
            paint.setColor(sky);
            canvas.drawRect(0, 0, w, top + 1, paint);
            if (land == null || landNight != night) return;
            paint.setColor(Color.BLACK);
            r.set(0, top, w, top + w * LAND_H / LAND_W);
            canvas.drawBitmap(land, null, r, paint);
            paint.setShader(new LinearGradient(0, top, 0, top + 60 * dp, sky, sky & 0xFFFFFF, Shader.TileMode.CLAMP));
            canvas.drawRect(0, top, w, top + 60 * dp, paint);
            if (night) moon(canvas, w * 0.86f, top + 250 * w / LAND_W, 17 * dp);
        }

        private void moon(Canvas canvas, float x, float y, float r) {
            paint.setColor(Color.BLACK);
            paint.setShader(new RadialGradient(x, y, r * 3, 0x55FFF0C0, 0x00FFF0C0, Shader.TileMode.CLAMP));
            canvas.drawCircle(x, y, r * 3, paint);
            paint.setShader(new RadialGradient(x - r * 0.4f, y - r * 0.4f, r * 2, 0xFFFFFBEA, 0xFFF0CF84, Shader.TileMode.CLAMP));
            canvas.drawCircle(x, y, r, paint);
            paint.setShader(null);
            paint.setColor(0x30A07A38);
            canvas.drawCircle(x - r * 0.3f, y + r * 0.25f, r * 0.2f, paint);
            canvas.drawCircle(x + r * 0.35f, y - r * 0.15f, r * 0.14f, paint);
            canvas.drawCircle(x + r * 0.15f, y + r * 0.55f, r * 0.11f, paint);
        }
    }

    /** What moves in it: light on the river, petals by day, stars and fireflies by night. At the pace of the screen. */
    private static final class Life extends View implements Choreographer.FrameCallback {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final float dp;
        private final boolean night = Ui.night;
        private long last;

        Life(Context context) {
            super(context);
            dp = getResources().getDisplayMetrics().density;
        }

        @Override public void onVisibilityAggregated(boolean visible) {
            super.onVisibilityAggregated(visible);
            Choreographer.getInstance().removeFrameCallback(this);
            if (visible && ValueAnimator.areAnimatorsEnabled()) Choreographer.getInstance().postFrameCallback(this);
        }

        /** In step with the screen, but never more than 60 times a second: a 120 Hz screen would only use battery. */
        @Override public void doFrame(long nanos) {
            Choreographer.getInstance().postFrameCallback(this);
            if (nanos - last < 15000000L) return;
            last = nanos;
            // Scrolled away: nobody to draw for.
            if (getTranslationY() + getTop() + getHeight() > 0) invalidate();
        }

        @Override protected void onDraw(Canvas canvas) {
            boolean animate = ValueAnimator.areAnimatorsEnabled();
            float w = getWidth(), scale = w / LAND_W, t = animate ? last / 1000000L % 3600000L / 1000f : 1;
            glints(canvas, scale, t);
            if (night) {
                stars(canvas, w, scale, t);
                fireflies(canvas, w, scale, t);
            } else {
                petals(canvas, w, scale, t);
            }
        }

        private void glints(Canvas canvas, float scale, float t) {
            for (int i = 0; i < 16; i++) {
                float glow = (float) Math.sin(t * (1.1f + i % 5 * 0.23f) + i * 2.1f);
                if (glow <= 0) continue;
                float x = (i * 0.6180f % 1) * LAND_W * scale, y = (688 + (i * 0.3819f % 1) * 52) * scale;
                paint.setColor(Color.argb((int) (190 * glow), 255, night ? 214 : 255, night ? 150 : 255));
                canvas.drawRoundRect(x - 7 * dp * glow, y - 0.8f * dp, x + 7 * dp * glow, y + 0.8f * dp, dp, dp, paint);
            }
        }

        private void stars(Canvas canvas, float w, float scale, float t) {
            for (int i = 0; i < 34; i++) {
                float glow = 0.55f + 0.45f * (float) Math.sin(t * 1.5f + i * 1.7f);
                paint.setColor(Color.argb((int) (225 * glow), 255, 246, 220));
                canvas.drawCircle((i * 0.6180f + 0.05f) % 1 * w, (i * 0.7549f + 0.02f) % 1 * 400 * scale,
                        (i % 5 == 0 ? 1.7f : 0.9f) * dp, paint);
            }
        }

        private void fireflies(Canvas canvas, float w, float scale, float t) {
            for (int i = 0; i < 9; i++) {
                float x = ((i * 0.618f) % 1 + 0.04f * (float) Math.sin(t * 0.5f + i)) * w;
                float y = (770 - 90 * (i * 0.382f % 1) + 14 * (float) Math.sin(t * 0.8f + i * 2)) * scale;
                int glow = (int) (200 * Math.max(0, Math.sin(t * 1.3f + i * 1.9f)));
                paint.setColor(Color.argb(glow / 4, 255, 236, 130));
                canvas.drawCircle(x, y, 5 * dp, paint);
                paint.setColor(Color.argb(glow, 255, 244, 170));
                canvas.drawCircle(x, y, 1.6f * dp, paint);
            }
        }

        private void petals(Canvas canvas, float w, float scale, float t) {
            for (int i = 0; i < 9; i++) {
                float p = (t * 0.045f + i * 0.37f) % 1;
                float x = (p * 1.2f - 0.1f) * w;
                float y = (300 + 420 * ((i * 0.618f) % 1) + 60 * p + 16 * (float) Math.sin(t * 1.4f + i * 2)) * scale;
                canvas.save();
                canvas.translate(x, y);
                canvas.rotate(t * 60 % 360 + i * 50);
                canvas.scale(1, 0.35f + 0.65f * Math.abs((float) Math.sin(t * 1.7f + i)));
                paint.setColor(i % 3 == 0 ? 0xE6FFFFFF : 0xE6FFB3C7);
                canvas.drawOval(-3.4f * dp, -2 * dp, 3.4f * dp, 2 * dp, paint);
                canvas.restore();
            }
        }
    }
}
