package tech.picnic.errorprone.refasterrules;

import static org.assertj.core.api.Assertions.assertThat;

import com.google.common.collect.ImmutableBiMap;
import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import com.google.common.collect.ImmutableMultiset;
import com.google.common.collect.ImmutableSet;
import com.google.common.collect.ImmutableSortedMap;
import com.google.common.collect.ImmutableSortedMultiset;
import com.google.common.collect.ImmutableSortedSet;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.TreeMap;
import java.util.TreeSet;
import org.assertj.core.api.AbstractAssert;
import org.assertj.core.api.AbstractObjectAssert;
import org.assertj.core.api.MapAssert;
import tech.picnic.errorprone.refaster.test.RefasterRuleCollectionTestCase;

final class AssertJMapRulesTest implements RefasterRuleCollectionTestCase {
  @Override
  public ImmutableSet<Object> elidedTypesAndStaticImports() {
    return ImmutableSet.of(
        ArrayList.class,
        HashMap.class,
        HashSet.class,
        ImmutableBiMap.class,
        ImmutableList.class,
        ImmutableMultiset.class,
        ImmutableSortedMap.class,
        ImmutableSortedMultiset.class,
        ImmutableSortedSet.class,
        LinkedHashMap.class,
        TreeMap.class,
        TreeSet.class);
  }

  void testAbstractMapAssertIsEmpty() {
    assertThat(ImmutableMap.of(1, 0)).containsExactlyEntriesOf(ImmutableMap.of(1, 2));
    assertThat(ImmutableMap.of(2, 0)).containsExactlyEntriesOf(ImmutableMap.of());
    assertThat(ImmutableMap.of(3, 0))
        .containsExactlyInAnyOrderEntriesOf(ImmutableMap.of(1, 2, 3, 4));
    assertThat(ImmutableMap.of(4, 0)).containsExactlyInAnyOrderEntriesOf(ImmutableMap.of());
    assertThat(ImmutableMap.of(5, 0)).hasSameSizeAs(ImmutableMap.of(1, 2));
    assertThat(ImmutableMap.of(6, 0)).hasSameSizeAs(ImmutableMap.of());
    assertThat(ImmutableMap.of(7, 0)).isEqualTo(ImmutableMap.of("foo", "bar"));
    assertThat(ImmutableMap.of(8, 0)).isEqualTo(ImmutableMap.of());
    assertThat(ImmutableMap.of(9, 0)).containsOnlyKeys(ImmutableList.of(1));
    assertThat(ImmutableMap.of(10, 0)).containsOnlyKeys(ImmutableList.of());
    assertThat(ImmutableMap.of(11, 0)).containsExactly();
    assertThat(ImmutableMap.of(12, 0)).containsOnly();
    assertThat(ImmutableMap.of(13, 0)).containsOnlyKeys();
  }

  void testAssertThatIsEmpty() {
    assertThat(ImmutableMap.of(1, 0)).hasSize(0);
    assertThat(ImmutableMap.of(2, 0).isEmpty()).isTrue();
    assertThat(ImmutableMap.of(3, 0).size()).isEqualTo(0L);
    assertThat(ImmutableMap.of(4, 0).size()).isNotPositive();
    assertThat(ImmutableMap.of(5, 0).keySet()).isEmpty();
    assertThat(ImmutableMap.of(6, 0).values()).isEmpty();
    assertThat(ImmutableMap.of(7, 0).entrySet()).isEmpty();
  }

  ImmutableSet<MapAssert<Integer, Integer>> testAbstractMapAssertIsNotEmpty() {
    return ImmutableSet.of(
        assertThat(ImmutableMap.of(1, 0)).isNotEqualTo(ImmutableMap.of("foo", "bar")),
        assertThat(ImmutableMap.of(2, 0)).isNotEqualTo(ImmutableMap.of()));
  }

  ImmutableSet<AbstractAssert<?, ?>> testAssertThatIsNotEmpty() {
    return ImmutableSet.of(
        assertThat(ImmutableMap.of(1, 0).isEmpty()).isFalse(),
        assertThat(ImmutableMap.of(2, 0).size()).isNotEqualTo(0),
        assertThat(ImmutableMap.of(3, 0).size()).isPositive(),
        assertThat(ImmutableMap.of(4, 0).keySet()).isNotEmpty(),
        assertThat(ImmutableMap.of(5, 0).values()).isNotEmpty(),
        assertThat(ImmutableMap.of(6, 0).entrySet()).isNotEmpty());
  }

  MapAssert<Integer, Integer> testAbstractMapAssertContainsExactlyInAnyOrderEntriesOf() {
    return assertThat(ImmutableMap.of(1, 2, 3, 4)).isEqualTo(ImmutableMap.of(1, 2, 3, 4));
  }

  MapAssert<Integer, Integer> testAbstractMapAssertContainsExactlyEntriesOfImmutableMapOf() {
    return assertThat(ImmutableMap.of(1, 2))
        .containsExactlyInAnyOrderEntriesOf(ImmutableMap.of(1, 2));
  }

  ImmutableSet<AbstractAssert<?, ?>> testAssertThatHasSize() {
    return ImmutableSet.of(
        assertThat(ImmutableMap.of(1, 2).size()).isEqualTo(1),
        assertThat(ImmutableMap.of(3, 4).keySet()).hasSize(1),
        assertThat(ImmutableMap.of(5, 6).values()).hasSize(1),
        assertThat(ImmutableMap.of(7, 8).entrySet()).hasSize(1));
  }

  MapAssert<Integer, Integer> testAbstractMapAssertHasSameSizeAs() {
    return assertThat(ImmutableMap.of(1, 2)).hasSize(ImmutableMap.of(3, 4).size());
  }

  ImmutableSet<AbstractAssert<?, ?>> testAssertThatContainsKey() {
    return ImmutableSet.of(
        assertThat(ImmutableMap.<Object, Integer>of(1, 2).containsKey(new Integer[] {3})).isTrue(),
        assertThat(ImmutableMap.of(4, 5).containsKey(6)).isTrue(),
        assertThat(ImmutableMap.<Object, Integer>of(7, 8).keySet()).contains(new Integer[] {9}),
        assertThat(ImmutableMap.of(10, 11).keySet()).contains(12));
  }

  ImmutableSet<AbstractAssert<?, ?>> testAssertThatDoesNotContainKey() {
    return ImmutableSet.of(
        assertThat(ImmutableMap.<Object, Integer>of(1, 2).containsKey(new Integer[] {3})).isFalse(),
        assertThat(ImmutableMap.of(4, 5).containsKey(6)).isFalse(),
        assertThat(ImmutableMap.<Object, Integer>of(7, 8).keySet())
            .doesNotContain(new Integer[] {9}),
        assertThat(ImmutableMap.of(10, 11).keySet()).doesNotContain(12));
  }

  ImmutableSet<AbstractAssert<?, ?>> testAssertThatContainsOnlyKeysObject() {
    return ImmutableSet.of(
        assertThat(ImmutableMap.<Object, Integer>of(1, 2).keySet())
            .containsExactly(new Integer[] {3}),
        assertThat(ImmutableMap.of(4, 5).keySet()).containsExactly(6));
  }

  AbstractAssert<?, ?> testAssertThatContainsOnlyKeysIterable() {
    return assertThat(ImmutableMap.of(1, 2).keySet()).hasSameElementsAs(ImmutableSet.of(3));
  }

  ImmutableSet<AbstractAssert<?, ?>> testAssertThatContainsValue() {
    return ImmutableSet.of(
        assertThat(ImmutableMap.<Integer, Object>of(1, 2).containsValue(new Integer[] {3}))
            .isTrue(),
        assertThat(ImmutableMap.of(4, 5).containsValue(6)).isTrue(),
        assertThat(ImmutableMap.<Integer, Object>of(7, 8).values()).contains(new Integer[] {9}),
        assertThat(ImmutableMap.of(10, 11).values()).contains(12));
  }

  ImmutableSet<AbstractAssert<?, ?>> testAssertThatDoesNotContainValue() {
    return ImmutableSet.of(
        assertThat(ImmutableMap.<Integer, Object>of(1, 2).containsValue(new Integer[] {3}))
            .isFalse(),
        assertThat(ImmutableMap.of(4, 5).containsValue(6)).isFalse(),
        assertThat(ImmutableMap.<Integer, Object>of(7, 8).values())
            .doesNotContain(new Integer[] {9}),
        assertThat(ImmutableMap.of(10, 11).values()).doesNotContain(12));
  }

  AbstractObjectAssert<?, ?> testAssertThatMapContainsEntry() {
    return assertThat(ImmutableMap.of(1, 2).get(1)).isEqualTo(2);
  }
}
