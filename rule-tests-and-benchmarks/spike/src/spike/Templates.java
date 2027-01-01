package spike;
import com.google.errorprone.refaster.Refaster;
import java.lang.reflect.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.stream.*;
/** Approach B: call the templates reflectively with generated arguments; compare outcomes. */
public class Templates {
  static final int MAX = 400;
  static List<String> log = Collections.synchronizedList(new ArrayList<>());
  static Gen gen = new Gen(log);
  record Outcome(boolean threw, Obs result, List<Obs> args, List<String> calls) {}
  static ExecutorService ex = Executors.newCachedThreadPool(r -> { Thread t = new Thread(r); t.setDaemon(true); return t; });
  static Object instance(Class<?> c) throws Exception {
    if (!Modifier.isAbstract(c.getModifiers())) { Constructor<?> k = c.getDeclaredConstructor(); k.setAccessible(true); return k.newInstance(); }
    return org.mockito.Mockito.mock(c, org.mockito.Mockito.withSettings().useConstructor().defaultAnswer(i -> {
      Method m = i.getMethod();
      if (!Modifier.isAbstract(m.getModifiers())) return i.callRealMethod();
      String s = Arrays.toString(i.getArguments()).replaceAll("@[0-9a-f]+", "@"); log.add("placeholder" + s);
      if (m.getReturnType() == void.class) return null;
      List<Gen.In> l = gen.samples(m.getGenericReturnType(), 0); return l.get(Math.floorMod(s.hashCode(), l.size())).make().get();
    }));
  }
  static Outcome run(Method m, Object self, Map<String, Gen.In> in, int[] choice) throws Exception {
    Object[] a = Arrays.stream(m.getParameters()).map(p -> in.get(p.getName()).make().get()).toArray();
    Map<String, Object> byName = new TreeMap<>(); int j = 0; for (Parameter p : m.getParameters()) byName.put(p.getName(), a[j++]);
    Refaster.choice = choice; Refaster.sizes = new ArrayList<>(); log.clear();
    boolean threw = false; Obs o;
    try { Object r = m.invoke(self, a); o = Obs.of(r); }
    catch (InvocationTargetException e) { threw = true; if (e.getCause() instanceof Refaster.Unsupported || e.getCause() instanceof Gen.NoInput) throw (RuntimeException) e.getCause(); o = Obs.of(e.getCause()); }
    List<String> calls = List.copyOf(log);
    Map<String, Object> st = byName;
    List<Obs> after = st.entrySet().stream().filter(e -> !(e.getValue() instanceof java.util.stream.BaseStream) && !(e.getValue() instanceof org.reactivestreams.Publisher) && !(e.getValue() != null && Obs.sam(e.getValue().getClass()) != null)).map(e -> { Obs x = Obs.of(e.getValue()); return new Obs(e.getKey(), "", false, false, List.of(x)); }).toList();
    return new Outcome(threw, o, after, calls);
  }
  static String category(Outcome x, Outcome y, Set<String> shared) {
    if (x.threw != y.threw) return "THROW/VALUE";
    if (x.threw) { String a = x.result.type(), b = y.result.type(); if (!a.equals(b)) return "EXC_TYPE"; if (!x.result.label().equals(y.result.label())) return "EXC_MSG"; }
    else { String d = Obs.diff(x.result, y.result); if (d != null) return d; }
    if (!st(x, shared).equals(st(y, shared))) return "ARG_STATE";
    if (!x.calls.equals(y.calls)) return "CALLS";
    return null;
  }
  static String st(Outcome o, Set<String> shared) { return o.args.stream().filter(a -> shared.contains(a.label())).map(a -> a.render(true, false)).toList().toString(); }
  static List<Map<String, Gen.In>> combos(Method m, boolean nulls) {
    Map<String, List<Gen.In>> s = new LinkedHashMap<>();
    for (Parameter p : m.getParameters()) { List<Gen.In> l = new ArrayList<>(gen.samples(p.getParameterizedType(), 0)); s.put(p.getName(), l); }
    if (nulls) { List<Map<String, Gen.In>> r = new ArrayList<>(); for (Parameter p : m.getParameters()) if (!p.getType().isPrimitive()) { Map<String, Gen.In> x = new HashMap<>(); s.forEach((k, v) -> x.put(k, v.get(0))); x.put(p.getName(), Gen.in(null)); r.add(x); } return r; }
    long tot = 1; for (var l : s.values()) tot = Math.min(1_000_000, tot * l.size());
    Random rnd = new Random(1); List<Map<String, Gen.In>> r = new ArrayList<>();
    for (long i = 0; i < Math.min(tot, MAX); i++) { long k = tot <= MAX ? i : rnd.nextLong(tot); Map<String, Gen.In> x = new HashMap<>(); for (var e : s.entrySet()) { x.put(e.getKey(), e.getValue().get((int) (k % e.getValue().size()))); k /= e.getValue().size(); } r.add(x); }
    return r;
  }
  static String rule(Class<?> c, List<String> diffs) throws Exception {
    List<Method> ms = Arrays.stream(c.getDeclaredMethods()).filter(m -> !m.isSynthetic() && !Modifier.isAbstract(m.getModifiers())).toList();
    Method after = ms.stream().filter(m -> m.getName().startsWith("after")).findFirst().orElse(null);
    List<Method> bs = ms.stream().filter(m -> m.getName().startsWith("before")).sorted(Comparator.comparing(Method::getName)).toList();
    if (after == null || bs.isEmpty()) return "UNRUNNABLE names";
    after.setAccessible(true); Object self;
    try { self = instance(c); } catch (Throwable e) { return "UNRUNNABLE instance " + e.getClass().getSimpleName(); }
    int runs = 0, ok = 0, opaque = 0; String worst = null; long end = System.currentTimeMillis() + 15000;
    for (Method b : bs) {
      b.setAccessible(true);
      Map<String, Class<?>> bt = new HashMap<>(); for (Parameter p : b.getParameters()) bt.put(p.getName(), p.getType());
      if (Arrays.stream(after.getParameters()).anyMatch(p -> p.getType().isPrimitive() && bt.get(p.getName()) != p.getType())) { continue; }
      Set<String> shared = Arrays.stream(b.getParameters()).map(Parameter::getName).collect(Collectors.toSet());
      for (Parameter p : after.getParameters()) if (!shared.contains(p.getName())) return "UNRUNNABLE params";
      shared.retainAll(Arrays.stream(after.getParameters()).map(Parameter::getName).toList());
      for (boolean nulls : new boolean[] {false, true}) {
        List<Map<String, Gen.In>> cs = combos(b, nulls);
        Map<String, Integer> seen = new TreeMap<>(); 
        for (Map<String, Gen.In> in : cs) {
          if (System.currentTimeMillis() > end) break;
          int[] ch = {}; int alt = 0;
          while (true) {
            Outcome x = run(b, self, in, ch); List<Integer> sz = List.copyOf(Refaster.sizes); Outcome y = run(after, self, in, new int[0]);
            runs++; if (!x.threw && !y.threw) ok++; if (x.result.anyOpaque()) opaque++;
            String cat = category(x, y, shared);
            if (cat != null) { if (nulls) cat = "NULL:" + cat; int n = seen.merge(cat, 1, Integer::sum);
              if (n == 1) { diffs.add(String.join("\t", cat, c.getName().replaceAll(".*\\.", ""), b.getName() + Arrays.toString(ch), in.entrySet().stream().map(e -> e.getKey() + "=" + e.getValue().desc()).sorted().collect(Collectors.joining(", ")), x.result.render(false, cat.contains("TYPE")) + (cat.contains("CALLS") ? " " + x.calls : cat.contains("ARG") ? st(x, shared) : ""), y.result.render(false, cat.contains("TYPE")) + (cat.contains("CALLS") ? " " + y.calls : cat.contains("ARG") ? st(y, shared) : "")).replaceAll("[\\n\\r]", " ")); } }
            // Next alternative (mixed radix over the `anyOf` calls that were made).
            int[] nx = new int[sz.size()]; System.arraycopy(ch, 0, nx, 0, Math.min(ch.length, nx.length)); int i = nx.length - 1;
            while (i >= 0 && ++nx[i] >= sz.get(i)) nx[i--] = 0;
            if (i < 0 || ++alt > 20) break; ch = nx;
          }
        }
        seen.forEach((k, v) -> diffs.add("#" + k + "\t" + c.getName().replaceAll(".*\\.", "") + "\t" + b.getName() + "\t" + v + "/" + cs.size()));
      }
    }
    return "RAN" + (ok == 0 ? " always throws" : opaque == runs ? " opaque" : "") + " " + runs;
  }
  public static void main(String[] a) throws Exception {
    PrintStreamSilencer.on(); List<String> out = new ArrayList<>(), diffs = new ArrayList<>(); TreeMap<String, Integer> st = new TreeMap<>(); long t0 = System.currentTimeMillis();
    List<Path> ps; try (Stream<Path> s = Files.list(Path.of(a[0], "tech/picnic/errorprone/refasterrules"))) { ps = s.filter(p -> p.getFileName().toString().matches(".*Rules\\$[^$]*\\.class")).sorted().toList(); }
    for (Path p : ps) {
      if (a.length > 2 && !p.toString().matches(a[2])) continue;
      Class<?> c = Class.forName("tech.picnic.errorprone.refasterrules." + p.getFileName().toString().replace(".class", ""), false, Templates.class.getClassLoader());
      List<String> d = Collections.synchronizedList(new ArrayList<>()); String r;
      Future<String> f = ex.submit(() -> rule(c, d));
      try { r = f.get(25, TimeUnit.SECONDS); } catch (TimeoutException e) { f.cancel(true); r = "TIMEOUT"; }
      catch (ExecutionException e) { Throwable k = e.getCause(); r = k instanceof Gen.NoInput ? "NOINPUT " + k.getMessage() : k instanceof Refaster.Unsupported ? "UNRUNNABLE " + k.getMessage() : "ERR " + k; }
      st.merge(r.replaceAll(" ?\\d+$", "").replaceAll("^(NOINPUT|ERR).*", "$1"), 1, Integer::sum);
      out.add(c.getName().replaceAll(".*\\.", "") + "\t" + r); synchronized (d) { diffs.addAll(d); }
      Files.write(Path.of(a[1] + ".rules"), out); 
    }
    Files.write(Path.of(a[1] + ".diffs"), diffs);
    PrintStreamSilencer.OUT.println(out.size() + " " + st + " " + (System.currentTimeMillis() - t0) + "ms"); System.exit(0);
  }
}
