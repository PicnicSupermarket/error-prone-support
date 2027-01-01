# Equivalence tests and benchmarks derived from Refaster rules

Status: idea, investigated with spikes on 2026-12-31 against `origin/master` (8ee8e13c0, 1,181 rules). Nothing is merged. Spike code: [`spike/`](spike).

## Conclusion

1. **Running the templates works, and was worth doing once.** Calling the compiled templates reflectively with sample values covers 1,043 of 1,181 rules (88%) in 39 s, with some 580 lines of spike code.
2. **Don't make it a test that fails the build.** 234 rules show a different value, exception or side effect, but most of these are artefacts of the generated inputs. If it is kept, then as a report on the rules that a branch changes.
3. **The best small, permanent addition is a static check**: does the `@AfterTemplate` use a parameter more often than a `@BeforeTemplate`? No test on values can see these.
4. **Benchmarks: on demand, one rule at a time; to be built later.** Default values per type give a working benchmark for 88% of the rules outside the test libraries, without writing anything. For the other rules and for interesting inputs, write a scenario: a method that calls the rule. Both cover every `Refaster.anyOf` alternative, which the maintainer prefers for now. See the [recommendation](#recommendation).

## Decisions

Decided on 2026-12-31.

- Benchmark generation will be built, but later. Benchmarks run only on demand. It must be very easy to generate one and assess the impact of a change, also for a simple model. Findings are recorded in one place, including the hardware used.
- A preference, to be revisited: benchmarks support every `Refaster.anyOf` alternative. This rules out some of the simpler approaches.

## Prior work

- Branch `sschroevers/reactor-optimizations`, module `refaster-rule-benchmark-generator`: commits 2b7a555c0, d85f2dd6a and b5f825b9f (April 2024). A `@Benchmarked` annotation (with nested `Param`, `OnResult` and `MinimalPlaceholder`) and a compiler plugin modelled on the documentation extractor. It finds annotated rules and prints them; it generates nothing. Next to it is a complete hand-written JMH benchmark for `MonoFromOptionalSwitchIfEmpty`, which shows the intended output.
- Why it stalled (inferred from its `XXX` notes; confidence M): how to supply parameters, `@Placeholder`s and `Refaster.anyOf`, and how to consume results, were all open. These are the hard questions, and generating source code answers none of them.
- PRs [#1410](https://github.com/PicnicSupermarket/error-prone-support/pull/1410) and [#1467](https://github.com/PicnicSupermarket/error-prone-support/pull/1467) mention the wish for such a framework; the latter ended up with a one-off benchmark. `StreamFlatMapOptionalStream` has a comment that announces it. No issue or PR proposes equivalence tests.

**Elsewhere.** The [Refaster paper](https://research.google.com/pubs/archive/41876.pdf) deliberately allows transformations that aren't "semantics-preserving in the general case", and relies on the unit tests of the *refactored* code to find false positives. Error Prone's [Refaster documentation](https://errorprone.info/docs/refaster) describes no equivalence testing, and I found none in OpenRewrite. Academic work tests refactorings by running the same generated tests before and after, as we would: [SafeRefactor](https://www.dsc.ufcg.edu.br/~spg/uploads/sbes09.pdf) and [follow-up work on refactoring engines](https://doi.org/10.1145/3747289). (Apart from the Refaster paper, read as excerpts only.)

## (a) Equivalence tests

### Generation

| Approach | Verdict |
|---|---|
| Reflection on the compiled rule classes | **Recommended.** Works for private and generic templates. `Refaster`'s methods throw at runtime, so it needs a stand-in for that class. The 300 rules with `anyOf` must be rewritten to evaluate only alternative *i*, and recompiled (77 lines). |
| Run `*TestInput.java` against `*TestOutput.java` | Cheapest: the build already compiles both, and the inputs are realistic. But the inputs were written to match, not to differ: of 1,182 test methods 54% complete with the same result, and 26% throw the same exception on both sides, which hides the rest of the method. It found nothing that reflection missed. |
| Annotation processor or compiler plugin that generates source code | Same inputs problem, more code, plus generated code to compile and debug. |
| Hand-written test per rule on a shared base | Best inputs, but some 1,180 tests. |

### Inputs

- Per *type*, a small fixed list: for `int` `0, 1, -1, MIN_VALUE, …`; for `double` also `NaN` and `-0.0`; for collections empty, singleton, duplicates; for streams a fresh one per call; for functional interfaces a proxy that counts calls; for Reactor types empty, a value and an error. Type variables become `String`. All combinations, capped.
- Not property-based: the differences are all at well-known edge cases, and [jqwik](https://github.com/jqwik-team/jqwik) is in maintenance mode.
- No annotation on rules. Rules that need special input (a valid regular expression, a class with a certain method) are the 7% that always throw.
- `@Matches`/`@NotMatches` operate on syntax trees, so they can't be evaluated on values. They have source retention, so reflection doesn't see them either. The report should name the constraint of such rules (72) and leave the judgement to the reader.

### Comparison

Compare a *structural description* of each outcome, not `equals`: the value (elements in order for ordered types, contents for streams, signals for publishers), or the exception's type and message; plus the state of mutable arguments and the calls made to functional arguments.

- Report by severity: value, "returns" versus "throws", argument state, calls, order. Hide differences in concrete type and in exception type or message (144 rules have only these) unless asked. Mutability isn't compared.
- `null` arguments differ for about 570 rules. That is noise: leave them out.
- **Evaluation of the arguments themselves is invisible**, as a template receives values. The rules evaluate an *expression* in place, and may duplicate or drop it. That needs a separate look at the source code: count the uses of each parameter per template. In 16 rules the number goes up.
- Another blind spot: a template binds an overload once, e.g. with `Object`, while rewritten code may bind the primitive one.

Exemptions aren't needed for a report. It should print a rule's `Warning:` or `XXX` comment next to the difference.

### Coverage

Measured with the reflective spike. "Automatic": at least one input completed normally. "Little help": always throws, no sample for a type, or a result that can't be described. "Never": uses `Refaster.clazz()` or `isInstance()`.

| Category | Automatic | Little help | Never |
|---|---:|---:|---:|
| Test libraries (AssertJ, JUnit, TestNG, Mockito) | 326 | 57 | 2 |
| JDK and Guava, other | 233 | 17 | 1 |
| Collections | 204 | 25 | 1 |
| Reactor | 130 | 11 | 2 |
| Streams | 139 | 3 | 0 |
| Other libraries | 11 | 18 | 1 |
| **Total** | **1,043** | **131** | **7** |

"Automatic" means that the rule runs, not that all differences are found. As an indication of the latter: of the 48 rules with a `Warning:` in their documentation, 34 (71%) were flagged, or 26 (54%) if differences in type and message are hidden.

### Minimal design

- **Now:** the static count, as a check on Refaster rules in `error-prone-guidelines`: flag an `@AfterTemplate` that uses a parameter more often than some `@BeforeTemplate` does. Some 80 lines plus tests (confidence M). Rules that accept this get a `@SuppressWarnings` next to the existing `XXX`.
- **Later, if at all:** a script like `run-branch-mutation-tests.sh` that reports on the changed rules. Per rule: the differences by severity with the smallest input, `@Matches` constraints that weren't evaluated, and documented caveats. 550 to 650 lines (confidence M), of which some 200 are samples.
  - Location: `refaster-test-support`, which must be told the classpath of `error-prone-contrib`, and run in a JVM of its own. The stand-in for `Refaster` and the recompiled rules would otherwise shadow the real classes for the regular tests.
- **Is the report worth it?** The collection grew by some 180 rules in 2025 and 50 in 2026, so expect less than one relevant finding per year. That doesn't justify 600 lines to maintain. An agent can rerun the spike once a year, or on a large new collection.

## (b) Benchmarks

### Recommendation

**The maintainer prefers that every `Refaster.anyOf` alternative is supported.** An alternative can perform differently from the others, and users write all of them. This is a preference to revisit, not a final design. It rules out the simplest approaches as the main mechanism: with [real code](#5-real-code-rewritten-by-refaster-itself) each alternative must be copied by hand, and the [fixtures](#6-the-existing-test-fixtures) have all of them in one expression. So benchmarks must be generated from the rules, one per template and alternative:

1. **Nothing to write in the common case.** `./run-refaster-benchmark.sh StringRules.StringStartsWith` creates values by parameter type, and inlines each alternative of each template around them. That yields a working benchmark for 88% of the rules outside the test libraries, and a meaningful one for roughly 73%.
2. **Otherwise, write a [scenario](#4-scenarios-call-the-rule-recommended)**: ordinary Java code that calls the rule once. The same generator makes all benchmarks from it:

   ```java
   @Scenario
   Object removeAll() {
     List<Integer> remaining = new ArrayList<>(ids);
     new CollectionRules.CollectionRemoveAllBlock<Integer, Integer>().before(remaining, ids);
     return remaining;
   }
   ```
3. **The generator is an annotation processor**, as scenarios are annotated: one compilation, and errors appear at the scenario. Try it in IntelliJ IDEA first. The [program](#annotation-processor-or-program) remains the fallback, as both share nearly all code. It copes better with defaults that don't compile, which make the processor's whole run fail.

**The strongest argument against** is simplicity. The prototype of scenarios has several traps (below) that real code doesn't have, and costs some 150 extra lines plus whatever solving the traps takes. In a small usability test by an independent reviewing agent, the first scenario didn't compile, while the same case as real code worked at once. If supporting all alternatives turns out not to be worth that, then use real code for what the defaults don't cover: a script of some 100 lines that is useful for every rule.

Real code remains a good addition in any case: only it measures what users get, and it also works for a `BugChecker`.

### How far defaults get

[`Defaults`](spike/benchmarks/runtime/bench/Defaults.java) is a class with some 77 methods. Each provides values of its return type, and its own parameters are provided in turn:

```java
public static String string(int i) { return "value-" + i; }
public static <T> ImmutableList<T> immutableList(IntFunction<T> element, int size) { … }
@Fresh public static <T> Stream<T> stream(ImmutableList<T> l) { return l.stream(); }
```

Collections thus get a size (10 and 1,000), and a type that is missing takes one line. `@Fresh` values, such as streams, are created anew for each invocation.

| | All rules | Without test libraries |
|---|---:|---:|
| Rules | 1,181 | 770 |
| Benchmark generated | 1,022 (87%) | 710 (92%) |
| … and compiles | 999 (85%) | 696 (90%) |
| … and completes for some input | 841 (71%) | 679 (88%) |
| … and the input is plausibly meaningful | not assessed | about 565 (73%) |

- The last row is an estimate: I judged a random sample of 60 of the 679 and accepted 50 (95% interval 72 to 91%). A reviewing agent independently accepted 18 of 20 other rules (only rules with equal results). Typical rejects: comparators and predicates that are created but never applied.
- Test libraries (AssertJ, JUnit, TestNG, Mockito, `StepVerifier`, Spring's test support, `BugChecker` tests) do badly, as an assertion on arbitrary values fails. Their performance hardly matters either.
- No default: `Tree`, `WebClient`, `Tag`, `ObjectMapper` and the like. Not compiling: mostly lambdas and method references that need a target type, a limit of the prototype.
- **Misleading defaults are the real risk.** `CollectionRemoveAllBlock` empties its collection on the first invocation, and from then on measures nothing. `CheckArgumentNotWithString` gets a constant message, and shows no cost. The first kind can be detected: before measuring, run the templates at every size, and report exceptions, different results and modified arguments. [`Coverage`](spike/benchmarks/check/Coverage.java) does this for size 10 only, and so misses `CollectionsSort`, whose default list is then sorted already. The second kind can't be detected, so a finding must list its inputs.

### Ideas for specifying inputs

Six rules serve as example. Ideas 4 and 5 were built, and their code below was compiled and run. Of idea 3 only the defaults were built; 1 and 2 are sketches.

| Rule | Why it is interesting |
|---|---|
| `StringStartsWith` | Easy; defaults suffice |
| `CheckArgumentNotWithString` | The cost is in the caller's computed message |
| `CollectionRemoveAllBlock` | Depends on the size, and modifies its argument |
| `OptionalMap` | Generic, with a `@Placeholder` and `anyOf` |
| `StreamFindAnyIsPresent` | `anyOf` with four alternatives; consumes its argument |
| `MonoFlatMap` | Reactor, with two functions |

#### 1. Annotations on the rule, with Java code in strings

```java
@Benchmarked(param = "message", value = "\"Invalid index: \" + index")
static final class CheckArgumentNotWithString { … }

@Benchmarked(param = "from", value = "new ArrayList<>(ids)")
@Benchmarked(param = "elementsToRemove", value = "ids")
static final class CollectionRemoveAllBlock<T, S extends T> { … }

@Benchmarked(param = "toNullableFunction", value = "s -> s.length()")
abstract static class OptionalMap<S, T> { … }

@Benchmarked(param = "stream", value = "ids.stream().filter(i -> i > 5)")
static final class StreamFindAnyIsPresent<T> { … }

@Benchmarked(param = "mono", value = "Mono.just(\"foo\").hide()")
@Benchmarked(param = "function", value = "s -> Mono.just(s.length())")
@Benchmarked(param = "identity", value = "m -> m")
static final class MonoFlatMap<I, T extends I, P extends Publisher<? extends I>> { … }
```

An annotation can hold only constants, so everything else becomes a string: no completion, refactoring or formatting, and errors appear in generated code. `ids` has to be defined elsewhere, and a second scenario needs a grouping construct. The 2024 branch got stuck here.

#### 2. A nested class in the rule

```java
static final class CheckArgumentNotWithString {
  @BeforeTemplate void before(boolean condition, String message) { … }
  @AfterTemplate void after(boolean condition, String message) { … }

  static class Inputs {
    int index = 7;
    boolean condition() { return index < 0; }
    String message() { return "Invalid index: " + index; }
  }
}

static final class CollectionRemoveAllBlock<T, S extends T> {
  …
  static class Inputs {
    @Param({"10", "1000"}) int size;
    List<Integer> elementsToRemove;
    @Setup void initialize() { elementsToRemove = IntStream.range(0, size).boxed().toList(); }
    Collection<Integer> from() { return new ArrayList<>(elementsToRemove); }
  }
}

abstract static class OptionalMap<S, T> {
  …
  static class Inputs { Integer toNullableFunction(String s) { return s.length(); } }
}
```

`StreamFindAnyIsPresent` and `MonoFlatMap` look alike: one method per parameter. Members are matched to parameters by name, which javac doesn't check. Refaster accepts such a class (tried, not kept). But it doubles the size of a rule, ends up in the published artifact, and makes JMH a dependency of `error-prone-contrib`. The earlier version of this document proposed the same class in a separate module, one per rule; that solves the last three problems, but not the names. The documentation extractor reads the test collections, not the rules, so isn't affected.

#### 3. Overriding defaults per rule

```java
class PreconditionsRulesDefaults extends Defaults {
  @For(CheckArgumentNotWithString.class)
  @Inline static String message(@Inline int index) { return "Invalid index: " + index; }
}

class CollectionRulesDefaults extends Defaults {
  @Fresh static <T> Collection<T> collection(IntFunction<T> element, int size) { … }
}

class OptionalRulesDefaults extends Defaults {
  static Function<String, Integer> toNullableFunction() { return String::length; }
}

class StreamRulesDefaults extends Defaults {
  @Fresh static Stream<Integer> stream(ImmutableList<Integer> ids) { return ids.stream().filter(i -> i > 5); }
}

class ReactorRulesDefaults extends Defaults {
  static Mono<String> mono() { return Mono.just("foo").hide(); }
}
```

Best reuse: one method helps every rule in a collection, and `StringStartsWith` needs nothing. This is how `Defaults` itself works; the overrides weren't built. For a single rule it is indirect: which method provides which parameter follows from types and names, and computed arguments and placeholders need extra concepts (`@Inline`, matching by name). Good for defaults, not for scenarios.

#### 4. Scenarios: call the rule (recommended)

```java
@State(Scope.Benchmark)
public class ExampleScenarios {
  @Param({"10", "1000"}) int size;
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
```

From `removeAll` the generator makes one benchmark per template and alternative; for example:

```java
@Benchmark
public Object after() {
  List<Integer> remaining = new ArrayList<>(ids);
  remaining.removeAll(ids);
  return remaining;
}
```

- The position of the code says when it runs: a field once per run, a statement once per invocation, and an argument where the template uses it. No annotations are needed for that.
- javac checks the names, types and placeholders, and renaming a parameter or rule can't break it silently. A second scenario is a second method, and shared state is a field or superclass.
- The rules stay untouched. The class must be in the package of the rules, which are package-private, though not in the same module.
- Limits by design: explicit type arguments rather than `<>`, and the rule written as `StringRules.StringStartsWith`, as processors run before types are inferred.
- Traps in the prototype, each of which gives an error in the *generated* code: a statement after a template that returns a value; a placeholder that uses a local variable of the scenario; and a rule whose templates declare a parameter with different types, such as `int` and `long`. The first is easy to solve, the others less so. At most some 200 rules have such overloads, and many of them will compile.
- To know: `@Param` multiplies all scenarios in its class, so put those with a size apart. And an argument that a template uses twice is evaluated twice, as in real code; use a local variable to avoid that.

#### 5. Real code, rewritten by Refaster itself

```java
@State(Scope.Benchmark)
public class Before {
  // Fields and `@Setup` as in idea 4.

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
```

[The script](spike/benchmarks/realcode/run.sh), five lines plus the usual `--add-exports` flags for Error Prone, copies this to `After`, applies the `Refaster` check in patch mode, shows the diff and compiles both. It worked at once for all six rules.

- There is nothing to learn, and it measures what users get, including the imports, casts and constraints that Refaster applies. It can also measure a `BugChecker`, or all rules together on realistic code.
- There are no defaults, but the rule's test fixture (idea 6) shows "before" code to start from. Each other alternative (`anyOf` has four in `StreamFindAnyIsPresent`) must be written by hand, and may be written differently from the rule. That rules this out as the main mechanism, as long as all alternatives must be supported.
- If the rule doesn't match, nothing changes; the script must then fail. Other rules may match too, unless restricted with `-XepOpt:Refaster:NamePattern`.

#### 6. The existing test fixtures

`*RulesTestInput.java` and `*RulesTestOutput.java` hold compilable code for every rule, before and after:

```java
ImmutableSet<Boolean> testStreamFindAnyIsPresent() {
  return ImmutableSet.of(Stream.of(1).count() != 0, Stream.of(2).count() > 0, …);
}
```

All six rules are there, so nothing needs to be written. But the arguments are literals, which the JIT compiler folds; all alternatives are in a single expression; the collections have one element; and only 54% of the methods complete with the same result. Good as an example of the "before" code for idea 5, not as a benchmark.

#### Compared

| | 1. Strings | 2. Nested class | 3. Overrides | 4. Call the rule | 5. Real code | 6. Fixtures |
|---|---|---|---|---|---|---|
| Checked by javac, refactorable | no | types, not names | types, not names | **yes** | **yes** | **yes** |
| Expressions, not only values | as text | yes | with extra concepts | **yes** | **yes** | literals only |
| Several scenarios per rule | awkward | awkward | awkward | **a method each** | **a method each** | no |
| Fresh state per invocation | as text | a method | `@Fresh` | **a statement** | **a statement** | n/a |
| Reuse between rules | no | no | **best** | fields, superclass | fields, superclass | n/a |
| Rule collections and artifact | cluttered | cluttered, needs JMH | **untouched** | **untouched** | **untouched** | **untouched** |
| All alternatives of the rule | **yes** | **yes** | **yes** | **yes** | by hand | mixed together |
| Compile errors show up in | generated code | generated code | generated code | partly generated code | **your code** | n/a |
| Combines with defaults | yes | yes | **is the default** | all arguments are written out | separate mechanism | n/a |
| Must know | escaping | naming rule | resolution rules | the rule's class and type arguments | **only JMH** | nothing |

### Results of the prototype

A short run on a busy laptop, so only the allocations and the large differences in time are reliable:

| Scenario | Before → after |
|---|---|
| `startsWith` | 48 → 0 B |
| `computedMessage` | 0 → 32 B, as with the hand-written benchmark |
| `length` | 16 → 16 B |
| `filtered`, n = 1,000 | some 3 → 0.5 µs for `count() > 0`; too noisy to tell for `findFirst()` |
| `flatMap`, including subscribing | 280 → 208 B |

A helper consumes the results: it subscribes to a `Publisher` and blocks, and iterates over a `Stream`. On both sides, that is part of what is measured.

Idea 5 shows the same large differences for `computedMessage` and `filtered`.

### Annotation processor or program?

Both were built around the same generator ([`BenchmarkGenerator`](spike/benchmarks/gen/BenchmarkGenerator.java), `DefaultInputs` and `Scenarios`), and their output is identical. Formatted by Google Java Format, the shared part has some 890 lines, at least 130 of them for scenarios, and `Defaults` 350. All of it uses only the public Compiler Tree API, no JDK internals.

| | [Processor](spike/benchmarks/gen/BenchmarkProcessor.java) | [Program](spike/benchmarks/gen/Main.java) | Plugin, like `RefasterRuleCompiler` |
|---|---|---|---|
| Works with JMH | yes: its processor picks up our generated classes in the same compilation | yes, in a second compilation | only in a second compilation: it runs after annotation processing |
| Own code | 87 lines | 64 lines, plus a step in the build or script | not built |
| Usage | compile the module; default benchmarks with `-Abenchmark.rules=StringRules,…` | run the program, then compile | runs with every compilation of the rules |
| Errors found by the generator | shown by javac at the scenario | printed, unless extra code maps them | shown by javac |
| A generated class that doesn't compile | fails the whole compilation, so `StreamRules` can't be generated as a whole | can be dropped and reported, as the coverage check does | can be dropped |
| Rebuild | by Maven: skipped if nothing changed, redone if a scenario or the rules' JAR changed (tried in a small Maven project, not kept); no finer than the whole module | always, or custom logic | with the rules |
| Source code of the rules | `-sourcepath`, with `-Xprefer:source` | the same | has it already |
| IDE | uncertain: Eclipse's compiler lacks the `Trees` API, and IntelliJ IDEA needs a known workaround (neither tried) | not affected | as today |
| Regular build | unaffected, as the module is behind a profile | unaffected | slower, and more in the published artifact |
| JDK internals | none | none | yes |

- **The rule sources needn't be compiled along.** From just the rule JAR the processor fails, as template bodies aren't in class files. With the sources of `error-prone-contrib` on the source path it works, and writes no classes for the rules. This is the least usual part of the setup.
- **With scenarios, the processor is more elegant**: one compilation, Maven tracks the changes, and the generator's errors appear at the scenario. **With only defaults, that advantage is gone**: nothing in the source code triggers it, a script hides the second compilation anyway, and the program copes better with rules that don't compile.
- **They can coexist**, as the shared part doesn't know which one runs it. So this choice can be revised cheaply. The recommendation includes scenarios, and hence the processor.
- **The 2024 branch** used the third column: a plugin that finds `@Benchmarked` rules after type analysis. That gives it all types, but too late for JMH. It got as far as printing the rules. Its hand-written example benchmark does show a good practice, to measure building and subscribing to a `Mono` separately; that takes two benchmarks.

### Earlier measurements, with hand-written benchmarks

JMH 1.37, JDK 25, 3 forks, 5 iterations of 200 ms, on a **heavily loaded laptop**. Times are only indicative: some confidence intervals are nearly as wide as the value. Allocations are reliable.

| Rule | ns/op, before → after | B/op, before → after |
|---|---:|---:|
| `CheckArgument` with computed message | 0.6 → 12 | 0 → 32 |
| `CheckState` | 1.4 → 17 | 0 → 32 |
| `CheckPositionIndex` | 1.2 → 29 | 0 → 32 |
| `RequireNonNull`, expression | 1.3 → 19 | 0 → 32 |
| `RequireNonNull`, block | 1.0 → 27 | 0 → 32 |
| `StreamFlatMapOptionalStream`, n = 10 | 127 → 308 | 288 → 888 |
| `StreamFlatMapOptionalStream`, n = 1,000 | 1,450 → 28,400 | 312 → 68,400 |
| `CollectionStreamFindFirst`, measured from `List.getFirst()` rather than `iterator().next()` | 9 → 65 | 16 → 128 |
| `OptionalOfNullableFilterNotStringIsEmpty` | 6.3 → 6.5 | 16 → 16 |
| `toArray(new T[n])` → `toArray(T[]::new)` | no difference | +16 |

- An empty benchmark takes 0.7 ns, so the "before" times of the `Preconditions` rules are effectively zero. Passing a template (`"%s"`) rather than a computed message keeps them there: 0.6 ns, 0 B.
- `StreamFlatMapOptionalStream` matches what [Palantir](https://github.com/palantir/gradle-baseline/pull/2946) found with a profiler; they made a check for the opposite direction.
- `OptionalOfNullableFilterNotStringIsEmpty` allocates the same, so can probably go from the list of suspects in [`../hot-code/design.md`](../hot-code/design.md).

### Facts that shape the design

- **The cost can be in the caller's argument.** `throw new IllegalArgumentException(message)` only evaluates `message` on failure, and `checkArgument(condition, message)` always does. A benchmark that calls the template methods evaluates it in both cases, and so hides the difference. The templates must be *inlined*, with an expression in place of the parameter.
- Where that doesn't matter, calling a template directly costs the same as inlined code (`StringStartsWith`: 29 and 31 ns, both 32 B). Reflection and method handles change time and allocation, so they aren't suitable.
- Hand-copied "before" code can drift from the rule, as with `CollectionStreamFindFirst` above. Generated code can't.
- Allocation is reproducible on any machine; time isn't. Call a difference in time significant only from a factor 2 *and* 5 ns, with disjoint confidence intervals, on each supported LTS JDK. Sizes 10 and 1,000 reveal a difference in complexity.
- A benchmark takes some 8 s with the short settings above, and 500 s with JMH's defaults. All rules: over 5 hours per JDK even with the short settings. Hence one rule at a time, never in the default build, and not on shared CI runners.
- Numbers age with each JDK; PMD deprecated performance rules for that reason (see the hot-code document). So each finding must name its environment.

### Remaining plan

**Running.** `./run-refaster-benchmark.sh <rule>` uses the rule's scenarios if there are any, and defaults otherwise. It measures every template and alternative, checks default inputs as described above, runs with `-prof gc`, and prints an entry for the findings. It runs on the current JDK. An option selects quick settings, meant only to check that the benchmark works.

**Location.** A module `refaster-benchmarks`, not published, and only part of the build with a profile. It holds the generator, `Defaults`, the scenarios and the findings, and keeps JMH out of the other modules.

**Findings.** One file, `refaster-benchmarks/FINDINGS.md`, with one section per rule. A rerun replaces the section; Git keeps the history. The command fills in everything but the conclusion:

> **PreconditionsRules.CheckArgument** – *Slower if the message is computed: allocates on each call.*
> Date, commit, JDK, JMH version and settings, processor model and number of cores, operating system, load at the start.
>
> | Benchmark | Parameters | ns/op | B/op |
> |---|---|---:|---:|
> | `before0` | | … ± … | … |
> | `before0`, second alternative | | … ± … | … |
> | `after` | | … ± … | … |

No host or user names. A rule's documentation only states the conclusion, if any. The hot-code idea can use this file as its evidence.

**First step.** The generator with scenarios, for `CheckArgumentNotWithString`, `CollectionRemoveAllBlock` and, because of its four alternatives, `StreamFindAnyIsPresent`. Then the hot-code rules that weren't measured: `StreamFlatMapStream` and `StreamsStreamFindFirst`. The defaults are the second step.

**Size** (confidence M): the script, POM and findings entry about 100 lines. The generator 850 to 1,000 formatted lines, including some 150 for scenarios, `Defaults` 350, the check of the inputs 200, and tests 200.

## Overlap with other tools

- The Refaster mutation tester (`sschroevers/refaster-mutation-testing`) and the [cross-check](../cross-check/design.md) work with source code and matching, and never execute it. They have no inputs to share. Extending either would cost more than it saves.
- (a) and (b) share little too: equivalence needs many odd inputs, a benchmark one realistic input.
- Hot code: the measurements support its conclusion that the `Preconditions` rules are the main case, and that `StreamFlatMapOptionalStream` and `CollectionStreamFindFirst` do cost something.

## Open questions

1. Is an occasional rerun of the equivalence spike by an agent enough, or should the report be in the repository?
2. Is "nothing to write" worth the additional lines: `Defaults`, the check of the inputs, and their tests? If not, stop after the first step.
3. Should the test-library rules (411) be left out? That saves most of the missing defaults.
4. What if a template modifies its default input? Warn and ask for a scenario (proposed), or copy collections automatically, which adds the cost of copying to both sides?
5. Does measuring all alternatives of an `anyOf` remain worth the traps of scenarios? If not, real code is the simpler choice.
6. Should CI at least compile the scenarios and the benchmarks generated from them? Otherwise a renamed or changed rule goes unnoticed until the next run.
7. Must a finding cover each supported LTS JDK before it is recorded, or only before the hot-code idea relies on it?
