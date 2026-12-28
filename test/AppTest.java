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
    ListenService.running = false; Prefs.slot = 1;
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

  @Test public void new_swap_single_and_long() throws Exception {
    MainActivity a = main(); Switch s = (Switch) find(a.getWindow().getDecorView(), "Inverti singola e lunga"); assertNotNull(s); s.performClick();
    allTargets(); start(); feed(ev(1_000_000, 1_000_080, 1_000_000)); idle(800); feed(ev(1_009_000, 1_009_900, 1_000_000)); idle(100); idle(800); // a page waiting to be drawn goes first
    assertEquals(Arrays.asList("long", "single"), gestures());
  }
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
    TextView b = (TextView) a.getWindow().getDecorView().findViewWithTag("listen-toggle"); assertNotNull(b); assertEquals("Riavvia l'ascolto", b.getText().toString());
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
  @Test public void new_title_scrolls_with_page_and_actor_plays() throws Exception {
    MainActivity a = main(); settle(); View d = a.getWindow().getDecorView(); TextView title = find(d, "SnapKey Mapper"); assertNotNull(title.getCompoundDrawables()[0]);
    ViewParent p = title.getParent(); boolean inside = false; while (p != null) { inside |= p instanceof ScrollView; p = p.getParent(); } assertTrue("il titolo scorre con la pagina", inside);
    assertNotNull(((ImageView) d.findViewWithTag("phone")).getDrawable());
  }

  // ---- found by the independent review
  static ScrollView scroll(View v) { if (v instanceof ScrollView) return (ScrollView) v; if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) { ScrollView r = scroll(((ViewGroup) v).getChildAt(i)); if (r != null) return r; } return null; }
  @Test @Config(sdk = 34, qualifiers = "it-w360dp-h600dp-xhdpi") public void rev_setup_step_change_while_scrolled() throws Exception {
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
  @Test public void rev_swap_keeps_double_and_triple() throws Exception {
    Keys.swapped(app, true); allTargets(); start(); long t = 1_000_000;
    for (int i = 0; i < 2; i++) { feed(ev(t + i * 900, t + i * 900 + 700, 1_000_000)); idle(200); } idle(900);
    t += 20000; feed(ev(t, t + 60, 1_000_000)); idle(900); assertEquals(Arrays.asList("double", "long"), gestures());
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
    assertEquals(1, n.getLineCount()); assertTrue(n.getLayout().getLineWidth(0) + " in " + room, n.getLayout().getLineWidth(0) <= room + 1); assertTrue(n.getTextSize() > 40);
  }

  @Test public void new_ambient_stops_when_the_page_is_hidden() throws Exception {
    ActivityController<MainActivity> c = open(Robolectric.buildActivity(MainActivity.class)); settle(); View life = null; ViewGroup scene = (ViewGroup) ((ViewGroup) c.get().findViewById(android.R.id.content)).getChildAt(0);
    for (int i = 0; i < scene.getChildCount(); i++) if (scene.getChildAt(i).getClass().getName().endsWith("Life")) life = scene.getChildAt(i);
    Field last = life.getClass().getDeclaredField("last"); last.setAccessible(true); Method seen = View.class.getMethod("onVisibilityAggregated", boolean.class); seen.invoke(life, true); long a = last.getLong(life); idle(200); long b = last.getLong(life); assertTrue("si muove", b > a);
    seen.invoke(life, false); idle(40); b = last.getLong(life); idle(300); assertEquals("ferma", b, last.getLong(life));
  }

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
  @Test public void hold_with_no_long_action_or_swap_waits_for_release() throws Exception {
    set("single", "snapkey:play-pause"); start(); long t = SystemClock.uptimeMillis(); feed(dn(t)); idle(900); feed(ev(t, t + 900, 1_000_000)); idle(1500); assertEquals(Arrays.asList(), gestures());
    allTargets(); Keys.swapped(app, true); t = SystemClock.uptimeMillis(); feed(dn(t)); idle(900); feed(ev(t, t + 900, 1_000_000)); idle(1500); assertEquals(Arrays.asList("single"), gestures());
  }

  @Test public void hold_time_is_chosen_with_the_slider() throws Exception {
    allTargets(); Prefs.gesture(app, "single"); start(); MainActivity a = main(); View box = a.getWindow().getDecorView().findViewWithTag("hold-time"); assertEquals("solo con Lunga", View.GONE, box.getVisibility());
    find(a.getWindow().getDecorView(), "Lunga").performClick(); idle(50); assertEquals(View.VISIBLE, box.getVisibility()); assertTrue(texts(a).toString(), texts(a).contains("Tieni premuto 0,5 secondi"));
    SeekBar bar = (SeekBar) ((ViewGroup) box).getChildAt(1); bar.setProgress(12); idle(50); assertTrue(texts(a).toString(), texts(a).contains("Tieni premuto 1,5 secondi")); assertEquals(1500, Keys.holdMs(app));
    long t = SystemClock.uptimeMillis(); feed(dn(t)); idle(1200); assertEquals(Arrays.asList(), gestures()); idle(400); assertEquals(Arrays.asList("long"), gestures()); feed(ev(t, t + 1700, 1_000_000));
    idle(1000); t = SystemClock.uptimeMillis(); feed(dn(t)); idle(900); feed(ev(t, t + 900, 1_000_000)); idle(2600); assertEquals("0,9 s ora e breve", Arrays.asList("long", "single"), gestures());
    bar.setProgress(0); assertEquals(300, Keys.holdMs(app)); bar.setProgress(bar.getMax()); assertEquals(2000, Keys.holdMs(app));
  }
  @Test public void hold_late_lines_are_judged_by_their_times() throws Exception {
    allTargets(); start(); long t = SystemClock.uptimeMillis() - 600; feed(dn(t)); idle(10); feed(ev(t, t + 80, 1_000_000)); idle(1500); assertEquals(Arrays.asList("single"), gestures());
    t = SystemClock.uptimeMillis() - 600; feed(dn(t)); idle(250); assertEquals(Arrays.asList("single", "long"), gestures());
  }
  @Test public void hold_slow_second_press_without_long_action_keeps_the_single() throws Exception {
    set("single", "snapkey:play-pause"); set("double", "snapkey:next"); start(); long t = SystemClock.uptimeMillis(); feed(dn(t)); idle(80); feed(ev(t, t + 80, 1_000_000)); idle(220);
    t = SystemClock.uptimeMillis(); feed(dn(t)); idle(600); feed(ev(t, t + 600, 1_000_000)); idle(1500); assertEquals(Arrays.asList("single"), gestures());
  }
  @Test public void hold_with_swap_opens_at_once_too() throws Exception {
    set("single", "snapkey:play-pause"); set("long", "snapkey:next"); Keys.swapped(app, true); start(); long t = SystemClock.uptimeMillis(); feed(dn(t)); idle(600); assertEquals(Arrays.asList("single"), gestures());
    feed(ev(t, t + 900, 1_000_000)); idle(1500); assertEquals(Arrays.asList("single"), gestures()); t = SystemClock.uptimeMillis(); feed(dn(t)); idle(80); feed(ev(t, t + 80, 1_000_000)); idle(200); assertEquals(Arrays.asList("single", "long"), gestures());
  }
  @Test public void hold_simple_mode_ignores_press_lines() throws Exception {
    app.getSharedPreferences("settings", 0).edit().putString("pattern", "side_key").putString("loose", "side_key").apply(); allTargets(); start(); long t = SystemClock.uptimeMillis();
    feed("D/GpioKeys( 1000: 7): side_key pressed"); feed(dn(t).replace("keyCode=" + KEY, "side_key")); idle(3000); assertEquals(Arrays.asList("single"), gestures());
  }
}
