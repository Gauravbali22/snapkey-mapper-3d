package io.github.damienllado.snapkeymapper;

import android.app.AlertDialog;
import android.content.Intent;
import android.net.Uri;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.io.IOException;
import java.io.InputStream;

/** Which version this is, whose work it is, and under which licences. */
public class AboutActivity extends PageActivity {
    @Override String heading() {
        return getString(R.string.about_title);
    }

    @Override void fill() {
        LinearLayout head = new LinearLayout(this);
        head.setGravity(android.view.Gravity.CENTER_VERTICAL);
        android.widget.ImageView logo = new android.widget.ImageView(this);
        logo.setImageResource(R.mipmap.ic_launcher);
        logo.setImportantForAccessibility(android.view.View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        head.addView(logo, new LinearLayout.LayoutParams(Ui.dp(this, 56), Ui.dp(this, 56)));
        LinearLayout words = new LinearLayout(this);
        words.setOrientation(LinearLayout.VERTICAL);
        TextView name = Ui.text(this, "SnapKey Mapper", 16, Ui.ink);
        name.setTypeface(Ui.display);
        words.addView(name);
        words.addView(Ui.text(this, Updates.version(this), 14, Ui.muted));
        LinearLayout.LayoutParams rest = new LinearLayout.LayoutParams(0, -2, 1);
        rest.setMarginStart(Ui.dp(this, 12));
        head.addView(words, rest);
        Kit.Group group = Kit.group(list, 8);
        group.put(head, 16, 12);
        TextView text = group.put(Ui.text(this, getString(R.string.about_text), 14, Ui.muted), 0, 16);
        text.setLineSpacing(0, 1.12f);

        Kit.Group more = Kit.group(list, 24);
        more.row(getString(R.string.menu_help)).icon(R.drawable.i_help).more().tap(v -> web(getString(R.string.help_url)));
        more.row(getString(R.string.menu_support)).icon(R.drawable.i_heart).more().tap(v -> web("https://github.com/sponsors/Damien-llado"));
        more.row(getString(R.string.about_licenses)).icon(R.drawable.i_paper).more().tap(v -> licences());
    }

    private void web(String address) {
        Ui.open(this, new Intent(Intent.ACTION_VIEW, Uri.parse(address)));
    }

    private void licences() {
        String text;
        try (InputStream in = getAssets().open("licenses.txt")) {
            text = Backup.read(in);
        } catch (IOException e) {
            text = String.valueOf(e.getMessage());
        }
        new AlertDialog.Builder(this).setTitle(R.string.about_licenses).setMessage(text).setPositiveButton(android.R.string.ok, null).show();
    }
}
