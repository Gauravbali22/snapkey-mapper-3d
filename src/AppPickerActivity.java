package io.github.damienllado.snapkeymapper;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/** The installed apps. Names are read once, icons as they come into view, never on the main thread. */
public class AppPickerActivity extends Activity {
    private static final class Entry {
        final ResolveInfo info;
        final String label;

        Entry(ResolveInfo info, String label) {
            this.info = info;
            this.label = label;
        }
    }

    private final List<Entry> all = new ArrayList<Entry>();
    private final List<Entry> shown = new ArrayList<Entry>();
    private BaseAdapter adapter;
    private EditText search;

    @Override protected void attachBaseContext(Context context) {
        super.attachBaseContext(Lang.wrap(context));
    }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        requestWindowFeature(1);
        LinearLayout page = Ui.page(this);
        final int side = Ui.dp(this, 16);
        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.VERTICAL);
        head.setPadding(side, Ui.dp(this, 12), side, Ui.dp(this, 8));
        head.addView(Ui.title(this, getString(R.string.app_choose)));
        search = Ui.field(this, "", getString(R.string.app_search));
        search.setTypeface(Typeface.DEFAULT);
        search.setSingleLine();
        Ui.add(head, search, 12);
        page.addView(head);

        ListView list = new ListView(this);
        list.setDivider(null);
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
                    row.setPadding(side, Ui.dp(AppPickerActivity.this, 10), side, Ui.dp(AppPickerActivity.this, 10));
                    int size = Ui.dp(AppPickerActivity.this, 44);
                    row.addView(new ImageView(AppPickerActivity.this), new LinearLayout.LayoutParams(size, size));
                    LinearLayout.LayoutParams rest = new LinearLayout.LayoutParams(0, -2, 1);
                    rest.leftMargin = Ui.dp(AppPickerActivity.this, 14);
                    row.addView(Ui.text(AppPickerActivity.this, "", 16, Ui.ink), rest);
                }
                final Entry entry = shown.get(position);
                ImageView icon = (ImageView) row.getChildAt(0);
                icon.setImageDrawable(null);
                Fast.icon(icon, "app:" + entry.info.activityInfo.packageName + "/" + entry.info.activityInfo.name, new Fast.Loader() {
                    @Override public Drawable load() {
                        return entry.info.loadIcon(getPackageManager());
                    }
                }, null);
                ((TextView) row.getChildAt(1)).setText(entry.label);
                return row;
            }
        };
        list.setAdapter(adapter);
        list.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            @Override public void onItemClick(AdapterView<?> parent, View view, int position, long id) {
                Prefs.appPackage(AppPickerActivity.this, shown.get(position).info.activityInfo.packageName);
                Prefs.targetType(AppPickerActivity.this, "app");
                setResult(-1);
                finish();
            }
        });
        page.addView(list, new LinearLayout.LayoutParams(-1, 0, 1));
        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override public void afterTextChanged(Editable s) {
                filter();
            }
        });
        setContentView(page);
        Ui.barsAppearance(this);
        page.setFocusableInTouchMode(true);
        page.requestFocus();
        read();
    }

    private void read() {
        final PackageManager packages = getPackageManager();
        Fast.worker().post(new Runnable() {
            @Override public void run() {
                final List<Entry> found = new ArrayList<Entry>();
                Intent launchers = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
                for (ResolveInfo info : packages.queryIntentActivities(launchers, 0)) {
                    if (info.activityInfo.packageName.equals(getPackageName())) continue;
                    found.add(new Entry(info, String.valueOf(info.loadLabel(packages))));
                }
                Collections.sort(found, new Comparator<Entry>() {
                    @Override public int compare(Entry a, Entry b) {
                        return a.label.compareToIgnoreCase(b.label);
                    }
                });
                Fast.MAIN.post(new Runnable() {
                    @Override public void run() {
                        all.clear();
                        all.addAll(found);
                        filter();
                    }
                });
            }
        });
    }

    private void filter() {
        String words = search.getText().toString().trim().toLowerCase(Locale.ROOT);
        shown.clear();
        for (Entry entry : all) if (entry.label.toLowerCase(Locale.ROOT).contains(words)) shown.add(entry);
        adapter.notifyDataSetChanged();
    }
}
