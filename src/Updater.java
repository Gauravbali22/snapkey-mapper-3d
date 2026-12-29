package io.github.damienllado.snapkeymapper;

import android.app.Activity;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.pm.PackageInstaller;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.net.ConnectivityManager;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.provider.Settings;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import javax.net.ssl.SSLException;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * New versions of the app: asks a public folder of files what the last one is, downloads it, checks that it is really ours
 * and hands it to Android. No account and nothing about the phone is sent. Everything public here is called on the main thread.
 */
final class Updater {
    /** The folder with versione.json and the packages, "SnapKey-Mapper-<code>.apk". Must be https and end with a slash. */
    static String base = "https://raw.githubusercontent.com/Gauravbali22/snapkey-mapper-3d/main/";
    private static final String NEWS = "versione.json";

    private static final long HOUR = 3600_000L, DAY = 24 * HOUR;
    private static final int MAX_NEWS = 64 << 10, MAX_NOTE = 1200;
    static final long MAX_APK = 64L << 20;
    private static final String STATUS = "io.github.damienllado.snapkeymapper.UPDATE_STATUS";

    enum Phase { IDLE, CHECKING, UP_TO_DATE, AVAILABLE, DOWNLOADING, INSTALLING, FAILED }

    enum Reason {
        /** No connection, or it dropped half way. */ OFFLINE,
        /** 404: the folder is private, was renamed, or a file is missing. */ NOT_PUBLISHED,
        /** Any other refusal, or a connection that cannot be trusted. */ SERVER,
        /** versione.json is not what it should be. */ BAD_ANSWER,
        NO_SPACE,
        /** The file is not the one announced. */ DAMAGED,
        /** Another app, another signature or another version. */ NOT_OURS,
        /** "Install unknown apps" is off for this app. */ NOT_ALLOWED,
        /** The phone's protection refused it. */ BLOCKED,
        INSTALL
    }

    /** What the page shows. The version is there from AVAILABLE on, also after a failure when trying again makes sense. */
    static final class State {
        final Phase phase;
        final int percent;
        final Info info;
        final Reason reason;

        State(Phase phase, int percent, Info info, Reason reason) {
            this.phase = phase;
            this.percent = percent;
            this.info = info;
            this.reason = reason;
        }
    }

    interface Listener { void changed(State state); }

    /** A version newer than the installed one, as announced. */
    static final class Info {
        final int code;
        final String name, sha256;
        final long size;
        private final JSONObject notes;
        private final String text;

        private Info(int code, String name, long size, String sha256, JSONObject notes, String text) {
            this.code = code;
            this.name = name;
            this.size = size;
            this.sha256 = sha256;
            this.notes = notes;
            this.text = text;
        }

        /** What is new, in the given language or in English; empty when nothing was written. */
        String note(String lang) {
            String s = clean(notes == null ? null : notes.opt(lang));
            return s.isEmpty() && notes != null ? clean(notes.opt("en")) : s;
        }
    }

    static final class Failure extends Exception {
        final Reason reason;

        Failure(Reason reason) {
            super(reason.name());
            this.reason = reason;
        }
    }

    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static volatile State state = new State(Phase.IDLE, 0, null, null);
    /** Goes up with every new piece of work: what an abandoned one still says is ignored. */
    private static volatile int turn;
    private static boolean asking;
    private static Listener listener;
    /** The question of the system installer, while nobody has answered it. */
    private static Intent question;
    private static volatile int session = -1;

    private Updater() {
    }

    static State state() {
        return state;
    }

    /** The one who draws the state: told now and at every change. */
    static void listen(Listener l) {
        listener = l;
        l.changed(state);
    }

    /** Only if it is still the one listening: a new page may already have taken over. */
    static void forget(Listener l) {
        if (listener == l) listener = null;
    }

    // ---- is there a new version?

    /**
     * Without force: at most once a day, in silence (no CHECKING, no failure), and a version already found is offered again
     * at once. With force: now, and the outcome is always told.
     */
    static void check(Context context, boolean force) {
        final Context app = app(context);
        Phase phase = state.phase;
        if (phase == Phase.CHECKING || phase == Phase.DOWNLOADING || phase == Phase.INSTALLING || asking && !force) return;
        if (state.info == null) {
            Info known = known(app);
            if (known != null) set(new State(Phase.AVAILABLE, 0, known, null));
        }
        if (!force) {
            long wait = p(app).getLong("next", 0) - System.currentTimeMillis();
            // More than a day ahead: the clock was moved.
            if (wait > 0 && wait <= DAY) {
                prepare(app);
                return;
            }
            if (app.getSystemService(ConnectivityManager.class).getActiveNetwork() == null) return;
        }
        final int mine = ++turn;
        asking = true;
        if (force) set(new State(Phase.CHECKING, 0, null, null));
        work(() -> {
            Info found = null;
            Reason reason = null;
            try {
                found = ask(app);
            } catch (Failure e) {
                reason = e.reason;
            } catch (RuntimeException e) {
                reason = Reason.SERVER;
            }
            // Nobody answered: worth another try before tomorrow.
            p(app).edit().putLong("next", System.currentTimeMillis() + (reason == Reason.OFFLINE ? HOUR : DAY)).apply();
            final Info info = found;
            final Reason why = reason;
            MAIN.post(() -> {
                if (mine != turn) return;
                asking = false;
                if (why != null) {
                    if (force) set(new State(Phase.FAILED, 0, null, why));
                    return;
                }
                if (info == null) p(app).edit().remove("text").apply();
                else p(app).edit().putString("text", info.text).apply();
                if (info != null) {
                    set(new State(Phase.AVAILABLE, 0, info, null));
                    prepare(app);
                } else set(new State(Phase.UP_TO_DATE, 0, null, null));
            });
        });
    }

    private static volatile boolean preparing;

    /** Takes the file of the version on offer beforehand, without a word: the tap then only has to install it. */
    private static void prepare(final Context app) {
        final Info info = state.info;
        if (info == null || state.phase != Phase.AVAILABLE || !Updates.auto(app)) return;
        ConnectivityManager net = app.getSystemService(ConnectivityManager.class);
        if (net.getActiveNetwork() == null || net.isActiveNetworkMetered()) return;
        if (preparing) return;
        preparing = true;
        // Whatever is asked for in the meantime changes the turn, and ends this.
        final int mine = turn;
        work(() -> {
            try {
                File apk = new File(folder(app), file(info.code));
                if (apk.length() != info.size || !info.sha256.equals(hash(apk))) download(info, apk, mine, true);
            } catch (Failure | IOException | RuntimeException e) {
                // The tap will try again, and say what is wrong.
            } finally {
                preparing = false;
            }
        });
    }

    private static Info ask(Context app) throws Failure {
        ByteArrayOutputStream all = new ByteArrayOutputStream();
        HttpURLConnection web = null;
        try {
            web = open(NEWS);
            long end = System.nanoTime() + 30_000_000_000L;
            try (InputStream in = web.getInputStream()) {
                byte[] b = new byte[8192];
                for (int n; (n = in.read(b)) > 0; ) {
                    all.write(b, 0, n);
                    if (all.size() > MAX_NEWS) throw new Failure(Reason.BAD_ANSWER);
                    if (System.nanoTime() > end) throw new Failure(Reason.OFFLINE);
                }
            }
        } catch (IOException e) {
            throw lost(e);
        } finally {
            if (web != null) web.disconnect();
        }
        return parse(new String(all.toByteArray(), StandardCharsets.UTF_8), installed(app));
    }

    /** The version announced by the text, or null when it is not newer than the installed one. Nothing in it is taken on trust. */
    static Info parse(String text, long installed) throws Failure {
        try {
            JSONObject o = new JSONObject(text);
            Object code = o.opt("code"), name = o.opt("name"), size = o.opt("size"), sha = o.opt("sha256"), notes = o.opt("notes");
            if (!(code instanceof Integer) || (Integer) code <= 0) throw new Failure(Reason.BAD_ANSWER);
            if ((Integer) code <= installed) return null;
            if (!(name instanceof String) || !((String) name).matches("[0-9A-Za-z][0-9A-Za-z. _-]{0,23}")) throw new Failure(Reason.BAD_ANSWER);
            if (!(size instanceof Integer || size instanceof Long)) throw new Failure(Reason.BAD_ANSWER);
            long bytes = ((Number) size).longValue();
            if (bytes <= 0 || bytes > MAX_APK) throw new Failure(Reason.BAD_ANSWER);
            if (!(sha instanceof String) || !((String) sha).matches("[0-9A-Fa-f]{64}")) throw new Failure(Reason.BAD_ANSWER);
            return new Info((Integer) code, (String) name, bytes, ((String) sha).toLowerCase(java.util.Locale.ROOT),
                    notes instanceof JSONObject ? (JSONObject) notes : null, text);
        } catch (JSONException | StackOverflowError e) {
            // Thousands of nested brackets exhaust the stack of the parser.
            throw new Failure(Reason.BAD_ANSWER);
        }
    }

    /** Text for the screen: no control characters, nothing that turns the writing around, a reasonable length. */
    private static String clean(Object note) {
        if (!(note instanceof String)) return "";
        String s = ((String) note).replace("\r\n", "\n").replaceAll("[\\p{Cc}\\u202A-\\u202E\\u2066-\\u2069&&[^\\n]]", "").replaceAll("\n{3,}", "\n\n").trim();
        if (s.length() <= MAX_NOTE) return s;
        int end = Character.isHighSurrogate(s.charAt(MAX_NOTE - 1)) ? MAX_NOTE - 1 : MAX_NOTE;
        return s.substring(0, end).trim() + "…";
    }

    /** The version found by an earlier check, unless it is the one running now. */
    private static Info known(Context app) {
        String text = p(app).getString("text", "");
        if (text.isEmpty()) return null;
        try {
            return parse(text, installed(app));
        } catch (Failure e) {
            return null;
        }
    }

    // ---- download and install

    /**
     * The one tap: downloads, checks and installs the version on offer. If Android does not allow it yet, opens the screen
     * that does; resume() goes on from there. After a refusal in the system's question, asks it again.
     */
    static void install(Activity activity) {
        Info info = state.info;
        if (info == null || state.phase == Phase.DOWNLOADING) return;
        if (state.phase == Phase.INSTALLING) {
            if (question != null) ask(activity, info);
            return;
        }
        if (allowed(activity)) {
            start(app(activity), info);
            return;
        }
        p(activity).edit().putInt("wanted", info.code).putLong("wanted_at", System.currentTimeMillis()).apply();
        try {
            activity.startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.fromParts("package", activity.getPackageName(), null)));
        } catch (RuntimeException e) {
            unwanted(activity);
            set(new State(Phase.FAILED, 0, info, Reason.NOT_ALLOWED));
        }
    }

    /**
     * From onResume, before anything else is started. True when an update is going on: it will close the app in a moment,
     * so it is not the time to start listening and have Android ask about the logs.
     */
    static boolean resume(Activity activity) {
        final Context app = app(activity);
        SharedPreferences s = p(app);
        int wanted = s.getInt("wanted", 0);
        if (wanted != 0) {
            // Back from the settings. The process may have been closed meanwhile: what was wanted is on file.
            boolean fresh = Math.abs(System.currentTimeMillis() - s.getLong("wanted_at", 0)) < HOUR / 4;
            unwanted(app);
            Info info = state.info != null ? state.info : known(app);
            if (fresh && info != null && info.code == wanted && state.phase != Phase.DOWNLOADING && state.phase != Phase.INSTALLING) {
                if (allowed(app)) start(app, info);
                else set(new State(Phase.FAILED, 0, info, Reason.NOT_ALLOWED));
            }
        } else if (state.phase == Phase.INSTALLING && question != null) {
            // Back from the system's question. A "no" is told to us, a question left behind is not.
            final int mine = turn;
            MAIN.postDelayed(() -> {
                if (mine != turn || question == null || state.phase != Phase.INSTALLING) return;
                // Waiting for the answer a session stands at 80%; after a "yes" it goes on, and is not to be offered again.
                PackageInstaller.SessionInfo now = app.getPackageManager().getPackageInstaller().getSessionInfo(session);
                if (now == null || now.getProgress() < 0.85f) offer(state.info);
            }, 3000);
        }
        return state.phase == Phase.DOWNLOADING || state.phase == Phase.INSTALLING;
    }

    /** Stops the download; the version stays on offer. */
    static void cancel() {
        if (state.phase == Phase.DOWNLOADING) offer(state.info);
    }

    /** Where the package can be taken with the browser, if the phone refuses to do it from here. */
    static Uri link(Info info) {
        return Uri.parse(base + file(info.code));
    }

    /** True once, the first time the app is opened after an update made from here. */
    static boolean justUpdated(Context context) {
        SharedPreferences s = p(context);
        boolean yes = s.getInt("updated", 0) == installed(context);
        if (s.contains("updated")) s.edit().remove("updated").apply();
        return yes;
    }

    private static void offer(Info info) {
        turn++;
        question = null;
        set(new State(Phase.AVAILABLE, 0, info, null));
    }

    private static void start(final Context app, final Info info) {
        final int mine = ++turn;
        asking = false;
        question = null;
        session = -1;
        set(new State(Phase.DOWNLOADING, 0, info, null));
        work(() -> {
            Reason reason;
            try {
                File apk = new File(folder(app), file(info.code));
                if (apk.length() != info.size || !info.sha256.equals(hash(apk))) download(info, apk, mine, false);
                if (mine != turn) return;
                verify(app, info, apk);
                tell(mine, new State(Phase.INSTALLING, 100, info, null));
                commit(app, info, apk, mine);
                return;
            } catch (Failure e) {
                reason = e.reason;
            } catch (IOException | RuntimeException e) {
                reason = Reason.INSTALL;
            }
            if (reason == Reason.DAMAGED || reason == Reason.NOT_OURS) empty(app);
            // That version may have been taken back: the next opening asks again at once.
            if (reason == Reason.NOT_PUBLISHED || reason == Reason.DAMAGED || reason == Reason.NOT_OURS) p(app).edit().remove("next").apply();
            tell(mine, new State(Phase.FAILED, 0, info, reason));
        });
    }

    /** Downloads to a file of its own and gives it the final name only when every byte is right. */
    static void download(Info info, File apk, int mine, boolean quiet) throws Failure {
        File[] old = apk.getParentFile().listFiles();
        if (old != null) for (File f : old) f.delete();
        if (apk.getParentFile().getUsableSpace() < info.size * 3) throw new Failure(Reason.NO_SPACE);
        File part = new File(apk.getPath() + "." + mine);
        MessageDigest sum = sha256();
        HttpURLConnection web = null;
        boolean done = false;
        try {
            web = open(apk.getName());
            long told = web.getContentLengthLong(), got = 0, end = System.nanoTime() + 600_000_000_000L;
            if (told >= 0 && told != info.size) throw new Failure(Reason.DAMAGED);
            int percent = 0;
            try (InputStream in = web.getInputStream(); FileOutputStream out = create(part)) {
                byte[] b = new byte[32768];
                for (int n; (n = in.read(b)) > 0; ) {
                    if (mine != turn) return;
                    got += n;
                    if (got > info.size) throw new Failure(Reason.DAMAGED);
                    if (System.nanoTime() > end) throw new Failure(Reason.OFFLINE);
                    sum.update(b, 0, n);
                    write(out, b, n);
                    int now = (int) (got * 100 / info.size);
                    if (now != percent && !quiet) tell(mine, new State(Phase.DOWNLOADING, percent = now, info, null));
                }
            }
            if (got < info.size) throw new Failure(Reason.OFFLINE);
            if (!hex(sum).equals(info.sha256)) throw new Failure(Reason.DAMAGED);
            if (mine != turn) return;
            if (!part.renameTo(apk)) throw new Failure(Reason.NO_SPACE);
            done = true;
        } catch (IOException e) {
            throw lost(e);
        } finally {
            if (web != null) web.disconnect();
            if (!done) part.delete();
        }
    }

    /** The same app, signed with the same key, in the version announced: Android asks for this too, but explains it badly. */
    static void verify(Context app, Info info, File apk) throws Failure {
        PackageManager pm = app.getPackageManager();
        PackageInfo theirs = pm.getPackageArchiveInfo(apk.getPath(), PackageManager.GET_SIGNING_CERTIFICATES), ours;
        try {
            ours = pm.getPackageInfo(app.getPackageName(), PackageManager.GET_SIGNING_CERTIFICATES);
        } catch (PackageManager.NameNotFoundException e) {
            throw new Failure(Reason.INSTALL);
        }
        if (!same(ours, theirs) || theirs.getLongVersionCode() != info.code) throw new Failure(Reason.NOT_OURS);
    }

    static boolean same(PackageInfo ours, PackageInfo theirs) {
        if (ours == null || theirs == null || !ours.packageName.equals(theirs.packageName)) return false;
        if (theirs.getLongVersionCode() <= ours.getLongVersionCode()) return false;
        Set<Signature> a = signers(ours), b = signers(theirs);
        return !a.isEmpty() && a.equals(b);
    }

    private static Set<Signature> signers(PackageInfo info) {
        Signature[] all = info.signingInfo == null ? null : info.signingInfo.getApkContentsSigners();
        return all == null ? new HashSet<>() : new HashSet<>(Arrays.asList(all));
    }

    private static void commit(Context app, Info info, File apk, int mine) throws IOException, Failure {
        PackageInstaller installer = app.getPackageManager().getPackageInstaller();
        // Left by an attempt that was interrupted.
        for (PackageInstaller.SessionInfo old : installer.getMySessions()) abandon(installer, old.getSessionId());
        PackageInstaller.SessionParams params = new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
        params.setAppPackageName(app.getPackageName());
        params.setSize(info.size);
        params.setInstallReason(PackageManager.INSTALL_REASON_USER);
        // An app that updates itself may do without the question. It is a request: the phone can ask all the same.
        if (Build.VERSION.SDK_INT >= 31) params.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED);
        int id = installer.createSession(params);
        boolean sent = false;
        try (PackageInstaller.Session s = installer.openSession(id)) {
            MessageDigest sum = sha256();
            try (InputStream in = new FileInputStream(apk); OutputStream out = s.openWrite("base.apk", 0, info.size)) {
                byte[] b = new byte[65536];
                for (int n; (n = in.read(b)) > 0; ) {
                    sum.update(b, 0, n);
                    out.write(b, 0, n);
                }
                s.fsync(out);
            }
            if (!hex(sum).equals(info.sha256)) throw new Failure(Reason.DAMAGED);
            if (mine != turn) return;
            session = id;
            p(app).edit().putInt("installing", info.code).putLong("installing_at", System.currentTimeMillis()).commit();
            // The system writes the outcome into it, so it must be mutable; and it names the class, as Android 14 wants.
            PendingIntent back = PendingIntent.getBroadcast(app, id, new Intent(app, Receiver.class).setAction(STATUS),
                    PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 31 ? PendingIntent.FLAG_MUTABLE : 0));
            s.commit(back.getIntentSender());
            sent = true;
        } finally {
            if (!sent) abandon(installer, id);
        }
        // No word at all: do not leave the page waiting for ever. A question on screen may take its time.
        MAIN.postDelayed(() -> {
            if (mine == turn && question == null && state.phase == Phase.INSTALLING) {
                turn++;
                set(new State(Phase.FAILED, 0, info, Reason.INSTALL));
            }
        }, 180_000);
    }

    private static void abandon(PackageInstaller installer, int id) {
        try {
            installer.abandonSession(id);
        } catch (RuntimeException ignored) {
        }
    }

    /** What Android says about the installation, and the first moment of life of the new version. */
    public static final class Receiver extends BroadcastReceiver {
        @Override public void onReceive(Context context, Intent intent) {
            if (Intent.ACTION_MY_PACKAGE_REPLACED.equals(intent.getAction())) {
                replaced(context);
                return;
            }
            Info info = state.info;
            // The success arrives in the new version, where nobody waits for it: replaced() does the rest.
            if (!STATUS.equals(intent.getAction()) || info == null || intent.getIntExtra(PackageInstaller.EXTRA_SESSION_ID, -2) != session) return;
            switch (intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
                case PackageInstaller.STATUS_SUCCESS:
                    return;
                case PackageInstaller.STATUS_PENDING_USER_ACTION:
                    if (state.phase != Phase.INSTALLING) return;
                    question = intent.getParcelableExtra(Intent.EXTRA_INTENT);
                    ask(context, info);
                    return;
                case PackageInstaller.STATUS_FAILURE_ABORTED:
                    // The person's "no", or the phone's own protection.
                    String why = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE);
                    if (why != null && why.contains("VERIFICATION")) fail(info, Reason.BLOCKED);
                    else offer(info);
                    return;
                case PackageInstaller.STATUS_FAILURE_BLOCKED:
                    fail(info, Reason.BLOCKED);
                    return;
                case PackageInstaller.STATUS_FAILURE_STORAGE:
                    fail(info, Reason.NO_SPACE);
                    return;
                case PackageInstaller.STATUS_FAILURE_CONFLICT:
                    fail(info, Reason.NOT_OURS);
                    return;
                default:
                    fail(info, Reason.INSTALL);
            }
        }
    }

    private static void fail(Info info, Reason reason) {
        turn++;
        question = null;
        set(new State(Phase.FAILED, 0, info, reason));
    }

    private static void ask(Context context, Info info) {
        try {
            context.startActivity(question.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (RuntimeException e) {
            // Also when there was no question to show.
            fail(info, Reason.INSTALL);
        }
    }

    /**
     * The new version is in place and the old process is gone, with the listening. Android gives the log only to an app on
     * display: the app opens again by itself if the update was just asked from here, and starts listening from there.
     * Where Android does not let it open, the "stopped" notification of BootReceiver is there to tap.
     */
    static void replaced(Context context) {
        SharedPreferences s = p(context);
        int code = s.getInt("installing", 0);
        boolean fresh = Math.abs(System.currentTimeMillis() - s.getLong("installing_at", 0)) < HOUR / 4;
        SharedPreferences.Editor e = s.edit().remove("installing").remove("installing_at").remove("wanted").remove("wanted_at").remove("text");
        boolean asked = code != 0 && code == installed(context);
        if (asked) e.putInt("updated", code);
        e.apply();
        empty(context);
        if (!asked || !fresh || !Settings.canDrawOverlays(context) || !context.getSystemService(PowerManager.class).isInteractive()) return;
        try {
            context.startActivity(new Intent(context, MainActivity.class).putExtra("restart", Prefs.active(context))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP));
        } catch (RuntimeException ignored) {
        }
    }

    // ---- small things

    private static HttpURLConnection open(String name) throws IOException, Failure {
        URL url = new URL(base + name);
        if (!"https".equals(url.getProtocol())) throw new Failure(Reason.SERVER);
        HttpURLConnection web = (HttpURLConnection) url.openConnection();
        web.setConnectTimeout(10_000);
        web.setReadTimeout(15_000);
        web.setInstanceFollowRedirects(false);
        web.setUseCaches(false);
        // The usual one tells the model of the phone and its Android build.
        web.setRequestProperty("User-Agent", "SnapKey");
        web.setRequestProperty("Accept-Encoding", "identity");
        int code;
        try {
            code = web.getResponseCode();
        } catch (IOException | RuntimeException e) {
            web.disconnect();
            throw e;
        }
        if (code == 200) return web;
        web.disconnect();
        throw new Failure(code == 404 ? Reason.NOT_PUBLISHED : Reason.SERVER);
    }

    private static Failure lost(IOException e) {
        return new Failure(e instanceof SSLException ? Reason.SERVER : Reason.OFFLINE);
    }

    private static FileOutputStream create(File f) throws Failure {
        try {
            return new FileOutputStream(f);
        } catch (IOException e) {
            throw new Failure(Reason.NO_SPACE);
        }
    }

    private static void write(OutputStream out, byte[] b, int n) throws Failure {
        try {
            out.write(b, 0, n);
        } catch (IOException e) {
            throw new Failure(Reason.NO_SPACE);
        }
    }

    static String hash(File f) throws IOException {
        MessageDigest sum = sha256();
        try (InputStream in = new FileInputStream(f)) {
            byte[] b = new byte[65536];
            for (int n; (n = in.read(b)) > 0; ) sum.update(b, 0, n);
        }
        return hex(sum);
    }

    private static MessageDigest sha256() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private static String hex(MessageDigest sum) {
        StringBuilder s = new StringBuilder();
        for (byte b : sum.digest()) s.append(Character.forDigit(b >> 4 & 15, 16)).append(Character.forDigit(b & 15, 16));
        return s.toString();
    }

    private static String file(int code) {
        return "SnapKey-Mapper-" + code + ".apk";
    }

    private static File folder(Context app) {
        File f = new File(app.getCacheDir(), "update");
        f.mkdirs();
        return f;
    }

    private static void empty(Context app) {
        File[] all = folder(app).listFiles();
        if (all != null) for (File f : all) f.delete();
    }

    private static boolean allowed(Context context) {
        try {
            return context.getPackageManager().canRequestPackageInstalls();
        } catch (RuntimeException e) {
            return false;
        }
    }

    static long installed(Context context) {
        try {
            return context.getPackageManager().getPackageInfo(context.getPackageName(), 0).getLongVersionCode();
        } catch (PackageManager.NameNotFoundException e) {
            return Long.MAX_VALUE;
        }
    }

    private static void unwanted(Context context) {
        p(context).edit().remove("wanted").remove("wanted_at").apply();
    }

    private static Context app(Context context) {
        return context.getApplicationContext();
    }

    private static SharedPreferences p(Context context) {
        return context.getSharedPreferences("update", 0);
    }

    private static void work(Runnable job) {
        new Thread(job, "update").start();
    }

    /** From the worker: only if its work is still wanted. */
    private static void tell(int mine, State s) {
        MAIN.post(() -> {
            if (mine == turn) set(s);
        });
    }

    private static void set(State s) {
        state = s;
        if (listener != null) listener.changed(s);
    }
}
