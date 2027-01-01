package bench;

import java.util.Iterator;
import java.util.stream.BaseStream;
import org.reactivestreams.Publisher;
import reactor.core.publisher.Flux;

/** Consumes lazy results; the compiler picks the overload. */
public final class Results {
  public static Object consume(Object o) { return o; }
  public static Object consume(BaseStream<?, ?> s) { return consume(s.iterator()); }
  public static Object consume(Iterator<?> i) { Object last = null; while (i.hasNext()) { last = i.next(); } return last; }
  public static Object consume(Publisher<?> p) { return Flux.from(p).blockLast(); }
}
