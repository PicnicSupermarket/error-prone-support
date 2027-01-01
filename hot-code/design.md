# Idea: let hot code opt out of (or into) Refaster rules

Status: investigated 2026-12-31; not implemented. Spike: `spike.diff` (on `sschroevers/refaster-non-statements`, 1e35f00f3; Error Prone 2.54.0).

## Conclusion

- **No Error Prone internals are needed**, nor any change to our `Refaster` check. A `Matcher` used through `@Matches`/`@NotMatches` can look at
  the code *around* a match. The spike proves this, and it held up on real code. The earlier nullness attempts failed for an unrelated reason. See
  [Does it work in practice?](#does-it-work-in-practice)
- **But the spike as written can crash a compilation**, if the matcher is on a parameter that is the receiver of a call. The fix is easy: test
  `RequiresComputation` *before* looking at the surroundings.
- **It's cheap (~60 lines), but few rules need it:** about 10 of 1181, by reading; none is benchmarked.
- **The five `Preconditions` rules are the only good reason to build it.** They make arbitrary code run that usually didn't, so the cost needs no
  benchmark. An unconditional guard was tried on `sschroevers/guard-lazy-arguments` (4d48902d1) and reverted (749fbbd1f), as it skipped too much.
  A guard for hot code only is the middle way.
- **Recommendation:** first document that `@SuppressWarnings("<RuleName>")` already works for a Refaster rule. Build the matcher if you know real
  hot code that those five rules make worse. Don't add opposite rules yet.

## Minimal design

Two matchers in `refaster-support`:

- `IsInHotCode`: true if an enclosing method or class, or the package, has an annotation with one of a few simple names.
- `RequiresComputationInHotCode`: `RequiresComputation` matches, *and then* the same. A constant message costs nothing, so should still be rewritten.
  The order matters; see [below](#does-it-work-in-practice).

A rule that may cost performance:

```java
/** Prefer {@link Preconditions#checkState(boolean, Object)} over more verbose alternatives. */
static final class CheckStateNotWithString {
  @BeforeTemplate
  void before(boolean expression, @NotMatches(RequiresComputationInHotCode.class) String errorMessage) {
    if (expression) {
      throw new IllegalStateException(errorMessage);
    }
  }
  ...
}
```

A rule only for hot code, such as the opposite, uses `@Matches` instead.

User code, with an annotation that users define themselves or already have:

```java
@PerformanceCritical
void onEvent(Event event) {
  if (!event.isValid()) {
    throw new IllegalStateException(describe(event)); // Left as is.
  }
}
```

**Size:** ~60 lines for both matchers, one annotation per `@BeforeTemplate`, and ~80 lines of tests.

### What the spike shows

`IsInHotCode` and the rule annotation (see Alternatives) pass the same six tests: a rule and its opposite in cold and hot code, output that is
stable on a second run, packages, and `@SuppressWarnings`. A seventh test covers `RequiresComputationInHotCode`. The 60 existing `RefasterTest`
tests still pass.

| Case | Hot? |
|---|---|
| Lambda, anonymous, local or nested class inside hot code | Yes: lexically enclosed |
| Subclass of a hot class, override of a hot method | No. It must be marked itself |
| Class in a package whose `package-info.java` is marked | Yes |
| Subpackage of a marked package | No |
| Marked package, `package-info` compiled earlier, `CLASS` retention | Yes |
| Same, `SOURCE` retention | **No**: an incremental build silently behaves differently from a full one |

Annotations for packages need at least `CLASS` retention. Marks on fields, enum constants and local variables are ignored, so the annotation's
`@Target` should not allow them.

## Does it work in practice?

### The earlier nullness attempts

Neither looked at surrounding annotations; both asked Error Prone's nullness *dataflow analysis*
about the argument, and failed on its answers. I reproduced both failures.

- **An earlier experiment** (early 2022): `@Matches(IsNullable.class)` to choose between
  `Optional.of` and `Optional.ofNullable`. No reason was written down. The matchers got the right path, but the analysis is flow-sensitive: in
  `test(x) ? Optional.of(x) : Optional.empty()`, `x` counts as non-null once `test(x)` has dereferenced it. So the wrong rule applied.
- **`sschroevers/introduce-IsNullableMatcher`** (70e92eed3): the analysis assumes that unannotated parameters and method results are nullable, as its
  commit message says. This matcher was never used in a rule.

An enclosing annotation doesn't depend on flow or defaults, so this doesn't apply here.

### When the path is missing

If upstream can't find the argument in the source, the matcher gets a state without a path, and `getPath()` *throws* rather than returning `null`.
That aborts the compilation, in cold code too, for `@Matches` and `@NotMatches` alike. It happens if the argument is a tree that upstream made up:

- **Implicit `this`** (common): `@Matches` on `t` in `t.getName()`, for an unqualified call `getName()`. Probably also the cause of
  [google/error-prone#3484](https://github.com/google/error-prone/issues/3484).
- **Placeholders** (rare): if a variable in the source has the same name as the placeholder method's parameter.

To measure this, I ran all rules as though *every* parameter had a matcher:

| Code | Arguments with the right path | Without path |
|---|---|---|
| Error Prone Support, main code | ~21,350 | 0 |
| Input of our rule tests | 38,658 | 84 (placeholders) |
| Guava, main code | 12,411 | 246 (implicit `this`) |

A path was never wrong (5% checked). `package-info.java` also works when compiled together with the code, earlier, from the source path, or in a module.

| Remedy | Verdict |
|---|---|
| **Test `RequiresComputation` first** (recommended) | Works: made-up trees don't require computation, so the path isn't needed. No extra code |
| Catch the exception | Not enough for `IsInHotCode` by itself: any fixed answer is wrong for either a rule or its opposite |
| Fix upstream: use the path of the unqualified member in `UMatches` | Works for implicit `this`. Needed for `IsInHotCode` on a receiver. Prepared as `upstream/refaster-matches-implicit-this`. (Merely falling back to the path of the match isn't enough: upstream's own `-XepPatchChecks:refaster:` doesn't provide it) |
| Filter in our `Refaster` check (rule annotation, below) | Never failed (4,607 matches), as it uses the position of the match itself. Costs ~70 lines |

The five `Preconditions` rules aren't affected: their message is always an explicit argument.

## Why no upstream internals are needed

- Upstream passes `@Matches`/`@NotMatches` matchers a `VisitorState` with the full path to the matched argument (`UMatches.makeVisitorState`),
  provided that the argument occurs in the source.
  `ASTHelpers.hasDirectAnnotationWithSimpleName` and `enclosingPackage` are public.
- A rejected match never becomes a match, so a rule that overlaps with it automatically gets its chance.
- Upstream already supports suppression per rule: `RefasterSuppressionHelper` uses the rule's simple name. Our user documentation doesn't mention it.

### Alternatives

| Option | Verdict |
|---|---|
| **Matcher** (recommended) | No infrastructure. Needs a rule parameter that is an expression; all candidates have one. Must be repeated on each `@BeforeTemplate`, and applies to all of its `Refaster.anyOf` branches. Can't read flags, so the annotation names are fixed |
| **Rule annotation**, `@HotCode(SKIP / ONLY)`, filtered by position in our runner | Works too (spike), through public API: the policy travels in the key of `RefasterRuleIndex`, and overlaps are resolved only afterwards (`Refaster.applyMatches`). Our rule compiler already stores any annotation. Covers rules without parameters, whole collections, flags and the website, but costs ~70 lines in two modules, and OpenRewrite ignores it (see below). Choose this only if many rules need it |
| **Rule groups by `Refaster:NamePattern`** | Exists today, but works per compilation, so per Maven module. Fine for a module that is hot throughout; hot code is usually a few methods |
| **`-XepExcludedPaths`** | [Turns off all of Error Prone](https://errorprone.info/docs/flags) for those files. Too coarse |
| **`@SuppressWarnings("<RuleName>")`** | Exists today, for classes, methods and variables; not packages. Uses the simple name, which 110 rules share with a rule in another collection (46 names). Must be repeated per rule, and can't enable opposite rules |

## Marking hot code

Recognize **simple names**, without a dependency on our side. Error Prone does the same for `@CheckReturnValue` and others. There is no standard
annotation; found in public code:

- [`@PerformanceSensitive`](https://github.com/apache/logging-log4j2/blob/2.x/log4j-api/src/main/java/org/apache/logging/log4j/util/PerformanceSensitive.java)
  (Log4j; `CLASS` retention), and one of the same name in Palantir's Tritium.
- `@PerformanceCritical` ([Infer](https://fbinfer.com/docs/checker-annotation-reachability/); `CLASS` retention).
- `@HotPath` (Android; nested in an internal class), `@HotMethod` (Chronicle-Core).

An annotation of our own would add a compile-time dependency for every user, for little gain.

## Opposite rules

- **No loops:** a match is either hot or not, so a rule and its opposite never both apply. Marking or unmarking code flips it once.
- **Only safe if the conditions are exact complements**, so both must use the same matcher.
- Upstream's `PreferPreconditions` (off by default) also rewrites `if`/`throw`, for constant messages and simple `String.format` calls. It could thus
  undo some opposites, though into the lazy form below.
- **Often the wrong fix.** For hot code, `checkState(b, "Invalid: %s", event)` is usually better than either form: clean, and the message isn't
  formatted unless needed. The opposite only helps if an *argument* is itself expensive.
- **Tests:** `RefasterRuleCollection` works unchanged. The test method of an opposite rule must be marked; a nested annotation in the fixture suffices.
- **Website:** it shows only before and after code, so the mark on the test method would be the only hint. Say it in the rule's Javadoc as well.
- **OpenRewrite:** recipes don't know the concept. With the matcher this is safe: `rewrite-templating` lists `@Matches`/`@NotMatches` as
  unsupported and skips those templates, at the price of losing the recipe. With `@HotCode` it isn't: a rule and its opposite would both become
  unconditional recipes.

## Which rules does it concern?

Refaster rules on `master` (8ee8e13c0): 1181 in 78 collections.

| Category | Rules | Examples |
|---|---|---|
| Documented as avoiding inefficiency | ~185 | `AssertJRules` (26), `StreamRules` (23), `CollectionRules` (17) |
| May cost performance | ~10 | See below |
| Neutral, unclear, or not judged one by one | the rest | `FluxTransformMathFluxMin` |

The ~185 come from a text search. The ~10 come from a script that picked 42 of ~790 non-test rules that add a lambda, stream, `Optional` or format
call, or drop an `if` or loop; I judged those by reading. Costs of another kind can have been missed. **Confidence: medium.**

- The five `Preconditions` rules of `sschroevers/guard-lazy-arguments`, for computed messages.
- `StreamFlatMapOptionalStream`: the only rule on `master` whose `XXX` comment says that it may be slower.
- `StreamFlatMapStream`, `CollectionStreamFindFirst`, `StreamsStreamFindFirst`,
  `OptionalOfNullableFilterNotStringIsEmpty`: extra stream or `Optional`.

The ~185 follow the existing convention (`refaster-rules.instructions.md`: work that is *evidently* avoided). They are also the cleaner form, so they
should apply everywhere. No issue or pull request, open or closed, proposes contexts; #1410, #1467 and #1892 do ask for benchmarks generated from rules.

**~1% of the rules is too few to justify infrastructure.** It may justify a matcher.

## `BugChecker`s

Cheap: a check has the same `VisitorState`, so it can call the same matcher. Hardly useful: performance-related checks (`EagerStringFormatting`,
`PrimitiveComparison`, `ExplicitArgumentEnumeration`) favour performance everywhere, and each can already be suppressed. Do nothing until a check needs it.

## Counterarguments

- **Claims age.** The JIT removes many short-lived allocations. PMD 7.30.0
  [deprecated a performance rule](https://pmd.github.io/pmd/pmd_rules_java_performance.html) because its "performance claim is not valid on modern JDKs".
- **So require evidence:** a JMH benchmark that shows a clear difference in time or allocation, on each supported LTS JDK, for realistic input. The draft on
  `sschroevers/reactor-optimizations` (`refaster-rule-benchmark-generator`) could provide this. The five `Preconditions` rules are the exception.
- **More contexts (memory, start-up time) are overengineering** for now. A matcher per context remains possible, without a framework.
- **Marks go stale**, and every rule that respects them becomes harder to predict: "why didn't this rule apply here?"

### Prior art

- **Marked by annotation:** Roslyn's
  [PerformanceSensitiveAnalyzers](https://github.com/dotnet/roslyn-analyzers/blob/main/src/PerformanceSensitiveAnalyzers/Microsoft.CodeAnalysis.PerformanceSensitiveAnalyzers.md)
  report allocations in marked code. [Infer](https://fbinfer.com/docs/checker-annotation-reachability/) reports calls from
  `@PerformanceCritical` to `@Expensive` code, also indirect ones.
- **Recognized by structure:** Android lint's
  [`DrawAllocation`](https://android.googlesource.com/platform/tools/base/+/master/lint/libs/lint-checks/src/main/java/com/android/tools/lint/checks/JavaPerformanceDetector.java) (`onDraw`).
- **A category that is on or off:** PMD, IntelliJ, and [Clang-Tidy](https://clang.llvm.org/extra/clang-tidy/) (`performance-*`, configurable per directory).

These all *add* warnings in hot code. I found none that switches clean-up rules off there, or reverses them. SonarJava wasn't checked.

## Steps

1. **Useful by itself:** document `@SuppressWarnings("<RuleName>")` for Refaster rules, including its limits, with a test in `RefasterTest` (~20 lines).
2. If question 1 below yields a real case: add the matchers and use them in the five `Preconditions` rules.
3. Benchmark the other candidates before using `IsInHotCode` there, and fix upstream first if it would be on a receiver. Consider opposite rules only on demand from real code.

**Not worth going beyond step 1 if** nobody can name real hot code that a rule made worse, or if suppressing a rule by name proves good enough. The other
five candidates don't justify the matcher by themselves.

## Open questions

1. Do you know of real hot code where eagerly computing the message matters? Without it, I'd stop after step 1.
2. Is losing the OpenRewrite recipe of a rule acceptable for this purpose too?
3. Which annotation names? Proposal: `HotPath`, `PerformanceCritical`, `PerformanceSensitive`. Existing uses of these get the new behaviour without asking.

## Review

A separate critical reviewer checked this against the source. It confirmed that no internals are needed, and led to: the narrower matcher, the
exception for computed messages, corrected counts, one candidate fewer (`OptionalEqualsOptionalOf`), and the limits of `@SuppressWarnings`. A
second investigation tried to break the spike in real use, and found the crash described under [Does it work in practice?](#does-it-work-in-practice).
