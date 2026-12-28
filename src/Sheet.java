package io.github.damienllado.snapkeymapper;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.ColorFilter;
import android.graphics.PixelFormat;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.view.animation.AccelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;

/** A drawer that comes up from below with a bounce. What it shows is built again by {@link #refresh()}. */
final class Sheet extends Dialog {
    interface Content {
        void fill(LinearLayout list);
    }

    private final Activity activity;
    private final Content content;
    private LinearLayout list;
    private Panel panel;
    private boolean leaving, blurred;

    Sheet(Activity activity, Content content) {
        super(activity, android.R.style.Theme_Translucent_NoTitleBar);
        this.activity = activity;
        this.content = content;
    }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        Window window = getWindow();
        window.setLayout(-1, -1);
        window.setBackgroundDrawable(new ColorDrawable(0));
        window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND | WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS);
        blurred = blur(activity);
        if (blurred) {
            window.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND);
            WindowManager.LayoutParams look = window.getAttributes();
            look.setBlurBehindRadius(Ui.dp(getContext(), 24));
            window.setAttributes(look);
        }
        window.setDimAmount(Ui.night ? 0.42f : 0.22f);
        window.setDecorFitsSystemWindows(false);
        window.setStatusBarColor(0);
        window.setNavigationBarColor(0);
        // White buttons need something dark behind them on a bright panel.
        window.setNavigationBarContrastEnforced(!Ui.night);

        FrameLayout all = new FrameLayout(getContext());
        all.setOnClickListener(v -> dismiss());
        panel = new Panel(getContext());
        panel.setClickable(true);
        ScrollView scroll = new ScrollView(getContext()) {
            @Override protected void onMeasure(int width, int height) {
                int most = (int) (getResources().getDisplayMetrics().heightPixels * 0.80f);
                super.onMeasure(width, View.MeasureSpec.makeMeasureSpec(most, View.MeasureSpec.AT_MOST));
            }
        };
        scroll.setVerticalScrollBarEnabled(false);
        list = new LinearLayout(getContext());
        list.setOrientation(LinearLayout.VERTICAL);
        int side = Ui.dp(getContext(), 20);
        list.setPadding(side, 0, side, Ui.dp(getContext(), 20));
        scroll.addView(list);
        panel.addView(scroll, new LinearLayout.LayoutParams(-1, -2));
        all.addView(panel, new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM));
        all.setOnApplyWindowInsetsListener((v, insets) -> {
            android.graphics.Insets bars = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
            panel.setPadding(bars.left, Ui.dp(getContext(), 26), bars.right, bars.bottom);
            return insets;
        });
        panel.setPadding(0, Ui.dp(getContext(), 26), 0, 0);
        setContentView(all, new ViewGroup.LayoutParams(-1, -1));
        window.getInsetsController().setSystemBarsAppearance(0, 24);
        refresh();
        if (!ValueAnimator.areAnimatorsEnabled()) return;
        panel.setTranslationY(getContext().getResources().getDisplayMetrics().heightPixels * 0.6f);
        panel.animate().translationY(0).setDuration(300).setInterpolator(new android.view.animation.DecelerateInterpolator(2.2f)).withLayer().start();
    }

    /** Whether this phone can put out of focus what lies behind a window: from Android 12, and not when saving power. */
    static boolean blur(Activity activity) {
        return Build.VERSION.SDK_INT >= 31 && activity.getWindowManager().isCrossWindowBlurEnabled();
    }

    void refresh() {
        if (list == null) return;
        list.removeAllViews();
        content.fill(list);
    }

    @Override public void dismiss() {
        if (leaving) return;
        leaving = true;
        if (panel == null || !ValueAnimator.areAnimatorsEnabled() || activity.isFinishing() || activity.isDestroyed() || !panel.isAttachedToWindow()) {
            super.dismiss();
            return;
        }
        getWindow().setDimAmount(0);
        panel.animate().translationY(panel.getHeight()).setDuration(170).setInterpolator(new AccelerateInterpolator())
                .withEndAction(this::close).start();
    }

    /** At once, for a page that is going away. */
    void close() {
        leaving = true;
        super.dismiss();
    }

    /** Rounded at the top, longer than the screen at the bottom so that no gap shows. */
    private final class Panel extends LinearLayout {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final float dp;

        Panel(Context context) {
            super(context);
            setOrientation(VERTICAL);
            setWillNotDraw(false);
            dp = getResources().getDisplayMetrics().density;
        }

        @Override protected void onDraw(Canvas canvas) {
            float edge = dp, bottom = getHeight() + 200 * dp;
            paint.setStyle(Paint.Style.FILL);
            // Without a blur behind, what is under would disturb the reading.
            paint.setColor(Ui.night ? blurred ? 0xB3101B27 : 0xF7142130 : blurred ? 0xC2F3F7FA : 0xF7F1F6F9);
            canvas.drawRoundRect(edge, edge, getWidth() - edge, bottom, 30 * dp, 30 * dp, paint);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(dp);
            paint.setColor(Ui.night ? 0x3DFFFFFF : 0xF2FFFFFF);
            canvas.drawRoundRect(edge, edge, getWidth() - edge, bottom, 30 * dp, 30 * dp, paint);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(Ui.night ? 0x80FFFFFF : 0x4D304050);
            float middle = getWidth() / 2f;
            canvas.drawRoundRect(middle - 22 * dp, 11 * dp, middle + 22 * dp, 16 * dp, 3 * dp, 3 * dp, paint);
        }
    }

    /** One pane under all that follows a view of the page. */
    static final class Under extends Drawable {
        private final ViewGroup page;
        private final View after;
        private final Glass.Pane pane;

        Under(ViewGroup page, View after) {
            this.page = page;
            this.after = after;
            pane = new Glass.Pane(page.getContext(), 28, Ui.pane);
        }

        @Override public void draw(Canvas canvas) {
            int last = page.getChildCount() - 1;
            if (last < 1) return;
            int edge = Ui.dp(page.getContext(), 14);
            pane.left = edge;
            pane.top = after.getBottom() + Ui.dp(page.getContext(), 18);
            canvas.save();
            canvas.translate(pane.left, pane.top);
            pane.draw(canvas, page, page.getWidth() - 2 * edge, page.getChildAt(last).getBottom() + Ui.dp(page.getContext(), 18) - pane.top);
            canvas.restore();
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
