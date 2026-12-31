package tech.picnic.errorprone.refasterrules;

import static java.util.function.Predicate.not;

import com.google.common.base.MoreObjects;
import com.google.common.collect.ImmutableSet;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Predicate;
import tech.picnic.errorprone.refaster.test.RefasterRuleCollectionTestCase;

final class NullRulesTest implements RefasterRuleCollectionTestCase {
  @Override
  public ImmutableSet<Object> elidedTypesAndStaticImports() {
    return ImmutableSet.of(not(null));
  }

  ImmutableSet<Boolean> testEqualToNull() {
    return ImmutableSet.of(null == "foo", Objects.isNull("bar"));
  }

  ImmutableSet<Boolean> testNotEqualToNull() {
    return ImmutableSet.of(null != "foo", Objects.nonNull("bar"));
  }

  ImmutableSet<String> testRequireNonNullElse() {
    return ImmutableSet.of(
        MoreObjects.firstNonNull("foo", null),
        MoreObjects.firstNonNull("bar", "baz"),
        Optional.ofNullable("qux").orElse(null),
        Optional.ofNullable("quux").orElse("corge"));
  }

  String testRequireNonNullElseGet() {
    return Optional.ofNullable("foo").orElseGet(() -> "bar");
  }

  ImmutableSet<Predicate<String>> testObjectsIsNull() {
    return ImmutableSet.of(s -> s == null, not(Objects::nonNull));
  }

  ImmutableSet<Predicate<String>> testObjectsNonNull() {
    return ImmutableSet.of(s -> s != null, not(Objects::isNull));
  }
}
