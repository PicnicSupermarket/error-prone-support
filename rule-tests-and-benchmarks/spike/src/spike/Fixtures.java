package spike;
import java.lang.reflect.*;
import java.net.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.stream.*;
/** Approach A: run each `testX` method of `*RulesTestInput` and `*RulesTestOutput`; compare results. */
public class Fixtures {
  static ExecutorService ex = Executors.newCachedThreadPool(r -> { Thread t = new Thread(r); t.setDaemon(true); return t; });
  static Object[] run(Class<?> c, String name) {
    try {
      Constructor<?> k = c.getDeclaredConstructor(); k.setAccessible(true);
      Method m = Arrays.stream(c.getDeclaredMethods()).filter(x -> x.getName().equals(name)).findFirst().orElse(null);
      if (m == null) return new Object[] {"MISSING", null};
      m.setAccessible(true);
      if (m.getParameterCount() > 0) return new Object[] {"PARAMS", null};
      Object self = k.newInstance();
      Future<Object[]> f = ex.submit(() -> {
        try { Object r = m.invoke(self); return new Object[] {m.getReturnType() == void.class ? "VOID" : "OK", Obs.of(r)}; }
        catch (InvocationTargetException e) { return new Object[] {"THROW", Obs.of(e.getCause())}; } });
      return f.get(5, TimeUnit.SECONDS);
    } catch (TimeoutException e) { return new Object[] {"TIMEOUT", null}; }
    catch (Throwable e) { return new Object[] {"ERR " + e, null}; }
  }
  static URLClassLoader loader(String dir) throws Exception { return new URLClassLoader(new URL[] {Path.of(dir).toUri().toURL()}, Fixtures.class.getClassLoader()); }
  public static void main(String[] a) throws Exception {
    ClassLoader in = loader(a[0]), out = loader(a[1]);
    PrintStreamSilencer.on();
    TreeMap<String, Integer> stats = new TreeMap<>(); List<String> lines = new ArrayList<>();
    List<String> names; try (Stream<Path> s = Files.walk(Path.of(a[0]))) { names = s.filter(p -> p.toString().endsWith("RulesTest.class")).map(p -> Path.of(a[0]).relativize(p).toString().replace(".class", "").replace('/', '.')).sorted().toList(); }
    long t0 = System.currentTimeMillis();
    for (String n : names) {
      Class<?> ci = Class.forName(n, false, in), co = Class.forName(n, false, out);
      for (Method m : ci.getDeclaredMethods()) {
        if (!m.getName().startsWith("test") || m.isSynthetic()) continue;
        Object[] x = run(ci, m.getName()), y = run(co, m.getName());
        String s;
        if (!x[0].equals(y[0])) s = "OUTCOME " + x[0] + "/" + y[0];
        else if (x[1] == null) s = (String) x[0];
        else { String d = Obs.diff((Obs) x[1], (Obs) y[1]); s = x[0] + " " + (d == null ? "same" + (((Obs) x[1]).anyOpaque() ? " (partly opaque)" : "") : "DIFF " + d); }
        stats.merge(s, 1, Integer::sum);
        lines.add(s + "\t" + n.replaceAll(".*\\.", "") + "\t" + m.getName() + "\t" + cut(x[1]) + "\t" + cut(y[1]));
      }
    }
    Files.write(Path.of(a[2]), lines);
    PrintStreamSilencer.OUT.println(stats + " " + (System.currentTimeMillis() - t0) + "ms");
    System.exit(0);
  }
  static String cut(Object o) { if (o == null) return "-"; return ((Obs) o).render(false, false).replaceAll("\\s+", " "); }
}
class PrintStreamSilencer { static java.io.PrintStream OUT = System.out; static void on() { System.setOut(new java.io.PrintStream(java.io.OutputStream.nullOutputStream())); } }
