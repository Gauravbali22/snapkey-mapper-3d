package io.github.damienllado.snapkeymapper;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.os.Build;
import android.widget.Toast;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.util.List;

/** The state of the app in a few lines, to send to who helps. Never what was chosen for the key. */
final class Diagnostic {
    private Diagnostic() {
    }

    static void copy(Context c) {
        c.getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("SnapKey Mapper", text(c)));
        Toast.makeText(c, R.string.diag_copied, Toast.LENGTH_LONG).show();
    }

    static String text(Context c) {
        boolean[] setup = SetupActivity.steps(c);
        StringBuilder all = new StringBuilder("SnapKey Mapper ").append(Updates.version(c))
                .append("\nPhone: ").append(model()).append(" (").append(Build.DEVICE).append(")")
                .append("\nSystem: Android ").append(Build.VERSION.RELEASE).append(" (SDK ").append(Build.VERSION.SDK_INT).append("), ").append(Build.DISPLAY).append(oplus())
                .append("\nLanguage: ").append(java.util.Locale.getDefault().toLanguageTag())
                .append("\nLog: ").append(setup[0]).append(", overlay: ").append(setup[1]).append(", battery: ").append(setup[2]).append(", own action off: ").append(setup[3])
                .append("\nSetup: ").append(scrub(Prefs.setupResult(c))).append(Prefs.refused(c) ? " (refused)" : "")
                .append("\nListening: ").append(ListenService.running).append(", log: ").append(new String[]{"waiting", "heard", "no access"}[ListenService.access])
                .append(", hold: ").append(Keys.holdMs(c)).append(" ms")
                .append("\nKey: ").append(Prefs.pattern(c)).append(Keys.isLoose(c, Prefs.pattern(c)) ? " (simple)" : "").append(", press line seen: ").append(Keys.downSeen(c)).append("\nSet:");
        for (String gesture : Prefs.GESTURES) all.append(' ').append(gesture).append(' ').append(Prefs.chain(c, gesture).size());
        all.append("\nIsland: ").append(Island.count(c)).append(Island.system(c) ? ", system " + Capsule.allowed(c) : ", own");
        List<History.Entry> last = History.list(c);
        all.append("\nLast presses:");
        for (History.Entry entry : last.subList(0, Math.min(5, last.size()))) {
            all.append("\n  ").append(entry.gesture).append(": ").append(entry.error == null ? "ok" : entry.error);
        }
        if (last.isEmpty()) all.append(" none");
        return all.append(Keys.recent()).toString();
    }

    /** The name in the shops when the phone tells it, with the code of the model. */
    static String model() {
        String name = property("ro.vendor.oplus.market.name");
        if (name.isEmpty()) name = property("ro.product.marketname");
        return name.isEmpty() ? Build.MANUFACTURER + " " + Build.MODEL : name + " (" + Build.MODEL + ")";
    }

    /** The setup can quote an error of the network: no addresses, no ports, no codes. */
    static String scrub(String message) {
        String text = message.replaceAll("\\d{1,3}(\\.\\d{1,3}){3}", "<ip>").replaceAll("[0-9a-fA-F]*:[0-9a-fA-F:]{2,}", "<ip>")
                .replaceAll("(?i)port \\d+", "port <n>").replaceAll(":\\d{2,5}\\b", ":<n>");
        return text.length() > 160 ? text.substring(0, 160) + "..." : text;
    }

    private static String oplus() {
        String version = property("ro.build.version.oplusrom.display");
        if (version.isEmpty()) version = property("ro.build.version.oplusrom");
        return version.isEmpty() ? "" : (Build.MANUFACTURER.equalsIgnoreCase("OnePlus") ? ", OxygenOS " : ", ColorOS ") + version;
    }

    private static String property(String name) {
        try {
            java.lang.Process get = new ProcessBuilder("getprop", name).start();
            try (BufferedReader in = new BufferedReader(new InputStreamReader(get.getInputStream()))) {
                String line = in.readLine();
                return line == null ? "" : line;
            }
        } catch (java.io.IOException e) {
            return "";
        }
    }
}
