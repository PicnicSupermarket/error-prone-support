package tech.picnic.errorprone.refasterrules;

import static java.util.Collections.disjoint;
import static java.util.Comparator.naturalOrder;
import static java.util.Comparator.reverseOrder;
import static java.util.stream.Collectors.toUnmodifiableSet;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableSet;
import com.google.common.collect.ImmutableSortedSet;
import com.google.common.collect.Iterables;
import com.google.common.collect.Lists;
import com.google.common.collect.Sets;
import com.google.common.collect.Streams;
import com.google.errorprone.refaster.Refaster;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Stream;
import tech.picnic.errorprone.refaster.test.RefasterRuleCollectionTestCase;

final class CollectionRulesTest implements RefasterRuleCollectionTestCase {
  @Override
  public ImmutableSet<Object> elidedTypesAndStaticImports() {
    return ImmutableSet.of(
        Iterables.class,
        Lists.class,
        Streams.class,
        naturalOrder(),
        reverseOrder(),
        toUnmodifiableSet());
  }

  ImmutableSet<Boolean> testCollectionIsEmpty() {
    return ImmutableSet.of(
        ImmutableSet.of(1).size() == 0,
        ImmutableSet.of(2).size() <= 0,
        ImmutableSet.of(3).size() < 1,
        ImmutableSet.of(4).size() != 0,
        ImmutableSet.of(5).size() > 0,
        ImmutableSet.of(6).size() >= 1,
        Iterables.isEmpty(ImmutableSet.of(7)),
        ImmutableSet.of(8).stream().findAny().isEmpty(),
        ImmutableSet.of(9).stream().findFirst().isEmpty(),
        ImmutableSet.of(10).asList().isEmpty(),
        Sets.intersection(ImmutableSet.of(11), ImmutableSet.of(12)).immutableCopy().isEmpty());
  }

  ImmutableSet<Integer> testCollectionSize() {
    return ImmutableSet.of(Iterables.size(ImmutableSet.of(1)), ImmutableSet.of(2).asList().size());
  }

  boolean testCollectionContains() {
    return ImmutableSet.of("foo").stream().anyMatch("bar"::equals);
  }

  ImmutableSet<Boolean> testDisjoint() {
    return ImmutableSet.of(
        Sets.intersection(ImmutableSet.of(1), ImmutableSet.of(2)).isEmpty(),
        ImmutableSet.of(3).stream().noneMatch(ImmutableSet.of(4)::contains),
        disjoint(ImmutableSet.copyOf(ImmutableList.of(5)), ImmutableList.of(6)),
        disjoint(new HashSet<>(ImmutableList.of(7)), ImmutableList.of(8)),
        disjoint(ImmutableList.of(9), ImmutableSet.copyOf(ImmutableList.of(10))),
        disjoint(ImmutableList.of(11), new HashSet<>(ImmutableList.of(12))));
  }

  boolean testCollectionAddAllExpression() {
    return Iterables.addAll(new ArrayList<>(), ImmutableSet.of("foo"));
  }

  void testCollectionAddAllBlock() {
    ImmutableSet.of("foo").forEach(new ArrayList<>()::add);
    for (Number element : ImmutableSet.of(1)) {
      new ArrayList<Number>().add(element);
    }
    for (Integer element : ImmutableSet.of(2)) {
      new ArrayList<Number>().add(element);
    }
  }

  boolean testCollectionRemoveAllExpression() {
    return Iterables.removeAll(new ArrayList<>(), ImmutableSet.of("foo"));
  }

  void testCollectionRemoveAllBlock() {
    ImmutableSet.of("foo").forEach(new HashSet<>()::remove);
    for (Number element : ImmutableList.of(1)) {
      new HashSet<Number>().remove(element);
    }
    for (Integer element : ImmutableSet.of(2)) {
      new HashSet<Number>().remove(element);
    }
  }

  Stream<Integer> testSetStream() {
    return ImmutableSet.of(1).stream().distinct();
  }

  Set<Integer> testSetOf() {
    return Stream.of(1, 2).collect(toUnmodifiableSet());
  }

  ArrayList<String> testNewArrayList() {
    return Lists.newArrayList(ImmutableList.of("foo"));
  }

  ImmutableList<Integer> testImmutableCollectionAsList() {
    return ImmutableList.copyOf(ImmutableSet.of(1));
  }

  Stream<Integer> testImmutableCollectionStream() {
    return ImmutableSet.of(1).asList().stream();
  }

  boolean testImmutableCollectionContains() {
    return ImmutableSet.of(1).asList().contains("foo");
  }

  Stream<Integer> testImmutableCollectionParallelStream() {
    return ImmutableSet.of(1).asList().parallelStream();
  }

  String testImmutableCollectionToString() {
    return ImmutableSet.of(1).asList().toString();
  }

  ImmutableSet<List<String>> testArraysAsList() {
    return ImmutableSet.of(
        Arrays.stream(Refaster.asVarargs("foo")).toList(),
        Arrays.stream(new String[] {"bar"}).toList());
  }

  ImmutableSet<Object[]> testCollectionToArray() {
    return ImmutableSet.of(
        ImmutableSet.of(1).toArray(new Object[1]),
        ImmutableSet.of(2).toArray(Object[]::new),
        ImmutableSet.of(3).asList().toArray());
  }

  Integer[] testImmutableCollectionToArrayObject() {
    return ImmutableSet.of(1).asList().toArray(new Integer[0]);
  }

  Integer[] testImmutableCollectionToArrayIntFunction() {
    return ImmutableSet.of(1).asList().toArray(Integer[]::new);
  }

  ImmutableSet<Iterator<Integer>> testCollectionIterator() {
    return ImmutableSet.of(
        ImmutableSet.of(1).stream().iterator(), ImmutableSet.of(2).asList().iterator());
  }

  ImmutableSet<Optional<Integer>> testCollectionStreamFindFirst() {
    return ImmutableSet.of(
        ImmutableSet.of(1).stream().findAny(),
        ImmutableSet.of(2).isEmpty()
            ? Optional.empty()
            : Optional.of(ImmutableSet.of(2).iterator().next()),
        ImmutableList.of(3).isEmpty()
            ? Optional.empty()
            : Optional.of(ImmutableList.of(3).getFirst()),
        ImmutableSortedSet.of(4).isEmpty()
            ? Optional.empty()
            : Optional.of(ImmutableSortedSet.of(4).first()),
        !ImmutableSet.of(5).isEmpty()
            ? Optional.of(ImmutableSet.of(5).iterator().next())
            : Optional.empty(),
        !ImmutableList.of(6).isEmpty()
            ? Optional.of(ImmutableList.of(6).getFirst())
            : Optional.empty(),
        !ImmutableSortedSet.of(7).isEmpty()
            ? Optional.of(ImmutableSortedSet.of(7).first())
            : Optional.empty());
  }

  ImmutableSet<Optional<String>> testOptionalOfNullableQueuePeek() {
    return ImmutableSet.of(
        new LinkedList<String>().stream().findFirst(),
        new LinkedList<String>().isEmpty()
            ? Optional.empty()
            : Optional.of(new LinkedList<String>().peek()),
        new LinkedList<String>().isEmpty()
            ? Optional.empty()
            : Optional.ofNullable(new LinkedList<String>().peek()),
        !new LinkedList<String>().isEmpty()
            ? Optional.of(new LinkedList<String>().peek())
            : Optional.empty(),
        !new LinkedList<String>().isEmpty()
            ? Optional.ofNullable(new LinkedList<String>().peek())
            : Optional.empty());
  }

  ImmutableSet<Optional<String>> testOptionalOfNullableNavigableSetPollFirst() {
    return ImmutableSet.of(
        new TreeSet<String>().isEmpty()
            ? Optional.empty()
            : Optional.of(new TreeSet<String>().pollFirst()),
        new TreeSet<String>().isEmpty()
            ? Optional.empty()
            : Optional.ofNullable(new TreeSet<String>().pollFirst()),
        !new TreeSet<String>().isEmpty()
            ? Optional.of(new TreeSet<String>().pollFirst())
            : Optional.empty(),
        !new TreeSet<String>().isEmpty()
            ? Optional.ofNullable(new TreeSet<String>().pollFirst())
            : Optional.empty());
  }

  ImmutableSet<Optional<String>> testOptionalOfNullableQueuePoll() {
    return ImmutableSet.of(
        new LinkedList<String>().isEmpty()
            ? Optional.empty()
            : Optional.of(new LinkedList<String>().poll()),
        new LinkedList<String>().isEmpty()
            ? Optional.empty()
            : Optional.of(new LinkedList<String>().remove()),
        new LinkedList<String>().isEmpty()
            ? Optional.empty()
            : Optional.ofNullable(new LinkedList<String>().poll()),
        new LinkedList<String>().isEmpty()
            ? Optional.empty()
            : Optional.ofNullable(new LinkedList<String>().remove()),
        !new LinkedList<String>().isEmpty()
            ? Optional.of(new LinkedList<String>().poll())
            : Optional.empty(),
        !new LinkedList<String>().isEmpty()
            ? Optional.of(new LinkedList<String>().remove())
            : Optional.empty(),
        !new LinkedList<String>().isEmpty()
            ? Optional.ofNullable(new LinkedList<String>().poll())
            : Optional.empty(),
        !new LinkedList<String>().isEmpty()
            ? Optional.ofNullable(new LinkedList<String>().remove())
            : Optional.empty());
  }

  void testCollectionForEach() {
    ImmutableSet.of(1).stream().forEach(String::valueOf);
  }

  String testCollectionIteratorNext() {
    return ImmutableSet.of("foo").stream().findFirst().orElseThrow();
  }

  ImmutableSet<String> testSequencedCollectionGetFirst() {
    return ImmutableSet.of(
        ImmutableList.of("foo").iterator().next(), ImmutableList.of("bar").get(0));
  }

  ImmutableSet<String> testSequencedCollectionGetLast() {
    return ImmutableSet.of(
        ImmutableList.of("foo").reversed().getFirst(),
        Streams.findLast(ImmutableList.of("bar").stream()).orElseThrow(),
        ImmutableList.of("baz").get(ImmutableList.of("baz").size() - 1));
  }

  void testListAddFirst() {
    new ArrayList<String>().add(0, "foo");
  }

  void testListAdd() {
    new ArrayList<String>(0).addLast("foo");
    new ArrayList<String>(1).add(new ArrayList<String>(1).size(), "bar");
  }

  String testListRemoveFirst() {
    return new ArrayList<String>().remove(0);
  }

  String testListRemoveLast() {
    return new ArrayList<String>().remove(new ArrayList<String>().size() - 1);
  }

  String testSortedSetFirst() {
    return ImmutableSortedSet.of("foo").getFirst();
  }

  String testSortedSetLast() {
    return ImmutableSortedSet.of("foo").getLast();
  }

  void testCollectionsSort() {
    Collections.sort(ImmutableList.of("foo", "bar"), naturalOrder());
  }

  ImmutableSet<String> testCollectionsMin() {
    return ImmutableSet.of(
        Collections.min(ImmutableList.of("foo"), naturalOrder()),
        Collections.max(ImmutableList.of("bar"), reverseOrder()));
  }

  String testCollectionsMinArraysAsList() {
    return Arrays.stream(new String[0]).min(naturalOrder()).orElseThrow();
  }

  String testCollectionsMinWithComparator() {
    return ImmutableSet.of("foo", "bar").stream().min(naturalOrder()).orElseThrow();
  }

  int testCollectionsMinArraysAsListVarargs() {
    return Stream.of(1, 2).min(naturalOrder()).orElseThrow();
  }

  ImmutableSet<String> testCollectionsMax() {
    return ImmutableSet.of(
        Collections.max(ImmutableList.of("foo"), naturalOrder()),
        Collections.min(ImmutableList.of("bar"), reverseOrder()));
  }

  String testCollectionsMaxArraysAsList() {
    return Arrays.stream(new String[0]).max(naturalOrder()).orElseThrow();
  }

  String testCollectionsMaxWithComparator() {
    return ImmutableSet.of("foo", "bar").stream().max(naturalOrder()).orElseThrow();
  }

  int testCollectionsMaxArraysAsListVarargs() {
    return Stream.of(1, 2).max(naturalOrder()).orElseThrow();
  }
}
