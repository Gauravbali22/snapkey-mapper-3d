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
    Prefs.nativeKeyOff(app, true); Lang.set(app, "it");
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
  @Test public void keep_every_screen_opens_in_every_language() {
    for (String[] l : Lang.ALL) { Lang.set(app, l[0]);
      for (Class<? extends Activity> c : Arrays.asList(MainActivity.class, LibraryActivity.class, SetupActivity.class, FinderActivity.class, ReportActivity.class, HistoryActivity.class, AppPickerActivity.class)) { ActivityController<? extends Activity> k = open(Robolectric.buildActivity(c)); assertTrue(c + l[0], texts(k.get()).size() > 1); k.close(); }
      for (Recipes.App a : Recipes.load(app)) for (Recipes.Recipe r : a.recipes) { ActivityController<RecipeActivity> k = open(Robolectric.buildActivity(RecipeActivity.class, new Intent().putExtra("recipe", r.id))); assertTrue(r.id, texts(k.get()).contains(r.title)); k.close(); }
    }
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
  @Test public void fix1_no_log_access_is_reported() throws Exception {
    allTargets(); start(); MainActivity a = main(); idle(12000); a.onWindowFocusChanged(true);
    assertFalse("dice ancora In ascolto: " + texts(a), texts(a).contains("In ascolto: premi il tasto"));
  }
  @Test public void fix1b_real_log_through_logcat_process() throws Exception {
    allTargets(); start(); MainActivity a = main();
    Files.write(log, ("I/Foo( 1000: 1): hello\n" + ev(1_000_000, 1_000_080, 1_000_000) + "\n").getBytes());
    for (int i = 0; i < 40 && gestures().isEmpty(); i++) { Thread.sleep(100); idle(100); } idle(900);
    assertEquals(Arrays.asList("single"), gestures()); idle(12000); a.onWindowFocusChanged(true);
    assertTrue(texts(a).toString(), texts(a).contains("In ascolto: premi il tasto"));
  }
  FinderActivity finder(String... lines) throws Exception {
    FinderActivity f = open(Robolectric.buildActivity(FinderActivity.class)).get();
    Field c = FinderActivity.class.getDeclaredField("captured"); c.setAccessible(true); ((List<String>) c.get(f)).addAll(Arrays.asList(lines)); return f;
  }
  void pick(FinderActivity f, String p) throws Exception { Method m = FinderActivity.class.getDeclaredMethod("pick", String.class); m.setAccessible(true); m.invoke(f, p); idle(0); }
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
  @Test public void fix5_link_waits_for_unlock() throws Exception {
    Shadows.shadowOf(app.getSystemService(KeyguardManager.class)).setKeyguardLocked(true); start(); Shadows.shadowOf(app).clearNextStartedActivities();
    set("single", "https://example.com"); feed(ev(1_000_000, 1_000_080, 1_000_000)); idle(800);
    assertEquals(UnlockActivity.class.getName(), Shadows.shadowOf(app).getNextStartedActivity().getComponent().getClassName());
    set("single", "intent:#Intent;action=android.media.action.STILL_IMAGE_CAMERA;end"); feed(ev(1_009_000, 1_009_080, 1_000_000)); idle(800);
    assertEquals("android.media.action.STILL_IMAGE_CAMERA", Shadows.shadowOf(app).getNextStartedActivity().getAction());
    Prefs.unlockFirst(app, "single", false); set("single", "https://example.com"); feed(ev(1_019_000, 1_019_080, 1_000_000)); idle(800);
    assertEquals(Intent.ACTION_VIEW, Shadows.shadowOf(app).getNextStartedActivity().getAction());
  }
  @Test public void fix6_stop_and_start_button() {
    allTargets(); start(); MainActivity a = main(); TextView b = find(a.getWindow().getDecorView(), "Interrompi l'ascolto"); assertNotNull("manca il pulsante", b); assertEquals(View.VISIBLE, b.getVisibility());
    b.performClick(); assertTrue(Prefs.paused(app)); sc.destroy(); sc = null; idle(400); a.onWindowFocusChanged(true);
    assertTrue(texts(a).toString(), texts(a).contains("Avvia l'ascolto")); assertTrue(texts(a).contains("L'ascolto è disattivato"));
    Shadows.shadowOf(app).clearStartedServices(); b.performClick(); assertFalse(Prefs.paused(app)); assertEquals(ListenService.class.getName(), Shadows.shadowOf(app).getNextStartedService().getComponent().getClassName());
  }
  @Test public void fix7_stopped_state() { allTargets(); MainActivity a = main(); ListenService.running = false; a.onWindowFocusChanged(true); assertFalse(texts(a).toString(), texts(a).contains("Scegli cosa apre il tasto")); }
  @Test public void fix8_empty_pattern_falls_back() throws Exception { Prefs.save(app, "", "  "); set("single", "snapkey:next"); assertEquals(KEY, Prefs.pattern(app)); }

  @Test public void new_zero_down_time_is_a_short_press() throws Exception { allTargets(); start(); feed(ev(0, 1_000_080, 1_000_000)); idle(800); assertEquals(Arrays.asList("single"), gestures()); }
  @Test public void new_dnd_and_volume() {
    NotificationManager n = app.getSystemService(NotificationManager.class); set("single", "snapkey:dnd");
    assertNotNull("senza accesso deve dirlo", History.run(app, "single", true));
    Shadows.shadowOf(n).setNotificationPolicyAccessGranted(true); int before = n.getCurrentInterruptionFilter(); n.setInterruptionFilter(1);
    assertNull(History.run(app, "single", true)); assertEquals(2, n.getCurrentInterruptionFilter()); assertNull(History.run(app, "single", true)); assertEquals(1, n.getCurrentInterruptionFilter());
    set("single", "snapkey:volume"); assertNull(History.run(app, "single", true)); assertTrue(Actions.known("snapkey:dnd")); assertFalse(Actions.known("snapkey:nope"));
    assertEquals("Mostra il volume", Recipes.find(app, "actions-volume").title);
  }
  @Test public void new_restart_button_when_denied() {
    allTargets(); start(); MainActivity a = main(); idle(12000); a.onWindowFocusChanged(true);
    TextView b = (TextView) a.getWindow().getDecorView().findViewWithTag("power"); assertNotNull(b); assertEquals("Riavvia l'ascolto", b.getContentDescription().toString());
    Shadows.shadowOf(app).clearStartedServices(); b.performClick(); idle(600); assertFalse(Prefs.paused(app)); assertNotNull(Shadows.shadowOf(app).getNextStartedService());
  }
  void settle() throws Exception { for (int i = 0; i < 12; i++) { Thread.sleep(40); idle(60); } }
  @Test public void new_app_list_loads_sorted_and_filters() throws Exception {
    ShadowPackageManager pm = Shadows.shadowOf(app.getPackageManager());
    for (String n : new String[]{"Zebra", "alfa", "Mela"}) { ResolveInfo r = new ResolveInfo(); r.activityInfo = new ActivityInfo(); r.activityInfo.packageName = "t." + n; r.activityInfo.name = "A"; r.activityInfo.applicationInfo = new ApplicationInfo(); r.activityInfo.applicationInfo.packageName = "t." + n; r.nonLocalizedLabel = n; pm.addResolveInfoForIntent(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), r); }
    AppPickerActivity a = open(Robolectric.buildActivity(AppPickerActivity.class)).get(); settle();
    ListView l = list(a.getWindow().getDecorView()); assertEquals(3, l.getAdapter().getCount());
    assertEquals("alfa", ((TextView) ((ViewGroup) l.getAdapter().getView(0, null, l)).getChildAt(1)).getText().toString());
    EditText e = edit(a.getWindow().getDecorView()); e.setText("MEL"); assertEquals(1, l.getAdapter().getCount());
    Prefs.gesture(app, "single"); l.performItemClick(null, 0, 0); assertEquals("t.Mela", Prefs.step(app, "single", 1).value); assertTrue(a.isFinishing());
  }
  static ListView list(View v) { if (v instanceof ListView) return (ListView) v; if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) { ListView r = list(((ViewGroup) v).getChildAt(i)); if (r != null) return r; } return null; }
  static EditText edit(View v) { if (v instanceof EditText) return (EditText) v; if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) { EditText r = edit(((ViewGroup) v).getChildAt(i)); if (r != null) return r; } return null; }
  @Test public void new_installed_cache_sees_changes() throws Exception {
    assertFalse(Fast.installed(app, "x.y", Collections.<String>emptyList())); PackageInfo p = new PackageInfo(); p.packageName = "x.y"; p.applicationInfo = new ApplicationInfo(); Shadows.shadowOf(app.getPackageManager()).installPackage(p);
    idle(21000); assertTrue(Fast.installed(app, "x.y", Collections.<String>emptyList()));
  }
  @Test public void new_title_scrolls_with_page_and_key_shows_the_state() throws Exception {
    allTargets(); start(); ListenService.access = 1; MainActivity a = main(); settle(); View d = a.getWindow().getDecorView(); TextView title = find(d, "SnapKey Mapper"); assertNotNull(title.getCompoundDrawables()[0]);
    ViewParent p = title.getParent(); boolean inside = false; while (p != null) { inside |= p instanceof ScrollView; p = p.getParent(); } assertTrue("il titolo scorre con la pagina", inside);
    KeyView k = (KeyView) d.findViewWithTag("phone"); assertEquals(KeyView.LISTENING, k.state()); assertFalse("fermo se non succede nulla", k.moving());
    KeyView.poke(); idle(100); assertTrue("si muove con il tasto", k.moving()); for (int i = 0; i < 12; i++) idle(100); assertFalse("poi si ferma da solo", k.moving());
    KeyView.poke(); idle(60); k.onVisibilityAggregated(false); assertFalse("fuori vista e fermo", k.moving());
    ListenService.access = 2; a.onWindowFocusChanged(true); assertEquals(KeyView.BLOCKED, k.state()); ListenService.running = false; a.onWindowFocusChanged(true); assertEquals(KeyView.STOPPED, k.state());
  }

  // ---- found by the independent review
  static ScrollView scroll(View v) { if (v instanceof ScrollView) return (ScrollView) v; if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) { ScrollView r = scroll(((ViewGroup) v).getChildAt(i)); if (r != null) return r; } return null; }
  @Test @Config(sdk = 34, qualifiers = "it-w360dp-h420dp-xhdpi") public void rev_setup_step_change_while_scrolled() throws Exception {
    ShadowSettings.setCanDrawOverlays(false); Shadows.shadowOf(app.getSystemService(PowerManager.class)).setIgnoringBatteryOptimizations(app.getPackageName(), false);
    ActivityController<SetupActivity> c = open(Robolectric.buildActivity(SetupActivity.class)); settle(); ScrollView s = scroll(c.get().getWindow().getDecorView());
    s.scrollTo(0, 100000); idle(100); int before = s.getScrollY(); assertTrue("deve scorrere", before > 0);
    ShadowSettings.setCanDrawOverlays(true); c.pause().resume(); idle(300); assertTrue("passo piu corto: " + before + " -> " + s.getScrollY(), s.getScrollY() < before); assertTrue(texts(c.get()).toString().contains("Passaggio 3"));
  }
  @Test public void rev_stop_survives_rotation_and_theme() {
    allTargets(); Intent tile = new Intent().putExtra("restart", true).putExtra("gesture", "triple");
    ActivityController<MainActivity> c = open(Robolectric.buildActivity(MainActivity.class, new Intent(tile))); assertEquals("triple", Prefs.gesture(app)); assertFalse("il riquadro rapido avvia", Prefs.paused(app)); assertNotNull(Shadows.shadowOf(app).getNextStartedService());
    Prefs.pause(app); Prefs.gesture(app, "long"); Shadows.shadowOf(app).clearStartedServices();
    // What Android does for a rotation or a new theme: same intent, saved state.
    Bundle saved = new Bundle(); c.pause().saveInstanceState(saved).stop().destroy();
    Robolectric.buildActivity(MainActivity.class, new Intent(tile)).create(saved).start().restoreInstanceState(saved).postCreate(saved).resume().visible(); idle(500);
    assertTrue("deve restare fermo", Prefs.paused(app)); assertNull(Shadows.shadowOf(app).getNextStartedService()); assertEquals("long", Prefs.gesture(app));
  }
  @Test public void rev_picked_line_gives_a_pattern_that_fires() throws Exception {
    String dn = "D/GpioKeys( 1000: 77): side_key down 1234"; String p = FinderActivity.suggestion(dn); assertEquals("side_key down", p);
    pick(finder(dn, "D/GpioKeys( 1000: 77): side_key up 1239"), p); set("single", "snapkey:play-pause"); start(); feed(dn); idle(5000); assertEquals(Arrays.asList("single"), gestures());
    assertEquals("keycode=735", FinderActivity.suggestion("D/Input( 1000: 7): dispatch keycode=735 action=1")); assertEquals(KEY, FinderActivity.suggestion(ev(1, 2, 1)));
    assertTrue(Keys.matches("x keycode=73 y", "keycode=73")); assertFalse(Keys.matches("x keycode=735 y", "keycode=73"));
    Prefs.save(app, "", "side_key"); assertTrue("ritoccato a mano resta valido", Keys.isLoose(app, "side_key")); assertFalse(Keys.isLoose(app, KEY));
  }
  @Test @Config(sdk = 34, qualifiers = "it-w360dp-h780dp-xxhdpi") @GraphicsMode(GraphicsMode.Mode.NATIVE) public void rev_title_is_whole_on_a_narrow_phone() throws Exception {
    MainActivity a = main(); settle(); TextView n = find(a.getWindow().getDecorView(), "SnapKey Mapper"); int room = n.getWidth() - n.getCompoundPaddingLeft() - n.getCompoundPaddingRight();
    assertEquals(1, n.getLineCount()); assertTrue(n.getLayout().getLineWidth(0) + " in " + room, n.getLayout().getLineWidth(0) <= room + 1); assertTrue(n.getTextSize() >= 36);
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
    assertTrue(Diagnostic.text(app), Diagnostic.text(app).contains("Press line seen: true"));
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
  @Test public void plus_hold_time_slider_in_the_drawer() throws Exception {
    allTargets(); start(); idle(2000); MainActivity a = main(); View d = a.getWindow().getDecorView(); d.findViewWithTag("tile-single").performClick(); idle(600); assertNull(drawer().findViewWithTag("hold-time")); closeDrawer();
    d.findViewWithTag("tile-long").performClick(); idle(600); View box = drawer().findViewWithTag("hold-time"); assertNotNull(box); assertNotNull(find(drawer(), "Tieni premuto 0,5 secondi"));
    SeekBar bar = bar(box); bar.setProgress(12); idle(50); assertNotNull(find(drawer(), "Tieni premuto 1,5 secondi")); assertEquals(1500, Keys.holdMs(app));
    long t = SystemClock.uptimeMillis(); feed(plus("ACTION_DOWN", t, t, 0)); idle(1200); assertEquals(Arrays.asList(), gestures()); idle(400); assertEquals(Arrays.asList("long"), gestures());
    bar(drawer()).setProgress(0); assertEquals(300, Keys.holdMs(app)); bar(drawer()).setProgress(bar.getMax()); assertEquals(2000, Keys.holdMs(app));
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
  @Test public void key_drawer_shows_presses_and_opens_nothing() throws Exception {
    allTargets(); start(); idle(2000); MainActivity a = main(); Method m = MainActivity.class.getDeclaredMethod("openKey"); m.setAccessible(true); m.invoke(a); idle(600);
    assertTrue(inDrawer().toString(), inDrawer().contains("Volume su")); assertEquals(3, Collections.frequency(inDrawer(), "Premilo per provarlo"));
    long t = SystemClock.uptimeMillis(); feed(plus("ACTION_DOWN", t, t, 0)); idle(20); assertTrue(inDrawer().toString(), inDrawer().contains("Premuto…")); idle(1180); feed(plus("ACTION_DOWN", t + 900, t, 1)); feed(plus("ACTION_UP", t + 1200, t, 0)); feed(plus("ACTION_UP", t + 1200, t, 0)); idle(20);
    assertTrue(inDrawer().toString(), inDrawer().contains("Funziona: tenuto 1,2 s")); assertFalse(inDrawer().toString(), inDrawer().toString().contains("solo quando lo lasci"));
    t = SystemClock.uptimeMillis(); feed(plus("ACTION_UP", t, t - 400, 0).replace(KEY, "KEYCODE_VOLUME_UP")); idle(20); assertTrue(inDrawer().toString(), inDrawer().contains("Funziona: tenuto 0,4 s"));
    feed(plus("ACTION_DOWN", t, t, 0).replace(KEY, "KEYCODE_F13")); idle(20); assertTrue("un tasto nuovo compare da solo", inDrawer().contains("F13")); assertEquals("niente si apre", Arrays.asList(), gestures());
    drawer().findViewWithTag("KEYCODE_VOLUME_UP").performClick(); idle(50); assertEquals("KEYCODE_VOLUME_UP", Prefs.pattern(app)); assertTrue(inDrawer().toString(), inDrawer().toString().contains("anche l'azione normale")); assertTrue(inDrawer().toString(), inDrawer().toString().contains("solo quando lo lasci"));
    closeDrawer(); assertNull(ListenService.tester); idle(1000); t = SystemClock.uptimeMillis(); feed(plus("ACTION_UP", t, t - 80, 0).replace(KEY, "KEYCODE_VOLUME_UP")); idle(1500); assertEquals(Arrays.asList("single"), gestures()); assertTrue(Diagnostic.text(app).contains("KEYLOG_PhoneWindowManagerExtImpl"));
  }

  // ---- 1.4: Snap Island
  void layout(boolean left, float height, int count) throws Exception {
    Island.count(app, count); Island.place(app, left, height); for (int i = 0; i < 8; i++) set(Island.slot(i), "snapkey:play-pause");
    ActivityController<IslandActivity> c = open(Robolectric.buildActivity(IslandActivity.class)); idle(1200); ViewGroup f = (ViewGroup) ((ViewGroup) c.get().findViewById(android.R.id.content)).getChildAt(0);
    String where = (left ? "sinistra " : "destra ") + height + " bolle " + count + " in " + f.getWidth() + "x" + f.getHeight(); float dp = app.getResources().getDisplayMetrics().density; assertEquals(where, count + 1, f.getChildCount());
    for (int i = 0; i < f.getChildCount(); i++) { View v = f.getChildAt(i); float x = v.getLeft() + v.getWidth() / 2f, y = v.getTop() + (i == 0 ? 26 : 31) * dp, r = (i == 0 ? 26 : 31) * dp;
      assertTrue(where + " fuori: " + i + " " + x + "," + y, x - r >= -1 && y - r >= -1 && x + r <= f.getWidth() + 1 && v.getBottom() <= f.getHeight() + 1); assertEquals(where, 1f, v.getAlpha(), .01f); assertEquals(0f, v.getTranslationX(), .5f);
      for (int k = 0; k < i; k++) { View o = f.getChildAt(k); double far = Math.hypot(x - (o.getLeft() + o.getWidth() / 2f), y - (o.getTop() + (k == 0 ? 26 : 31) * dp)); assertTrue(where + " si toccano " + k + "," + i + " " + far / dp, far >= ((k == 0 ? 26 : 31) + 31) * dp); } }
    c.pause().stop().destroy();
  }
  void everywhere() throws Exception { for (boolean l : new boolean[]{true, false}) for (float h : new float[]{.05f, .24f, .5f, .95f}) for (int n = 3; n <= 8; n++) layout(l, h, n); }
  @Test @Config(sdk = 34, qualifiers = "it-w412dp-h915dp-xhdpi") public void island_fits_everywhere() throws Exception { everywhere(); }
  @Test @Config(sdk = 34, qualifiers = "it-w360dp-h640dp-xhdpi") public void island_fits_small_phone() throws Exception { everywhere(); }
  @Test @Config(sdk = 34, qualifiers = "it-w915dp-h412dp-land-xhdpi") public void island_fits_sideways() throws Exception {
    for (int turn : new int[]{Surface.ROTATION_90, Surface.ROTATION_270}) { Shadows.shadowOf(app.getSystemService(WindowManager.class).getDefaultDisplay()).setRotation(turn); everywhere(); }
  }
  @Test public void island_key_opens_bubbles_runs_one_and_closes() throws Exception {
    set("long", Island.LINK); set("island2", "https://example.com/bolla"); Prefs.unlockFirst(app, "island2", false); start(); idle(2000); long t = SystemClock.uptimeMillis(); Shadows.shadowOf(app).clearNextStartedActivities(); feed(plus("ACTION_DOWN", t, t, 0)); idle(560);
    Intent i = Shadows.shadowOf(app).getNextStartedActivity(); assertNotNull("si apre tenendo premuto", i); assertEquals(IslandActivity.class.getName(), i.getComponent().getClassName()); feed(plus("ACTION_UP", t + 700, t, 0));
    IslandActivity a = open(Robolectric.buildActivity(IslandActivity.class, i)).get(); idle(1000); ViewGroup f = (ViewGroup) ((ViewGroup) a.findViewById(android.R.id.content)).getChildAt(0); ((ViewGroup) f.getChildAt(2)).getChildAt(0).performClick(); idle(500);
    assertTrue(a.isFinishing()); Intent ran = Shadows.shadowOf(app).getNextStartedActivity(); assertNotNull("la bolla apre", ran); assertEquals("https://example.com/bolla", ran.getDataString()); assertEquals(Arrays.asList("long"), gestures()); idle(1000);
    a = open(Robolectric.buildActivity(IslandActivity.class, i)).get(); idle(1000); Shadows.shadowOf(app).clearNextStartedActivities(); t = SystemClock.uptimeMillis(); feed(plus("ACTION_DOWN", t, t, 0)); idle(900); assertTrue("il tasto le richiude", a.isFinishing()); assertNull(Shadows.shadowOf(app).getNextStartedActivity());
  }
  @Test public void island_waits_for_unlock_when_asked() throws Exception {
    Shadows.shadowOf(app.getSystemService(KeyguardManager.class)).setKeyguardLocked(true); set("single", Island.LINK); Shadows.shadowOf(app).clearNextStartedActivities(); assertNull(History.run(app, "single", true)); assertEquals(UnlockActivity.class.getName(), Shadows.shadowOf(app).getNextStartedActivity().getComponent().getClassName());
    Prefs.unlockFirst(app, "single", false); assertNull(History.run(app, "single", true)); assertEquals(IslandActivity.class.getName(), Shadows.shadowOf(app).getNextStartedActivity().getComponent().getClassName());
  }
  @Test public void island_is_filled_from_the_drawer() throws Exception {
    Prefs.gesture(app, "double"); set("double", "snapkey:next"); start(); MainActivity a = main(); View d = a.getWindow().getDecorView(); TextView name = find(d, "Snap Island"); assertNotNull(name); ((View) name.getParent()).performClick(); idle(600);
    find(drawer(), "7").performClick(); idle(50); assertEquals(7, Island.count(app)); assertNotNull(drawer().findViewWithTag("bubble-6")); assertNull(drawer().findViewWithTag("bubble-7"));
    View sheet = drawer(); sheet.findViewWithTag("bubble-3").performClick(); idle(100); ListView ways = ((AlertDialog) ShadowDialog.getLatestDialog()).getListView(); assertEquals(3, ways.getCount()); Shadows.shadowOf(a).clearNextStartedActivities(); Shadows.shadowOf(ways).performItemClick(1); idle(100);
    ShadowActivity.IntentForResult got = Shadows.shadowOf(a).getNextStartedActivityForResult(); assertEquals(LibraryActivity.class.getName(), got.intent.getComponent().getClassName()); assertEquals("island4", Prefs.gesture(app));
    LibraryActivity lib = open(Robolectric.buildActivity(LibraryActivity.class)).get(); assertFalse("niente isola nell'isola", texts(lib).contains("Snap Island"));
    Prefs.setChain(app, "island4", Arrays.asList(new Prefs.Step(false, "snapkey:torch"))); Shadows.shadowOf(a).receiveResult(got.intent, Activity.RESULT_OK, new Intent()); idle(100); assertEquals("il gesto di prima torna", "double", Prefs.gesture(app)); assertEquals("snapkey:next", Prefs.step(app, "double", 1).value);
    List<String> l = new ArrayList<>(); walk(sheet, l); assertTrue(l.toString(), l.contains("Torcia sì o no") || l.toString().toLowerCase().contains("torcia"));
    sheet.findViewWithTag("opens-triple").performClick(); idle(50); assertTrue(Island.opensWith(app, "triple")); sheet.findViewWithTag("opens-triple").performClick(); idle(50); assertFalse(Island.opensWith(app, "triple"));
    sheet.findViewWithTag("opens-double").performClick(); idle(50); assertFalse("prima chiede", Island.opensWith(app, "double")); ((AlertDialog) ShadowDialog.getLatestDialog()).getButton(AlertDialog.BUTTON_POSITIVE).performClick(); idle(50); assertTrue(Island.opensWith(app, "double"));
  }
  @Test public void island_is_in_the_library_in_every_language() { for (String[] l : Lang.ALL) { Lang.set(app, l[0]); Recipes.Recipe r = Recipes.find(app, "actions-island"); assertNotNull(l[0], r); assertEquals("Snap Island", r.title); assertEquals(Island.LINK, r.link); } assertTrue(Actions.known(Island.LINK)); }
  @Test public void home_menu_and_drawers_open_in_every_language() throws Exception {
    allTargets(); set("double", Island.LINK);
    for (String[] l : Lang.ALL) { Lang.set(app, l[0]); ActivityController<MainActivity> c = open(Robolectric.buildActivity(MainActivity.class)); for (String m : new String[]{"openMenu", "openGesture", "openIsland", "openKey"}) for (String g : m.equals("openGesture") ? Prefs.GESTURES : new String[]{"single"}) { Prefs.gesture(app, g); Method x = MainActivity.class.getDeclaredMethod(m); x.setAccessible(true); x.invoke(c.get()); idle(30); assertTrue(l[0] + m, inDrawer().size() > 3); ShadowDialog.getLatestDialog().dismiss(); idle(300); } c.close(); }
  }

  // ---- found by the review of 1.4.0
  EditText typed(View v) { if (v instanceof EditText) return (EditText) v; if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) { EditText r = typed(((ViewGroup) v).getChildAt(i)); if (r != null) return r; } return null; }
  void call(MainActivity a, String name) throws Exception { java.lang.reflect.Method m = MainActivity.class.getDeclaredMethod(name); m.setAccessible(true); m.invoke(a); idle(600); }
  void pressed(long hold, long lateBy) throws Exception { long t = SystemClock.uptimeMillis(); idle(lateBy); feed(plus("ACTION_DOWN", t, t, 0)); idle(hold); feed(plus("ACTION_UP", t + hold, t, 0)); }
  @Test public void rev2_link_goes_where_it_was_asked() throws Exception {
    for (int step = 0; step < 2; step++) {
      set("double", "snapkey:torch"); Prefs.gesture(app, "double"); start(); ActivityController<MainActivity> c = open(Robolectric.buildActivity(MainActivity.class));
      if (step == 0) { call(c.get(), "openIsland"); drawer().findViewWithTag("bubble-0").performClick(); idle(100); } else call(c.get(), "addStep");
      Shadows.shadowOf(((AlertDialog) ShadowDialog.getLatestDialog()).getListView()).performItemClick(2); idle(100); AlertDialog d = (AlertDialog) ShadowDialog.getLatestDialog();
      c.pause().stop(); idle(50); c.restart().start().resume(); idle(50); typed(d.getWindow().getDecorView()).setText("https://example.com/x"); d.getButton(AlertDialog.BUTTON_POSITIVE).performClick(); idle(200);
      assertEquals("snapkey:torch", Prefs.step(app, "double", 1).value); assertEquals("https://example.com/x", step == 0 ? Prefs.step(app, "island1", 1).value : Prefs.step(app, "double", 2).value); c.pause().stop().destroy(); }
  }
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
  @Test public void rev2_key_drawer_changes_nothing_by_itself() throws Exception {
    app.getSharedPreferences("settings", 0).edit().putString("pattern", "side_key").putString("loose", "side_key").apply(); allTargets(); start(); idle(2000); MainActivity a = main(); call(a, "openKey");
    drawer().findViewWithTag("side_key").performClick(); idle(50); assertTrue("il tasto gia scelto resta valido", Keys.isLoose(app, "side_key")); closeDrawer();
    Prefs.pause(app); ListenService.running = false; call(a, "openKey"); closeDrawer(); assertTrue("resta fermo", Prefs.paused(app));
  }
  @Test public void rev2_island_chip_keeps_other_steps() throws Exception {
    Prefs.setChain(app, "double", Arrays.asList(new Prefs.Step(false, "snapkey:torch"), new Prefs.Step(false, Island.LINK))); start(); MainActivity a = main(); call(a, "openIsland"); drawer().findViewWithTag("opens-double").performClick(); idle(100);
    assertEquals(1, Prefs.chain(app, "double").size()); assertEquals("snapkey:torch", Prefs.step(app, "double", 1).value);
  }
  @Test @Config(sdk = 34, qualifiers = "it-w360dp-h780dp-xhdpi") public void rev2_large_font_is_not_cut() throws Exception {
    set("double", "snapkey:play-pause"); start(); android.content.res.Configuration big = new android.content.res.Configuration(app.getResources().getConfiguration()); RuntimeEnvironment.setFontScale(1.3f); MainActivity a = main(); settle();
    View tile = a.getWindow().getDecorView().findViewWithTag("tile-double"); assertTrue(tile.getHeight() > 0); whole((ViewGroup) tile);
  }
  void whole(ViewGroup g) { for (int i = 0; i < g.getChildCount(); i++) { View v = g.getChildAt(i); if (v.getVisibility() != View.VISIBLE) continue; if (v instanceof TextView && ((TextView) v).getLayout() != null) { TextView x = (TextView) v; assertTrue("tagliato: " + x.getText(), x.getLayout().getHeight() + x.getPaddingTop() + x.getPaddingBottom() <= x.getHeight() + 1 && x.getBottom() <= g.getHeight() - g.getPaddingBottom() + 1); } else if (v instanceof ViewGroup) whole((ViewGroup) v); } }
}
