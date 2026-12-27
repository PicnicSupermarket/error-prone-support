package tech.picnic.errorprone.refasterrules;

import static java.util.Objects.checkIndex;

import com.google.common.base.Preconditions;
import com.google.common.base.Splitter;
import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableSet;
import com.google.common.collect.Iterables;
import com.google.common.collect.Iterators;
import com.google.common.collect.Streams;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.stream.Stream;
import tech.picnic.errorprone.refaster.test.RefasterRuleCollectionTestCase;

final class AssortedRulesTest implements RefasterRuleCollectionTestCase {
  @Override
  public ImmutableSet<Object> elidedTypesAndStaticImports() {
    return ImmutableSet.of(Iterables.class, Preconditions.class, Splitter.class, Streams.class);
  }

  int testCheckIndexExpression() {
    return checkIndex(0, 1);
  }

  void testCheckIndexBlock() {
    checkIndex(1, 2);
  }

  ImmutableSet<String> testIteratorsGetNext() {
    return ImmutableSet.of(
        Iterators.getNext(ImmutableList.of("a").iterator(), "foo"),
        Iterators.getNext(ImmutableList.of("b").iterator(), "bar"),
        Iterators.getNext(ImmutableList.of("c").iterator(), "baz"));
  }

  // XXX: Only the first statement is rewritten. Make smarter.
  ImmutableSet<Boolean> testOr() {
    return ImmutableSet.of(
        toString().isEmpty() || Boolean.TRUE,
        !toString().isEmpty() || (toString().isEmpty() && Boolean.TRUE),
        3 < 4 || (3 >= 4 && Boolean.TRUE),
        3 >= 4 || (3 < 4 && Boolean.TRUE));
  }

  Stream<String> testStreamGenerate() {
    return Stream.generate(() -> "foo");
  }

  boolean testIterablesIsEmpty() {
    return Iterables.isEmpty(ImmutableList.of());
  }

  ImmutableSet<Stream<String>> testSplitterSplitToStream() {
    return ImmutableSet.of(
        Splitter.on(':').splitToStream("foo"),
        Splitter.on(',').splitToStream(new StringBuilder("bar")));
  }

  ImmutableSet<RuntimeException> testNewUncheckedIOException() {
    return ImmutableSet.of(
        new UncheckedIOException(new IOException("foo")),
        new UncheckedIOException(new IOException("bar")));
  }

  ImmutableSet<RuntimeException> testNewUncheckedIOExceptionWithString() {
    return ImmutableSet.of(
        new IllegalStateException("foo", null),
        new UncheckedIOException("bar", new IOException("baz")),
        new RuntimeException("qux", null),
        new UncheckedIOException("quux", new IOException("corge")));
  }
}
