package io.github.damienllado.snapkeymapper;

import android.content.Context;
import android.content.SharedPreferences;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Pattern;
import org.json.JSONException;
import org.json.JSONObject;

/** Everything a person has chosen, in one file: presses, island, key, look. Not what belongs to this phone, like the setup. */
final class Backup {
    static final String NAME = "SnapKey-Mapper.json";
    private static final int VERSION = 1, MOST = 300_000;
    private static final Pattern TEXT = Pattern.compile("(?:single|double|triple|long|island[1-8])(?:\\.s[23])?\\.(?:target_type|link|app_package)|theme|lang|pattern|loose");
    private static final Pattern SWITCH = Pattern.compile("(?:buzz|unlock)_(?:single|double|triple|long)|down_seen|island_system|auto_update");
    private static final Pattern NUMBER = Pattern.compile("hold_ms|island_size");

    private Backup() {
    }

    private static SharedPreferences p(Context context) {
        return context.getSharedPreferences("settings", 0);
    }

    static String write(Context context) {
        try {
            JSONObject chosen = new JSONObject();
            for (Map.Entry<String, ?> one : new TreeMap<>(p(context).getAll()).entrySet()) {
                if (fits(one.getKey(), one.getValue())) chosen.put(one.getKey(), one.getValue());
            }
            return new JSONObject().put("snapkey_backup", VERSION).put("settings", chosen).toString(1);
        } catch (JSONException e) {
            throw new IllegalStateException(e);
        }
    }

    private static boolean fits(String key, Object value) {
        return value instanceof String ? TEXT.matcher(key).matches() && ((String) value).length() <= 4000
                : value instanceof Boolean ? SWITCH.matcher(key).matches()
                : value instanceof Integer && NUMBER.matcher(key).matches();
    }

    static String read(InputStream in) throws IOException {
        ByteArrayOutputStream all = new ByteArrayOutputStream();
        byte[] part = new byte[8192];
        for (int n; (n = in.read(part)) > 0; ) {
            all.write(part, 0, n);
            if (all.size() > MOST) throw new IOException("too big");
        }
        return new String(all.toByteArray(), StandardCharsets.UTF_8);
    }

    /** What the file holds, without what this app does not know; null when it is not one of its files. */
    static Map<String, Object> parse(String text) {
        try {
            JSONObject file = new JSONObject(text);
            if (file.optInt("snapkey_backup") != VERSION) return null;
            JSONObject chosen = file.getJSONObject("settings");
            Map<String, Object> all = new LinkedHashMap<>();
            for (Iterator<String> keys = chosen.keys(); keys.hasNext(); ) {
                String key = keys.next();
                if (fits(key, chosen.get(key))) all.put(key, chosen.get(key));
            }
            return all.isEmpty() ? null : all;
        } catch (JSONException e) {
            return null;
        }
    }

    /** One of its files, written by a version that knows more than this one. */
    static boolean newer(String text) {
        try {
            return new JSONObject(text).optInt("snapkey_backup") > VERSION;
        } catch (JSONException e) {
            return false;
        }
    }

    /** Puts it in the place of what is there now. */
    static void restore(Context context, Map<String, Object> all) {
        SharedPreferences.Editor edit = p(context).edit();
        for (Map.Entry<String, ?> one : p(context).getAll().entrySet()) if (fits(one.getKey(), one.getValue())) edit.remove(one.getKey());
        for (Map.Entry<String, Object> one : all.entrySet()) {
            Object value = one.getValue();
            if (value instanceof String) edit.putString(one.getKey(), (String) value);
            else if (value instanceof Boolean) edit.putBoolean(one.getKey(), (Boolean) value);
            else edit.putInt(one.getKey(), (Integer) value);
        }
        edit.apply();
        Island.tidy(context);
    }
}
