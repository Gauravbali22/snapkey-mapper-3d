package io.github.damienllado.snapkeymapper;

import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** The installed apps. Names are read once, icons as they come into view, never on the main thread. */
public class AppPickerActivity extends PageActivity {
    private static final class Entry {
        final ResolveInfo info;
        final String label;

        Entry(ResolveInfo info, String label) {
            this.info = info;
            this.label = label;
        }
    }

    private final List<Entry> all = new ArrayList<>(), shown = new ArrayList<>();
    private BaseAdapter adapter;
    private EditText search;
    private TextView none;
    private boolean read;

    @Override String heading() {
        return getString(R.string.way_app);
    }

    @Override void fill() {
        // A list of its own, below.
    }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        LinearLayout page = (LinearLayout) scroll.getParent();
        page.removeView(scroll);
        search = search(getString(R.string.app_search));
        page.addView(search, 1);
        none = Ui.body(this, getString(R.string.library_empty));
        none.setPadding(Ui.dp(this, 32), Ui.dp(this, 24), Ui.dp(this, 32), 0);
        none.setVisibility(View.GONE);
        page.addView(none, 2);
        ListView apps = new ListView(this);
        apps.setDivider(null);
        apps.setSelector(android.R.color.transparent);
        apps.setClipToPadding(false);
        apps.setPadding(0, 0, 0, Ui.dp(this, 16));
        adapter = new BaseAdapter() {
            @Override public int getCount() {
                return shown.size();
            }

            @Override public Object getItem(int position) {
                return shown.get(position);
            }

            @Override public long getItemId(int position) {
                return position;
            }

            @Override public View getView(int position, View old, ViewGroup parent) {
                LinearLayout row = (LinearLayout) old;
                if (row == null) {
                    row = new LinearLayout(AppPickerActivity.this);
                    row.setGravity(Gravity.CENTER_VERTICAL);
                    row.setBackground(Kit.touch(0));
                    row.setPadding(Ui.dp(AppPickerActivity.this, 32), Ui.dp(AppPickerActivity.this, 10), Ui.dp(AppPickerActivity.this, 16), Ui.dp(AppPickerActivity.this, 10));
                    int size = Ui.dp(AppPickerActivity.this, 36);
                    row.addView(new ImageView(AppPickerActivity.this), new LinearLayout.LayoutParams(size, size));
                    LinearLayout.LayoutParams rest = new LinearLayout.LayoutParams(0, -2, 1);
                    rest.setMarginStart(Ui.dp(AppPickerActivity.this, 12));
                    TextView name = Ui.text(AppPickerActivity.this, "", 16, Ui.ink);
                    name.setTypeface(Ui.medium);
                    row.addView(name, rest);
                }
                Entry entry = shown.get(position);
                ImageView icon = (ImageView) row.getChildAt(0);
                icon.setImageDrawable(null);
                Fast.icon(icon, "app:" + entry.info.activityInfo.packageName + "/" + entry.info.activityInfo.name, () -> entry.info.loadIcon(getPackageManager()), null);
                ((TextView) row.getChildAt(1)).setText(entry.label);
                return row;
            }
        };
        apps.setAdapter(adapter);
        apps.setOnItemClickListener((parent, view, position, id) -> {
            Home.assign(this, getIntent().getStringExtra(Chooser.PRESS), getIntent().getIntExtra(Chooser.PLACE, 1),
                    new Prefs.Step(true, shown.get(position).info.activityInfo.packageName));
            setResult(RESULT_OK);
            finish();
        });
        page.addView(apps, new LinearLayout.LayoutParams(-1, 0, 1));
        search.addTextChangedListener(new Typed() {
            @Override void typed(String text) {
                filter();
            }
        });
        page.setFocusableInTouchMode(true); // the search field must not open the keyboard by itself
        page.requestFocus();
        PackageManager packages = getPackageManager();
        String own = getPackageName();
        Fast.worker().post(() -> {
            List<Entry> found = new ArrayList<>();
            for (ResolveInfo info : packages.queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)) {
                if (!info.activityInfo.packageName.equals(own)) found.add(new Entry(info, String.valueOf(info.loadLabel(packages))));
            }
            java.text.Collator order = java.text.Collator.getInstance();
            found.sort((a, b) -> order.compare(a.label, b.label));
            Fast.MAIN.post(() -> {
                all.clear();
                all.addAll(found);
                read = true;
                filter();
            });
        });
    }

    abstract static class Typed implements TextWatcher {
        abstract void typed(String text);

        @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {
        }

        @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
        }

        @Override public void afterTextChanged(Editable s) {
            typed(s.toString().trim().toLowerCase(Locale.ROOT));
        }
    }

    private void filter() {
        String words = search.getText().toString().trim().toLowerCase(Locale.ROOT);
        shown.clear();
        for (Entry entry : all) if (entry.label.toLowerCase(Locale.ROOT).contains(words)) shown.add(entry);
        none.setVisibility(read && shown.isEmpty() ? View.VISIBLE : View.GONE);
        adapter.notifyDataSetChanged();
    }
}
