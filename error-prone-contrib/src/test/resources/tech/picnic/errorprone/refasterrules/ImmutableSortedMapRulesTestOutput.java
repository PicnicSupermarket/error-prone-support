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
    return ImmutableSortedMap.orderedBy(Comparator.comparingInt(String::length));
  }

  ImmutableSortedMap.Builder<String, Integer> testImmutableSortedMapNaturalOrder() {
    return ImmutableSortedMap.naturalOrder();
  }

  ImmutableSortedMap.Builder<String, Integer> testImmutableSortedMapReverseOrder() {
    return ImmutableSortedMap.reverseOrder();
  }

  ImmutableSortedMap<String, Integer> testImmutableSortedMapOf() {
    return ImmutableSortedMap.of();
  }

  ImmutableSortedMap<String, Integer> testImmutableSortedMapOfWithComparableAndObject() {
    return ImmutableSortedMap.of("foo", 1);
  }

  ImmutableSet<ImmutableSortedMap<String, Integer>>
      testImmutableSortedMapOfEntryGetKeyEntryGetValue() {
    return ImmutableSet.of(
        ImmutableSortedMap.of(Map.entry("foo", 1).getKey(), Map.entry("foo", 1).getValue()),
        ImmutableSortedMap.of(Map.entry("bar", 2).getKey(), Map.entry("bar", 2).getValue()));
  }

  ImmutableSet<ImmutableSortedMap<String, Integer>> testImmutableSortedMapCopyOf() {
    return ImmutableSet.of(
        ImmutableSortedMap.copyOf(ImmutableSortedMap.of("foo", 1)),
        ImmutableSortedMap.copyOf(ImmutableSortedMap.of("bar", 2)),
        ImmutableSortedMap.copyOf(MAP),
        ImmutableSortedMap.copyOf(ImmutableSortedMap.of("qux", 4)),
        ImmutableSortedMap.copyOf(Iterables.cycle(Map.entry("quux", 5))),
        ImmutableSortedMap.copyOf(ImmutableSortedMap.of("corge", 6).entrySet()),
        ImmutableSortedMap.copyOf(
            Iterables.<Map.Entry<String, ? extends Integer>>cycle(Map.entry("grault", 7))),
        ImmutableSortedMap.copyOf(Iterables.cycle(Map.entry("garply", 8))),
        ImmutableSortedMap.copyOf(ImmutableSortedMap.of("waldo", 9).entrySet()),
        ImmutableSortedMap.copyOf(
            ImmutableSet.<Map.Entry<String, ? extends Integer>>of(Map.entry("fred", 10))));
  }

  Collector<Integer, ?, ImmutableSortedMap<String, Double>> testToImmutableSortedMap() {
    return toImmutableSortedMap(String::valueOf, Double::valueOf);
  }

  Collector<Integer, ?, ImmutableSortedMap<String, Double>>
      testToImmutableSortedMapWithBinaryOperator() {
    return toImmutableSortedMap(String::valueOf, Double::valueOf, Double::sum);
  }
}
