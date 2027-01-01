package tech.picnic.errorprone.refasterrules;

import bench.Scenario;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import org.openjdk.jmh.annotations.Param;
import org.openjdk.jmh.annotations.Scope;
import org.openjdk.jmh.annotations.Setup;
import org.openjdk.jmh.annotations.State;
import reactor.core.publisher.Mono;

@State(Scope.Benchmark)
public class ExampleScenarios {
  @Param({"10", "1000"})
  int size;

  int index = 7;
  String text = "Hello, world";
  Optional<String> optional = Optional.of("foo");
  Mono<String> mono = Mono.just("foo").hide();
  List<Integer> ids;

  @Setup
  public void initialize() {
    ids = IntStream.range(0, size).boxed().toList();
  }

  @Scenario
  boolean startsWith() {
    return new StringRules.StringStartsWith().before(text, "world", index);
  }

  @Scenario
  void computedMessage() {
    new PreconditionsRules.CheckArgumentNotWithString().before(index < 0, "Invalid index: " + index);
  }

  @Scenario
  Object removeAll() {
    List<Integer> remaining = new ArrayList<>(ids);
    new CollectionRules.CollectionRemoveAllBlock<Integer, Integer>().before(remaining, ids);
    return remaining;
  }

  @Scenario
  Optional<Integer> length() {
    return new OptionalRules.OptionalMap<String, Integer>() {
      @Override
      Integer toNullableFunction(String s) {
        return s.length();
      }
    }.before(optional);
  }

  @Scenario
  boolean filtered() {
    return new StreamRules.StreamFindAnyIsPresent<Integer>().before(ids.stream().filter(i -> i > 5));
  }

  @Scenario
  Mono<Integer> flatMap() {
    return new ReactorRules.MonoFlatMap<String, Integer, Mono<Integer>>()
        .before(mono, s -> Mono.just(s.length()), m -> m);
  }
}
