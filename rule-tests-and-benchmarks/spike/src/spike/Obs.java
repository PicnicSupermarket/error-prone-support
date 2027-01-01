package spike;
import java.lang.reflect.*;
import java.time.Duration;
import java.util.*;
import java.util.function.*;
import java.util.stream.*;
import org.reactivestreams.Publisher;
import reactor.core.publisher.*;
/** Structural observation of a value. */
record Obs(String label, String type, boolean unordered, boolean opaque, List<Obs> kids) {
  static final Object[] PROBES = {"", "a", "foo", 1, 2L, 1.5, true, Optional.empty(), Optional.of("a"), List.of("a"), Map.entry("a", "b"), "b", new String[] {"a"}};
  static Obs leaf(Object v) { return new Obs(String.valueOf(v), v == null ? "null" : v.getClass().getName(), false, false, List.of()); }
  static Obs of(Object v) { return of(v, 0); }
  static Obs node(String l, Object v, boolean un, Iterator<?> c, int d) {
    List<Obs> k = new ArrayList<>(); int n = 0;
    try { while (c.hasNext() && n++ < 100) k.add(of(c.next(), d + 1)); } catch (Throwable t) { k.add(err("iteration", v, t)); }
    return new Obs(l, v.getClass().getName(), un, false, k);
  }
  static Obs err(String l, Object v, Throwable t) { return new Obs(l + "!" + t.getClass().getName() + ":" + t.getMessage(), v.getClass().getName(), false, false, List.of()); }
  static Obs opaque(Object v) { return new Obs("opaque", v.getClass().getName(), false, true, List.of()); }
  static boolean overrides(Class<?> c, String m, Class<?>... p) {
    try { return c.getMethod(m, p).getDeclaringClass() != Object.class; } catch (Exception e) { return false; }
  }
  static Obs of(Object v, int d) {
    if (v == null) return leaf(null);
    if (d > 6) return new Obs("deep", v.getClass().getName(), false, true, List.of());
    if (v instanceof String || v instanceof Number || v instanceof Boolean || v instanceof Character || v instanceof Enum || v instanceof Class) return leaf(v);
    Class<?> c = v.getClass();
    try {
      if (v instanceof AssertionError) return new Obs("assertion failed", "AssertionError", false, false, List.of());
      if (v instanceof Throwable t) return new Obs("throwable " + c.getName() + ": " + t.getMessage(), c.getName(), false, false, t.getCause() == null ? List.of() : List.of(of(t.getCause(), d + 1)));
      if (v instanceof BaseStream<?, ?> s) { boolean p = s.isParallel(); return node(p ? "parallel stream" : "stream", v, false, s.iterator(), d); }
      if (c.isArray()) { List<Object> l = new ArrayList<>(); for (int i = 0; i < Array.getLength(v); i++) l.add(Array.get(v, i)); return node("array", v, false, l.iterator(), d); }
      if (v instanceof Optional<?> o) return node("Optional", v, false, o.stream().iterator(), d);
      if (v instanceof Map<?, ?> m) return node("map", v, !(v instanceof SortedMap), m.entrySet().iterator(), d);
      if (v instanceof Map.Entry<?, ?> e) return node("entry", v, false, Arrays.asList(e.getKey(), e.getValue()).iterator(), d);
      if (v instanceof com.google.common.collect.Multimap<?, ?> m) return node("multimap", v, true, m.entries().iterator(), d);
      if (v instanceof java.nio.file.Path) return leaf(v);
      if (v instanceof Publisher<?> p) {
        List<Object> l = new ArrayList<>();
        Flux.from(p).take(100).materialize().doOnNext(l::add).blockLast(Duration.ofMillis(1500));
        List<Obs> k = new ArrayList<>();
        for (Object o : l) { Signal<?> s = (Signal<?>) o; k.add(s.isOnNext() ? of(s.get(), d + 1) : s.isOnError() ? of(s.getThrowable(), d + 1) : new Obs("complete", "", false, false, List.of())); }
        return new Obs(v instanceof Mono ? "mono" : "flux", c.getName(), false, false, k);
      }
      if (v instanceof Iterator<?> i) return node("iterator", v, false, i, d);
      if (v instanceof Collection<?> i) return node(v instanceof List ? "list" : v instanceof Set ? "set" : "collection", v, v instanceof Set && !(v instanceof SortedSet) || v instanceof com.google.common.collect.Multiset, i.iterator(), d);
      if (v instanceof Iterable<?> i && !(v instanceof org.assertj.core.api.Assert)) return node("iterable", v, false, i.iterator(), d);
      if (v instanceof org.assertj.core.api.AbstractAssert<?, ?> a) {
        return new Obs("assertion passed", "assert", false, false, List.of());
      }
      if (v instanceof Collector<?, ?, ?> k0) { @SuppressWarnings("unchecked") Collector<Object, Object, Object> k = (Collector<Object, Object, Object>) k0;
        List<Obs> r = new ArrayList<>();
        for (List<Object> in : List.<List<Object>>of(List.of(), List.of("b", "a"), List.of(2, 1), List.of("a", "a"), List.of(1.5), List.of(Map.entry("a", 1)))) r.add(call(() -> in.stream().collect(k), v, d));
        return new Obs("collector " + k.characteristics(), c.getName(), false, false, r); }
      if (v instanceof Comparator<?> k0) { @SuppressWarnings("unchecked") Comparator<Object> k = (Comparator<Object>) k0;
        List<Obs> r = new ArrayList<>();
        Object[][] ps = {{"a", "b"}, {"b", "a"}, {"a", "a"}, {1, 2}, {2, 1}, {null, "a"}, {"a", null}, {Map.entry("a", 1), Map.entry("b", 0)}, {1.0, 2.0}, {0.0, -0.0}};
        for (Object[] p : ps) r.add(call(() -> Integer.signum(k.compare(p[0], p[1])), v, d));
        return new Obs("comparator", c.getName(), false, false, r); }
      Method m = sam(c);
      if (m != null && !Proxy.isProxyClass(c)) {
        List<Obs> r = new ArrayList<>();
        int n = m.getParameterCount();
        List<Object[]> calls = new ArrayList<>();
        if (n == 0) calls.add(new Object[0]);
        else { for (Object p : PROBES) { Object[] a = new Object[n]; Arrays.fill(a, p); calls.add(a); }
          Object[] a = new Object[n]; calls.add(a);
          if (n == 2) { calls.add(new Object[] {"a", "b"}); calls.add(new Object[] {2, 1}); calls.add(new Object[] {2L, 1L}); calls.add(new Object[] {2.0, 1.0}); } }
        m.setAccessible(true);
        for (Object[] a : calls) r.add(call(() -> m.invoke(v, a), v, d));
        return new Obs("lambda", "lambda", false, false, r);
      }
      if (overrides(c, "equals", Object.class) && overrides(c, "toString")) return leaf(v);
      if (overrides(c, "toString")) { String s = v.toString(); return new Obs(s.replaceAll("@[0-9a-f]+", "@"), c.getName(), false, s.contains("@"), List.of()); }
    } catch (Throwable e) { return err("observe", v, e); }
    return opaque(v);
  }
  static Obs call(java.util.concurrent.Callable<Object> k, Object v, int d) {
    try { return of(k.call(), d + 1); }
    catch (InvocationTargetException e) { return new Obs(name(e.getCause()), "", false, false, List.of()); }
    catch (IllegalArgumentException e) { return new Obs("IAE", "", false, false, List.of()); }
    catch (Throwable e) { return new Obs(name(e), "", false, false, List.of()); }
  }
  static String name(Throwable t) { return "throws " + t.getClass().getName(); }
  static Method sam(Class<?> c) {
    for (Class<?> k = c; k != null; k = k.getSuperclass()) for (Class<?> i : k.getInterfaces()) { Method m = samOf(i); if (m != null) return m; }
    return null;
  }
  static Method samOf(Class<?> i) {
    if (!i.isInterface()) return null;
    Method r = null;
    for (Method m : i.getMethods()) if (Modifier.isAbstract(m.getModifiers()) && !overridesObject(m)) { if (r != null && !(r.getName().equals(m.getName()) && r.getParameterCount() == m.getParameterCount())) return null; r = m; }
    return r;
  }
  static boolean overridesObject(Method m) { try { Object.class.getMethod(m.getName(), m.getParameterTypes()); return true; } catch (NoSuchMethodException e) { return false; } }

  boolean anyOpaque() { return opaque || kids.stream().anyMatch(Obs::anyOpaque); }
  String render(boolean sorted, boolean types) {
    List<String> k = kids.stream().map(o -> o.render(sorted, types)).collect(Collectors.toCollection(ArrayList::new));
    if (sorted && unordered) Collections.sort(k);
    return label + (types ? "<" + type + ">" : "") + (k.isEmpty() ? "" : k.toString());
  }
  /** Difference category, or null. */
  static String diff(Obs a, Obs b) {
    if (!a.render(true, false).equals(b.render(true, false))) return "VALUE";
    if (!a.render(false, false).equals(b.render(false, false))) return "ORDER";
    if (!a.render(true, true).equals(b.render(true, true))) return "TYPE";
    return null;
  }
}
