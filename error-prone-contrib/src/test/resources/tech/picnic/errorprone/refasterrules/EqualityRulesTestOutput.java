package tech.picnic.errorprone.refasterrules;

import static java.util.function.Predicate.isEqual;
import static java.util.function.Predicate.not;

import com.google.common.collect.BoundType;
import com.google.common.collect.ImmutableSet;
import java.math.RoundingMode;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Predicate;
import java.util.stream.Stream;
import tech.picnic.errorprone.refaster.test.RefasterRuleCollectionTestCase;

final class EqualityRulesTest implements RefasterRuleCollectionTestCase {
  @Override
  public ImmutableSet<Object> elidedTypesAndStaticImports() {
    return ImmutableSet.of(Objects.class, Optional.class, not(null));
  }

  ImmutableSet<Boolean> testEqualToWithEnum() {
    return ImmutableSet.of(
        RoundingMode.UP == RoundingMode.DOWN,
        RoundingMode.UP == RoundingMode.DOWN,
        RoundingMode.UP == RoundingMode.DOWN,
        RoundingMode.UP != RoundingMode.DOWN,
        RoundingMode.UP != RoundingMode.DOWN,
        RoundingMode.UP != RoundingMode.DOWN);
  }

  ImmutableSet<Predicate<RoundingMode>> testEqualTo() {
    return ImmutableSet.of(
        isEqual(RoundingMode.valueOf("foo")),
        v -> v == RoundingMode.DOWN,
        RoundingMode.valueOf("bar")::equals,
        v -> v == RoundingMode.UP);
  }

  ImmutableSet<Boolean> testObjectEquals() {
    // XXX: When boxing is involved this rule seems to break. Example:
    // `Stream.of(1).anyMatch(e -> Integer.MIN_VALUE.equals(e))`.
    return ImmutableSet.of(
        Stream.of("foo").anyMatch(s -> toString().equals(s)),
        Stream.of("bar").anyMatch("baz"::equals));
  }

  boolean testBooleanIdentity() {
    return Boolean.TRUE;
  }

  @SuppressWarnings("SimplifyBooleanExpression" /* Tests use dummy expressions. */)
  ImmutableSet<Boolean> testNotEqualTo() {
    return ImmutableSet.of(
        true != false,
        true != false,
        (byte) 3 != (byte) 4,
        (char) 3 != (char) 4,
        (short) 3 != (short) 4,
        3 != 4,
        3L != 4L,
        3f != 4f,
        3.0 != 4.0,
        BoundType.OPEN != BoundType.CLOSED);
  }

  @SuppressWarnings("SimplifyBooleanExpression" /* Tests use dummy expressions. */)
  ImmutableSet<Boolean> testEqualToWithBoolean() {
    return ImmutableSet.of(
        true == false,
        true == false,
        (byte) 3 == (byte) 4,
        (char) 3 == (char) 4,
        (short) 3 == (short) 4,
        3 == 4,
        3L == 4L,
        3f == 4f,
        3.0 == 4.0,
        BoundType.OPEN == BoundType.CLOSED);
  }

  Predicate<String> testNot() {
    return v -> !v.isEmpty();
  }

  ImmutableSet<Boolean> testObjectEqualsWithObject() {
    return ImmutableSet.of("foo".equals("bar"), "baz".equals("qux"), "corge".equals("quux"));
  }

  boolean testObjectsEquals() {
    return Objects.equals("foo", "bar");
  }
}
