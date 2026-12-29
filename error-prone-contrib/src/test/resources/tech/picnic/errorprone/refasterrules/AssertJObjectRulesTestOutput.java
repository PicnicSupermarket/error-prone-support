package tech.picnic.errorprone.refasterrules;

import static org.assertj.core.api.Assertions.assertThat;

import com.google.common.collect.ImmutableSet;
import org.assertj.core.api.AbstractAssert;
import tech.picnic.errorprone.refaster.test.RefasterRuleCollectionTestCase;

final class AssertJObjectRulesTest implements RefasterRuleCollectionTestCase {
  ImmutableSet<AbstractAssert<?, ?>> testAssertThatIsInstanceOfClass() {
    return ImmutableSet.of(
        assertThat(ImmutableSet.of() instanceof ImmutableSet<?>).isTrue(),
        assertThat("foo").isInstanceOf(String.class));
  }

  AbstractAssert<?, ?> testAssertThatIsInstanceOf() {
    return assertThat("foo").isInstanceOf(String.class);
  }

  ImmutableSet<AbstractAssert<?, ?>> testAssertThatIsNotInstanceOfClass() {
    return ImmutableSet.of(
        assertThat(ImmutableSet.of() instanceof ImmutableSet<?>).isFalse(),
        assertThat("foo").isNotInstanceOf(String.class));
  }

  AbstractAssert<?, ?> testAssertThatIsEqualTo() {
    return assertThat("foo").isEqualTo("bar");
  }

  AbstractAssert<?, ?> testAssertThatIsNotEqualTo() {
    return assertThat("foo").isNotEqualTo("bar");
  }

  AbstractAssert<?, ?> testAssertThatHasToString() {
    return assertThat(new Object()).hasToString("foo");
  }

  ImmutableSet<AbstractAssert<?, ?>> testAssertThatIsSameAs() {
    return ImmutableSet.of(
        assertThat(null == "foo").isTrue(),
        assertThat("bar").isSameAs("baz"),
        assertThat(null != "qux").isFalse(),
        assertThat("quux").isSameAs("corge"));
  }

  ImmutableSet<AbstractAssert<?, ?>> testAssertThatIsNotSameAs() {
    return ImmutableSet.of(
        assertThat(null == "foo").isFalse(),
        assertThat("bar").isNotSameAs("baz"),
        assertThat(null != "qux").isTrue(),
        assertThat("quux").isNotSameAs("corge"));
  }

  AbstractAssert<?, ?> testAssertThatHasSameHashCodeAs() {
    return assertThat("foo").hasSameHashCodeAs("bar");
  }
}
