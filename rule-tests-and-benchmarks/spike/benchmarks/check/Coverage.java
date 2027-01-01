import java.lang.reflect.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.stream.*;
import javax.tools.*;

/** Compiles and runs all generated benchmarks: `Coverage <sources> <classes> <classpath> <result.tsv>`. */
public class Coverage {
  static String describe(Object o) {
    String s = switch (o) { case null -> "null"; case Object[] a -> Arrays.deepToString(a); case int[] a -> Arrays.toString(a); case long[] a -> Arrays.toString(a); case double[] a -> Arrays.toString(a);
      case byte[] a -> Arrays.toString(a); case char[] a -> Arrays.toString(a); case boolean[] a -> Arrays.toString(a); case Throwable t -> t.getClass().getName(); default -> String.valueOf(o); };
    return s.replaceAll("\\S*\\$\\$Lambda\\S*", "<lambda>").replaceAll("@[0-9a-f]+", "").replaceAll("\\s+", " ");
  }
  static final ExecutorService POOL = Executors.newCachedThreadPool(r -> { Thread t = new Thread(r); t.setDaemon(true); return t; });
  static String run(Method m, Object o) {
    Future<String> f = POOL.submit(() -> { try { return describe(m.invoke(o)); } catch (InvocationTargetException e) { return "THROWS " + e.getCause().getClass().getName(); } catch (Throwable e) { return "THROWS! " + e; } });
    try { return f.get(5, TimeUnit.SECONDS); } catch (TimeoutException e) { f.cancel(true); return "TIMEOUT"; } catch (Exception e) { return "THROWS! " + e; }
  }
  static Object instance(Class<?> c, int size, Boolean bool) throws Throwable {
    Object o = c.getConstructor().newInstance();
    for (Field f : c.getDeclaredFields()) { if (f.getName().equals("defaultSize")) { f.setInt(o, size); } }
    try { for (Method m : c.getDeclaredMethods()) { if (m.getName().equals("setUp")) { m.invoke(o); } } } catch (InvocationTargetException e) { throw e.getCause(); }
    for (Field f : c.getDeclaredFields()) { f.setAccessible(true); if (f.getType() == boolean.class && bool != null) { f.setBoolean(o, bool); } }
    return o;
  }
  static String fields(Object o) throws Exception { StringBuilder r = new StringBuilder(); for (Field f : o.getClass().getDeclaredFields()) { f.setAccessible(true); r.append(describe(f.get(o))).append(';'); } return r.toString(); }

  public static void main(String[] a) throws Throwable {
    List<Path> files; try (var s = Files.walk(Path.of(a[0]))) { files = new ArrayList<>(s.filter(p -> p.toString().endsWith("_Benchmark.java")).toList()); }
    List<Path> all = List.copyOf(files); Map<String, String> errors = new TreeMap<>();
    JavaCompiler c = ToolProvider.getSystemJavaCompiler();
    for (int round = 0; ; round++) {
      var ds = new DiagnosticCollector<JavaFileObject>(); var fm = c.getStandardFileManager(null, null, null);
      List<String> opts = new ArrayList<>(List.of("-proc:none", "-Xmaxerrs", "100000", "-nowarn", "-d", a[1], "-cp", a[2]));
      for (String p : List.of("util", "code", "tree")) { opts.addAll(List.of("--add-exports", "jdk.compiler/com.sun.tools.javac." + p + "=ALL-UNNAMED")); }
      Files.createDirectories(Path.of(a[1]));
      if (c.getTask(null, fm, ds, opts, null, fm.getJavaFileObjectsFromPaths(files)).call()) { break; }
      Set<String> bad = new HashSet<>();
      for (var d : ds.getDiagnostics()) { if (d.getKind() == Diagnostic.Kind.ERROR && d.getSource() != null) { bad.add(Path.of(d.getSource().toUri()).toString()); errors.putIfAbsent(Path.of(d.getSource().toUri()).getFileName().toString(), "line " + d.getLineNumber() + " " + d.getMessage(null).replaceAll("\\s+", " ")); } }
      System.err.println("round " + round + ": " + bad.size() + " files with errors");
      if (bad.isEmpty()) { ds.getDiagnostics().stream().limit(5).forEach(System.err::println); return; }
      files.removeIf(p -> bad.contains(p.toAbsolutePath().toString()));
    }
    var loader = new java.net.URLClassLoader(new java.net.URL[] {Path.of(a[1]).toUri().toURL()});
    List<String> out = new ArrayList<>();
    for (Path p : all) {
      String file = p.getFileName().toString(), id = file.replace("_Benchmark.java", "");
      if (errors.containsKey(file)) { out.add(id + "\tDOES_NOT_COMPILE\t" + errors.get(file)); continue; }
      String cls = Path.of(a[0]).relativize(p).toString().replace(".java", "").replace('/', '.');
      try {
        Class<?> k = loader.loadClass(cls); boolean hasBool = Arrays.stream(k.getDeclaredFields()).anyMatch(f -> f.getType() == boolean.class);
        List<Method> ms = Arrays.stream(k.getMethods()).filter(m -> m.getDeclaringClass() == k && !m.getName().equals("setUp")).sorted(Comparator.comparing(Method::getName)).toList();
        Set<String> outcome = new TreeSet<>(); String sample = "";
        for (Boolean b : hasBool ? new Boolean[] {true, false} : new Boolean[] {null}) {
          Map<String, String> r = new TreeMap<>(); boolean mutates = false;
          for (Method m : ms) {
            m.setAccessible(true); Object o = instance(k, 10, b); String s0 = fields(o); String first = run(m, o); r.put(m.getName(), first);
            mutates |= !s0.equals(fields(o)) || !run(m, o).equals(first);
          }
          Set<String> vs = new TreeSet<>(r.values()); boolean anyThrow = vs.stream().anyMatch(v -> v.startsWith("THROWS")), allThrow = vs.stream().allMatch(v -> v.startsWith("THROWS"));
          outcome.add((vs.contains("TIMEOUT") ? "TIMEOUT" : allThrow ? "ALL_THROW" : anyThrow ? "SOME_THROW" : vs.size() == 1 ? "SAME" : "DIFFERENT") + (mutates ? "+MUTATES" : ""));
          sample = vs.stream().map(v -> v.substring(0, Math.min(v.length(), 90))).collect(Collectors.joining(" | "));
        }
        out.add(id + "\t" + String.join(",", outcome) + "\t" + sample);
      } catch (Throwable e) { out.add(id + "\tSETUP_FAILS\t" + String.valueOf(e).replaceAll("\\s+", " ")); }
    }
    Collections.sort(out); Files.write(Path.of(a[3]), out); System.exit(0);
  }
}
