package tech.picnic.errorprone.refasterrules;
import static com.google.common.base.Preconditions.*;
import static java.util.Objects.requireNonNull;
import static java.util.function.Predicate.not;
import com.google.common.base.Strings;
import java.lang.invoke.*;
import java.lang.reflect.Method;
import java.util.*;
import java.util.concurrent.TimeUnit;
import java.util.stream.*;
import org.openjdk.jmh.annotations.*;

@State(Scope.Thread) @BenchmarkMode(Mode.AverageTime) @OutputTimeUnit(TimeUnit.NANOSECONDS)
public class RuleBench {
  int value = 42, size = 100; Object obj = "x"; String str = "hello world", prefix = "world", empty = ""; int off = 6;

  // The five Preconditions rules: message computed eagerly after the rewrite.
  @Benchmark public void p1_CheckArgument_before() { if (value < 0) { throw new IllegalArgumentException("Invalid: " + value); } }
  @Benchmark public void p1_CheckArgument_after() { checkArgument(!(value < 0), "Invalid: " + value); }
  @Benchmark public void p1_CheckArgument_template() { checkArgument(!(value < 0), "Invalid: %s", value); }
  @Benchmark public void p2_CheckState_before() { if (value < 0) { throw new IllegalStateException("Invalid: " + value); } }
  @Benchmark public void p2_CheckState_after() { checkState(!(value < 0), "Invalid: " + value); }
  @Benchmark public void p3_CheckPositionIndex_before() { if (value < 0 || value > size) { throw new IndexOutOfBoundsException("Invalid: " + value); } }
  @Benchmark public int p3_CheckPositionIndex_after() { return checkPositionIndex(value, size, "Invalid: " + value); }
  @Benchmark public Object p4_RequireNonNullExpr_before() { return Optional.ofNullable(obj).orElseThrow(() -> new NullPointerException("Invalid: " + value)); }
  @Benchmark public Object p4_RequireNonNullExpr_after() { return requireNonNull(obj, "Invalid: " + value); }
  @Benchmark public void p5_RequireNonNullBlock_before() { if (obj == null) { throw new NullPointerException("Invalid: " + value); } }
  @Benchmark public void p5_RequireNonNullBlock_after() { requireNonNull(obj, "Invalid: " + value); }

  @State(Scope.Thread) public static class L {
    @Param({"10", "1000"}) int n; List<Optional<Integer>> opts; List<Integer> ints;
    @Setup public void s() { Random r = new Random(1); ints = r.ints(n).boxed().collect(Collectors.toCollection(ArrayList::new));
      opts = ints.stream().map(i -> i % 2 == 0 ? Optional.of(i) : Optional.<Integer>empty()).toList(); }
  }
  @Benchmark public long s1_FlatMapOptional_before(L l) { return l.opts.stream().filter(Optional::isPresent).map(Optional::orElseThrow).count(); }
  @Benchmark public long s1_FlatMapOptional_after(L l) { return l.opts.stream().flatMap(Optional::stream).count(); }
  @Benchmark public Optional<Integer> s3_FindFirst_before(L l) { return l.ints.isEmpty() ? Optional.empty() : Optional.of(l.ints.getFirst()); }
  @Benchmark public Optional<Integer> s3_FindFirst_after(L l) { return l.ints.stream().findFirst(); }
  @Benchmark public Optional<String> s4_NotEmpty_before() { return Strings.isNullOrEmpty(str) ? Optional.empty() : Optional.of(str); }
  @Benchmark public Optional<String> s4_NotEmpty_after() { return Optional.ofNullable(str).filter(not(String::isEmpty)); }

  @Benchmark public Object[] f3_ToArray_before(L l) { return l.ints.toArray(new Integer[l.ints.size()]); }
  @Benchmark public Object[] f3_ToArray_after(L l) { return l.ints.toArray(Integer[]::new); }

  // Same rule (StringStartsWith), five ways of invoking it.
  static final StringRules.StringStartsWith RULE = new StringRules.StringStartsWith();
  static final MethodHandle B, A, BS, AS; static final Method BM, AM;
  static { try {
    BM = StringRules.StringStartsWith.class.getDeclaredMethod(System.getProperty("b", "before"), String.class, String.class, int.class);
    AM = StringRules.StringStartsWith.class.getDeclaredMethod("after", String.class, String.class, int.class);
    B = MethodHandles.lookup().unreflect(BM).bindTo(RULE); A = MethodHandles.lookup().unreflect(AM).bindTo(RULE);
    BS = B.asType(MethodType.genericMethodType(3)).asSpreader(Object[].class, 3); AS = A.asType(MethodType.genericMethodType(3)).asSpreader(Object[].class, 3);
  } catch (Exception e) { throw new AssertionError(e); } }
  Object[] args = {str, prefix, off};
  @Benchmark public boolean o1_inline_before() { return str.substring(off).startsWith(prefix); }
  @Benchmark public boolean o1_inline_after() { return str.startsWith(prefix, off); }
  @Benchmark public boolean o2_call_before() { return RULE.before(str, prefix, off); }
  @Benchmark public boolean o2_call_after() { return RULE.after(str, prefix, off); }
  @Benchmark public Object o3_spread_before() throws Throwable { return BS.invokeExact(args); }
  @Benchmark public Object o3_spread_after() throws Throwable { return AS.invokeExact(args); }
  @Benchmark public Object o4_reflect_before() throws Throwable { return BM.invoke(RULE, args); }
  @Benchmark public Object o4_reflect_after() throws Throwable { return AM.invoke(RULE, args); }
  @Benchmark public void o0_empty() {}
}
