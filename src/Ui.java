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
    static int pane;
    /** Arrows, handles and hints of what can be tapped; what to look at; what went wrong. */
    static int faint, warning, error;
    static Typeface medium;

    Ui() {
    }

    static void init(Context context) {
        boolean z = (context.getResources().getConfiguration().uiMode & 48) == 32;
        night = z;
        bg = z ? 0xFF0B1420 : 0xFFEFF5F9;
        card = z ? 0x24FFFFFF : 0x99FFFFFF;
        pane = z ? 0xB81A2632 : 0xCCFFFFFF;
        ink = z ? 0xFFF3F7FA : 0xFF0E1A24;
        muted = z ? 0xFFB9C6D2 : 0xFF41515F;
        faint = z ? 0xFF8D9AA6 : 0xFF6F7C88;
        line = z ? 0x1FFFFFFF : 0x1A0E1A24;
        outline = line;
        accent = z ? 0xFF6BE3B8 : 0xFF0A6B53;
        accentInk = z ? 0xFF04261B : 0xFFFFFFFF;
        warning = z ? 0xFFFFC98A : 0xFF8A4300;
        error = z ? 0xFFFFB3B3 : 0xFFB3261E;
        soft = z ? 0x1FFFFFFF : 0x0F0E1A24;
        display = Typeface.create(Typeface.SANS_SERIF, 600, false);
        medium = Typeface.create(Typeface.SANS_SERIF, 500, false);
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
            gradientDrawable.setStroke(dp(context, 1.0f), i2);
        }
        return gradientDrawable;
    }

    static void ripple(View view, GradientDrawable gradientDrawable) {
        view.setBackground(new RippleDrawable(ColorStateList.valueOf(864059520), gradientDrawable, null));
    }

    /** The same key and system have other names on OnePlus: use the ones written on that phone. */
    static String brand(String text) {
        if (text == null || !android.os.Build.MANUFACTURER.equalsIgnoreCase("OnePlus")) return text;
        // Where both names are given there is nothing to change.
        if (text.contains("Plus Key")) return text;
        return text.replace("Snap Key", "Plus Key").replace("ColorOS", "OxygenOS");
    }

    static LinearLayout card(Context context) {
        LinearLayout linearLayout = new Glass.Card(context);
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
        TextView text = new Glass.Button(context, z ? accent : soft, 26);
        text.setText(brand(str));
        text.setTextSize(16.0f);
        text.setTextColor(z ? accentInk : ink);
        text.setTypeface(display);
        text.setGravity(17);
        text.setMinHeight(dp(context, 52.0f));
        text.setPadding(dp(context, 20.0f), dp(context, 6.0f), dp(context, 20.0f), dp(context, 6.0f));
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
        editText.setBackground(shape(context, soft, 12.0f, line));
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
        imageView.setPadding(dp(context, 11.0f), dp(context, 11.0f), dp(context, 11.0f), dp(context, 11.0f));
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
        FrameLayout.LayoutParams layoutParams = new FrameLayout.LayoutParams(dp(context, 44.0f), dp(context, 44.0f), 8388661);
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
        imageView.setBackground(shape(context, app.system ? soft : 0xF2FFFFFF, f * 0.3f, app.system ? 0 : line));
        if (app.system) imageView.setColorFilter(ink);
        if (app.system || !app.installed(context)) return imageView;
        // The real icon takes its place as soon as Android has read it.
        final Context appContext = context.getApplicationContext();
        Fast.icon(imageView, "logo:" + app.id, new Fast.Loader() {
            @Override public Drawable load() {
                return app.icon(appContext);
            }
        }, new Fast.Shown() {
            @Override public void shown() {
                imageView.clearColorFilter();
                imageView.setPadding(0, 0, 0, 0);
                imageView.setBackground(null);
            }
        });
        return imageView;
    }

    /** Each built-in action has its own drawing: on bubbles they are told apart at a glance. */
    static int actionIcon(String link) {
        if (!link.startsWith("snapkey:")) return 0;
        String name = link.substring(8);
        if (name.indexOf('?') > 0) name = name.substring(0, name.indexOf('?'));
        switch (name) {
            case "island": return R.drawable.i_island;
            case "torch": return R.drawable.i_do_torch;
            case "play-pause": return R.drawable.i_do_play;
            case "next": return R.drawable.i_do_next;
            case "previous": return R.drawable.i_do_previous;
            case "ring": return R.drawable.i_do_ring;
            case "ring-vibrate": return R.drawable.i_do_ring_vibrate;
            case "ringer": return R.drawable.i_do_ringer;
            case "silent": return R.drawable.i_do_silent;
            case "vibrate": return R.drawable.i_do_vibrate;
            case "dnd": return R.drawable.i_do_dnd;
            case "volume": return R.drawable.i_do_volume;
            case "unlocked-only": return R.drawable.i_do_unlocked;
            default: return 0;
        }
    }

    static ImageView badge(Context context, int drawable, int i) {
        ImageView own = new ImageView(context);
        own.setImageResource(drawable);
        own.setColorFilter(ink);
        int edge = dp(context, 0.21f * i);
        own.setPadding(edge, edge, edge, edge);
        own.setBackground(shape(context, soft, i * 0.3f, 0));
        return own;
    }

    static ImageView stepIcon(Context context, Prefs.Step step, int i) {
        Recipes.Recipe forLink;
        int own = step.app ? 0 : actionIcon(step.value);
        if (own != 0) return badge(context, own, i);
        if (!step.app && (forLink = Recipes.forLink(context, step.value)) != null) {
            return logo(context, forLink.app, i);
        }
        final Context appContext = context.getApplicationContext();
        // Until it is read, or when it is gone, a drawing says what kind of thing it is.
        final ImageView view = badge(context, step.app ? R.drawable.i_apps : R.drawable.i_link, i);
        Fast.icon(view, (step.app ? "pkg:" : "link:") + step.value, () -> {
            android.content.pm.PackageManager packages = appContext.getPackageManager();
            if (step.app) {
                try {
                    return packages.getApplicationIcon(step.value);
                } catch (android.content.pm.PackageManager.NameNotFoundException gone) {
                    return null;
                }
            }
            ResolveInfo opens = packages.resolveActivity(Prefs.intent(appContext, step.value), android.content.pm.PackageManager.MATCH_DEFAULT_ONLY);
            return opens == null || opens.activityInfo.packageName.equals("android") ? null : opens.activityInfo.applicationInfo.loadIcon(packages);
        }, () -> {
            view.clearColorFilter();
            view.setPadding(0, 0, 0, 0);
            view.setBackground(null);
        });
        return view;
    }
}
