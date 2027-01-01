package bench;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.IntStream;
import org.openjdk.jmh.annotations.*;
import reactor.core.publisher.Mono;

@State(Scope.Benchmark)
public class Before {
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

  @Benchmark
  public boolean startsWith() {
    return text.substring(index).startsWith("world");
  }

  @Benchmark
  public void computedMessage() {
    if (index < 0) {
      throw new IllegalArgumentException("Invalid index: " + index);
    }
  }

  @Benchmark
  public Object removeAll() {
    List<Integer> remaining = new ArrayList<>(ids);
    ids.forEach(remaining::remove);
    return remaining;
  }

  @Benchmark
  public Optional<Integer> length() {
    return optional.flatMap(s -> Optional.of(s.length()));
  }

  @Benchmark
  public boolean filtered() {
    return ids.stream().filter(i -> i > 5).count() > 0;
  }

  @Benchmark
  public Integer flatMap() {
    return mono.map(s -> Mono.just(s.length())).flatMap(m -> m).block();
  }
}
