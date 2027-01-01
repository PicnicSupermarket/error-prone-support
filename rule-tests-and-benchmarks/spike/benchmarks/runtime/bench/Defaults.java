package bench;

import com.google.common.collect.*;
import java.math.*;
import java.nio.charset.*;
import java.nio.file.*;
import java.time.*;
import java.time.chrono.*;
import java.time.temporal.*;
import java.util.*;
import java.util.function.*;
import java.util.regex.Pattern;
import java.util.stream.*;
import org.reactivestreams.Publisher;
import reactor.core.publisher.*;

/**
 * Default inputs: a method provides values of its return type. Its parameters are provided in turn;
 * an `int size` is the benchmark's size, and an `int i` the index of an element.
 */
public final class Defaults {
  // Once per benchmark.
  public static boolean bool() { return true; }
  public static byte aByte() { return 42; }
  public static short aShort() { return 42; }
  public static int anInt(int i) { return 1 + i; }
  public static long aLong(int i) { return 1 + i; }
  public static float aFloat(int i) { return 4.2F + i; }
  public static double aDouble(int i) { return 4.2 + i; }
  public static char aChar() { return 'a'; }
  public static String string(int i) { return "value-" + i; }
  public static Number number(int i) { return 42 + i; }
  public static BigDecimal bigDecimal(int i) { return new BigDecimal("4.2").add(BigDecimal.valueOf(i)); }
  public static BigInteger bigInteger(int i) { return BigInteger.valueOf(42 + i); }
  public static RoundingMode anEnum() { return RoundingMode.HALF_UP; }
  public static <T> Class<T> clazz(Class<T> type) { return type; }
  public static Throwable throwable() { return new IllegalStateException("message"); }
  public static Duration duration(int i) { return Duration.ofSeconds(90 + i); }
  public static Instant instant(int i) { return Instant.ofEpochSecond(1_700_000_000L + i); }
  public static ZoneId zoneId() { return ZoneId.of("Europe/Amsterdam"); }
  public static ZoneOffset zoneOffset() { return ZoneOffset.UTC; }
  public static LocalDate localDate(int i) { return LocalDate.of(2024, 2, 1).plusDays(i); }
  public static LocalTime localTime() { return LocalTime.of(12, 34); }
  public static LocalDateTime localDateTime(LocalDate d, LocalTime t) { return d.atTime(t); }
  public static OffsetTime offsetTime(LocalTime t, ZoneOffset z) { return t.atOffset(z); }
  public static OffsetDateTime offsetDateTime(LocalDateTime d, ZoneOffset z) { return d.atOffset(z); }
  public static ZonedDateTime zonedDateTime(LocalDateTime d, ZoneId z) { return d.atZone(z); }
  public static ChronoUnit chronoUnit() { return ChronoUnit.SECONDS; }
  public static Clock clock(Instant i, ZoneId z) { return Clock.fixed(i, z); }
  public static Charset charset() { return StandardCharsets.UTF_8; }
  public static Locale locale() { return Locale.ROOT; }
  public static Pattern pattern() { return Pattern.compile("a.*"); }
  public static UUID uuid() { return new UUID(1, 2); }
  public static java.net.URI uri() { return java.net.URI.create("https://example.com/"); }
  public static <T> T[] array(IntFunction<T> element, int size, Class<T> type) { return IntStream.range(0, size).mapToObj(element).toArray(n -> (T[]) java.lang.reflect.Array.newInstance(type, n)); }
  public static int[] intArray(int size) { return IntStream.range(0, size).toArray(); }
  public static long[] longArray(int size) { return LongStream.range(0, size).toArray(); }
  public static double[] doubleArray(int size) { return IntStream.range(0, size).asDoubleStream().toArray(); }
  public static byte[] byteArray(int size) { return new byte[size]; }
  public static char[] charArray(int size) { return new char[size]; }
  public static short[] shortArray(int size) { return new short[size]; }
  public static float[] floatArray(int size) { return new float[size]; }
  public static boolean[] booleanArray(int size) { return new boolean[size]; }
  public static Void aVoid() { return null; }
  public static <T> java.util.concurrent.CompletableFuture<T> future(T value) { return java.util.concurrent.CompletableFuture.completedFuture(value); }
  public static <T> Optional<T> optional(T value) { return Optional.of(value); }
  public static OptionalInt optionalInt(int i) { return OptionalInt.of(i); }
  public static OptionalLong optionalLong(long i) { return OptionalLong.of(i); }
  public static OptionalDouble optionalDouble(double i) { return OptionalDouble.of(i); }
  public static <T> List<T> list(ImmutableList<T> l) { return new ArrayList<>(l); }
  public static <T> Set<T> set(ImmutableList<T> l) { return new HashSet<>(l); }
  public static <T extends Comparable<? super T>> NavigableSet<T> navigableSet(ImmutableList<T> l) { return new TreeSet<>(l); }
  public static <T> Deque<T> deque(ImmutableList<T> l) { return new ArrayDeque<>(l); }
  public static <K, V> Map<K, V> map(ImmutableMap<K, V> m) { return new HashMap<>(m); }
  public static <T> ImmutableList<T> immutableList(IntFunction<T> element, int size) { return IntStream.range(0, size).mapToObj(element).collect(ImmutableList.toImmutableList()); }
  public static <T> ImmutableSet<T> immutableSet(ImmutableList<T> l) { return ImmutableSet.copyOf(l); }
  public static <T extends Comparable<? super T>> ImmutableSortedSet<T> immutableSortedSet(ImmutableList<T> l) { return ImmutableSortedSet.copyOf(l); }
  public static <T> ImmutableMultiset<T> immutableMultiset(ImmutableList<T> l) { return ImmutableMultiset.copyOf(l); }
  public static <T extends Comparable<? super T>> ImmutableSortedMultiset<T> immutableSortedMultiset(ImmutableList<T> l) { return ImmutableSortedMultiset.copyOf(l); }
  public static <K, V> Map.Entry<K, V> entry(K k, V v) { return Map.entry(k, v); }
  public static <K, V> ImmutableMap<K, V> immutableMap(ImmutableSet<K> ks, V v) { return Maps.toMap(ks, k -> v); }
  public static <K extends Comparable<? super K>, V> ImmutableSortedMap<K, V> immutableSortedMap(ImmutableMap<K, V> m) { return ImmutableSortedMap.copyOf(m); }
  public static <K, V> ImmutableListMultimap<K, V> immutableListMultimap(ImmutableMap<K, V> m) { return ImmutableListMultimap.copyOf(m.entrySet()); }
  public static <K, V> ImmutableSetMultimap<K, V> immutableSetMultimap(ImmutableMap<K, V> m) { return ImmutableSetMultimap.copyOf(m.entrySet()); }
  public static <T extends Comparable<? super T>> Comparator<T> comparator() { return Comparator.naturalOrder(); }
  public static <T> Collector<T, ?, List<T>> collector() { return Collectors.toList(); }
  public static <T> Mono<T> mono(T value) { return Mono.justOrEmpty(value).hide(); }
  public static <T> Flux<T> flux(ImmutableList<T> l) { return Flux.fromIterable(l).hide(); }
  public static Path path() { return Path.of("a", "b"); }
  public static java.io.File file(Path p) { return p.toFile(); }

  // Anew for each invocation.
  @Fresh public static <T> Iterator<T> iterator(ImmutableList<T> l) { return l.iterator(); }
  @Fresh public static <T> ListIterator<T> listIterator(ImmutableList<T> l) { return l.listIterator(); }
  @Fresh public static <T> Stream<T> stream(ImmutableList<T> l) { return l.stream(); }
  @Fresh public static IntStream intStream(int size) { return IntStream.range(0, size); }
  @Fresh public static LongStream longStream(int size) { return LongStream.range(0, size); }
  @Fresh public static DoubleStream doubleStream(int size) { return IntStream.range(0, size).asDoubleStream(); }
  @Fresh public static StringBuilder stringBuilder(String s) { return new StringBuilder(s); }
  @Fresh public static <K, V> ImmutableMap.Builder<K, V> immutableMapBuilder() { return ImmutableMap.builder(); }

  @Fresh public static java.io.InputStream inputStream(byte[] b) { return new java.io.ByteArrayInputStream(b); }

  @interface Fresh {}
}
