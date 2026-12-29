package io.github.damienllado.snapkeymapper;
import org.junit.runner.*; import org.junit.runner.manipulation.Filter; import org.junit.internal.TextListener; import java.util.*;
/** A share of the tests, so that several run at once. The slow ones are dealt first. */
public class Part {
  static final List<String> SLOW = Arrays.asList("pages_open_in_languages_1", "pages_open_in_languages_2", "pages_open_in_languages_3", "pages_open_in_languages_4", "island_fits_sideways", "island_fits_phone", "island_fits_small_phone", "island_fits_large_font", "fix1b_real_log_through_logcat_process", "pages_larger_font_in_german_is_not_cut", "pages_large_font_is_not_cut");
  public static void main(String[] a) throws Exception {
    int me = Integer.parseInt(a[0]), all = Integer.parseInt(a[1]); List<String> names = new ArrayList<>(SLOW); List<String> rest = new ArrayList<>();
    for (java.lang.reflect.Method m : AppTest.class.getMethods()) if (m.isAnnotationPresent(org.junit.Test.class) && !SLOW.contains(m.getName())) rest.add(m.getName());
    Collections.sort(rest); names.addAll(rest); Set<String> mine = new HashSet<>(); for (int i = 0; i < names.size(); i++) if (i % all == me) mine.add(names.get(i));
    if (a.length > 2) { mine.clear(); mine.addAll(Arrays.asList(a[2].split(","))); }
    JUnitCore core = new JUnitCore(); core.addListener(new TextListener(System.out));
    Result r = core.run(Request.aClass(AppTest.class).filterWith(new Filter() { @Override public boolean shouldRun(Description d) { return d.isSuite() || mine.contains(d.getMethodName()); } @Override public String describe() { return "part"; } }));
    System.out.println("PART " + me + " run " + r.getRunCount() + " failed " + r.getFailureCount() + " ms " + r.getRunTime()); System.exit(r.wasSuccessful() ? 0 : 1);
  }
}
