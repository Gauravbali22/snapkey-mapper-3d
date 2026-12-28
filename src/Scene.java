package io.github.damienllado.snapkeymapper;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.drawable.GradientDrawable;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.view.animation.DecelerateInterpolator;
import android.widget.LinearLayout;
import android.widget.ScrollView;

/**
 * The page of every screen: large soft shapes behind, glass in front. On the pages with real glass the shapes scroll with
 * the content, so that nothing is drawn again while the finger moves.
 */
final class Scene extends LinearLayout implements Glass.Behind {
    private final float dp;
    private final boolean home;
    private final Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final RectF whole = new RectF();
    private ScrollView scroller;
    private Wall wall;
    private GradientDrawable mist;
    private int mistAlpha = -1, mistColor, inset;
    private boolean arranged;

    Scene(Activity activity) {
        super(activity);
        setOrientation(VERTICAL);
        setWillNotDraw(false);
        setClipToPadding(false);
        dp = getResources().getDisplayMetrics().density;
        home = activity instanceof MainActivity;
        if (home || activity instanceof SetupActivity) {
            wall = new Wall(activity);
            // Takes its own room but leaves none: what follows is laid out as if it were not there.
            LayoutParams params = new LayoutParams(LayoutParams.MATCH_PARENT, 1);
            params.bottomMargin = -1;
            addView(wall, params);
        }
        getViewTreeObserver().addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() {
            @Override public boolean onPreDraw() {
                getViewTreeObserver().removeOnPreDrawListener(this);
                enter();
                return true;
            }
        });
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        if (arranged) return;
        arranged = true;
        View bar = null;
        for (int i = 0; i < getChildCount(); i++) {
            View child = getChildAt(i);
            if (child instanceof ScrollView) scroller = (ScrollView) child;
            else if (child != wall) bar = child;
        }
        if (scroller == null) return;
        ViewGroup content = (ViewGroup) scroller.getChildAt(0);
        content.setClipChildren(false);
        content.setClipToPadding(false);
        scroller.setVerticalScrollBarEnabled(false);
        if (home && bar != null) {
            // The title scrolls away with the page instead of cutting it.
            removeView(bar);
            LayoutParams params = new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
            params.setMargins(-content.getPaddingLeft(), -content.getPaddingTop(), -content.getPaddingRight(), Ui.dp(getContext(), 4));
            content.addView(bar, 0, params);
        }
        scroller.setOnScrollChangeListener((view, x, y, oldX, oldY) -> place());
        mist = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{0, 0});
        getOverlay().add(mist);
    }

    /** On the pages with the shapes the content goes up to the edge of the screen, under the clock. */
    @Override public void setPadding(int left, int top, int right, int bottom) {
        if (wall == null || scroller == null && !arranged) {
            super.setPadding(left, top, right, bottom);
            return;
        }
        super.setPadding(0, 0, 0, bottom);
        if (scroller == null) return;
        // Beside a camera hole or side buttons only the content moves, the wallpaper stays full width.
        LayoutParams room = (LayoutParams) scroller.getLayoutParams();
        if (room.leftMargin != left || room.rightMargin != right) {
            room.leftMargin = left;
            room.rightMargin = right;
            scroller.setLayoutParams(room);
        }
        View content = scroller.getChildAt(0);
        content.setPadding(content.getPaddingLeft(), content.getPaddingTop() - inset + top, content.getPaddingRight(), content.getPaddingBottom());
        inset = top;
    }

    @Override protected void onLayout(boolean changed, int l, int t, int r, int b) {
        super.onLayout(changed, l, t, r, b);
        if (wall != null) {
            int content = scroller == null ? 0 : scroller.getTop() + scroller.getChildAt(0).getHeight() + getPaddingBottom();
            wall.layout(0, 0, getWidth(), Math.max(getHeight(), content));
        }
        if (mist != null && scroller != null) {
            int top = wall != null ? 0 : scroller.getTop();
            mistColor = 0;
            mist.setBounds(0, top, getWidth(), top + (wall != null ? inset : 0) + (int) (18 * dp));
        }
        place();
    }

    private void place() {
        int scroll = scroller == null ? 0 : scroller.getScrollY();
        if (wall != null) wall.setTranslationY(-scroll);
        if (mist == null || getWidth() == 0) return;
        int alpha = (int) (255 * Math.min(1, scroll / (40 * dp)));
        if (alpha != mistAlpha) {
            mistAlpha = alpha;
            mist.setAlpha(alpha);
        }
        // The veil under the clock has the colour of what passes behind it.
        Bitmap blur = Glass.blurred();
        float tall = wall != null ? getWidth() * Glass.WALL : getHeight();
        int row = (int) ((mist.getBounds().top + inset + (wall != null ? scroll : 0)) * blur.getHeight() / Math.max(1, tall));
        int color = blur.getPixel(blur.getWidth() / 2, Math.max(0, Math.min(blur.getHeight() - 1, row)));
        if (wall == null) color = Glass.mix(color, 0xFF000000 | Glass.veil(), Color.alpha(Glass.veil()) / 255f);
        if (color == mistColor) return;
        mistColor = color;
        mist.setColors(new int[]{color, color & 0xFFFFFF | 0xB3000000, color & 0xFFFFFF});
    }

    @Override public boolean behind(Matrix matrix) {
        if (wall == null || getWidth() == 0) return false;
        Bitmap blur = Glass.blurred();
        matrix.setScale(getWidth() / (float) blur.getWidth(), getWidth() * Glass.WALL / blur.getHeight());
        return true;
    }

    /** The page comes up as one thing, once. */
    private void enter() {
        View page = scroller == null ? null : scroller.getChildAt(0);
        if (page == null || !ValueAnimator.areAnimatorsEnabled()) return;
        page.setAlpha(0);
        page.setTranslationY(14 * dp);
        page.animate().alpha(1).translationY(0).setDuration(260).setInterpolator(new DecelerateInterpolator(1.6f)).withLayer().start();
    }

    @Override protected void onDraw(Canvas canvas) {
        canvas.drawColor(Ui.bg);
        if (wall != null) return;
        // The other pages: the same shapes, out of focus.
        whole.set(0, 0, getWidth(), getHeight());
        canvas.drawBitmap(Glass.blurred(), null, whole, paint);
        canvas.drawColor(Glass.veil());
    }

    /** The shapes, drawn once. */
    private static final class Wall extends View {
        Wall(Context context) {
            super(context);
        }

        @Override protected void onDraw(Canvas canvas) {
            Glass.wall(canvas, getWidth(), 1);
        }
    }
}
