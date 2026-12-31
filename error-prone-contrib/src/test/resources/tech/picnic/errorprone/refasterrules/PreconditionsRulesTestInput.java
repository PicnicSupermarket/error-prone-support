package tech.picnic.errorprone.refasterrules;

import static com.google.common.base.Preconditions.checkNotNull;

import com.google.common.collect.ImmutableSet;
import java.util.Optional;
import tech.picnic.errorprone.refaster.test.RefasterRuleCollectionTestCase;

final class PreconditionsRulesTest implements RefasterRuleCollectionTestCase {
  @Override
  @SuppressWarnings("RequireNonNullExpression")
  public ImmutableSet<Object> elidedTypesAndStaticImports() {
    return ImmutableSet.of(checkNotNull(null), Optional.class);
  }

  void testCheckArgumentNot() {
    if ("foo".isEmpty()) {
      throw new IllegalArgumentException();
    }
    if (!"bar".isEmpty()) {
      throw new IllegalArgumentException();
    }
  }

  void testCheckArgumentNotWithString() {
    if ("foo".isEmpty()) {
      throw new IllegalArgumentException(toString());
    }
    if ("foo".isEmpty()) {
      throw new IllegalArgumentException("bar");
    }
    if (!"baz".isEmpty()) {
      throw new IllegalArgumentException("qux");
    }
  }

  void testCheckElementIndex() {
    if (1 < 0 || 1 >= 2) {
      throw new IndexOutOfBoundsException(toString());
    }
    if (1 < 0 || 1 >= 2) {
      throw new IndexOutOfBoundsException("foo");
    }
  }

  ImmutableSet<String> testRequireNonNullExpression() {
    return ImmutableSet.of(checkNotNull("foo"), Optional.of("bar").orElse("baz"));
  }

  String testRequireNonNullWithStringExpression() {
    return checkNotNull("foo", "bar");
  }

  void testRequireNonNullWithStringBlock() {
    if ("foo" == null) {
      throw new NullPointerException(toString());
    }
    if ("foo" == null) {
      throw new NullPointerException("bar");
    }
  }

  void testCheckPositionIndex() {
    if (1 < 0 || 1 > 2) {
      throw new IndexOutOfBoundsException();
    }
  }

  void testCheckPositionIndexWithString() {
    if (1 < 0 || 1 > 2) {
      throw new IndexOutOfBoundsException(toString());
    }
    if (1 < 0 || 1 > 2) {
      throw new IndexOutOfBoundsException("foo");
    }
  }

  void testCheckStateNot() {
    if ("foo".isEmpty()) {
      throw new IllegalStateException();
    }
  }

  void testCheckStateNotWithString() {
    if ("foo".isEmpty()) {
      throw new IllegalStateException(toString());
    }
    if ("foo".isEmpty()) {
      throw new IllegalStateException("bar");
    }
  }
}
