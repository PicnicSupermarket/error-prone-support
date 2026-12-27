package tech.picnic.errorprone.refasterrules;

import static org.assertj.core.api.Assertions.assertThat;

import com.google.common.collect.ImmutableSet;
import com.google.common.collect.Iterables;
import org.assertj.core.api.AbstractAssert;
import org.assertj.core.api.AbstractIntegerAssert;
import tech.picnic.errorprone.refaster.test.RefasterRuleCollectionTestCase;

final class AssertJIterableRulesTest implements RefasterRuleCollectionTestCase {
  void testAssertThatIsEmpty() {
    assertThat(ImmutableSet.of(1)).isEmpty();
    assertThat(ImmutableSet.of(2)).isEmpty();
  }

  ImmutableSet<AbstractAssert<?, ?>> testAssertThatIsNotEmpty() {
    return ImmutableSet.of(
        assertThat(ImmutableSet.of(1)).isNotEmpty(), assertThat(ImmutableSet.of(2)).isNotEmpty());
  }

  ImmutableSet<AbstractIntegerAssert<?>> testAssertThatSize() {
    return ImmutableSet.of(
        assertThat(ImmutableSet.of(1)).size(), assertThat(ImmutableSet.of(2)).size());
  }

  ImmutableSet<AbstractAssert<?, ?>> testAssertThatContains() {
    return ImmutableSet.of(
        assertThat(ImmutableSet.<Object>of(1).contains(new Integer[] {2})).isTrue(),
        assertThat(ImmutableSet.of(3)).contains(4));
  }

  ImmutableSet<AbstractAssert<?, ?>> testAssertThatDoesNotContain() {
    return ImmutableSet.of(
        assertThat(ImmutableSet.<Object>of(1).contains(new Integer[] {2})).isFalse(),
        assertThat(ImmutableSet.of(3)).doesNotContain(4));
  }

  AbstractAssert<?, ?> testAssertThatContainsAll() {
    return assertThat(ImmutableSet.of(1)).containsAll(ImmutableSet.of(2));
  }

  ImmutableSet<AbstractAssert<?, ?>> testAssertThatContainsExactly() {
    return ImmutableSet.of(
        assertThat(Iterables.getOnlyElement(ImmutableSet.of(new Object())))
            .isEqualTo(new String[] {"foo"}),
        assertThat(ImmutableSet.of(new Object())).containsExactly("bar"));
  }
}
