package io.github.damienllado.snapkeymapper;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ResolveInfo;
import android.content.res.ColorStateList;
import android.graphics.Insets;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.View;
import android.view.WindowInsets;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import java.util.function.Supplier;

final class Ui {
    static int accent;
    static int accentInk;
    static int bg;
    static int card;
    static Typeface display;
    static int ink;
    static int line;
    static Typeface mono;
    static int muted;
    static boolean night;
    static int soft;
    static int outline;
    private static Typeface toy;

    Ui() {
    }

    static void init(Context context) {
        boolean z = (context.getResources().getConfiguration().uiMode & 48) == 32;
        night = z;
        bg = z ? 0xFF1F2B4F : 0xFFE6F3EC;
        card = z ? 0xFF2D3566 : 0xFFFFFDF6;
        ink = z ? 0xFFF4F5FF : 0xFF14233F;
        muted = z ? 0xFFC3C7EC : 0xFF364561;
        line = z ? 0xFF5A63A6 : 0xFF6B7080;
        outline = z ? 0xFF0D1230 : 0xFF5A5F6B;
        accent = z ? 0xFF6BF0AE : 0xFF08704A;
        accentInk = Toy.INK;
        soft = z ? 0xFF1F2650 : 0xFFF1EDE0;
        if (toy == null) toy = Typeface.createFromAsset(context.getAssets(), "toy.ttf");
        display = Lang.current(context).equals("vi") ? Typeface.DEFAULT_BOLD : toy;
        mono = Typeface.MONOSPACE;
    }

    static int dp(Context context, float f) {
        return (int) TypedValue.applyDimension(1, f, context.getResources().getDisplayMetrics());
    }

    static GradientDrawable shape(Context context, int i, float f, int i2) {
        GradientDrawable gradientDrawable = new GradientDrawable();
        gradientDrawable.setColor(i);
        gradientDrawable.setCornerRadius(dp(context, f));
        if (i2 != 0) {
            gradientDrawable.setStroke(dp(context, 2.0f), i2);
        }
        return gradientDrawable;
    }

    static void ripple(View view, GradientDrawable gradientDrawable) {
        view.setBackground(new RippleDrawable(ColorStateList.valueOf(864059520), gradientDrawable, null));
    }

    /** The same key and system have other names on OnePlus: use the ones written on that phone. */
    static String brand(String text) {
        if (text == null || !android.os.Build.MANUFACTURER.equalsIgnoreCase("OnePlus")) return text;
        return text.replace("Snap Key", "Plus Key").replace("ColorOS", "OxygenOS");
    }

    static LinearLayout card(Context context) {
        LinearLayout linearLayout = new Toy.Card(context);
        int dp = dp(context, 18.0f);
        linearLayout.setPadding(dp, dp, dp, dp);
        return linearLayout;
    }

    static TextView title(Context context, String str) {
        TextView text = text(context, str, 20.0f, ink);
        text.setTypeface(display);
        return text;
    }

    static TextView body(Context context, String str) {
        TextView text = text(context, str, 14.0f, muted);
        text.setLineSpacing(0.0f, 1.15f);
        return text;
    }

    static TextView text(Context context, String str, float f, int i) {
        TextView textView = new TextView(context);
        textView.setText(brand(str));
        textView.setTextSize(f);
        textView.setTextColor(i);
        return textView;
    }

    static TextView button(Context context, String str, boolean z, View.OnClickListener onClickListener) {
        TextView text = new Toy.Button(context, z ? Toy.GREEN : night ? 0xFF474C97 : 0xFFFFFFFF);
        text.setText(brand(str));
        text.setTextSize(16.0f);
        text.setTextColor(z ? accentInk : ink);
        text.setTypeface(display);
        text.setGravity(17);
        text.setMinHeight(dp(context, 56.0f));
        text.setPadding(dp(context, 18.0f), dp(context, 6.0f), dp(context, 18.0f), dp(context, 6.0f));
        text.setOnClickListener(onClickListener);
        return text;
    }

    static EditText field(Context context, String str, String str2) {
        EditText editText = new EditText(context);
        editText.setText(str);
        editText.setHint(str2);
        editText.setTextSize(14.0f);
        editText.setTextColor(ink);
        editText.setHintTextColor(muted);
        editText.setTypeface(mono);
        editText.setBackground(shape(context, soft, 14.0f, line));
        editText.setPadding(dp(context, 14.0f), dp(context, 12.0f), dp(context, 14.0f), dp(context, 12.0f));
        editText.setInputType(17);
        return editText;
    }

    static <T extends View> T add(LinearLayout linearLayout, T t, float f) {
        LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(-1, -2);
        layoutParams.topMargin = dp(linearLayout.getContext(), f);
        linearLayout.addView(t, layoutParams);
        return t;
    }

    static ImageView copyIcon(final Context context, final Supplier<String> supplier) {
        final ImageView imageView = new ImageView(context);
        imageView.setImageResource(R.drawable.ic_copy);
        imageView.setColorFilter(muted);
        imageView.setPadding(dp(context, 7.0f), dp(context, 7.0f), dp(context, 7.0f), dp(context, 7.0f));
        imageView.setContentDescription(context.getString(R.string.perm_copy));
        ripple(imageView, shape(context, 0, 10.0f, 0));
        imageView.setOnClickListener(new View.OnClickListener() {
            @Override
            public final void onClick(View view) {
                Ui.lambda$copyIcon$1(supplier, context, imageView, view);
            }
        });
        return imageView;
    }

    static void lambda$copyIcon$1(Supplier supplier, Context context, final ImageView imageView, View view) {
        String str = (String) supplier.get();
        if (str == null) {
            return;
        }
        ((ClipboardManager) context.getSystemService(ClipboardManager.class)).setPrimaryClip(ClipData.newPlainText("command", str));
        imageView.setImageResource(R.drawable.ic_check);
        imageView.setColorFilter(accent);
        imageView.postDelayed(new Runnable() {
            @Override
            public final void run() {
                Ui.lambda$copyIcon$0(imageView);
            }
        }, 1500L);
    }

    static void lambda$copyIcon$0(ImageView imageView) {
        imageView.setImageResource(R.drawable.ic_copy);
        imageView.setColorFilter(muted);
    }

    static FrameLayout.LayoutParams copyIconParams(Context context) {
        FrameLayout.LayoutParams layoutParams = new FrameLayout.LayoutParams(dp(context, 36.0f), dp(context, 36.0f), 8388661);
        layoutParams.setMargins(0, dp(context, 4.0f), dp(context, 4.0f), 0);
        return layoutParams;
    }

    static LinearLayout page(Activity activity) {
        init(activity);
        activity.getWindow().setBackgroundDrawable(new ColorDrawable(bg));
        activity.getWindow().setDecorFitsSystemWindows(false);
        activity.getWindow().setStatusBarColor(0);
        activity.getWindow().setNavigationBarColor(0);
        activity.getWindow().setNavigationBarContrastEnforced(false);
        LinearLayout linearLayout = new Scene(activity);
        linearLayout.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
            @Override
            public final WindowInsets onApplyWindowInsets(View view, WindowInsets windowInsets) {
                return Ui.lambda$page$2(view, windowInsets);
            }
        });
        return linearLayout;
    }

    static WindowInsets lambda$page$2(View view, WindowInsets windowInsets) {
        int types = WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout();
        // The key finder slides up by itself when the keyboard opens.
        if (!(view.getContext() instanceof FinderActivity)) types |= WindowInsets.Type.ime();
        Insets insets = windowInsets.getInsets(types);
        view.setPadding(insets.left, insets.top, insets.right, insets.bottom);
        return windowInsets;
    }

    static void barsAppearance(Activity activity) {
        activity.getWindow().getInsetsController().setSystemBarsAppearance(night ? 0 : 24, 24);
    }

    static void openSetting(Context context, String str, String str2) {
        Intent addFlags = new Intent(str).addFlags(268435456);
        if (str2 != null) {
            addFlags.putExtra(":settings:fragment_args_key", str2);
            Bundle bundle = new Bundle();
            bundle.putString(":settings:fragment_args_key", str2);
            addFlags.putExtra(":settings:show_fragment_args", bundle);
        }
        open(context, addFlags);
    }

    static void open(Context context, Intent... intentArr) {
        for (Intent intent : intentArr) {
            try {
                context.startActivity(intent.addFlags(268435456));
                return;
            } catch (RuntimeException unused) {
            }
        }
        try {
            context.startActivity(new Intent("android.settings.SETTINGS").addFlags(268435456));
        } catch (RuntimeException unused2) {
            Toast.makeText(context, "android.settings.SETTINGS", 1).show();
        }
    }

    static ImageView logo(Context context, final Recipes.App app, int i) {
        final ImageView imageView = new ImageView(context);
        imageView.setContentDescription(app.name);
        int identifier = context.getResources().getIdentifier(app.logo, "drawable", context.getPackageName());
        if (identifier != 0) {
            imageView.setImageResource(identifier);
        }
        float f = i;
        int dp = dp(context, 0.22f * f);
        imageView.setPadding(dp, dp, dp, dp);
        imageView.setBackground(shape(context, app.system ? night ? 0xFF33486F : 0xFFDCEFE4 : night ? 0xFFF0F2F8 : 0xFFFFFFFF, f * 0.3f, app.system ? 0 : line));
        if (app.system && night) imageView.setColorFilter(accent);
        if (app.system || !app.installed(context)) return imageView;
        // The real icon takes its place as soon as Android has read it.
        final Context appContext = context.getApplicationContext();
        Fast.icon(imageView, "logo:" + app.id, new Fast.Loader() {
            @Override public Drawable load() {
                return app.icon(appContext);
            }
        }, new Fast.Shown() {
            @Override public void shown() {
                imageView.setPadding(0, 0, 0, 0);
                imageView.setBackground(null);
            }
        });
        return imageView;
    }

    static ImageView stepIcon(Context context, Prefs.Step step, int i) {
        Recipes.Recipe forLink;
        if (!step.app && (forLink = Recipes.forLink(context, step.value)) != null) {
            return logo(context, forLink.app, i);
        }
        ImageView imageView = new ImageView(context);
        if (step.app) {
            final Context appContext = context.getApplicationContext();
            final String name = step.value;
            Fast.icon(imageView, "pkg:" + name, new Fast.Loader() {
                @Override public Drawable load() {
                    try {
                        return appContext.getPackageManager().getApplicationIcon(name);
                    } catch (android.content.pm.PackageManager.NameNotFoundException gone) {
                        return null;
                    }
                }
            }, null);
            return imageView;
        }
        try {
        ResolveInfo resolveActivity = context.getPackageManager().resolveActivity(Prefs.intent(context, step.value), 65536);
        if (resolveActivity != null && !resolveActivity.activityInfo.packageName.equals("android")) {
            imageView.setImageDrawable(resolveActivity.activityInfo.applicationInfo.loadIcon(context.getPackageManager()));
        }
        } catch (RuntimeException invalid) {
            return imageView;
        }
        return imageView;
    }

    /** Four presses, one pill that slides to the chosen one. */
    static final class Segmented extends LinearLayout {
        private final TextView[] items;
        private final Toy.Block pill;
        private final android.graphics.Paint paint = new android.graphics.Paint(1);
        private float at;
        private android.animation.ValueAnimator motion;

        interface Choice {
            void picked(int i);
        }

        Segmented(Context context, String[] labels, int chosen, final Choice choice) {
            super(context);
            setWillNotDraw(false);
            int p = Ui.dp(context, 5.0f);
            setPadding(p, p, p, p);
            pill = new Toy.Block(context, Toy.YELLOW, 14, 5, true);
            items = new TextView[labels.length];
            for (int n = 0; n < labels.length; n++) {
                final int index = n;
                TextView text = Ui.text(context, labels[n], 15.0f, Ui.ink);
                text.setGravity(17);
                text.setMinHeight(Ui.dp(context, 50.0f));
                text.setPadding(0, 0, 0, Ui.dp(context, 5.0f));
                text.setTypeface(Ui.display);
                text.setMaxLines(1);
                text.setAutoSizeTextTypeUniformWithConfiguration(9, 15, 1, TypedValue.COMPLEX_UNIT_SP);
                text.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View view) {
                        view.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY);
                        select(index);
                        choice.picked(index);
                    }
                });
                addView(text, new LinearLayout.LayoutParams(0, Ui.dp(context, 50.0f), 1.0f));
                items[n] = text;
            }
            at = chosen;
            select(chosen);
        }

        void select(int index) {
            for (int n = 0; n < items.length; n++) {
                items[n].setTextColor(n == index ? Toy.INK : Ui.muted);
                items[n].setSelected(n == index);
            }
            if (motion != null) motion.cancel();
            if (at == index || !android.animation.ValueAnimator.areAnimatorsEnabled()) {
                at = index;
                invalidate();
                return;
            }
            motion = android.animation.ValueAnimator.ofFloat(at, index);
            motion.setDuration(380);
            motion.setInterpolator(new android.view.animation.OvershootInterpolator(1.5f));
            motion.addUpdateListener(new android.animation.ValueAnimator.AnimatorUpdateListener() {
                @Override public void onAnimationUpdate(android.animation.ValueAnimator animator) {
                    at = Math.max(-0.04f, Math.min(items.length - 0.96f, (Float) animator.getAnimatedValue()));
                    invalidate();
                }
            });
            motion.start();
        }

        @Override protected void onDraw(android.graphics.Canvas canvas) {
            float d = getResources().getDisplayMetrics().density, edge = 1.25f * d;
            paint.setStyle(android.graphics.Paint.Style.FILL);
            paint.setColor(Ui.soft);
            canvas.drawRoundRect(edge, edge, getWidth() - edge, getHeight() - edge, 18 * d, 18 * d, paint);
            paint.setColor(0x1F000000);
            canvas.drawRoundRect(9 * d, 3 * d, getWidth() - 9 * d, 8 * d, 3 * d, 3 * d, paint);
            paint.setStyle(android.graphics.Paint.Style.STROKE);
            paint.setStrokeWidth(2.5f * d);
            paint.setColor(Ui.outline);
            canvas.drawRoundRect(edge, edge, getWidth() - edge, getHeight() - edge, 18 * d, 18 * d, paint);
            float width = (getWidth() - getPaddingLeft() - getPaddingRight()) / (float) items.length;
            canvas.save();
            canvas.translate(getPaddingLeft() + width * at, getPaddingTop());
            pill.draw(canvas, width, getHeight() - getPaddingTop() - getPaddingBottom(), 0);
            canvas.restore();
        }
    }
}
