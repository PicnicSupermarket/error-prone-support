# Mutation testing of `static final Matcher` fields

Evaluated on 2026-12-30 with Pitest 1.31.1, on `master` at 05c942d96.
Prototype: [`spike/`](spike).

## Conclusions

1.  **It works at bytecode level, with little code**: 146 lines of Java (a
    121-line mutator and 25 lines of test selection) plus some Pitest
    configuration. The fields can stay `static`.
2.  **It finds real problems.** It finds both known historical cases that it was
    tried on.
3.  **Making the fields non-static also works**, and is faster (13 s instead of an
    estimated 50 s for 56 mutants), but 16 of the 48 matcher classes no longer
    compile. It also still needs the custom mutator.
4.  **The hard part isn't Error Prone-specific.** Running static initializer
    mutants reliably belongs in Pitest; only the mutator is ours. The Pitest
    maintainer would "ideally like to mutate this", in [an existing
    issue][pitest-1291].
5.  **Recommendation: don't add this to the build now.**
    - Use the prototype by hand: once for all 46 classes, and for PRs with
      non-trivial matchers.
    - Post the findings on [pitest#1291][pitest-1291] and offer the generic
      part.
    - Add the mutator to this repository only if Pitest accepts that part, or
      if the one-off run finds enough to justify a separate Pitest run.

## How it works

Three mutators, applied to all code that builds matchers:

| Mutator | Example | Mutants |
|---|---|---|
| Operand becomes `anything()` | `allOf(A, B)` -> `allOf(A, anything())` | 208 |
| Operand becomes `nothing()` | `anyOf(A, B)` -> `anyOf(A, nothing())` | 208 |
| Drop `.named*(...)` or `.with*(...)` | `.onClass(X).named("y")` -> `.onClass(X)` | 109 |

These always yield valid bytecode: each replaces a value by one of the same
type. That is 525 mutants in 46 classes: median 6, average 11, maximum 64.

A static initializer runs once per JVM, so the run also needs:

- `-FSTATI`: Pitest otherwise filters out these mutants.
- `mutationUnitSize=1`: a new JVM per mutant.
- `timeoutConstant=60000`: Pitest derives timeouts from a warm JVM. With the
  default, 10 of 15 "timed out" mutants (which count as detected) had really
  survived.
- **Custom test selection.** Pitest attributes a static initializer to the first
  test that loads the class, so it runs just that test. In 5 checks this made
  14 of 121 mutants survive incorrectly.
  The same goes for helper methods called by the initializer
  (`JUnitValueSource:279`).

**This must be a separate Pitest run**, with only these mutators. A new JVM per
mutant slows down all other mutants, and without it a mutated initializer
affects later mutants in the same JVM.

The existing mutators don't cover this: `EXTENDED` and `STRONGER` with
`-FSTATI` yield 197 mutants for the same 5 checks, 4 of them in a static
initializer.

## Evidence

### Validation

| Change to the tests | Result |
|---|---|
| Remove the `abstract` class from `JUnitClassModifiersTest` | `not(hasModifier(ABSTRACT))` -> `anything()` now survives; the other 21 stay killed |
| Add `Math.abs(1)` to `IdentityConversionTest` | Kills all 8 surviving `anything()` mutants |
| Add `LocalDate.of(2000, 1, 1)` to `TimeZoneUsageTest` | Kills `TimeZoneUsage:78` |
| Add an unrelated annotation, `mockStatic`, and `Mono` calls to three other tests | Kills the expected survivors in `JUnitClassModifiers`, `MockitoMockClassReference` and `NonEmptyMono` |

### Signal-to-noise

Run on 10 more checks on `master`: 128 mutants, 40 survivors.

| Survivors | Verdict | Basis |
|---|---|---|
| 9 | Real gap | Verified: an added test kills them |
| 1 | Artefact of the test selection, since fixed | Verified by a rerun |
| 3 | Equivalent, or practically so | Judged by reading |
| 27 | Missing negative test | Judged by reading; not verified one by one |

- One gap often shows up as several survivors: the 8 in `IdentityConversion`
  needed one line of test code.
- Many survivors come down to "no test calls another method of this type". That
  is a true gap, but not always one worth a test.
- **Dropped: removing type constraints** (`onClass`, `onDescendantOf`,
  `anyClass`, ...). In 9 checks 30 of 33 such mutants survived, mostly because
  no test uses an unrelated type with a method of the same name.
- `anything()` and `nothing()` are the most precise: 10 of 100 survived there.

### Run time

Measured with 4 threads on a busy laptop:

| Run | Mutants | Mutation phase | Per mutant |
|---|---|---|---|
| 1 check (`JUnitClassModifiers`) | 22 | 14 s | 0.6 s |
| 10 checks | 128 | 105 s | 0.8 s |
| 3 checks with slower tests | 70 | 114 s | 1.6 s |
| 5 checks, non-static fields | 56 | 13 s | 0.2 s |

Extrapolated, not measured: 5-10 s for a typical check, and 7-14 minutes for all
46 classes. Maven adds 10-30 s, or more on a busy machine.

## Alternatives

| | Static, bytecode | Non-static, bytecode | Source-level |
|---|---|---|---|
| Code | 146 lines | 121 lines (no test selection) | 150-300 lines (rough estimate) |
| Pitest settings | Four, in a separate run | None | Not applicable: needs its own harness |
| Works for | All matcher fields | 32 of 48 classes | All matcher fields |
| Valid mutants | Yes, by construction | Same | `javac` rejects invalid ones |

- **Non-static** gives the same verdicts on the same 56 mutants, apart from
  differences explained by tests that I had added and one false timeout. The 16
  broken classes use the field from a static context. As a permanent style it
  would go against how matchers are declared everywhere else, so it only suits a
  temporary local edit.
- **Source-level mutation** (evaluated on paper) needs code to compile mutants,
  load them, run tests, filter on changed lines and report. Pitest already does
  all of that.
- **Not covered by either bytecode variant:** single names in
  `namedAnyOf("a", "b")`, and the 10 `static final Pattern` regexes. A
  source-level tool could cover both. I found no regex mutator in Pitest or
  Arcmutate.

## Here or upstream

| Part | Where | Size |
|---|---|---|
| Own JVM, all tests of the class, larger timeout for static initializer mutants | Pitest, as an opt-in feature | Small; estimated, not built |
| Matcher mutators | Here: Error Prone-specific | 121 lines |

**Earlier upstream discussion:**

- [pitest#1291][pitest-1291] (open): "Although we'd ideally like to mutate this,
  because the code is only executed once within a JVM, it is only possible to
  kill these mutants if pitest happens to have launched a fresh JVM".
- [pitest#379][pitest-379]: earlier support was removed in 1.3.0 because it
  "adds significant complexity". If it returns, it should use "process
  isolation", which is what `mutationUnitSize=1` does.
- [pitest#353][pitest-353] describes the same "first test" problem.
- [`CONTRIBUTING.md`][pitest-contributing] prefers PRs that use plugin extension
  points, and requires disclosing AI use.
- I found no other issue or PR that proposes to bring this back.

The minimal upstream change is an opt-in feature that touches
`DefaultTestPrioritiser` (all tests of the class) and `DefaultGrouper` (one unit
per static initializer mutant), plus the timeout. The grouping can't be done in
a plugin: it is hard-coded in `SettingsFactory`. With this change our separate
run wouldn't be needed.

**If it were to live here:**

- **Module:** Pitest needs the plugin as a jar with a matching manifest, so a
  module in this build must be installed or published first. A clean checkout
  can't use it straight away (follows from the manifest requirement; not
  tried).
- **Scripts and CI:** `run-branch-mutation-tests.sh` and
  `pitest-analyze-pr.yml` would each need a second Pitest run with its own
  report directory. How `pitest-git:aggregate` handles that is not tried.
- **Arcmutate:** works alongside the prototype. Its Git filter also applies:
  after changing one line, `+GIT(from[HEAD])` left 3 of 22 mutants.
- **Stability:** the plugin interfaces are public, but [likely to
  change][pitest-advanced].

## Test gaps found on `master`

Not fixed.

**Verified: an added test kills the mutant**

- `IdentityConversion:68-96`: no call to an unlisted method, such as
  `Math.abs(1)`.
- `JUnitClassModifiers:50-51`: no non-final test class with an unrelated
  annotation.
- `MockitoMockClassReference:56`: no call to a method other than `mock` or
  `spy`.
- `NonEmptyMono:53` and `:79`: no calls to other `Mono` methods.
- `TimeZoneUsage:78`: no call to a method other than `now`.

**Judged by reading**

- `FluxGroupByUsage:83-84`: `onDescendantOf(FLUX)` looks redundant.
- `JUnitValueSource:94-95`, `:113` and `:118-119`: no other factory methods, no
  `Arguments.of(...)` with several values, no unsupported parameter types.
- `EagerStringFormatting:71-87`, `EmptyMonoZip:53-54`, `DirectReturn:66`:
  no calls to other methods of the same type.

## Reproducing this

Apply `spike/pom.diff`, run `spike/build.sh <local Maven repository>`, and run
Pitest on the check to be examined.

[pitest-353]: https://github.com/hcoles/pitest/issues/353
[pitest-379]: https://github.com/hcoles/pitest/issues/379
[pitest-1291]: https://github.com/hcoles/pitest/issues/1291
[pitest-advanced]: https://pitest.org/quickstart/advanced/
[pitest-contributing]: https://github.com/hcoles/pitest/blob/master/CONTRIBUTING.md
