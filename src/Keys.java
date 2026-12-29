package io.github.damienllado.snapkeymapper;

import java.util.ArrayList;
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
    private static final Pattern REPEAT = Pattern.compile("repeatCount=(\\d+)");
    private static final Pattern SCAN = Pattern.compile("scanCode=(\\d+)");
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

    /** One edge of a key: it went down, or it came up. Times are -1 when the line does not say them. */
    static final class Edge {
        final boolean down;
        final long pressed, time;

        Edge(boolean down, long pressed, long time) {
            this.down = down;
            this.pressed = pressed;
            this.time = time;
        }
    }

    /** {@code null} for a line that is neither, and for the repeats of a key held down. */
    static Edge edge(String line, long now) {
        boolean down = line.contains("ACTION_DOWN");
        if (down == line.contains("ACTION_UP")) return null;
        if (down) {
            Matcher repeat = REPEAT.matcher(line);
            if (repeat.find() && !repeat.group(1).equals("0")) return null;
        }
        return new Edge(down, time(DOWN_TIME, line, now), time(UP_TIME, line, now));
    }

    private static long time(Pattern field, String line, long now) {
        Matcher m = field.matcher(line);
        if (!m.find()) return -1;
        try {
            long time = millis(Long.parseLong(m.group(1)), now);
            return time > 0 ? time : -1;
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    /** The name of the key in a line, or its number when the phone has no name for it; {@code null} without either. */
    static String name(String line) {
        Matcher named = NAMED.matcher(line);
        if (named.find() && !named.group().equals("KEYCODE_UNKNOWN")) return named.group();
        Matcher scan = SCAN.matcher(line);
        return scan.find() && !scan.group(1).equals("0") ? scan.group() : null;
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
    static boolean downSeen(Context context) {
        return p(context).getBoolean("down_seen", false);
    }

    static void sawDown(Context context) {
        if (!p(context).getBoolean("down_seen", false)) p(context).edit().putBoolean("down_seen", true).apply();
    }

    private static final java.util.ArrayDeque<String> RECENT = new java.util.ArrayDeque<>();

    /** The last key lines of the system, for a report: what this phone writes when a key is pressed. */
    static void remember(String line) {
        synchronized (RECENT) {
            RECENT.addLast(line.length() > 260 ? line.substring(0, 260) : line);
            if (RECENT.size() > 8) RECENT.removeFirst();
        }
    }

    static String recent() {
        synchronized (RECENT) {
            StringBuilder all = new StringBuilder();
            for (String line : RECENT) all.append("\n").append(line);
            return all.length() == 0 ? "" : "\nKey lines:" + all;
        }
    }

    static boolean tellsPress(Context context) {
        return p(context).getBoolean("down_seen", false);
    }

    static String diagnostic(Context context, String text) {
        return text + "\nPress line seen: " + p(context).getBoolean("down_seen", false) + ", hold: " + holdMs(context) + recent();
    }

    /** Both times of a release, or a line that only marks one. */
    private static boolean precise(String line) {
        return line.contains("ACTION_UP");
    }

    /** Android 13 and later print nanoseconds, Android 11 and 12 milliseconds. */
    private static long millis(long time, long now) {
        return time / 1000 > now ? time / 1000000 : time;
    }

    private static SharedPreferences p(Context context) {
        return context.getSharedPreferences("settings", 0);
    }

    /** The key that opens things. Chosen by its name it is read precisely. */
    static void use(Context context, String name) {
        p(context).edit().putString("pattern", name).remove("loose").remove("down_seen").apply();
    }

    /**
     * Up to 1.3 the single and the long press could be swapped. What was opened by holding the key goes on being opened
     * so, under its true name. With nothing to open by holding, the names were right and the swap was in the way.
     */
    static void forgetSwap(Context context) {
        if (!p(context).contains("swap")) return;
        boolean on = p(context).getBoolean("swap", false);
        p(context).edit().remove("swap").apply();
        if (!on || !Prefs.hasTarget(context, "single")) return;
        List<Prefs.Step> single = new ArrayList<>(Prefs.chain(context, "single")), held = new ArrayList<>(Prefs.chain(context, "long"));
        boolean buzz = Prefs.buzz(context, "single"), unlock = Prefs.unlockFirst(context, "single");
        Prefs.setChain(context, "single", held);
        Prefs.setChain(context, "long", single);
        Prefs.buzz(context, "single", Prefs.buzz(context, "long"));
        Prefs.buzz(context, "long", buzz);
        Prefs.unlockFirst(context, "single", Prefs.unlockFirst(context, "long"));
        Prefs.unlockFirst(context, "long", unlock);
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
                if (precise(line)) {
                    result = PRECISE;
                    break;
                }
                if (!line.contains("ACTION_DOWN")) result = SIMPLE;
            }
        }
        if (result == REFUSED) return result;
        android.content.SharedPreferences.Editor edit = p(context).edit().putString("pattern", pattern).remove("down_seen");
        (result == SIMPLE ? edit.putString("loose", pattern) : edit.remove("loose")).apply();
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
