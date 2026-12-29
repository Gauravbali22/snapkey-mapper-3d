package io.github.damienllado.snapkeymapper;
import static org.junit.Assert.*;
import android.app.*; import android.content.*; import android.content.pm.*; import android.hardware.camera2.*; import android.os.*; import android.view.*; import android.widget.*; import android.net.Uri; import android.provider.Settings;
import java.io.*; import java.lang.reflect.*; import java.nio.file.*; import java.util.*;
import org.junit.*; import org.junit.runner.RunWith; import org.robolectric.*; import org.robolectric.android.controller.*; import org.robolectric.annotation.*; import org.robolectric.shadows.*; import org.robolectric.shadow.api.Shadow;
import java.time.Duration;

@RunWith(RobolectricTestRunner.class) @Config(sdk = 34) @LooperMode(LooperMode.Mode.PAUSED)
public class AppTest {
  Application app; Path log = Paths.get(System.getenv("FAKE_LOG")); ServiceController<ListenService> sc; ListenService svc;
  static final String KEY = "KEYCODE_ACTION_BUTTON_CLICK";

  @Before public void up() throws Exception {
    ShadowChoreographer.setPaused(true); ShadowChoreographer.setFrameDelay(Duration.ofMillis(16)); app = RuntimeEnvironment.getApplication(); Files.write(log, new byte[0]);
    ListenService.running = false; ListenService.tester = null; Prefs.slot = 1;
    for (String n : new String[]{"on", "watching"}) { Field w = Class.forName("io.github.damienllado.snapkeymapper.Torch").getDeclaredField(n); w.setAccessible(true); if (n.equals("on")) ((Set<?>) w.get(null)).clear(); else w.set(null, false); }
    Shadows.shadowOf(app).grantPermissions("android.permission.READ_LOGS", "android.permission.POST_NOTIFICATIONS");
    ShadowSettings.setCanDrawOverlays(true);
    Shadows.shadowOf(app.getSystemService(PowerManager.class)).setIgnoringBatteryOptimizations(app.getPackageName(), true);
    Prefs.nativeKeyOff(app, true); Lang.set(app, "it"); Updates.auto(app, false); Field pages = PageActivity.class.getDeclaredField("started"); pages.setAccessible(true); pages.setInt(null, 0); Field old = Fast.class.getDeclaredField("asked"); old.setAccessible(true); old.setLong(null, -1_000_000);
    SystemClock.setCurrentTimeMillis(5_000_000);
  }
  @After public void down() { if (sc != null) sc.destroy(); }
  /** The simulator may leave a task due exactly now for the next turn: one more frame runs it. */
  void idle(long ms) { idleOnce(ms); Shadows.shadowOf(Looper.getMainLooper()).idle(); if (ms > 0) idleOnce(1); }
  void idleOnce(long ms) { ShadowLooper.idleMainLooper(Duration.ofMillis(ms).toMillis(), java.util.concurrent.TimeUnit.MILLISECONDS); }
  /** With the manual clock the first layout needs a frame, as on a phone. */
  static <T extends Activity> ActivityController<T> open(ActivityController<T> c) { c.create().start().postCreate(null).resume().visible(); ShadowLooper.idleMainLooper(60, java.util.concurrent.TimeUnit.MILLISECONDS); c.windowFocusChanged(true); ShadowLooper.idleMainLooper(20, java.util.concurrent.TimeUnit.MILLISECONDS); return c; }
  void start() { sc = Robolectric.buildService(ListenService.class).create().startCommand(0, 1); svc = sc.get(); }
  void feed(String s) throws Exception {
    Method m; try { m = ListenService.class.getDeclaredMethod("line", String.class); } catch (NoSuchMethodException e) { m = ListenService.class.getDeclaredMethod("lambda$onStartCommand$1", String.class); }
    m.setAccessible(true); m.invoke(svc, s); idle(0);
  }
  String ev(long down, long up, long unit) { return "I/WindowManager( 1000: 1500): interceptKey KeyEvent { action=ACTION_UP, keyCode=" + KEY + ", eventTime=" + up * unit + ", downTime=" + down * unit + " }"; }
  void set(String g, String link) { Prefs.setChain(app, g, Collections.singletonList(new Prefs.Step(false, link))); }
  List<String> gestures() { List<String> r = new ArrayList<>(); for (History.Entry e : History.list(app)) r.add(0, e.gesture); return r; }
  void allTargets() { for (String g : Prefs.GESTURES) set(g, "snapkey:play-pause"); }
  String title() { return String.valueOf(Shadows.shadowOf(app.getSystemService(NotificationManager.class)).getNotification(1).extras.get("android.title")); }
  static void walk(View v, List<String> out) { if (v.getVisibility() != View.VISIBLE) return; if (v instanceof TextView) out.add(((TextView) v).getText().toString()); if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) walk(((ViewGroup) v).getChildAt(i), out); }
  static List<String> texts(Activity a) { List<String> l = new ArrayList<>(); walk(a.getWindow().getDecorView(), l); return l; }
  static TextView find(View v, String t) { if (v instanceof TextView && ((TextView) v).getText().toString().equals(t)) return (TextView) v; if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) { TextView r = find(((ViewGroup) v).getChildAt(i), t); if (r != null) return r; } return null; }
  MainActivity main() { ActivityController<MainActivity> c = open(Robolectric.buildActivity(MainActivity.class)); c.windowFocusChanged(true); return c.get(); }

  // ---- must behave the same before and after
  void gesturesWith(long unit) throws Exception {
    allTargets(); start(); long t = 1_000_000;
    feed(ev(t, t + 80, unit)); idle(800);
    t += 5000; feed(ev(t, t + 80, unit)); idle(250); feed(ev(t + 250, t + 330, unit)); idle(800);
    t += 5000; for (int i = 0; i < 3; i++) { feed(ev(t + i * 250, t + i * 250 + 80, unit)); idle(250); } idle(800);
    t += 5000; feed(ev(t, t + 700, unit)); idle(800);
    assertEquals(Arrays.asList("single", "double", "triple", "long"), gestures());
  }
  @Test public void keep_gestures_nanoseconds() throws Exception { gesturesWith(1_000_000); }
  @Test public void keep_duplicate_and_foreign_lines_ignored() throws Exception {
    allTargets(); start(); String l = ev(1_000_000, 1_000_080, 1_000_000);
    feed(l); feed(l); feed(l.replace("( 1000:", "(10234:")); feed(l.replace("ACTION_UP", "ACTION_DOWN")); feed("I/Other( 1000: 1): " + KEY + " seen"); idle(1000);
    assertEquals(Arrays.asList("single"), gestures());
  }
  @Test public void keep_ringer_and_timed_silent() {
    app.getSystemService(android.media.AudioManager.class).setRingerMode(2);
    Shadows.shadowOf(app.getSystemService(NotificationManager.class)).setNotificationPolicyAccessGranted(true);
    Actions.run(app, "snapkey:silent?for=30"); assertEquals(0, app.getSystemService(android.media.AudioManager.class).getRingerMode());
    new Timed().onReceive(app, new Intent("now")); assertEquals(2, app.getSystemService(android.media.AudioManager.class).getRingerMode());
    Actions.run(app, "snapkey:ring-vibrate"); assertEquals(1, app.getSystemService(android.media.AudioManager.class).getRingerMode());
  }
  @Test public void keep_share_round_trip() {
    List<Prefs.Step> s = Arrays.asList(new Prefs.Step(false, "snapkey:torch"), new Prefs.Step(false, "snapkey:next"));
    assertEquals(2, Share.parse(app, Share.export(s)).size());
  }
  @Test public void keep_boot_warns() { Prefs.active(app, true); new BootReceiver().onReceive(app, new Intent(Intent.ACTION_BOOT_COMPLETED)); assertNotNull(Shadows.shadowOf(app.getSystemService(NotificationManager.class)).getNotification(2)); }

  // ---- the eight defects
  @Test public void fix1b_real_log_through_logcat_process() throws Exception {
    allTargets(); start(); MainActivity a = main();
    Files.write(log, ("I/Foo( 1000: 1): hello\n" + ev(1_000_000, 1_000_080, 1_000_000) + "\n").getBytes());
    for (int i = 0; i < 40 && gestures().isEmpty(); i++) { Thread.sleep(100); idle(100); } idle(900);
    assertEquals(Arrays.asList("single"), gestures()); idle(12000); a.onWindowFocusChanged(true);
    assertTrue(texts(a).toString(), texts(a).contains("In ascolto")); assertFalse(texts(a).contains("Riavvia l'ascolto"));
  }
  FinderActivity finder(String... lines) throws Exception {
    FinderActivity f = open(Robolectric.buildActivity(FinderActivity.class)).get();
    Field c = FinderActivity.class.getDeclaredField("captured"); c.setAccessible(true); ((List<String>) c.get(f)).addAll(Arrays.asList(lines)); return f;
  }
  void pick(FinderActivity f, String p) throws Exception { Method m = FinderActivity.class.getDeclaredMethod("pick", String.class, String.class); m.setAccessible(true); m.invoke(f, "", p); idle(50); ((AlertDialog) ShadowDialog.getLatestDialog()).getButton(AlertDialog.BUTTON_POSITIVE).performClick(); idle(50); }
  @Test public void fix2_unusable_line_refused() throws Exception { pick(finder("I/SomeApp(10200: 9): side button hit"), "side button hit"); assertEquals(KEY, Prefs.pattern(app)); }
  @Test public void fix2b_line_without_times_works() throws Exception {
    String dn = "D/GpioKeys( 1000: 77): side_key down 1234", up = "D/GpioKeys( 1000: 77): side_key up 1239";
    pick(finder(dn, up), "side_key"); for (String g : new String[]{"single", "double"}) set(g, "snapkey:play-pause"); start();
    feed(dn); idle(90); feed(up); idle(5000);
    feed(dn); idle(90); feed(up); idle(150); feed(dn.replace("1234", "2234")); idle(90); feed(up); idle(5000);
    feed(dn); idle(1500); feed(up); idle(1000);
    assertEquals(Arrays.asList("single", "double", "single"), gestures());
  }
  @Test @Config(sdk = 31) public void fix3_android12_milliseconds() throws Exception { gesturesWith(1); }
  @Test public void fix4_torch_already_on() throws Exception {
    CameraManager cm = app.getSystemService(CameraManager.class); CameraCharacteristics ch = ShadowCameraCharacteristics.newCameraCharacteristics();
    ((ShadowCameraCharacteristics) Shadow.extract(ch)).set(CameraCharacteristics.FLASH_INFO_AVAILABLE, true); Shadows.shadowOf(cm).addCamera("0", ch);
    try { Field w = Class.forName("io.github.damienllado.snapkeymapper.Torch").getDeclaredField("watching"); w.setAccessible(true); w.set(null, false); } catch (ClassNotFoundException e) { }
    set("single", "snapkey:torch"); start(); idle(0); cm.setTorchMode("0", true); idle(0);
    feed(ev(1_000_000, 1_000_080, 1_000_000)); idle(0); assertFalse("resta accesa", Shadows.shadowOf(cm).getTorchMode("0"));
    feed(ev(1_009_000, 1_009_080, 1_000_000)); idle(0); assertTrue(Shadows.shadowOf(cm).getTorchMode("0"));
  }
  @Test public void fix8_empty_pattern_falls_back() throws Exception { Prefs.save(app, "", "  "); set("single", "snapkey:next"); assertEquals(KEY, Prefs.pattern(app)); }

  @Test public void new_zero_down_time_is_a_short_press() throws Exception { allTargets(); start(); feed(ev(0, 1_000_080, 1_000_000)); idle(800); assertEquals(Arrays.asList("single"), gestures()); }
  @Test public void new_dnd_and_volume() {
    NotificationManager n = app.getSystemService(NotificationManager.class); set("single", "snapkey:dnd");
    assertNotNull("senza accesso deve dirlo", History.run(app, "single", true));
    Shadows.shadowOf(n).setNotificationPolicyAccessGranted(true); int before = n.getCurrentInterruptionFilter(); n.setInterruptionFilter(1);
    assertNull(History.run(app, "single", true)); assertEquals(2, n.getCurrentInterruptionFilter()); assertNull(History.run(app, "single", true)); assertEquals(1, n.getCurrentInterruptionFilter());
    set("single", "snapkey:volume"); assertNull(History.run(app, "single", true)); assertTrue(Actions.known("snapkey:dnd")); assertFalse(Actions.known("snapkey:nope"));
    assertEquals("Volume", Recipes.find(app, "actions-volume").title);
  }
  void settle() throws Exception { for (int i = 0; i < 12; i++) { Thread.sleep(40); idle(60); } }
  static ListView list(View v) { if (v instanceof ListView) return (ListView) v; if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) { ListView r = list(((ViewGroup) v).getChildAt(i)); if (r != null) return r; } return null; }
  static EditText edit(View v) { if (v instanceof EditText) return (EditText) v; if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) { EditText r = edit(((ViewGroup) v).getChildAt(i)); if (r != null) return r; } return null; }
  @Test public void new_installed_cache_sees_changes() throws Exception {
    assertFalse(Fast.installed(app, "x.y", Collections.<String>emptyList())); PackageInfo p = new PackageInfo(); p.packageName = "x.y"; p.applicationInfo = new ApplicationInfo(); Shadows.shadowOf(app.getPackageManager()).installPackage(p);
    idle(21000); assertTrue(Fast.installed(app, "x.y", Collections.<String>emptyList()));
  }

  // ---- found by the independent review
  static ScrollView scroll(View v) { if (v instanceof ScrollView) return (ScrollView) v; if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) { ScrollView r = scroll(((ViewGroup) v).getChildAt(i)); if (r != null) return r; } return null; }
  @Test @Config(sdk = 34, qualifiers = "it-w360dp-h420dp-xhdpi") public void rev_setup_step_change_while_scrolled() throws Exception {
    ShadowSettings.setCanDrawOverlays(false); Shadows.shadowOf(app.getSystemService(PowerManager.class)).setIgnoringBatteryOptimizations(app.getPackageName(), false);
    ActivityController<SetupActivity> c = open(Robolectric.buildActivity(SetupActivity.class)); settle(); ScrollView s = scroll(c.get().getWindow().getDecorView());
    s.scrollTo(0, 100000); idle(100); int before = s.getScrollY(); assertTrue("deve scorrere", before > 0);
    ShadowSettings.setCanDrawOverlays(true); c.pause().resume(); idle(300); assertTrue("passo piu corto: " + before + " -> " + s.getScrollY(), s.getScrollY() < before); assertTrue(texts(c.get()).toString().contains("Passaggio 3"));
  }
  @Test public void rev_picked_line_gives_a_pattern_that_fires() throws Exception {
    String dn = "D/GpioKeys( 1000: 77): side_key down 1234"; String p = Keys.suggestion(dn); assertEquals("side_key down", p);
    pick(finder(dn, "D/GpioKeys( 1000: 77): side_key up 1239"), p); set("single", "snapkey:play-pause"); start(); feed(dn); idle(5000); assertEquals(Arrays.asList("single"), gestures());
    assertEquals("keycode=735", Keys.suggestion("D/Input( 1000: 7): dispatch keycode=735 action=1")); assertEquals(KEY, Keys.suggestion(ev(1, 2, 1)));
    assertTrue(Keys.matches("x keycode=73 y", "keycode=73")); assertFalse(Keys.matches("x keycode=735 y", "keycode=73"));
    Prefs.save(app, "", "side_key"); assertTrue("ritoccato a mano resta valido", Keys.isLoose(app, "side_key")); assertFalse(Keys.isLoose(app, KEY));
  }

  @Test @GraphicsMode(GraphicsMode.Mode.NATIVE) public void new_words_can_be_read_on_the_glass() throws Exception {
    for (String theme : new String[]{"day", "night"}) { app.getSharedPreferences("settings", 0).edit().putString("theme", theme).apply(); open(Robolectric.buildActivity(MainActivity.class)); assertEquals(theme.equals("night"), Ui.night);
      android.graphics.Bitmap b = Glass.blurred(); double worst = 99; for (int y = 0; y < b.getHeight(); y++) for (int x = 0; x < b.getWidth(); x++) { int glass = over(b.getPixel(x, y), Ui.pane); for (int c : new int[]{Ui.ink, Ui.muted, Ui.accent}) worst = Math.min(worst, contrast(c, glass)); int read = over(b.getPixel(x, y), Glass.veil()); worst = Math.min(worst, contrast(Ui.muted, read)); }
      System.out.println("CONTRASTO " + theme + " " + worst); assertTrue(theme + " contrasto " + worst, worst >= 4.5); assertTrue(contrast(0xFFFFFFFF, Glass.PRIMARY) >= 4.5); } }
  static int over(int below, int above) { float a = (above >>> 24) / 255f; int r = 0xFF; for (int s = 16; s >= 0; s -= 8) r = r << 8 | Math.round((below >> s & 255) * (1 - a) + (above >> s & 255) * a); return r; }
  static double light(int c) { double[] w = {.2126, .7152, .0722}; double l = 0; for (int i = 0; i < 3; i++) { double v = (c >> (16 - 8 * i) & 255) / 255.0; l += w[i] * (v <= .04045 ? v / 12.92 : Math.pow((v + .055) / 1.055, 2.4)); } return l; }
  static double contrast(int a, int b) { double x = light(a), y = light(b); return (Math.max(x, y) + .05) / (Math.min(x, y) + .05); }

  // ---- setup from the phone alone
  void tap(Activity a, String label) { TextView v = find(a.getWindow().getDecorView(), label); assertNotNull(label + " in " + texts(a), v); v.performClick(); idle(100); }
  @Test public void full_setup_goes_step_by_step_without_a_computer() throws Exception {
    Shadows.shadowOf(app).denyPermissions("android.permission.READ_LOGS");
    ShadowConnectivityManager cm = Shadows.shadowOf(app.getSystemService(android.net.ConnectivityManager.class)); cm.clearAllNetworks();
    ActivityController<SetupActivity> c = open(Robolectric.buildActivity(SetupActivity.class)); SetupActivity a = c.get();
    assertTrue(texts(a).toString(), texts(a).contains("Connettiti al Wi-Fi")); assertFalse("il comando per il computer resta nascosto", texts(a).toString().contains("adb shell")); tap(a, "Già fatto, continua");
    assertTrue(texts(a).toString(), texts(a).contains("Attiva Opzioni sviluppatore")); Settings.Global.putInt(app.getContentResolver(), "development_settings_enabled", 1); c.pause().resume(); idle(100);
    assertTrue(texts(a).toString(), texts(a).contains("Accoppia l'app con il telefono"));
    tap(a, "Apri Debug wireless"); assertEquals(SetupService.class.getName(), Shadows.shadowOf(app).getNextStartedService().getComponent().getClassName()); Intent opened = Shadows.shadowOf(app).getNextStartedActivity(); if (opened == null) opened = Shadows.shadowOf(a).getNextStartedActivity(); assertNotNull(opened);
    Shadows.shadowOf(app).grantPermissions("android.permission.READ_LOGS"); c.pause().resume(); idle(100); assertFalse(texts(a).toString().contains("Accoppia"));
  }
  @Test public void full_adb_identity_is_made_on_the_phone() throws Exception {
    Adb adb = new Adb(app); assertNotNull(adb.getPrivateKey()); java.security.cert.X509Certificate x = (java.security.cert.X509Certificate) adb.getCertificate(); x.checkValidity(); assertTrue(x.getSubjectX500Principal().getName().contains("SnapKey"));
  }

  @Test public void full_oneplus_speaks_of_plus_key_and_oxygenos() throws Exception {
    org.robolectric.util.ReflectionHelpers.setStaticField(Build.class, "MANUFACTURER", "OnePlus"); Settings.Global.putInt(app.getContentResolver(), "development_settings_enabled", 1); Prefs.skip(app, "wifi");
    Shadows.shadowOf(app).denyPermissions("android.permission.READ_LOGS"); ActivityController<SetupActivity> c = open(Robolectric.buildActivity(SetupActivity.class)); SetupActivity a = c.get(); idle(50);
    assertTrue("prima l'interruttore nascosto: " + texts(a), texts(a).contains("Prima un interruttore nascosto di OxygenOS")); tap(a, "Fatto, continua"); assertTrue(texts(a).toString(), texts(a).contains("Accoppia l'app con il telefono"));
    Shadows.shadowOf(app).grantPermissions("android.permission.READ_LOGS"); Prefs.nativeKeyOff(app, false); c.pause().resume(); idle(50); String all = texts(a).toString();
    assertTrue(all, all.contains("Fatto: la Plus Key non fa nulla da sola")); assertFalse(all, all.contains("Snap Key")); assertFalse(all, all.contains("ColorOS")); assertTrue(find(main().getWindow().getDecorView(), "SnapKey Mapper") != null);
    org.robolectric.util.ReflectionHelpers.setStaticField(Build.class, "MANUFACTURER", "robolectric");
  }

  // ---- the long press opens while the key is still down
  String dn(long down) { return ev(down, down, 1_000_000).replace("ACTION_UP", "ACTION_DOWN"); }
  @Test public void hold_opens_before_release_and_only_once() throws Exception {
    allTargets(); start(); long t = SystemClock.uptimeMillis(); feed(dn(t)); idle(400); assertEquals(Arrays.asList(), gestures());
    feed(dn(t)); idle(150); assertEquals("tasto ancora premuto", Arrays.asList("long"), gestures());
    idle(900); feed(ev(t, t + 1450, 1_000_000)); idle(1500); assertEquals("al rilascio niente di piu", Arrays.asList("long"), gestures());
    t = SystemClock.uptimeMillis(); feed(dn(t)); idle(700); assertEquals("anche la volta dopo", Arrays.asList("long", "long"), gestures());
  }
  @Test public void hold_short_double_and_triple_still_work_with_press_lines() throws Exception {
    allTargets(); start();
    for (int n = 1; n <= 3; n++) { for (int i = 0; i < n; i++) { long t = SystemClock.uptimeMillis(); feed(dn(t)); idle(90); feed(ev(t, t + 90, 1_000_000)); idle(200); } idle(1500); }
    assertEquals(Arrays.asList("single", "double", "triple"), gestures());
  }
  @Test public void hold_after_a_short_press_is_only_a_long_one() throws Exception {
    allTargets(); start(); long t = SystemClock.uptimeMillis(); feed(dn(t)); idle(80); feed(ev(t, t + 80, 1_000_000)); idle(300);
    t = SystemClock.uptimeMillis(); feed(dn(t)); idle(800); feed(ev(t, t + 800, 1_000_000)); idle(1500); assertEquals(Arrays.asList("long"), gestures());
  }
  @Test public void hold_without_press_lines_or_with_old_ones_works_on_release() throws Exception {
    allTargets(); start(); feed(dn(1_000)); idle(800); assertEquals("riga vecchia", Arrays.asList(), gestures());
    long t = SystemClock.uptimeMillis(); idle(700); feed(ev(t, t + 700, 1_000_000)); idle(100); assertEquals(Arrays.asList("long"), gestures());
  }
  @Test public void hold_lost_release_does_not_block_the_next_press() throws Exception {
    allTargets(); start(); long t = SystemClock.uptimeMillis(); feed(dn(t)); idle(700); idle(5000);
    t = SystemClock.uptimeMillis(); feed(dn(t)); idle(80); feed(ev(t, t + 80, 1_000_000)); idle(1500); assertEquals(Arrays.asList("long", "single"), gestures());
    assertTrue(Diagnostic.text(app), Diagnostic.text(app).contains("press line seen: true"));
  }
  @Test public void hold_with_no_long_action_does_nothing() throws Exception {
    set("single", "snapkey:play-pause"); start(); long t = SystemClock.uptimeMillis(); feed(dn(t)); idle(900); feed(ev(t, t + 900, 1_000_000)); idle(1500); assertEquals(Arrays.asList(), gestures());
  }

  @Test public void hold_late_lines_are_judged_by_their_times() throws Exception {
    allTargets(); start(); long t = SystemClock.uptimeMillis() - 600; feed(dn(t)); idle(10); feed(ev(t, t + 80, 1_000_000)); idle(1500); assertEquals(Arrays.asList("single"), gestures());
    t = SystemClock.uptimeMillis() - 600; feed(dn(t)); idle(250); assertEquals(Arrays.asList("single", "long"), gestures());
  }
  @Test public void hold_slow_second_press_without_long_action_keeps_the_single() throws Exception {
    set("single", "snapkey:play-pause"); set("double", "snapkey:next"); start(); long t = SystemClock.uptimeMillis(); feed(dn(t)); idle(80); feed(ev(t, t + 80, 1_000_000)); idle(220);
    t = SystemClock.uptimeMillis(); feed(dn(t)); idle(600); feed(ev(t, t + 600, 1_000_000)); idle(1500); assertEquals(Arrays.asList("single"), gestures());
  }
  @Test public void hold_simple_mode_ignores_press_lines() throws Exception {
    app.getSharedPreferences("settings", 0).edit().putString("pattern", "side_key").putString("loose", "side_key").apply(); allTargets(); start(); long t = SystemClock.uptimeMillis();
    feed("D/GpioKeys( 1000: 7): side_key pressed"); feed(dn(t).replace("keyCode=" + KEY, "side_key")); idle(3000); assertEquals(Arrays.asList("single"), gestures());
  }

  // ---- 1.4: the lines a OnePlus writes
  String plus(String action, long time, long down, int repeat) { return "D/KEYLOG_PhoneWindowManagerExtImpl( 1000: 3174): overrideInterceptKeyBeforeQueueing:KeyEvent { action=" + action + ", keyCode=" + KEY + ", scanCode=735, metaState=0, flags=0x8, repeatCount=" + repeat + ", eventTime=" + time + "000000, downTime=" + down + "000000, deviceId=3, source=0x101, displayId=-1 }"; }
  @Test public void plus_long_press_opens_while_held_with_repeats() throws Exception {
    app.getSharedPreferences("settings", 0).edit().putBoolean("swap", true).apply(); set("long", "snapkey:play-pause"); start(); idle(2000); long t = SystemClock.uptimeMillis();
    feed(plus("ACTION_DOWN", t, t, 0)); feed(plus("ACTION_DOWN", t, t, 0)); idle(420); feed(plus("ACTION_DOWN", t + 400, t, 1)); assertEquals(Arrays.asList(), gestures()); idle(150); assertEquals("ancora premuto", Arrays.asList("long"), gestures());
    for (int i = 0; i < 8; i++) { idle(50); feed(plus("ACTION_DOWN", SystemClock.uptimeMillis(), t, i + 2)); } long up = SystemClock.uptimeMillis(); feed(plus("ACTION_UP", up, t, 0)); feed(plus("ACTION_UP", up, t, 0)); idle(2000); assertEquals(Arrays.asList("long"), gestures());
    assertFalse("l'inversione vecchia sparisce", app.getSharedPreferences("settings", 0).contains("swap"));
  }
  @Test public void plus_press_line_without_a_real_time_still_counts() throws Exception {
    allTargets(); start(); idle(2000);
    for (String odd : new String[]{plus("ACTION_DOWN", 0, 0, 0), "D/KEYLOG_X( 1000: 3174): KeyEvent { action=ACTION_DOWN, keyCode=" + KEY + " }"}) {
      int before = gestures().size(); feed(odd); idle(100); feed(odd); idle(500); assertEquals(odd, before + 1, gestures().size()); assertEquals("long", gestures().get(before)); idle(600);
      long up = SystemClock.uptimeMillis(); feed(plus("ACTION_UP", up, up - 1200, 0)); idle(1500); assertEquals(before + 1, gestures().size());
      feed(odd); idle(90); up = SystemClock.uptimeMillis(); feed(plus("ACTION_UP", up, up - 90, 0)); idle(1500); assertEquals("single", gestures().get(before + 1)); assertEquals(before + 2, gestures().size());
    }
  }
  @Test public void plus_no_times_at_all() throws Exception {
    allTargets(); start(); idle(2000); String d = "D/KEYLOG_X( 1000: 3174): KeyEvent { action=ACTION_DOWN, keyCode=" + KEY + " }", u = d.replace("DOWN", "UP");
    feed(d); idle(80); feed(u); feed(u); idle(1500); feed(d); idle(700); feed(u); feed(u); idle(1500); feed(d); idle(80); feed(u); idle(200); feed(d); idle(80); feed(u); idle(1500);
    assertEquals(Arrays.asList("single", "long", "double"), gestures());
  }
  static SeekBar bar(View v) { if (v instanceof SeekBar) return (SeekBar) v; if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) { SeekBar r = bar(((ViewGroup) v).getChildAt(i)); if (r != null) return r; } return null; }
  View drawer() { Dialog x = ShadowDialog.getLatestDialog(); assertNotNull("nessun pannello", x); return x.getWindow().getDecorView(); }
  void closeDrawer() { ShadowDialog.getLatestDialog().dismiss(); for (int i = 0; i < 6; i++) idle(100); assertFalse("si chiude", ShadowDialog.getLatestDialog().isShowing()); }
  List<String> inDrawer() { List<String> l = new ArrayList<>(); walk(drawer(), l); return l; }

  // ---- 1.4: which button
  @Test public void key_volume_button_can_be_chosen() throws Exception {
    allTargets(); Keys.use(app, "KEYCODE_VOLUME_UP"); start(); idle(2000); long t = SystemClock.uptimeMillis();
    feed(plus("ACTION_DOWN", t, t, 0)); idle(700); feed(plus("ACTION_UP", t + 700, t, 0)); idle(1500); assertEquals("il vecchio tasto non apre", Arrays.asList(), gestures());
    t = SystemClock.uptimeMillis(); feed(plus("ACTION_DOWN", t, t, 0).replace(KEY, "KEYCODE_VOLUME_UP")); idle(560); assertEquals(Arrays.asList("long"), gestures()); feed(plus("ACTION_UP", t + 600, t, 0).replace(KEY, "KEYCODE_VOLUME_UP")); idle(1500);
    t = SystemClock.uptimeMillis(); feed(plus("ACTION_UP", t + 80, t, 0).replace(KEY, "KEYCODE_VOLUME_DOWN")); idle(1500); assertEquals(Arrays.asList("long"), gestures()); assertFalse(Keys.isLoose(app, "KEYCODE_VOLUME_UP")); Prefs.gesture(app, "double"); Prefs.save(app, "snapkey:next", Prefs.pattern(app)); assertFalse("scegliere una scorciatoia non tocca il tasto", Keys.isLoose(app, "KEYCODE_VOLUME_UP"));
  }

  // ---- 1.4: Snap Island

  // ---- found by the review of 1.4.0
  EditText typed(View v) { if (v instanceof EditText) return (EditText) v; if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) { EditText r = typed(((ViewGroup) v).getChildAt(i)); if (r != null) return r; } return null; }
  void unusedCall(MainActivity a, String name) throws Exception { java.lang.reflect.Method m = MainActivity.class.getDeclaredMethod(name); m.setAccessible(true); m.invoke(a); idle(600); }
  void pressed(long hold, long lateBy) throws Exception { long t = SystemClock.uptimeMillis(); idle(lateBy); feed(plus("ACTION_DOWN", t, t, 0)); idle(hold); feed(plus("ACTION_UP", t + hold, t, 0)); }
  @Test public void rev2_slow_double_is_one_double() throws Exception {
    set("single", "snapkey:play-pause"); set("double", "snapkey:next"); start(); idle(2000); pressed(80, 0); idle(500); pressed(250, 0); idle(2000); assertEquals("[double]", gestures().toString());
  }
  @Test public void rev2_swap_keeps_what_holding_opened() throws Exception {
    app.getSharedPreferences("settings", 0).edit().putBoolean("swap", true).apply(); set("single", "snapkey:play-pause"); start(); idle(2000);
    long t = SystemClock.uptimeMillis(); feed(plus("ACTION_DOWN", t, t, 0)); idle(900); assertEquals("mentre e premuto", "[long]", gestures().toString()); feed(plus("ACTION_UP", t + 900, t, 0)); idle(1500); assertEquals("[long]", gestures().toString());
    assertEquals("snapkey:play-pause", Prefs.step(app, "long", 1).value); assertFalse(Prefs.hasTarget(app, "single")); Keys.forgetSwap(app); assertTrue("una volta sola", Prefs.hasTarget(app, "long"));
  }
  @Test public void rev2_mixed_release_lines_count_once() throws Exception {
    allTargets(); start(); idle(2000); String u = "D/KEYLOG_X( 1000: 3174): KeyEvent { action=ACTION_UP, keyCode=" + KEY + " }";
    long t = SystemClock.uptimeMillis(); feed(plus("ACTION_DOWN", t, t, 0)); idle(80); feed(u); idle(2); feed(plus("ACTION_UP", t + 78, t, 0)); idle(2000); assertEquals("[single]", gestures().toString());
    History.clear(app); t = SystemClock.uptimeMillis(); feed(plus("ACTION_DOWN", t, t, 0)); idle(700); feed(u); idle(2); feed(plus("ACTION_UP", t + 698, t, 0)); idle(2000); assertEquals("[long]", gestures().toString());
  }
  @Test public void rev2_release_written_twice_with_another_time_counts_once() throws Exception {
    allTargets(); start(); idle(2000); for (long hold : new long[]{3000, 80}) { History.clear(app); long t = SystemClock.uptimeMillis(); feed(plus("ACTION_DOWN", t, t, 0)); idle(hold / 2); feed(plus("ACTION_DOWN", t + hold / 2, t, 0)); idle(hold / 2); feed(plus("ACTION_UP", t + hold, t, 0)); idle(450); feed(plus("ACTION_UP", t + hold + 450, t, 0)); idle(2500);
      assertEquals(hold > 500 ? "[long]" : "[single]", gestures().toString()); }
  }
  @Test public void rev2_late_log_keeps_a_short_press_short() throws Exception { allTargets(); start(); idle(2000); pressed(400, 120); idle(2000); assertEquals("[single]", gestures().toString()); }
  void whole(ViewGroup g) { for (int i = 0; i < g.getChildCount(); i++) { View v = g.getChildAt(i); if (v.getVisibility() != View.VISIBLE) continue; if (v instanceof TextView && ((TextView) v).getLayout() != null) { TextView x = (TextView) v; assertTrue("tagliato: " + x.getText(), x.getLayout().getHeight() + x.getPaddingTop() + x.getPaddingBottom() <= x.getHeight() + 1 && x.getBottom() <= g.getHeight() - g.getPaddingBottom() + 1); } else if (v instanceof ViewGroup) whole((ViewGroup) v); } }

  // ==== 2.0: the pages
  static <T extends Activity> Intent on(Class<T> page, String gesture) { return new Intent(RuntimeEnvironment.getApplication(), page).putExtra("gesture", gesture).putExtra("place", 1); }
  static View tag(Activity a, String tag) { return a.getWindow().getDecorView().findViewWithTag(tag); }
  static void forget() { Shadows.shadowOf(RuntimeEnvironment.getApplication()).clearNextStartedActivities(); }
  static String next() { Intent i = Shadows.shadowOf(RuntimeEnvironment.getApplication()).getNextStartedActivity(); return i == null ? null : i.getComponent() == null ? i.getAction() : i.getComponent().getShortClassName().replace("io.github.damienllado.snapkeymapper", ""); }
  static List<View> images(View v, List<View> out) { if (v instanceof ImageView) out.add(v); if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) images(((ViewGroup) v).getChildAt(i), out); return out; }
  static View named(View v, String description) { if (description.contentEquals(String.valueOf(v.getContentDescription()))) return v; if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) { View r = named(((ViewGroup) v).getChildAt(i), description); if (r != null) return r; } return null; }
  /** The nearest row or button around these words. */
  static void press(View inside, String words) { View v = find(inside, words); assertNotNull(words, v); while (!v.hasOnClickListeners()) v = (View) v.getParent(); v.performClick(); }
  void pressed(Activity a, String words) { press(a.getWindow().getDecorView(), words); idle(400); }
  /** The simulator draws one frame each time it is asked: a motion has to be played in steps. */
  void play(long ms) { for (long i = 0; i < ms; i += 40) idle(40); }
  void island(int count) { for (int i = 0; i < count; i++) set(Island.slot(i), "https://example.com/" + (i + 1)); app.getSharedPreferences("settings", 0).edit().putInt("island_size", count).apply(); }

  static final List<Class<? extends Activity>> PAGES = Arrays.asList(MainActivity.class, PressActivity.class, IslandPageActivity.class, KeyActivity.class, SettingsActivity.class, ReportActivity.class, AboutActivity.class, LibraryActivity.class, AppPickerActivity.class, FinderActivity.class, SetupActivity.class, IslandActivity.class);
  void every(String[][] languages) {
    allTargets(); set("double", Island.LINK); island(5); start();
    for (String[] l : languages) { Lang.set(app, l[0]);
      for (Class<? extends Activity> c : PAGES) { ActivityController<? extends Activity> k = open(Robolectric.buildActivity(c, on(c, "long"))); assertTrue(c + l[0], texts(k.get()).size() > (c == IslandActivity.class ? 4 : 1)); for (String t : texts(k.get())) assertFalse(l[0] + c + " " + t, t.contains("%1$") || t.contains("%s") || t.contains("%d")); k.close(); }
      for (Recipes.App a : Recipes.load(app)) for (Recipes.Recipe r : a.recipes) { ActivityController<RecipeActivity> k = open(Robolectric.buildActivity(RecipeActivity.class, on(RecipeActivity.class, "single").putExtra("recipe", r.id))); assertTrue(r.id, texts(k.get()).contains(r.title)); k.close(); } }
  }
  @Test public void pages_open_in_languages_1() { every(Arrays.copyOfRange(Lang.ALL, 0, 4)); }
  @Test public void pages_open_in_languages_2() { every(Arrays.copyOfRange(Lang.ALL, 4, 7)); }
  @Test public void pages_open_in_languages_3() { every(Arrays.copyOfRange(Lang.ALL, 7, 11)); }
  @Test public void pages_open_in_languages_4() { every(Arrays.copyOfRange(Lang.ALL, 11, Lang.ALL.length)); }

  @Test public void home_denied_log_says_so_and_can_be_asked_again() throws Exception {
    allTargets(); start(); MainActivity a = main(); assertFalse(texts(a).contains("Riavvia l'ascolto")); ListenService.access = ListenService.NO_ACCESS; a.onWindowFocusChanged(true);
    assertFalse("dice ancora In ascolto: " + texts(a), texts(a).contains("In ascolto")); assertTrue(texts(a).toString(), texts(a).contains("Riavvia l'ascolto"));
    Shadows.shadowOf(app).clearStartedServices(); tag(a, "restart").performClick(); idle(900); assertFalse(Prefs.paused(app)); assertNotNull(Shadows.shadowOf(app).getNextStartedService());
  }
  @Test public void home_switch_stops_and_starts() {
    allTargets(); start(); MainActivity a = main(); Switch b = (Switch) tag(a, "power"); assertTrue(b.isChecked()); b.setChecked(false); assertTrue(Prefs.paused(app)); sc.destroy(); sc = null; idle(500);
    assertTrue(texts(a).toString(), texts(a).contains("Fermo")); Shadows.shadowOf(app).clearStartedServices(); b = (Switch) tag(a, "power"); assertFalse(b.isChecked()); b.setChecked(true); assertFalse(Prefs.paused(app)); assertEquals(ListenService.class.getName(), Shadows.shadowOf(app).getNextStartedService().getComponent().getClassName());
  }
  @Test public void home_with_nothing_chosen_cannot_be_switched_on() { MainActivity a = main(); assertFalse(tag(a, "power").isEnabled()); assertEquals(4, Collections.frequency(texts(a), "Scegli cosa fa")); }
  @Test public void home_title_scrolls_and_the_key_shows_the_state() throws Exception {
    allTargets(); start(); ListenService.access = 1; MainActivity a = main(); settle(); TextView title = find(a.getWindow().getDecorView(), "SnapKey Mapper");
    ViewParent p = title.getParent(); boolean inside = false; while (p != null) { inside |= p instanceof ScrollView; p = p.getParent(); } assertTrue("il titolo scorre con la pagina", inside);
    KeyView k = key(a.getWindow().getDecorView()); assertEquals(KeyView.LISTENING, k.state()); assertFalse("fermo se non succede nulla", k.moving());
    KeyView.poke(); idle(100); assertTrue("si muove con il tasto", k.moving()); for (int i = 0; i < 12; i++) idle(100); assertFalse("poi si ferma da solo", k.moving());
    KeyView.poke(); idle(60); k.onVisibilityAggregated(false); assertFalse("fuori vista e fermo", k.moving());
    ListenService.access = 2; a.onWindowFocusChanged(true); assertEquals(KeyView.BLOCKED, key(a.getWindow().getDecorView()).state()); ListenService.running = false; a.onWindowFocusChanged(true); assertEquals(KeyView.STOPPED, key(a.getWindow().getDecorView()).state());
  }
  static KeyView key(View v) { if (v instanceof KeyView) return (KeyView) v; if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) { KeyView r = key(((ViewGroup) v).getChildAt(i)); if (r != null) return r; } return null; }
  @Test @Config(sdk = 34, qualifiers = "it-w412dp-h915dp-xhdpi") @GraphicsMode(GraphicsMode.Mode.NATIVE) public void home_fits_without_scrolling() throws Exception { allTargets(); island(8); start(); MainActivity a = main(); settle(); ScrollView s = scroll(a.getWindow().getDecorView()); assertFalse("scorre: " + s.getChildAt(0).getHeight() + " in " + s.getHeight(), s.canScrollVertically(1)); }
  @Test public void home_order_of_a_tile_is_obeyed_once() {
    allTargets(); Intent tile = new Intent().putExtra("restart", true).putExtra("gesture", "triple"); forget();
    ActivityController<MainActivity> c = open(Robolectric.buildActivity(MainActivity.class, new Intent(tile))); Intent page = Shadows.shadowOf(app).getNextStartedActivity(); assertEquals("triple", page.getStringExtra("gesture")); assertFalse("il riquadro rapido avvia", Prefs.paused(app)); assertNotNull(Shadows.shadowOf(app).getNextStartedService());
    Prefs.pause(app); Shadows.shadowOf(app).clearStartedServices(); forget(); Bundle saved = new Bundle(); c.pause().saveInstanceState(saved).stop().destroy();
    Robolectric.buildActivity(MainActivity.class, new Intent(tile)).create(saved).start().restoreInstanceState(saved).postCreate(saved).resume().visible(); idle(500);
    assertTrue("deve restare fermo", Prefs.paused(app)); assertNull(Shadows.shadowOf(app).getNextStartedService()); assertNull(Shadows.shadowOf(app).getNextStartedActivity());
  }

  @Test public void press_page_is_filled_changed_and_emptied() throws Exception {
    PressActivity a = open(Robolectric.buildActivity(PressActivity.class, on(PressActivity.class, "double"))).get(); assertTrue(texts(a).toString(), texts(a).contains("Doppia")); assertFalse(texts(a).contains("Prova"));
    pressed(a, "Scegli un'azione"); assertTrue(inDrawer().toString(), inDrawer().containsAll(Arrays.asList("App", "Scorciatoie", "Isola", "Link"))); press(drawer(), "Isola"); idle(400);
    assertTrue(Island.opensWith(app, "double")); assertFalse("dopo l'isola non c'e altro", texts(a).contains("Aggiungi un'altra azione")); assertTrue(texts(a).contains("Prova"));
    set("double", "snapkey:torch"); a.refresh(); pressed(a, "Aggiungi un'altra azione"); press(drawer(), "Link"); idle(400); AlertDialog d = (AlertDialog) ShadowDialog.getLatestDialog(); typed(d.getWindow().getDecorView()).setText("example.com/x"); d.getButton(AlertDialog.BUTTON_POSITIVE).performClick(); idle(400);
    assertEquals("snapkey:torch", Prefs.step(app, "double", 1).value); assertEquals("https://example.com/x", Prefs.step(app, "double", 2).value); assertFalse("un link chiude la serie", texts(a).contains("Aggiungi un'altra azione"));
    named(a.getWindow().getDecorView(), "Rimuovi questa azione: Torcia").performClick(); idle(100); assertEquals(1, Prefs.chain(app, "double").size());
  }
  @Test public void press_link_that_is_no_link_is_not_saved() throws Exception {
    PressActivity a = open(Robolectric.buildActivity(PressActivity.class, on(PressActivity.class, "single"))).get(); pressed(a, "Scegli un'azione"); press(drawer(), "Link"); idle(300); AlertDialog d = (AlertDialog) ShadowDialog.getLatestDialog();
    for (String bad : new String[]{"ciao", "snapkey:nulla"}) { typed(d.getWindow().getDecorView()).setText(bad); d.getButton(AlertDialog.BUTTON_POSITIVE).performClick(); idle(100); assertTrue(bad, d.isShowing()); assertFalse(Prefs.hasTarget(app, "single")); }
    typed(d.getWindow().getDecorView()).setText("  "); d.getButton(AlertDialog.BUTTON_POSITIVE).performClick(); idle(100); assertFalse(d.isShowing()); assertFalse(Prefs.hasTarget(app, "single"));
  }
  @Test public void press_hold_time_slider() throws Exception {
    allTargets(); start(); idle(2000); PressActivity one = open(Robolectric.buildActivity(PressActivity.class, on(PressActivity.class, "single"))).get(); assertNull(bar(one.getWindow().getDecorView()));
    PressActivity a = open(Robolectric.buildActivity(PressActivity.class, on(PressActivity.class, "long"))).get(); assertTrue(texts(a).toString(), texts(a).contains("Tieni premuto 0,5 secondi"));
    SeekBar bar = bar(a.getWindow().getDecorView()); bar.setProgress(12); idle(50); assertTrue(texts(a).toString(), texts(a).contains("Tieni premuto 1,5 secondi")); assertEquals(1500, Keys.holdMs(app));
    long t = SystemClock.uptimeMillis(); feed(plus("ACTION_DOWN", t, t, 0)); idle(1200); assertEquals(Arrays.asList(), gestures()); idle(400); assertEquals(Arrays.asList("long"), gestures());
    bar.setProgress(0); assertEquals(300, Keys.holdMs(app)); bar.setProgress(bar.getMax()); assertEquals(2000, Keys.holdMs(app));
  }
  @Test public void press_error_is_told_until_it_is_put_right() throws Exception {
    set("single", "snapkey:torch"); start(); idle(2000); long t = SystemClock.uptimeMillis(); feed(plus("ACTION_UP", t, t - 80, 0)); idle(2500); assertNotNull(PressActivity.lastError(app, "single")); MainActivity a = main(); assertTrue(texts(a).toString(), texts(a).contains("Questo telefono non ha la torcia"));
    set("single", "snapkey:volume"); assertNull("un'altra azione", PressActivity.lastError(app, "single"));
  }

  @Test public void picker_loads_sorted_filters_and_saves() throws Exception {
    ShadowPackageManager pm = Shadows.shadowOf(app.getPackageManager());
    for (String n : new String[]{"Zebra", "alfa", "Mela"}) { ResolveInfo r = new ResolveInfo(); r.activityInfo = new ActivityInfo(); r.activityInfo.packageName = "t." + n; r.activityInfo.name = "A"; r.activityInfo.applicationInfo = new ApplicationInfo(); r.activityInfo.applicationInfo.packageName = "t." + n; r.nonLocalizedLabel = n; pm.addResolveInfoForIntent(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), r); }
    set("single", "snapkey:next"); AppPickerActivity a = open(Robolectric.buildActivity(AppPickerActivity.class, on(AppPickerActivity.class, "single").putExtra("place", 2))).get(); settle();
    ListView l = list(a.getWindow().getDecorView()); assertEquals(3, l.getAdapter().getCount()); assertEquals("alfa", ((TextView) ((ViewGroup) l.getAdapter().getView(0, null, l)).getChildAt(1)).getText().toString());
    EditText e = edit(a.getWindow().getDecorView()); e.setText("xyz"); assertEquals(0, l.getAdapter().getCount()); assertTrue(texts(a).toString(), texts(a).size() > 1); e.setText("MEL"); assertEquals(1, l.getAdapter().getCount());
    l.performItemClick(null, 0, 0); assertEquals("snapkey:next", Prefs.step(app, "single", 1).value); assertEquals("t.Mela", Prefs.step(app, "single", 2).value); assertTrue(a.isFinishing()); assertEquals(Activity.RESULT_OK, Shadows.shadowOf(a).getResultCode());
  }
  @Test public void library_search_finds_and_a_tap_chooses() throws Exception {
    LibraryActivity a = open(Robolectric.buildActivity(LibraryActivity.class, on(LibraryActivity.class, "island1"))).get(); assertFalse("niente isola nell'isola", texts(a).contains("Isola")); assertNull(tag(a, "recipe-actions-unlocked"));
    edit(a.getWindow().getDecorView()).setText("torcia"); idle(300); assertNotNull(texts(a).toString(), tag(a, "recipe-actions-torch")); tag(a, "recipe-actions-torch").performClick(); idle(200);
    assertTrue(a.isFinishing()); assertEquals("snapkey:torch", Prefs.step(app, "island1", 1).value); assertEquals(1, Island.count(app));
  }
  @Test public void library_app_opens_a_drawer_with_its_shortcuts() throws Exception {
    LibraryActivity a = open(Robolectric.buildActivity(LibraryActivity.class, on(LibraryActivity.class, "triple"))).get(); int seen = 0;
    for (Recipes.App one : Recipes.load(app)) { View row = tag(a, "app-" + one.id); if (row == null) continue; row.performClick(); idle(300); assertTrue(one.id, inDrawer().contains(one.recipes.get(0).title)); seen++; if (seen > 5) break; } assertTrue(seen > 5);
  }

  @Test public void key_page_shows_presses_and_opens_nothing() throws Exception {
    allTargets(); start(); idle(2000); ActivityController<KeyActivity> c = open(Robolectric.buildActivity(KeyActivity.class)); KeyActivity a = c.get(); assertTrue(texts(a).toString(), texts(a).containsAll(Arrays.asList("Volume su", "Volume giù", "Premilo per provarlo")));
    long t = SystemClock.uptimeMillis(); feed(plus("ACTION_DOWN", t, t, 0)); idle(20); assertTrue(texts(a).toString(), texts(a).contains("Premuto…")); idle(1180); feed(plus("ACTION_DOWN", t + 900, t, 1)); feed(plus("ACTION_UP", t + 1200, t, 0)); feed(plus("ACTION_UP", t + 1200, t, 0)); idle(20);
    assertTrue(texts(a).toString(), texts(a).contains("Funziona: tenuto 1,2 s")); assertFalse(texts(a).toString(), texts(a).toString().contains("solo quando lo lasci"));
    t = SystemClock.uptimeMillis(); feed(plus("ACTION_UP", t, t - 400, 0).replace(KEY, "KEYCODE_VOLUME_UP")); idle(20); assertTrue(texts(a).toString(), texts(a).contains("Funziona: tenuto 0,4 s"));
    feed(plus("ACTION_DOWN", t, t, 0).replace(KEY, "KEYCODE_F13")); idle(20); assertTrue("un tasto nuovo compare da solo", texts(a).contains("F13")); assertEquals("niente si apre", Arrays.asList(), gestures());
    tag(a, "key-KEYCODE_VOLUME_UP").performClick(); idle(50); assertEquals("KEYCODE_VOLUME_UP", Prefs.pattern(app)); assertTrue(texts(a).toString(), texts(a).toString().contains("anche l'azione normale")); assertTrue(texts(a).toString(), texts(a).toString().contains("solo quando lo lasci"));
    c.pause(); assertNull(ListenService.tester); idle(1500); sc.destroy(); start(); idle(2000); t = SystemClock.uptimeMillis(); feed(plus("ACTION_UP", t, t - 80, 0).replace(KEY, "KEYCODE_VOLUME_UP")); idle(1500); assertEquals(Arrays.asList("single"), gestures()); assertTrue(Diagnostic.text(app).contains("KEYLOG_PhoneWindowManagerExtImpl"));
  }
  @Test public void key_page_changes_nothing_by_itself() throws Exception {
    app.getSharedPreferences("settings", 0).edit().putString("pattern", "side_key").putString("loose", "side_key").apply(); allTargets(); start(); idle(2000); ActivityController<KeyActivity> c = open(Robolectric.buildActivity(KeyActivity.class));
    tag(c.get(), "key-side_key").performClick(); idle(50); assertTrue("il tasto gia scelto resta valido", Keys.isLoose(app, "side_key")); c.close();
    Prefs.pause(app); ListenService.running = false; Shadows.shadowOf(app).clearStartedServices(); c = open(Robolectric.buildActivity(KeyActivity.class)); assertNotNull("prova il tasto anche da fermo", Shadows.shadowOf(app).getNextStartedService()); c.get().finish(); c.pause().stop().destroy(); assertTrue("resta fermo", Prefs.paused(app)); assertNotNull("e poi si ferma", Shadows.shadowOf(app).getNextStoppedService());
  }

  @Test public void settings_switches_theme_and_copy() throws Exception {
    allTargets(); island(3); SettingsActivity a = open(Robolectric.buildActivity(SettingsActivity.class)).get(); assertFalse(Prefs.buzz(app, "triple")); press(tag(a, "buzz_title"), "Tripla"); assertTrue(Prefs.buzz(app, "triple")); assertFalse(Prefs.buzz(app, "single")); assertTrue(Prefs.unlockFirst(app, "long")); press(tag(a, "unlock_title"), "Lunga"); assertFalse(Prefs.unlockFirst(app, "long"));
    String copy = Backup.write(app); assertFalse("niente di questo telefono", copy.contains("native_off") || copy.contains("active")); press(tag(a, "theme"), "Scuro"); again(); assertEquals("night", Home.theme(app)); set("single", "snapkey:torch"); Prefs.buzz(app, "triple", false); Island.remove(app, 0); a.restore(copy); idle(100); ((AlertDialog) ShadowDialog.getLatestDialog()).getButton(AlertDialog.BUTTON_POSITIVE).performClick(); again();
    assertEquals(copy, Backup.write(app)); assertEquals(3, Island.count(app)); assertEquals("https://example.com/1", Island.at(app, 0).get(0).value); assertTrue(Prefs.buzz(app, "triple"));
    for (String bad : new String[]{"", "{}", "ciao", "{\"snapkey_backup\":1,\"settings\":{\"native_off\":true}}", "{\"snapkey_backup\":1,\"settings\":3}", "{\"snapkey_backup\":9,\"settings\":{\"theme\":\"day\"}}"}) { assertNull(bad, Backup.parse(bad)); a.restore(bad); idle(50); assertEquals("nulla cambia", copy, Backup.write(app)); }
  }

  /** The simulator cannot build a page again on its own. */
  void again() { try { idle(300); } catch (NullPointerException simulator) { } }

  // ==== 2.0: the island
  IslandActivity out(int count) { island(count); return out(); }
  IslandActivity out() { IslandActivity a = open(Robolectric.buildActivity(IslandActivity.class)).get(); play(900); return a; }
  static List<IslandCard.Item> items(View v, List<IslandCard.Item> out) { if (v instanceof IslandCard.Item) out.add((IslandCard.Item) v); else if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) items(((ViewGroup) v).getChildAt(i), out); return out; }
  void fits() throws Exception {
    float dp = app.getResources().getDisplayMetrics().density;
    for (int n = 1; n <= 8; n++) { IslandActivity a = out(n); View root = a.getWindow().getDecorView(); List<IslandCard.Item> all = items(root, new ArrayList<>()); assertEquals(n, all.size()); List<android.graphics.Rect> done = new ArrayList<>();
      for (IslandCard.Item one : all) { int[] at = new int[2]; one.getLocationInWindow(at); android.graphics.Rect r = new android.graphics.Rect(at[0], at[1], at[0] + one.getWidth(), at[1] + one.getHeight()); String where = n + ": " + r + " in " + root.getWidth() + "x" + root.getHeight();
        assertTrue(where, r.left >= 0 && r.top >= 0 && r.right <= root.getWidth() && r.bottom <= root.getHeight()); assertTrue("troppo piccolo " + where, r.width() >= 48 * dp - 1 && r.height() >= 48 * dp - 1); assertEquals(1f, one.getAlpha(), .01f); assertEquals(1f, one.getScaleX(), .01f); for (android.graphics.Rect o : done) assertFalse("si toccano " + where, android.graphics.Rect.intersects(o, r)); done.add(r); }
      a.finish(); }
  }
  @Test @Config(sdk = 34, qualifiers = "it-w412dp-h915dp-xhdpi") public void island_fits_phone() throws Exception { fits(); }
  @Test @Config(sdk = 34, qualifiers = "it-w320dp-h568dp-xhdpi") public void island_fits_small_phone() throws Exception { fits(); }
  @Test @Config(sdk = 34, qualifiers = "it-w915dp-h412dp-land-xhdpi") public void island_fits_sideways() throws Exception { fits(); }
  @Test @Config(sdk = 34, qualifiers = "it-w360dp-h780dp-xhdpi") public void island_fits_large_font() throws Exception { RuntimeEnvironment.setFontScale(1.5f); fits(); }
  @Test public void island_key_opens_runs_one_and_closes() throws Exception {
    set("long", Island.LINK); island(5); start(); idle(2000); long t = SystemClock.uptimeMillis(); forget(); feed(plus("ACTION_DOWN", t, t, 0)); idle(560);
    Intent i = Shadows.shadowOf(app).getNextStartedActivity(); assertNotNull("si apre tenendo premuto", i); assertEquals(IslandActivity.class.getName(), i.getComponent().getClassName()); feed(plus("ACTION_UP", t + 700, t, 0)); assertEquals(Arrays.asList("long"), gestures());
    IslandActivity a = out(); items(a.getWindow().getDecorView(), new ArrayList<>()).get(1).performClick(); play(500); assertTrue(a.isFinishing()); assertEquals("https://example.com/2", Shadows.shadowOf(app).getNextStartedActivity().getDataString()); idle(1000);
    a = out(); forget(); t = SystemClock.uptimeMillis(); feed(plus("ACTION_DOWN", t, t, 0)); idle(560); play(500); assertTrue("il tasto la richiude", a.isFinishing()); assertNull(Shadows.shadowOf(app).getNextStartedActivity());
  }
  @Test public void island_opens_over_the_lock_screen_too() throws Exception {
    Shadows.shadowOf(app.getSystemService(KeyguardManager.class)).setKeyguardLocked(true); set("single", Island.LINK); island(2); forget(); assertNull(History.run(app, "single", true)); assertEquals(".IslandActivity", next());
  }
  @Test public void island_touch_outside_and_a_push_up_close_it() throws Exception {
    for (int way = 0; way < 2; way++) { IslandActivity a = out(4); long t = SystemClock.uptimeMillis(); float x = 200, y = way == 0 ? a.getWindow().getAttributes().height + 60 : 100;
      a.dispatchTouchEvent(MotionEvent.obtain(t, t, MotionEvent.ACTION_DOWN, x, y, 0)); if (way == 1) a.dispatchTouchEvent(MotionEvent.obtain(t, t + 40, MotionEvent.ACTION_MOVE, x, y - 90, 0)); a.dispatchTouchEvent(MotionEvent.obtain(t, t + 60, MotionEvent.ACTION_UP, x, way == 1 ? y - 90 : y, 0)); play(500); assertTrue("modo " + way + " " + a.getWindow().getDecorView().getWidth() + "x" + a.getWindow().getDecorView().getHeight(), a.isFinishing()); }
  }
  @Test public void island_waits_only_over_the_lock_screen() throws Exception {
    IslandActivity a = out(3); idle(9000); assertFalse(a.isFinishing()); a.finish(); Shadows.shadowOf(app.getSystemService(KeyguardManager.class)).setKeyguardLocked(true); a = out(3); idle(4000); assertFalse(a.isFinishing()); idle(2500); play(600); assertTrue(a.isFinishing());
  }
  @Test public void island_app_over_the_lock_screen_waits_for_the_unlock() throws Exception {
    Shadows.shadowOf(app.getSystemService(KeyguardManager.class)).setKeyguardLocked(true); IslandActivity a = out(2); forget(); items(a.getWindow().getDecorView(), new ArrayList<>()).get(0).performClick(); play(500); assertEquals(".UnlockActivity", next()); assertTrue(a.isFinishing());
    a = out(); forget(); pressed(a, "Modifica"); assertEquals(".UnlockActivity", next());
  }
  @Test public void island_failure_is_told_on_the_island() throws Exception {
    set("island1", "snapkey:torch"); app.getSharedPreferences("settings", 0).edit().putInt("island_size", 1).apply(); IslandActivity a = out(); items(a.getWindow().getDecorView(), new ArrayList<>()).get(0).performClick(); idle(300); assertFalse("resta aperta", a.isFinishing()); assertTrue(texts(a).toString(), texts(a).contains("Questo telefono non ha la torcia"));
  }
  @Test public void island_empty_shows_the_way_to_fill_it() throws Exception { IslandActivity a = out(0); forget(); pressed(a, "Aggiungi"); assertTrue(String.valueOf(Shadows.shadowOf(app).getNextStartedActivity().getComponent()).contains("IslandPageActivity")); }
  @Test public void island_page_adds_moves_removes_and_opens_with() throws Exception {
    set("double", "snapkey:next"); start(); IslandPageActivity a = open(Robolectric.buildActivity(IslandPageActivity.class)).get(); assertTrue(texts(a).toString(), texts(a).toString().contains("0 di 8")); assertFalse(texts(a).contains("Prova"));
    pressed(a, "Aggiungi"); assertFalse(inDrawer().contains("Isola")); press(drawer(), "Scorciatoie"); idle(300); Intent asked = Shadows.shadowOf(a).getNextStartedActivityForResult().intent; assertEquals("island1", asked.getStringExtra("gesture"));
    island(3); a.refresh(); assertTrue(texts(a).toString().contains("3 di 8")); Island.move(app, 2, 0); assertEquals("https://example.com/3", Island.at(app, 0).get(0).value); a.refresh(); named(tag(a, "item-1"), "Rimuovi: " + Island.at(app, 1).get(0).label(a)).performClick(); idle(100); assertEquals(2, Island.count(app)); assertEquals("https://example.com/2", Island.at(app, 1).get(0).value); assertTrue(Island.at(app, 2).isEmpty());
    press(tag(a, "opens"), "Tripla"); idle(50); assertTrue(Island.opensWith(app, "triple")); press(tag(a, "opens"), "Tripla"); idle(50); assertFalse(Island.opensWith(app, "triple"));
    press(tag(a, "opens"), "Doppia"); idle(50); assertFalse("prima chiede", Island.opensWith(app, "double")); ((AlertDialog) ShadowDialog.getLatestDialog()).getButton(AlertDialog.BUTTON_POSITIVE).performClick(); idle(50); assertTrue(Island.opensWith(app, "double"));
    Prefs.setChain(app, "double", Arrays.asList(new Prefs.Step(false, "snapkey:torch"), new Prefs.Step(false, Island.LINK))); a.refresh(); press(tag(a, "opens"), "Doppia"); idle(50); assertEquals(1, Prefs.chain(app, "double").size()); assertEquals("snapkey:torch", Prefs.step(app, "double", 1).value);
  }
  @Test public void island_of_1_4_is_kept_without_holes() throws Exception {
    SharedPreferences p = app.getSharedPreferences("settings", 0); set("island1", "https://example.com/a"); set("island3", "https://example.com/b"); set("island7", "https://example.com/nascosta"); p.edit().putInt("bubbles", 6).putBoolean("bubbles_left", true).apply();
    assertEquals(2, Island.count(app)); assertEquals("https://example.com/b", Island.at(app, 1).get(0).value); assertTrue(Island.at(app, 2).isEmpty()); assertTrue(Island.at(app, 6).isEmpty()); assertFalse(p.contains("bubbles"));
  }
  @Test public void island_is_a_card_below_the_bar_and_its_words_can_be_read() throws Exception {
    for (String theme : new String[]{"day", "night"}) { app.getSharedPreferences("settings", 0).edit().putString("theme", theme).commit(); IslandActivity a = out(4); WindowManager.LayoutParams p = a.getWindow().getAttributes(); float dp = a.getResources().getDisplayMetrics().density;
      assertTrue("sotto la barra " + p.y / dp, p.y >= 28 * dp); assertEquals("solo la scheda", android.view.Gravity.TOP, p.gravity & android.view.Gravity.VERTICAL_GRAVITY_MASK); assertTrue(p.width > 200 * dp && p.width <= a.getResources().getDisplayMetrics().widthPixels - 30 * dp); assertTrue("alta " + p.height / dp, p.height > 100 * dp && p.height < 240 * dp); assertEquals("il resto resta com'e'", 0, p.flags & (WindowManager.LayoutParams.FLAG_DIM_BEHIND | WindowManager.LayoutParams.FLAG_BLUR_BEHIND));
      for (boolean blur : new boolean[]{true, false}) for (int glass : IslandCard.glass(blur)) for (int c : new int[]{IslandCard.NAME, IslandCard.QUIET, IslandCard.ON, IslandCard.WRONG}) assertTrue(blur + " su bianco " + contrast(c, over(0xFFFFFFFF, glass)), contrast(c, over(0xFFFFFFFF, glass)) >= 4.5);
      for (String x : new String[]{"torch", "dnd", "next", "volume", "ring", "silent", "island"}) assertTrue(x, contrast(0xFFFFFFFF, IslandCard.color("snapkey:" + x)) >= 3); a.finish(); }
  }
  @Test public void island_opens_at_once_even_for_who_had_chosen_the_capsule() throws Exception {
    island(5); NotificationManager nm = app.getSystemService(NotificationManager.class); nm.createNotificationChannel(new NotificationChannel("capsule", "Isola", NotificationManager.IMPORTANCE_LOW)); nm.notify(6, new Notification.Builder(app, "capsule").setSmallIcon(R.drawable.ic_tile).build());
    app.getSharedPreferences("settings", 0).edit().putBoolean("island_system", true).commit(); org.robolectric.util.ReflectionHelpers.setStaticField(IslandActivity.class, "open", new java.lang.ref.WeakReference<IslandActivity>(null)); forget(); Island.open(app); Intent i = Shadows.shadowOf(app).getNextStartedActivity(); assertNotNull("subito, senza capsula", i); assertEquals(IslandActivity.class.getName(), i.getComponent().getClassName());
    new BootReceiver().onReceive(app, new Intent(Intent.ACTION_MY_PACKAGE_REPLACED)); assertNull(Shadows.shadowOf(nm).getNotification(6)); assertNull(nm.getNotificationChannel("capsule")); assertFalse(app.getSharedPreferences("settings", 0).contains("island_system"));
    assertFalse("una copia vecchia non la riporta", Backup.parse("{\"snapkey_backup\":1,\"settings\":{\"island_system\":true,\"lang\":\"it\"}}").containsKey("island_system"));
  }

  // ==== 2.0: the engine
  @Test public void lock_links_wait_camera_and_timer_do_not() throws Exception {
    Shadows.shadowOf(app.getSystemService(KeyguardManager.class)).setKeyguardLocked(true); start(); forget(); String[][] cases = {{"https://example.com", ".UnlockActivity"}, {"tel:123", ".UnlockActivity"}, {"intent:#Intent;action=android.settings.WIFI_SETTINGS;end", ".UnlockActivity"}, {"intent:#Intent;action=android.media.action.STILL_IMAGE_CAMERA;end", ".CameraActivity"}, {"intent:#Intent;action=android.intent.action.SET_TIMER;end", "android.intent.action.SET_TIMER"}};
    long t = 1_000_000; for (String[] one : cases) { set("single", one[0]); feed(ev(t, t + 80, 1_000_000)); idle(900); assertEquals(one[0], one[1], next()); t += 10_000; forget(); }
    Prefs.unlockFirst(app, "single", false); set("single", "https://example.com"); feed(ev(t, t + 80, 1_000_000)); idle(900); assertEquals(Intent.ACTION_VIEW, next());
    CameraActivity c = open(Robolectric.buildActivity(CameraActivity.class)).get(); idle(1500); assertEquals("android.media.action.STILL_IMAGE_CAMERA_SECURE", next()); assertTrue(c.isFinishing());
  }
  @Test public void engine_started_by_android_alone_warns_and_stops() throws Exception {
    allTargets(); Prefs.active(app, true); ServiceController<ListenService> c = Robolectric.buildService(ListenService.class).create(); int how = c.get().onStartCommand(null, 0, 1); idle(200); assertEquals(Service.START_NOT_STICKY, how); assertNotNull("lo dice", Shadows.shadowOf(app.getSystemService(NotificationManager.class)).getNotification(2)); assertTrue(Shadows.shadowOf(c.get()).isStoppedBySelf()); c.destroy(); assertFalse(ListenService.works());
  }
  @Test public void boot_is_quiet_when_nothing_was_on() throws Exception {
    NotificationManager m = app.getSystemService(NotificationManager.class); allTargets(); new BootReceiver().onReceive(app, new Intent(Intent.ACTION_BOOT_COMPLETED)); assertNull(Shadows.shadowOf(m).getNotification(2)); Prefs.active(app, true); Prefs.pause(app); Prefs.active(app, false); new BootReceiver().onReceive(app, new Intent(Intent.ACTION_BOOT_COMPLETED)); assertNull(Shadows.shadowOf(m).getNotification(2));
    Prefs.active(app, true); new BootReceiver().onReceive(app, new Intent("altro")); assertNull(Shadows.shadowOf(m).getNotification(2)); new BootReceiver().onReceive(app, new Intent(Intent.ACTION_MY_PACKAGE_REPLACED)); assertNotNull(Shadows.shadowOf(m).getNotification(2)); assertNull("con le notifiche non apre da solo", Shadows.shadowOf(app).getNextStartedActivity());
  }
  @Test public void finder_stops_by_itself() throws Exception { FinderActivity f = open(Robolectric.buildActivity(FinderActivity.class)).get(); pressed(f, "Avvia la registrazione"); assertTrue(texts(f).toString(), texts(f).contains("Interrompi la registrazione")); idle(121_000); assertFalse(texts(f).toString(), texts(f).contains("Interrompi la registrazione")); }
  @Test public void report_page_lists_and_forgets() throws Exception {
    allTargets(); start(); idle(2000); long t = SystemClock.uptimeMillis(); feed(plus("ACTION_UP", t, t - 80, 0)); idle(2000); ReportActivity a = open(Robolectric.buildActivity(ReportActivity.class)).get(); assertTrue(texts(a).toString(), texts(a).contains("Riproduci o pausa")); pressed(a, "Svuota l'elenco"); assertTrue(History.list(app).isEmpty()); assertFalse(texts(a).contains("Riproduci o pausa"));
    String d = Diagnostic.text(app); assertFalse(d, d.contains("example.com")); assertTrue(d.contains("2.0"));
  }

  // ==== 2.0: large letters are not cut
  @Test @Config(sdk = 34, qualifiers = "it-w360dp-h780dp-xhdpi") public void pages_large_font_is_not_cut() throws Exception { large(1.3f); }
  @Test @Config(sdk = 34, qualifiers = "de-w360dp-h780dp-xhdpi") public void pages_larger_font_in_german_is_not_cut() throws Exception { Lang.set(app, "de"); large(1.7f); }
  void large(float scale) throws Exception { allTargets(); set("double", Island.LINK); island(6); start(); RuntimeEnvironment.setFontScale(scale); for (Class<? extends Activity> c : PAGES) { if (c == SetupActivity.class) continue; ActivityController<? extends Activity> k = open(Robolectric.buildActivity(c, on(c, "long"))); settleShort(); try { whole((ViewGroup) k.get().getWindow().getDecorView()); } catch (AssertionError e) { throw new AssertionError(c.getSimpleName() + " " + e.getMessage(), e); } k.close(); } }
  void settleShort() throws Exception { for (int i = 0; i < 4; i++) { Thread.sleep(20); idle(200); } }

  // ==== found by the review of 2.0
  @Test public void v2_finder_ignores_lines_without_words() throws Exception { finder("I/System.out(10234: 4321): ", "D/KeyguardX( 1000: 77): ", "D/KeyguardX( 1000: 77)"); }
  @Test public void v2_silence_question_closed_with_back_leaves_the_page_alive() throws Exception {
    LibraryActivity a = open(Robolectric.buildActivity(LibraryActivity.class, new Intent().putExtra("gesture", "double").putExtra("place", 1))).get(); tag(a, "recipe-actions-dnd").performClick(); idle(50);
    Dialog d = ShadowDialog.getLatestDialog(); assertNotNull(d); d.cancel(); idle(50); assertFalse(a.isFinishing()); assertFalse(Prefs.hasTarget(app, "double"));
    tag(a, "recipe-actions-volume").performClick(); idle(50); assertTrue(a.isFinishing()); assertEquals("snapkey:volume", Prefs.chain(app, "double").get(0).value);
  }
  @Test public void v2_key_page_stops_what_it_started_however_it_is_left() throws Exception {
    allTargets(); Prefs.pause(app); ActivityController<KeyActivity> c = open(Robolectric.buildActivity(KeyActivity.class)); assertNotNull(Shadows.shadowOf(app).getNextStartedService());
    c.pause().stop(); assertNotNull("si ferma anche con Home", Shadows.shadowOf(app).getNextStoppedService()); assertTrue(Prefs.paused(app));
  }
  @Test public void v2_another_key_keeps_the_log_already_given() throws Exception {
    allTargets(); start(); Prefs.active(app, true); ActivityController<KeyActivity> c = open(Robolectric.buildActivity(KeyActivity.class)); tag(c.get(), "key-KEYCODE_VOLUME_UP").performClick(); idle(1200);
    assertEquals("KEYCODE_VOLUME_UP", Prefs.pattern(app)); assertNull("niente riavvio", Shadows.shadowOf(app).getNextStoppedService()); assertNull(Shadows.shadowOf(app).getNextStartedService());
  }
  @Test public void v2_finder_does_not_switch_on_what_was_stopped_by_hand() throws Exception {
    allTargets(); Prefs.pause(app); start(); pick(finder("D/GpioKeys( 1000: 77): side_key down 1234"), "side_key down"); idle(1200); assertEquals("side_key down", Prefs.pattern(app)); assertTrue(Prefs.paused(app)); assertFalse(Prefs.active(app));
  }
  @Test public void v2_any_page_brings_a_dead_listener_back() throws Exception {
    allTargets(); Prefs.active(app, true); open(Robolectric.buildActivity(PressActivity.class, new Intent().putExtra("gesture", "single"))); assertNotNull(Shadows.shadowOf(app).getNextStartedService());
    Prefs.pause(app); open(Robolectric.buildActivity(SettingsActivity.class)); assertNull("fermato a mano resta fermo", Shadows.shadowOf(app).getNextStartedService());
  }
  @Test public void v2_restart_by_android_spares_a_newer_start() throws Exception {
    allTargets(); Prefs.active(app, true); sc = Robolectric.buildService(ListenService.class).create(); svc = sc.get(); assertEquals(Service.START_NOT_STICKY, svc.onStartCommand(null, 0, 7)); assertEquals(7, Shadows.shadowOf(svc).getStopSelfResultId());
  }
  @Test public void v2_no_alarm_while_android_asks_over_the_page() throws Exception {
    allTargets(); NotificationManager n = app.getSystemService(NotificationManager.class); ActivityController<PressActivity> c = open(Robolectric.buildActivity(PressActivity.class, new Intent().putExtra("gesture", "single"))); start(); c.pause(); idle(25_000);
    assertNull("la domanda e ancora aperta", Shadows.shadowOf(n).getNotification(2)); c.stop(); idle(25_000); assertNotNull("andati via lo dice", Shadows.shadowOf(n).getNotification(2));
  }
  @Test public void v2_report_names_a_listener_that_is_off() throws Exception {
    allTargets(); Prefs.nativeKeyOff(app, true); Prefs.pause(app); ReportActivity a = open(Robolectric.buildActivity(ReportActivity.class)).get(); assertTrue(texts(a).toString(), texts(a).contains("Fermo")); assertFalse(texts(a).toString(), texts(a).contains("Tutto a posto"));
  }
  @Test public void v2_what_was_typed_survives_a_new_page() throws Exception {
    Recipes.Recipe r = null; for (Recipes.App one : Recipes.load(app)) for (Recipes.Recipe x : one.recipes) if (r == null && !x.vars.isEmpty()) r = x; Intent i = new Intent().putExtra("recipe", r.id).putExtra("gesture", "single");
    ActivityController<RecipeActivity> c = open(Robolectric.buildActivity(RecipeActivity.class, i)); edit(c.get().getWindow().getDecorView()).setText("300"); Bundle b = new Bundle(); c.pause().stop().saveInstanceState(b).destroy();
    ActivityController<RecipeActivity> d = Robolectric.buildActivity(RecipeActivity.class, i); d.create(b).start().restoreInstanceState(b).postCreate(b).resume().visible(); idle(50); assertEquals("300", edit(d.get().getWindow().getDecorView()).getText().toString());
  }
  @Test public void v2_reason_that_says_tap_can_be_tapped() throws Exception {
    set("single", "snapkey:dnd"); String wrong = History.run(Lang.wrap(app), "single", true); assertNotNull(wrong); PressActivity a = open(Robolectric.buildActivity(PressActivity.class, new Intent().putExtra("gesture", "single"))).get(); forget();
    View v = null; for (String t : texts(a)) if (t.contains(wrong)) v = find(a.getWindow().getDecorView(), t); assertNotNull(texts(a).toString(), v); assertTrue("si tocca: " + wrong + " / " + texts(a), v.performClick()); assertEquals("android.settings.NOTIFICATION_POLICY_ACCESS_SETTINGS", next());
  }
  @Test public void v2_island_press_while_it_closes_brings_it_back() throws Exception {
    IslandActivity a = out(3); set("single", Island.LINK); forget(); assertTrue(IslandActivity.putAway()); assertTrue(IslandActivity.closing()); Island.open(app); assertNull("non mentre si chiude", next()); play(600); assertTrue(a.isFinishing()); assertEquals(".IslandActivity", next());
  }
  @Test public void v2_press_that_opens_the_island_leads_to_its_page() throws Exception {
    set("long", Island.LINK); PressActivity a = open(Robolectric.buildActivity(PressActivity.class, new Intent().putExtra("gesture", "long"))).get(); forget(); press(a.getWindow().getDecorView(), "Isola"); assertEquals(".IslandPageActivity", next());
  }
}
