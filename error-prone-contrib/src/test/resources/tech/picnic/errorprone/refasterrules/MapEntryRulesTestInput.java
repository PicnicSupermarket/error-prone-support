package tech.picnic.errorprone.refasterrules;

import com.google.common.collect.ImmutableSet;
import com.google.common.collect.Maps;
import java.util.AbstractMap;
import java.util.Comparator;
import java.util.Map;
import tech.picnic.errorprone.refaster.test.RefasterRuleCollectionTestCase;

final class MapEntryRulesTest implements RefasterRuleCollectionTestCase {
  ImmutableSet<Map.Entry<String, Integer>> testMapEntry() {
    return ImmutableSet.of(
        Maps.immutableEntry(null, 1),
        Maps.immutableEntry("foo", null),
        Maps.immutableEntry("bar", 2),
        new AbstractMap.SimpleImmutableEntry<>(null, 3),
        new AbstractMap.SimpleImmutableEntry<>("baz", null),
        new AbstractMap.SimpleImmutableEntry<>("qux", 4));
  }

  ImmutableSet<Comparator<Map.Entry<Integer, String>>> testComparingByKey() {
    return ImmutableSet.of(
        Comparator.comparing(Map.Entry::getKey),
        Map.Entry.comparingByKey(Comparator.naturalOrder()));
  }

  Comparator<Map.Entry<Integer, String>> testComparingByKeyWithComparator() {
    return Comparator.comparing(Map.Entry::getKey, Comparator.comparingInt(i -> i * 2));
  }

  ImmutableSet<Comparator<Map.Entry<Integer, String>>> testComparingByValue() {
    return ImmutableSet.of(
        Comparator.comparing(Map.Entry::getValue),
        Map.Entry.comparingByValue(Comparator.naturalOrder()));
  }

  Comparator<Map.Entry<Integer, String>> testComparingByValueWithComparator() {
    return Comparator.comparing(Map.Entry::getValue, Comparator.comparingInt(String::length));
  }
}
