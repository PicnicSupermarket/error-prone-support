package spike;
import com.google.common.collect.*;
import com.google.common.primitives.*;
import java.lang.reflect.*;
import java.math.*;
import java.time.*;
import java.util.*;
import java.util.function.*;
import java.util.stream.*;
import org.reactivestreams.Publisher;
import reactor.core.publisher.*;
/** Suppliers of fresh sample values, by generic type. */
class Gen {
  static class NoInput extends RuntimeException { NoInput(String m) { super(m); } }
  final List<String> log; // calls made to functional arguments
  Gen(List<String> log) { this.log = log; }
  record In(String desc, Supplier<Object> make, boolean hasNull) {}
  static In in(Object v) { return new In(String.valueOf(v), () -> v, v == null); }
  static List<In> ins(Object... v) { return Arrays.stream(v).map(Gen::in).toList(); }

  static Type resolve(Type t, int d) {
    if (d > 5) return String.class;
    if (t instanceof WildcardType w) return w.getLowerBounds().length > 0 ? resolve(w.getLowerBounds()[0], d + 1) : resolve(w.getUpperBounds()[0], d + 1);
    if (t instanceof TypeVariable<?> v) {
      Type b = v.getBounds()[0]; Class<?> r = raw(b, d + 1);
      if (r == Object.class || r == Comparable.class || r == CharSequence.class || r == java.io.Serializable.class) return String.class;
      return resolve(b, d + 1);
    }
    return t;
  }
  static Class<?> raw(Type t, int d) {
    if (d > 8) return Object.class;
    if (t instanceof Class<?> c) return c;
    if (t instanceof ParameterizedType p) return (Class<?>) p.getRawType();
    if (t instanceof GenericArrayType g) return Array.newInstance(raw(resolve(g.getGenericComponentType(), d + 1), d + 1), 0).getClass();
    if (t instanceof TypeVariable<?> v) return raw(v.getBounds()[0], d + 1);
    if (t instanceof WildcardType w) return raw(w.getUpperBounds()[0], d + 1);
    return Object.class;
  }
  static Type arg(Type t, int i) { return t instanceof ParameterizedType p ? resolve(p.getActualTypeArguments()[i], 0) : String.class; }

  List<In> samples(Type t0, int d) {
    Type t = resolve(t0, 0); Class<?> c = raw(t, 0);
    if (d > 4) throw new NoInput("depth");
    if (c.isPrimitive() || Primitives.isWrapperType(c) || c == Number.class) {
      Class<?> p = Primitives.unwrap(c);
      if (p == boolean.class) return ins(false, true);
      if (p == int.class || c == Number.class) return ins(0, 1, -1, 2, 7, Integer.MAX_VALUE, Integer.MIN_VALUE);
      if (p == long.class) return ins(0L, 1L, -1L, 2L, 7L, Long.MAX_VALUE, Long.MIN_VALUE);
      if (p == short.class) return ins((short) 0, (short) 1, (short) -1, Short.MAX_VALUE);
      if (p == byte.class) return ins((byte) 0, (byte) 1, (byte) -1, Byte.MIN_VALUE);
      if (p == char.class) return ins('a', 'b', '\0', '\uffff', ' ');
      if (p == double.class) return ins(0.0, -0.0, 1.5, -2.0, Double.NaN, Double.POSITIVE_INFINITY, 1e10);
      if (p == float.class) return ins(0.0f, -0.0f, 1.5f, -2.0f, Float.NaN, Float.POSITIVE_INFINITY);
    }
    if (c == Void.class) return ins((Object) null);
    if (c == Enum.class) return ins(RoundingMode.UP, RoundingMode.DOWN, RoundingMode.FLOOR);
    if (c == OffsetTime.class) return ins(OffsetTime.parse("01:00+00:00"), OffsetTime.parse("01:00+02:00"));
    if (c == java.time.chrono.ChronoLocalDate.class) return ins(LocalDate.EPOCH, LocalDate.of(2024, 2, 29));
    if (c == java.time.chrono.ChronoLocalDateTime.class) return ins(LocalDateTime.of(1970, 1, 1, 0, 0), LocalDateTime.of(2024, 10, 27, 2, 30));
    if (c == java.time.chrono.ChronoZonedDateTime.class) return samples(ZonedDateTime.class, d);
    if (c == java.util.concurrent.CompletableFuture.class) return List.of(new In("cf", () -> java.util.concurrent.CompletableFuture.completedFuture("a"), false), new In("cfNull", () -> java.util.concurrent.CompletableFuture.completedFuture(null), false), new In("cfFail", () -> java.util.concurrent.CompletableFuture.failedFuture(new IllegalStateException("boom")), false));
    if (c == java.io.InputStream.class) return List.of(new In("in", () -> new java.io.ByteArrayInputStream(new byte[] {97, 10, 98}), false));
    if (c == java.net.URI.class) return ins(java.net.URI.create("file:///tmp/x"));
    if (c == io.micrometer.core.instrument.Tag.class) return ins(io.micrometer.core.instrument.Tag.of("a", "b"), io.micrometer.core.instrument.Tag.of("c", "d"), io.micrometer.core.instrument.Tag.of("a", "e"));
    if (c == com.fasterxml.jackson.databind.ObjectMapper.class) return ins(new com.fasterxml.jackson.databind.ObjectMapper());
    if (c == tools.jackson.databind.ObjectMapper.class) return ins(new tools.jackson.databind.ObjectMapper());
    if (c == com.fasterxml.jackson.databind.JsonNode.class) return ins(com.fasterxml.jackson.databind.node.IntNode.valueOf(3), com.fasterxml.jackson.databind.node.TextNode.valueOf("x"), com.fasterxml.jackson.databind.node.NullNode.getInstance(), com.fasterxml.jackson.databind.node.DoubleNode.valueOf(2.0), com.fasterxml.jackson.databind.node.MissingNode.getInstance());
    if (c == tools.jackson.databind.JsonNode.class) return ins(tools.jackson.databind.node.IntNode.valueOf(3), tools.jackson.databind.node.StringNode.valueOf("x"), tools.jackson.databind.node.NullNode.getInstance(), tools.jackson.databind.node.DoubleNode.valueOf(2.0), tools.jackson.databind.node.MissingNode.getInstance());
    if (c == reactor.test.StepVerifier.LastStep.class || c == reactor.test.StepVerifier.Step.class || c == reactor.test.StepVerifier.FirstStep.class) return List.of(new In("svEmpty", () -> reactor.test.StepVerifier.create(Flux.empty()), false), new In("svA", () -> reactor.test.StepVerifier.create(Flux.just("a")), false), new In("svErr", () -> reactor.test.StepVerifier.create(Flux.error(new IllegalStateException("a"))), false));
    if (c == reactor.test.StepVerifier.class) return List.of(new In("sv", () -> reactor.test.StepVerifier.create(Flux.empty()).expectComplete(), false));
    if (c == reactor.test.publisher.PublisherProbe.class) return List.of(new In("probe", reactor.test.publisher.PublisherProbe::empty, false), new In("probeUsed", () -> { var p = reactor.test.publisher.PublisherProbe.empty(); p.mono().block(); return p; }, false));
    if (c == org.assertj.core.data.Offset.class) return ins(org.assertj.core.data.Offset.offset(0.5), org.assertj.core.data.Offset.offset(0.0));
    if (c == java.nio.file.OpenOption.class) return ins(java.nio.file.StandardOpenOption.READ);
    if (c == SequencedCollection.class) return map(lists(arg(t, 0), d), "seq", l -> new ArrayList<>((List<?>) l));
    if (c == ImmutableMap.Builder.class) return List.of(new In("mb", ImmutableMap::builder, false));
    if (c == ImmutableListMultimap.Builder.class) return List.of(new In("mb", ImmutableListMultimap::builder, false));
    if (c == ImmutableSetMultimap.Builder.class) return List.of(new In("mb", ImmutableSetMultimap::builder, false));
    if (c == ImmutableTable.Builder.class) return List.of(new In("tb", ImmutableTable::builder, false));
    if (c == Table.Cell.class) return ins(Tables.immutableCell("r", "c", "v"));
    if (c == SortedSetMultimap.class) return List.of(new In("ssm", () -> TreeMultimap.create(ImmutableSetMultimap.of("a", "b", "a", "c")), false));
    if (c == Sets.SetView.class) return List.of(new In("sv", () -> Sets.union(ImmutableSet.of("a"), ImmutableSet.of("b")), false));
    if (c == String.class || c == Object.class || c == CharSequence.class || c == Comparable.class) return ins("a", "", "b", "foo", " ", "A", "%s");
    if (c == Class.class) return ins(String.class, Integer.class);
    if (c.isArray()) {
      Class<?> e = c.getComponentType(); Type et = t instanceof GenericArrayType g ? g.getGenericComponentType() : e;
      return lists(et, d).stream().map(l -> new In("array" + l.desc, () -> { List<?> x = (List<?>) l.make.get(); Object a = Array.newInstance(e, x.size()); for (int i = 0; i < x.size(); i++) Array.set(a, i, x.get(i)); return a; }, false)).toList();
    }
    if (c.isEnum()) return Arrays.stream(c.getEnumConstants()).limit(4).map(Gen::in).toList();
    if (c == Optional.class) return plus(new In("Optional.empty", Optional::empty, false), map(samples(arg(t, 0), d + 1), "Optional.of", Optional::of));
    if (c == OptionalInt.class) return ins(OptionalInt.empty(), OptionalInt.of(0), OptionalInt.of(3));
    if (c == OptionalLong.class) return ins(OptionalLong.empty(), OptionalLong.of(0), OptionalLong.of(3));
    if (c == OptionalDouble.class) return ins(OptionalDouble.empty(), OptionalDouble.of(0), OptionalDouble.of(Double.NaN));
    if (c == ImmutableList.class) return map(lists(arg(t, 0), d), "IL", l -> ImmutableList.copyOf((List<?>) l));
    if (c == ImmutableCollection.class) return map(lists(arg(t, 0), d), "IL", l -> ImmutableList.copyOf((List<?>) l));
    if (c == ImmutableSet.class) return map(lists(arg(t, 0), d), "IS", l -> ImmutableSet.copyOf((List<?>) l));
    if (c == ImmutableSortedSet.class) return map(lists(arg(t, 0), d), "ISS", l -> ImmutableSortedSet.copyOf(cl(l)));
    if (c == ImmutableMultiset.class || c == Multiset.class) return map(lists(arg(t, 0), d), "IMS", l -> ImmutableMultiset.copyOf((List<?>) l));
    if (c == ImmutableSortedMultiset.class) return map(lists(arg(t, 0), d), "ISMS", l -> ImmutableSortedMultiset.copyOf(cl(l)));
    if (c == List.class || c == Collection.class || c == Iterable.class || c == ArrayList.class) return map(lists(arg(t, 0), d), "", l -> new ArrayList<>((List<?>) l));
    if (c == Set.class) return map(lists(arg(t, 0), d), "LHS", l -> new LinkedHashSet<>((List<?>) l));
    if (c == SortedSet.class || c == NavigableSet.class) return map(lists(arg(t, 0), d), "TS", l -> new TreeSet<>((List<?>) l));
    if (c == Queue.class || c == Deque.class) return map(lists(arg(t, 0), d), "AD", l -> new ArrayDeque<>((List<?>) l));
    if (c == Iterator.class) return map(lists(arg(t, 0), d), "it", l -> new ArrayList<>((List<?>) l).iterator());
    if (c == ListIterator.class) return map(lists(arg(t, 0), d), "it", l -> new ArrayList<>((List<?>) l).listIterator());
    if (c == Stream.class) return map(lists(arg(t, 0), d), "stream", l -> ((List<?>) l).stream());
    if (c == IntStream.class) return List.of(new In("is0", IntStream::empty, false), new In("is", () -> IntStream.of(2, 1, 2), false), new In("isMax", () -> IntStream.of(Integer.MAX_VALUE, 1), false));
    if (c == LongStream.class) return List.of(new In("ls0", LongStream::empty, false), new In("ls", () -> LongStream.of(2, 1, 2), false));
    if (c == DoubleStream.class) return List.of(new In("ds0", DoubleStream::empty, false), new In("ds", () -> DoubleStream.of(2, 1, 2), false), new In("dsNaN", () -> DoubleStream.of(1, Double.NaN, -0.0, 0.0), false));
    if (c == Map.Entry.class) return pairs(arg(t, 0), arg(t, 1), d, "entry", l -> l.isEmpty() ? Map.entry("k", "v") : l.get(0)).stream().filter(x -> !x.desc.equals("entry[]")).toList();
    if (c == Map.class) return pairs(arg(t, 0), arg(t, 1), d, "map", l -> { Map<Object, Object> m = new LinkedHashMap<>(); for (var e : l) m.put(e.getKey(), e.getValue()); return m; });
    if (c == ImmutableMap.class) return pairs(arg(t, 0), arg(t, 1), d, "imap", l -> { Map<Object, Object> m = new LinkedHashMap<>(); for (var e : l) m.put(e.getKey(), e.getValue()); return ImmutableMap.copyOf(m); });
    if (c == ImmutableSortedMap.class || c == SortedMap.class || c == NavigableMap.class) return pairs(arg(t, 0), arg(t, 1), d, "smap", l -> { TreeMap<Object, Object> m = new TreeMap<>(); for (var e : l) m.put(e.getKey(), e.getValue()); return c == ImmutableSortedMap.class ? ImmutableSortedMap.copyOfSorted((SortedMap) m) : m; });
    if (c == ImmutableListMultimap.class || c == Multimap.class || c == ImmutableMultimap.class || c == ListMultimap.class) return pairs(arg(t, 0), arg(t, 1), d, "lmm", ImmutableListMultimap::copyOf);
    if (c == ImmutableSetMultimap.class || c == SetMultimap.class) return pairs(arg(t, 0), arg(t, 1), d, "smm", ImmutableSetMultimap::copyOf);
    if (c == Comparator.class) return List.of(new In("natural", Comparator::naturalOrder, false), new In("reverse", Comparator::reverseOrder, false), new In("allEqual", () -> (Comparator<Object>) (a, b) -> 0, false));
    if (c == Mono.class) return plus(new In("Mono.empty", Mono::empty, false), plus(new In("Mono.error", () -> Mono.error(new IllegalStateException("boom")), false), map(first(samples(arg(t, 0), d + 1), 3), "Mono.just", Mono::justOrEmpty)));
    if (c == Flux.class || c == Publisher.class) return plus(new In("Flux.error", () -> Flux.just(sampleOne(arg(t, 0), d)).concatWith(Flux.error(new IllegalStateException("boom"))), false), map(lists(arg(t, 0), d), "Flux", l -> Flux.fromIterable((List<?>) l)));
    if (c == Duration.class) return ins(Duration.ZERO, Duration.ofSeconds(90), Duration.ofNanos(-1), Duration.ofDays(400));
    if (c == Instant.class) return ins(Instant.EPOCH, Instant.ofEpochSecond(1, 5), Instant.MIN, Instant.MAX, Instant.parse("2024-02-29T12:34:56Z"));
    if (c == ZoneId.class) return ins(ZoneOffset.UTC, ZoneId.of("Europe/Amsterdam"), ZoneId.of("UTC"));
    if (c == ZoneOffset.class) return ins(ZoneOffset.UTC, ZoneOffset.ofHours(5));
    if (c == LocalDate.class) return ins(LocalDate.EPOCH, LocalDate.of(2024, 2, 29), LocalDate.of(2024, 3, 31));
    if (c == LocalTime.class) return ins(LocalTime.MIDNIGHT, LocalTime.of(1, 30), LocalTime.MAX);
    if (c == LocalDateTime.class) return ins(LocalDateTime.of(1970, 1, 1, 0, 0), LocalDateTime.of(2024, 10, 27, 2, 30), LocalDateTime.of(2024, 3, 31, 2, 30));
    if (c == OffsetDateTime.class) return ins(OffsetDateTime.parse("1970-01-01T00:00Z"), OffsetDateTime.parse("2024-10-27T02:30+02:00"));
    if (c == ZonedDateTime.class) return ins(ZonedDateTime.parse("2024-10-27T02:30+02:00[Europe/Amsterdam]"), ZonedDateTime.parse("2024-10-27T02:30+01:00[Europe/Amsterdam]"), ZonedDateTime.parse("1970-01-01T00:00Z[UTC]"));
    if (c == java.time.temporal.Temporal.class) return ins(Instant.EPOCH, LocalDateTime.of(2024, 10, 27, 2, 30));
    if (c == java.time.temporal.TemporalUnit.class) return ins(java.time.temporal.ChronoUnit.SECONDS, java.time.temporal.ChronoUnit.DAYS, java.time.temporal.ChronoUnit.MONTHS);
    if (c == java.time.temporal.TemporalAmount.class) return ins(Duration.ofSeconds(5), Period.ofMonths(1));
    if (c == Clock.class) return ins(Clock.fixed(Instant.EPOCH, ZoneOffset.UTC));
    if (c == BigDecimal.class) return ins(BigDecimal.ZERO, BigDecimal.ONE, new BigDecimal("1.0"), new BigDecimal("-0.5"));
    if (c == BigInteger.class) return ins(BigInteger.ZERO, BigInteger.ONE, BigInteger.TWO.pow(70));
    if (c == java.nio.charset.Charset.class) return ins(java.nio.charset.StandardCharsets.UTF_8, java.nio.charset.StandardCharsets.UTF_16);
    if (c == Locale.class) return ins(Locale.ROOT, Locale.of("tr"));
    if (c == java.util.regex.Pattern.class) return ins(java.util.regex.Pattern.compile("a+"), java.util.regex.Pattern.compile(","));
    if (c == java.nio.file.Path.class) return ins(java.nio.file.Path.of("a/b"), java.nio.file.Path.of(""), java.nio.file.Path.of("/nonexistent"), java.nio.file.Path.of("/tmp"));
    if (c == java.io.File.class) return ins(new java.io.File("a/b"), new java.io.File(""), new java.io.File("/tmp"));
    if (c == UUID.class) return ins(new UUID(1, 2));
    if (c == StringBuilder.class) return List.of(new In("sb", () -> new StringBuilder("ab"), false));
    if (c == BitSet.class) return List.of(new In("bs", () -> BitSet.valueOf(new long[] {5}), false));
    if (c == com.google.common.base.Splitter.class) return ins(com.google.common.base.Splitter.on(','));
    if (c == com.google.common.base.Joiner.class) return ins(com.google.common.base.Joiner.on(','));
    if (c == com.google.common.hash.HashCode.class) return ins(com.google.common.hash.HashCode.fromInt(5));
    if (c == com.google.common.hash.HashFunction.class) return ins(com.google.common.hash.Hashing.sha256());
    if (Throwable.class.isAssignableFrom(c)) try { Constructor<?> k = (Modifier.isAbstract(c.getModifiers()) ? IllegalStateException.class : c == Throwable.class || c == Exception.class || c == RuntimeException.class ? IllegalStateException.class : c).getConstructor(String.class); return List.of(new In("exc", () -> { try { return k.newInstance("msg"); } catch (Exception e) { throw new RuntimeException(e); } }, false)); } catch (ReflectiveOperationException e) { }
    if (c == Collector.class) return List.of(new In("toList", Collectors::toList, false), new In("toISet", ImmutableSet::toImmutableSet, false));
    if (c == org.reactivestreams.Subscriber.class) throw new NoInput(c.getName());
    if (org.assertj.core.api.Assert.class.isAssignableFrom(c)) return asserts(t, c, d);
    Method sam = Obs.samOf(c);
    if (sam != null) return lambda(t, c, sam, d);
    throw new NoInput(c.getName());
  }
  static <T extends Comparable<T>> List<T> cl(Object o) { return (List<T>) o; }
  Object sampleOne(Type t, int d) { return samples(t, d + 1).get(0).make.get(); }
  static List<In> first(List<In> l, int n) { return l.subList(0, Math.min(n, l.size())); }
  static List<In> plus(In a, List<In> b) { List<In> r = new ArrayList<>(); r.add(a); r.addAll(b); return r; }
  static List<In> map(List<In> l, String p, Function<Object, Object> f) { return l.stream().map(i -> new In(p + "(" + i.desc + ")", () -> f.apply(i.make.get()), i.hasNull)).toList(); }
  List<In> lists(Type e, int d) {
    List<In> s = samples(e, d + 1); List<List<In>> r = new ArrayList<>(); r.add(List.of()); r.add(List.of(s.get(0)));
    int n = s.size();
    r.add(List.of(s.get(n > 2 ? 2 : n - 1), s.get(0), s.get(n > 1 ? 1 : 0)));
    r.add(List.of(s.get(n > 1 ? 1 : 0), s.get(0), s.get(n > 1 ? 1 : 0)));
    if (n > 5) r.add(List.of(s.get(3), s.get(4), s.get(5), s.get(0)));
    return r.stream().map(l -> new In(l.stream().map(In::desc).toList().toString(), () -> { List<Object> o = new ArrayList<>(); for (In i : l) o.add(i.make.get()); return o; }, false)).toList();
  }
  List<In> pairs(Type k, Type v, int d, String p, Function<List<Map.Entry<Object, Object>>, Object> f) {
    List<In> ks = samples(k, d + 1), vs = samples(v, d + 1);
    int[][] is = {{}, {0}, {1, 0}, {0, 2, 1}}; List<In> r = new ArrayList<>();
    for (int[] x : is) { r.add(new In(p + Arrays.toString(x), () -> { List<Map.Entry<Object, Object>> l = new ArrayList<>(); for (int i : x) l.add(new AbstractMap.SimpleImmutableEntry<>(ks.get(i % ks.size()).make.get(), vs.get((i + 1) % vs.size()).make.get())); return f.apply(l); }, false)); }
    return r;
  }
  /** Assertion objects: use any `Assertions.assertThat` overload that yields the type. */
  List<In> asserts(Type t, Class<?> c, int d) {
    for (Method m : org.assertj.core.api.Assertions.class.getMethods())
      if (m.getName().equals("assertThat") && m.getParameterCount() == 1 && c.isAssignableFrom(m.getReturnType()) && !(m.getGenericParameterTypes()[0] instanceof TypeVariable) && m.getParameterTypes()[0] != org.assertj.core.api.AssertProvider.class)
        try { return first(samples(m.getGenericParameterTypes()[0], d + 1), 5).stream().map(i -> new In("assertThat(" + i.desc + ")", () -> { try { return m.invoke(null, i.make.get()); } catch (ReflectiveOperationException e) { throw new RuntimeException(e); } }, false)).toList(); } catch (NoInput e) { }
    if (c.isAssignableFrom(org.assertj.core.api.ObjectAssert.class)) return List.of(new In("assertThat(a)", () -> org.assertj.core.api.Assertions.assertThat((Object) "a"), false));
    throw new NoInput(c.getName());
  }
  /** A deterministic, logging implementation of a functional interface; two variants. */
  List<In> lambda(Type t, Class<?> c, Method sam, int d) {
    Type rt = sam.getGenericReturnType();
    if (rt instanceof TypeVariable<?> v) { int ix = Arrays.asList(c.getTypeParameters()).indexOf(v); if (ix >= 0) rt = arg(t, ix); }
    Type rtype = rt;
    List<In> rs = raw(resolve(rt, 0), 0) == void.class ? null : samples(rt, d + 1);
    List<In> out = new ArrayList<>();
    for (int variant : rs == null && sam.getExceptionTypes().length > 0 ? new int[] {0, 2, 3, 4, 5, 6} : new int[] {0, 1, 2}) {
      if (variant == 2 && rs == null && sam.getExceptionTypes().length == 0) continue;
      out.add(new In("fn" + variant, () -> Proxy.newProxyInstance(Gen.class.getClassLoader(), new Class<?>[] {c}, (p, m, a) -> {
        if (m.getDeclaringClass() == Object.class) return switch (m.getName()) { case "toString" -> "fn" + variant; case "hashCode" -> 1; default -> p == a[0]; };
        if (m.isDefault()) return InvocationHandler.invokeDefault(p, m, a);
        String s = a == null ? "" : Obs.of(List.of()).label() + Arrays.stream(a).map(x -> x instanceof BaseStream || x instanceof Publisher || x instanceof Iterator ? "?" : String.valueOf(x).replaceAll("@[0-9a-f]+", "@")).toList();
        log.add(c.getSimpleName() + s);
        if (variant == 2) throw new IllegalStateException("from fn");
        if (variant > 2) throw variant == 3 ? new IllegalStateException("a") : variant == 4 ? new IllegalArgumentException("a") : variant == 5 ? new java.io.IOException("a") : new NullPointerException("a");
        return rs == null ? null : rs.get(Math.floorMod(s.hashCode() + variant, rs.size())).make.get();
      }), false));
    }
    return out;
  }
}
