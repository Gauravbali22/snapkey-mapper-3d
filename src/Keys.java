package io.github.damienllado.snapkeymapper;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Process;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Reads key presses out of log lines. */
final class Keys {
    private static final Pattern UP_TIME = Pattern.compile("eventTime=(\\d+)");
    private static final Pattern DOWN_TIME = Pattern.compile("downTime=(\\d+)");
    private static final Pattern OWNER = Pattern.compile("^./[^(]*\\(\\s*(\\w+)\\s*:");

    private static final Pattern NAMED = Pattern.compile("KEYCODE_[A-Z0-9_]+");
    private static final Pattern NUMBER = Pattern.compile("(?i)(?:key|scan)_?code\\s*[=:]?\\s*\\d+");

    static final int REFUSED = 0, PRECISE = 1, SIMPLE = 2;

    private Keys() {
    }

    private static String owner(String line) {
        Matcher m = OWNER.matcher(line);
        return m.find() ? m.group(1) : null;
    }

    /** "keycode=73" is not "keycode=735". */
    static boolean matches(String line, String pattern) {
        int at = line.indexOf(pattern);
        if (pattern.isEmpty() || !Character.isDigit(pattern.charAt(pattern.length() - 1))) return at >= 0;
        for (; at >= 0; at = line.indexOf(pattern, at + 1)) {
            int end = at + pattern.length();
            if (end == line.length() || !Character.isDigit(line.charAt(end))) return true;
        }
        return false;
    }

    /** The part of a picked line that comes back with every press of that key, and only that key. */
    static String suggestion(String line) {
        // The press and the release of a key are twins: only the release has both times.
        if (line.contains("eventTime=")) line = line.replace("ACTION_DOWN", "ACTION_UP");
        Matcher named = NAMED.matcher(line);
        if (named.find() && !named.group().equals("KEYCODE_UNKNOWN")) return named.group();
        Matcher number = NUMBER.matcher(line);
        if (number.find()) return number.group();
        int start = line.indexOf("): ");
        if (start >= 0) line = line.substring(start + 3);
        for (int i = 6; i < line.length(); i++) {
            if (Character.isDigit(line.charAt(i))) return line.substring(0, i).trim();
        }
        return line.trim();
    }

    static boolean fromSystem(String line) {
        String owner = owner(line);
        return "1000".equals(owner) || "system".equals(owner);
    }

    /** A line written by someone else: proof that Android really gives the log to this app. */
    static boolean foreign(String line) {
        String owner = owner(line);
        if (owner == null) return false;
        int uid = Process.myUid();
        return !owner.equals(String.valueOf(uid))
                && !owner.equals("u" + uid / 100000 + "_a" + (uid % 100000 - 10000));
    }

    /** When the key went down, in milliseconds; -1 for any other line. */
    static long pressed(String line, long now) {
        if (!line.contains("ACTION_DOWN")) return -1;
        Matcher down = DOWN_TIME.matcher(line);
        if (!down.find()) return -1;
        try {
            long time = millis(Long.parseLong(down.group(1)), now);
            return time > 0 ? time : -1;
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    static final int HOLD_MIN = 300, HOLD_MAX = 2000, HOLD_STEP = 100;

    /** How long the key is held for a long press, in milliseconds. */
    static int holdMs(Context context) {
        return Math.max(HOLD_MIN, Math.min(HOLD_MAX, p(context).getInt("hold_ms", 500)));
    }

    static void holdMs(Context context, int time) {
        p(context).edit().putInt("hold_ms", time).apply();
    }

    /** Remembered for the diagnostic: whether this phone says at once that the key is down. */
    static void sawDown(Context context) {
        if (!p(context).getBoolean("down_seen", false)) p(context).edit().putBoolean("down_seen", true).apply();
    }

    static String diagnostic(Context context, String text) {
        return text + "\nPress line seen: " + p(context).getBoolean("down_seen", false) + ", swap: " + swapped(context) + ", hold: " + holdMs(context);
    }

    /** {down, up} in milliseconds for the release of a key, {@code null} for a line without them. */
    static long[] times(String line, long now) {
        if (!line.contains("ACTION_UP")) return null;
        Matcher up = UP_TIME.matcher(line), down = DOWN_TIME.matcher(line);
        if (!up.find() || !down.find()) return null;
        try {
            long released = millis(Long.parseLong(up.group(1)), now), pressed = millis(Long.parseLong(down.group(1)), now);
            // Without a real press time the length is unknown: a short press, not an endless one.
            return new long[]{pressed <= 0 || pressed > released ? released : pressed, released};
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** Android 13 and later print nanoseconds, Android 11 and 12 milliseconds. */
    private static long millis(long time, long now) {
        return time / 1000 > now ? time / 1000000 : time;
    }

    private static SharedPreferences p(Context context) {
        return context.getSharedPreferences("settings", 0);
    }

    static boolean swapped(Context context) {
        return p(context).getBoolean("swap", false);
    }

    static void swapped(Context context, boolean swap) {
        p(context).edit().putBoolean("swap", swap).apply();
    }

    static boolean isLoose(Context context, String pattern) {
        String loose = p(context).getString("loose", null);
        // Shortened or completed by hand it is still the same key.
        return loose != null && !pattern.isEmpty() && (loose.contains(pattern) || pattern.contains(loose));
    }

    /** Checks a pattern against the capture it comes from, and remembers how to read it. */
    static int learn(Context context, List<String> captured, String pattern) {
        int result = REFUSED;
        pattern = pattern.trim();
        synchronized (captured) {
            for (String line : captured) {
                if (!matches(line, pattern) || !fromSystem(line)) continue;
                if (times(line, 0) != null) {
                    result = PRECISE;
                    break;
                }
                if (!line.contains("eventTime=")) result = SIMPLE;
            }
        }
        if (result == SIMPLE) {
            p(context).edit().putString("loose", pattern).apply();
        } else if (result == PRECISE) {
            p(context).edit().remove("loose").apply();
        }
        return result;
    }

    /** Lines without times: one press often writes several, only the first kind seen counts. */
    static final class Loose {
        private String first;
        private long lastPress, lastLine;

        boolean isPress(String line, long now) {
            String kind = line.substring(line.indexOf("):") + 1).replaceAll("\\d{2,}", "#");
            boolean quiet = first == null || now - lastLine > 3000;
            lastLine = now;
            if (quiet) {
                first = kind;
            } else if (!kind.equals(first) || now - lastPress < 60) {
                return false;
            }
            lastPress = now;
            return true;
        }
    }
}
