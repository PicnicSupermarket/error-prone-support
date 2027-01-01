# A nullness matcher for Refaster rules

Verdict: worthwhile in one narrow form. `IsNullable` matches expressions that
are _known_ to possibly be `null`, and rules use it as a `@NotMatches`
constraint. A "definitely non-null" matcher currently has no worthwhile user.
Implemented on branch `sschroevers/nullness-matcher`.

## Semantics

There are three answers: possibly null, non-null and unknown. Most expressions
in code without nullness annotations are unknown.

- `IsNullable` matches only "possibly null": the `null` literal, `@Nullable`
  parameters, fields and method results, and locals that got such a value. It is
  flow-sensitive: a `@Nullable` variable is not matched after a null check.
- "Unknown" isn't matched. A rule that uses `@NotMatches(IsNullable.class)` thus
  still applies to unknown expressions, and still needs an `XXX` comment. This
  isn't fully safe, but requiring proof of non-nullness would disable the rules
  for nearly all code. It only removes the rewrites that are known to be wrong.
- This matches the defaults of JSpecify's `@NullMarked`, although the matcher
  doesn't look at that annotation. Annotations are recognized by simple name.
- The analysis runs on the argument expression itself, i.e. where the value is
  evaluated.

It delegates to Error Prone's `TrustingNullnessAnalysis`, which is public, and
trusts that unannotated code is non-null. No upstream matcher does this.

## The earlier attempts

- `sschroevers/introduce-IsNullableMatcher` negates `NullnessMatcher(NONNULL)`.
  That uses `NullnessAnalysis`, which assumes that unannotated parameters and
  method results are nullable. The matcher thus also flags those, and no rule
  used it. The idea and the name are kept; the analysis is replaced.
- An earlier experiment splits the rules that turn a
  ternary into `Optional#filter` into variants for `Optional#of` and
  `Optional#ofNullable`. `Optional.of(v).filter(…)` evaluates `v` before the
  condition, but the analysis at the original `Optional.of(v)` also knows what
  the condition established, so its answer can't be used. `Optional#ofNullable`
  is always possible, at the cost of a lost `NullPointerException`.

## Which rules benefit

| Rule                 | Previously incorrect rewrite                                            |
| -------------------- | ----------------------------------------------------------------------- |
| `ImmutableListOf1`   | `singletonList(null)` to `ImmutableList.of(null)`, which throws         |
| `ImmutableSetOf1`    | `singleton(null)` to `ImmutableSet.of(null)`, which throws              |
| `ImmutableMapOf2`    | `singletonMap(k, null)` to `ImmutableMap.of(k, null)`, which throws     |
| `RequireNonNullElse` | `ofNullable(x).orElse(null)` to `requireNonNullElse(x, null)`, may throw |
| `MapEntry`           | `immutableEntry(k, null)` to `Map.entry(k, null)`, which throws         |

GitHub code search finds about 7,000 files with `Collections.singletonList(null)`
and about 5,500 with `Collections.singleton(null)` (inexact counts).

Variants that already throw for `null`, such as `List.of(null)` and
`MoreObjects.firstNonNull(x, null)`, are in a separate, unconstrained
`@BeforeTemplate`, so that no valid rewrite is lost.

## Rejected

- `IsNonNull`, e.g. to replace `Optional.ofNullable(x)` with `Optional.of(x)`.
  Matches are rare. `NullnessAnalysis` is also not a proof: it assumes
  that all methods of `java.util.Objects` return non-null values, which is wrong
  for `Objects.toString(x, null)`.
- `RequireNonNullElseGet`: the value comes from a supplier, so the expression
  itself says nothing. It retains its `XXX` comment.

## Known limitations

- Unannotated library methods that can return `null`, such as
  `System.getProperty`, are not matched.
- The rules with this matcher are no longer part of the OpenRewrite recipes, as
  those don't support Refaster matchers.
- Nullable variables captured by a lambda or class, and elements of arrays with
  nullable elements, are not matched. Falling back to the variable's annotation
  would wrongly match variables that were null-checked before the capture.
- Non-null `switch` expressions, and generic methods such as `requireNonNull`
  with a nullable argument, are matched. This only loses a rewrite.

## Effect on the integration tests

Only Checkstyle's expected changes differ: two `@SuppressWarnings("ImmutableSetOf1")`
workarounds around `Collections.singleton(null)`, each with an `XXX` comment asking
for exactly this constraint, could be dropped. No other rewrite in Checkstyle,
Metrics or the Prometheus Java client is lost.
