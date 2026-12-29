package io.github.damienllado.snapkeymapper;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.List;

/** A page with the way back, its name and what it holds. What it holds is written again whenever something has changed. */
abstract class PageActivity extends Activity {
    protected LinearLayout list, foot;
    protected ScrollView scroll;
    protected boolean front;
    private String look;
    private static int started;

    @Override protected void attachBaseContext(Context base) {
        super.attachBaseContext(Lang.wrap(base));
    }

    abstract String heading();

    abstract void fill();

    /** Theme and language this page was drawn with. */
    static String look(Context context) {
        return Home.theme(context) + Lang.current(context) + (context.getApplicationContext().getResources().getConfiguration().uiMode & 48);
    }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        look = look(this);
        LinearLayout root = Ui.page(this);
        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(Ui.dp(this, 16), 0, Ui.dp(this, 16), Ui.dp(this, 32));
        scroll = new ScrollView(this);
        LinearLayout all = new LinearLayout(this);
        all.setOrientation(LinearLayout.VERTICAL);
        // At home the title scrolls away with the page instead of cutting it.
        (this instanceof MainActivity ? all : root).addView(bar());
        all.addView(list);
        scroll.addView(all);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        foot = new LinearLayout(this);
        foot.setOrientation(LinearLayout.VERTICAL);
        foot.setPadding(Ui.dp(this, 16), Ui.dp(this, 8), Ui.dp(this, 16), Ui.dp(this, 16));
        foot.setVisibility(View.GONE);
        root.addView(foot, new LinearLayout.LayoutParams(-1, -2));
        setContentView(root);
        Ui.barsAppearance(this);
    }

    View bar() {
        LinearLayout bar = new LinearLayout(this);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setMinimumHeight(Ui.dp(this, 64));
        bar.setPadding(Ui.dp(this, 4), Ui.dp(this, 8), Ui.dp(this, 16), Ui.dp(this, 8));
        bar.addView(round(R.drawable.i_back, getString(R.string.back), v -> finish()), new LinearLayout.LayoutParams(Ui.dp(this, 48), Ui.dp(this, 48)));
        TextView name = Ui.text(this, heading(), 22, Ui.ink);
        name.setTypeface(Ui.display);
        name.setAccessibilityHeading(true);
        name.setMaxLines(2);
        LinearLayout.LayoutParams rest = new LinearLayout.LayoutParams(0, -2, 1);
        rest.setMarginStart(Ui.dp(this, 4));
        bar.addView(name, rest);
        return bar;
    }

    /** A drawing to tap, without a box around it. */
    ImageView round(int drawable, String name, View.OnClickListener action) {
        ImageView button = Kit.icon(this, drawable, Ui.ink);
        int p = Ui.dp(this, 12);
        button.setPadding(p, p, p, p);
        button.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
        button.setContentDescription(name);
        button.setBackground(new android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(Glass.alpha(Ui.ink, 0.12f)), null, null));
        button.setOnClickListener(action);
        return button;
    }

    /** The one solid button of the page, always in reach. */
    TextView main(String text, View.OnClickListener action) {
        TextView button = Ui.button(this, text, true, action);
        foot.removeAllViews();
        foot.addView(button, new LinearLayout.LayoutParams(-1, -2));
        foot.setVisibility(View.VISIBLE);
        return button;
    }

    void refresh() {
        if (list == null || isDestroyed()) return;
        Ui.init(this);
        int at = scroll.getScrollY();
        // Who listens to the page instead of looking at it stays where he was.
        int read = -1;
        List<View> before = taps(foot, taps(list, new ArrayList<>()));
        for (int i = 0; i < before.size(); i++) if (before.get(i).isAccessibilityFocused()) read = i;
        list.removeAllViews();
        fill();
        if (at > 0) scroll.post(() -> scroll.scrollTo(0, at));
        if (read < 0) return;
        int again = read;
        list.post(() -> {
            List<View> now = taps(foot, taps(list, new ArrayList<>()));
            if (!now.isEmpty()) now.get(Math.min(again, now.size() - 1)).performAccessibilityAction(AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS, null);
        });
    }

    private static List<View> taps(View view, List<View> found) {
        if (view.isClickable() && view.isImportantForAccessibility()) found.add(view);
        if (view instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) view).getChildCount(); i++) taps(((ViewGroup) view).getChildAt(i), found);
        return found;
    }

    @Override protected void onResume() {
        super.onResume();
        front = true;
        if (!look.equals(look(this))) {
            // Changed in the settings, one page further on.
            look = look(this);
            recreate();
            return;
        }
        refresh();
        // The phone may have closed the app and brought back only this page: the home page is not there to listen again.
        if (this instanceof MainActivity || this instanceof KeyActivity || Updater.resume(this)) return;
        // What was stopped by hand stays stopped.
        if (!Home.ready(this) || !Prefs.hasAnyTarget(this) || Prefs.paused(this)) return;
        if (!ListenService.running) Home.listen(this);
        else ListenService.askAgain(this, () -> {
            if (front) refresh();
        });
    }

    @Override protected void onStart() {
        super.onStart();
        started++;
    }

    @Override protected void onStop() {
        started--;
        super.onStop();
    }

    /** True also behind a question of Android, which only pauses the page. */
    static boolean onScreen() {
        return started > 0;
    }

    @Override protected void onPause() {
        front = false;
        super.onPause();
    }

    void go(Class<?> page) {
        startActivity(new Intent(this, page));
    }

    android.widget.EditText search(String hint) {
        android.widget.EditText field = Ui.field(this, "", hint);
        field.setTypeface(android.graphics.Typeface.DEFAULT);
        field.setTextSize(16);
        field.setSingleLine();
        // With a number, what was typed survives a rotation.
        field.setId(1);
        field.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);
        LinearLayout.LayoutParams size = new LinearLayout.LayoutParams(-1, -2);
        size.setMargins(Ui.dp(this, 16), 0, Ui.dp(this, 16), Ui.dp(this, 4));
        field.setLayoutParams(size);
        return field;
    }
}
