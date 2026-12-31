package tech.picnic.errorprone.refasterrules;

import static com.google.common.collect.ImmutableSortedMap.toImmutableSortedMap;
import static java.util.Comparator.naturalOrder;

import com.google.common.collect.ImmutableSet;
import com.google.common.collect.ImmutableSortedMap;
import com.google.common.collect.Iterables;
import com.google.common.collect.Streams;
import java.util.Comparator;
import java.util.Map;
import java.util.stream.Collector;
import java.util.stream.Stream;
import tech.picnic.errorprone.refaster.test.RefasterRuleCollectionTestCase;

final class ImmutableSortedMapRulesTest implements RefasterRuleCollectionTestCase {
  private static final ImmutableSortedMap<String, ? extends Integer> MAP =
      ImmutableSortedMap.of("baz", 3);

  @Override
  public ImmutableSet<Object> elidedTypesAndStaticImports() {
    return ImmutableSet.of(
        Stream.class, Streams.class, naturalOrder(), toImmutableSortedMap(null, null));
  }

  ImmutableSortedMap.Builder<String, Integer> testImmutableSortedMapOrderedBy() {
    return new ImmutableSortedMap.Builder<>(Comparator.comparingInt(String::length));
  }

  ImmutableSortedMap.Builder<String, Integer> testImmutableSortedMapNaturalOrder() {
    return ImmutableSortedMap.orderedBy(Comparator.<String>naturalOrder());
  }

  ImmutableSortedMap.Builder<String, Integer> testImmutableSortedMapReverseOrder() {
    return ImmutableSortedMap.orderedBy(Comparator.<String>reverseOrder());
  }

  ImmutableSortedMap<String, Integer> testImmutableSortedMapOf() {
    return ImmutableSortedMap.<String, Integer>naturalOrder().buildOrThrow();
  }

  ImmutableSortedMap<String, Integer> testImmutableSortedMapOfWithComparableAndObject() {
    return ImmutableSortedMap.<String, Integer>naturalOrder().put("foo", 1).buildOrThrow();
  }

  ImmutableSet<ImmutableSortedMap<String, Integer>>
      testImmutableSortedMapOfEntryGetKeyEntryGetValue() {
    return ImmutableSet.of(
        ImmutableSortedMap.<String, Integer>naturalOrder().put(Map.entry("foo", 1)).buildOrThrow(),
        Stream.of(Map.entry("bar", 2))
            .collect(toImmutableSortedMap(Map.Entry::getKey, Map.Entry::getValue)));
  }

  ImmutableSet<ImmutableSortedMap<String, Integer>> testImmutableSortedMapCopyOf() {
    return ImmutableSet.of(
        ImmutableSortedMap.copyOf(ImmutableSortedMap.of("foo", 1), naturalOrder()),
        ImmutableSortedMap.copyOf(ImmutableSortedMap.of("bar", 2).entrySet()),
        ImmutableSortedMap.copyOf(MAP.entrySet()),
        ImmutableSortedMap.<String, Integer>naturalOrder()
            .putAll(ImmutableSortedMap.of("qux", 4))
            .buildOrThrow(),
        ImmutableSortedMap.copyOf(Iterables.cycle(Map.entry("quux", 5)), naturalOrder()),
        ImmutableSortedMap.<String, Integer>naturalOrder()
            .putAll(ImmutableSortedMap.of("corge", 6).entrySet())
            .buildOrThrow(),
        ImmutableSortedMap.<String, Integer>naturalOrder()
            .putAll(Iterables.<Map.Entry<String, ? extends Integer>>cycle(Map.entry("grault", 7)))
            .buildOrThrow(),
        Streams.stream(Iterables.cycle(Map.entry("garply", 8)))
            .collect(toImmutableSortedMap(Map.Entry::getKey, Map.Entry::getValue)),
        ImmutableSortedMap.of("waldo", 9).entrySet().stream()
            .collect(toImmutableSortedMap(Map.Entry::getKey, Map.Entry::getValue)),
        ImmutableSet.<Map.Entry<String, ? extends Integer>>of(Map.entry("fred", 10)).stream()
            .collect(toImmutableSortedMap(Map.Entry::getKey, Map.Entry::getValue)));
  }

  Collector<Integer, ?, ImmutableSortedMap<String, Double>> testToImmutableSortedMap() {
    return toImmutableSortedMap(naturalOrder(), String::valueOf, Double::valueOf);
  }

  Collector<Integer, ?, ImmutableSortedMap<String, Double>>
      testToImmutableSortedMapWithBinaryOperator() {
    return toImmutableSortedMap(naturalOrder(), String::valueOf, Double::valueOf, Double::sum);
  }
}
