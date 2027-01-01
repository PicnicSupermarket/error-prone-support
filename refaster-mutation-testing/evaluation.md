# Mutation testing of Refaster rules

> **Update, 2026-12-30**: this is the original evaluation. Since then the tester
> has become a `BugChecker` that always runs, and the branch resolves all 44
> findings. So the parts on opting in, the commands and the decisions are
> outdated. See [`mutators.md`](mutators.md) for the mutations
> that could be added.

Evaluated on 2026-12-30, on `master` at 05c942d96 (Error Prone 2.54.0).
Branch: `sschroevers/refaster-mutation-testing`. Prototype: [`spike/`](spike).

## Recommendation

**Do it, without Pitest: as a small test utility in `refaster-test-support`.**

- `RefasterMutationTester` drops parts of a rule (a `@BeforeTemplate`, an
  `anyOf` argument, a `@Matches` or `@NotMatches`), and reports each part whose
  removal doesn't change how `*TestInput` is rewritten. It's about 220 lines,
  including Javadoc.
- On all 78 collections it reports 44 fragments, in 10 collections. Each is
  either untested or redundant: I found no noise.
- It adds about 10 s to the `error-prone-contrib` tests.
- Adopt it as an opt-in test first. Resolve the findings, and then enable it by
  default, so that new rules must pass. At least one finding must stay because
  of OpenRewrite (see below), so that also requires a way to exclude findings.

**What it won't do**: it finds little in recent work. I ran the prototype, which
has the same mutations and more, on 14 finished branches (on the first commit for
several), and it reported nothing new. So expect the tool
to clean up existing rules and to guard new ones.

Confidence that the findings are right: high.

## How to read a finding

`ComparatorsMin2:278: b.compareTo(a) >= 0 ? a : b` means: without this
argument the test input is rewritten the same way. Add a test case for it:

- The finding disappears: the code was untested. Keep the test case.
- The finding remains: another part of the rule covers it. Drop the code, unless
  the OpenRewrite recipe derived from the rule needs it.

The tool doesn't say which of the two applies. Everything it reports can be
dropped at once, as it keeps one of each set of interchangeable fragments.

## What can be mutated

Measured with the full prototype, which has 13 mutators. A mutant "survives" if
the rule's replacements on the test input stay the same.

| Mutation | Killed | Survived | Verdict |
|---|---|---|---|
| Drop an `anyOf` argument | 997 | 28 | useful, in the tool |
| Drop a `@BeforeTemplate` | 574 | 20 | useful, in the tool |
| Drop `@Matches` | 59 | 3 | useful, in the tool |
| Drop `@NotMatches` | 15 | 4 | useful, in the tool |
| Drop `@Repeated` | 41 | 5 | useful, not in the tool |
| Swap same-typed `@AfterTemplate` parameters | 358 | 2 | useful, not in the tool |
| Drop either half of `@AlsoNegation` | 54 | 0 | no yield |
| Drop `@UseImportPolicy` | 130 | 187 | noise: `assertThat` is imported statically regardless |
| Drop `@MayOptionallyUse` | 0 | 60 | noise: no effect on replacements |
| Drop `@AllowsIdentity`-like annotations | 9 | 24 | mostly noise |
| Drop a type variable bound | 8 | 321 | noise: mostly doesn't compile |
| Widen a parameter type to `Object` | 28 | 2580 | noise: mostly doesn't compile |

### The survivors, judged by hand

I judged all 62 survivors of the first six mutations, not a sample.

**22 are missing or weak test cases.**

- Never exercised: `UTC.normalized()` (`TimeRules` 56) and `mono.flux()`
  (`ReactorRules` 1381), both likely mistakes, as another expression is tested
  twice; and five `delayUntilEnd`-like variants (`ReactorRules`
  1112, 1113, 1189, 1192, 1193).
- `@Repeated` tested with a single argument: the five `*HasMessageVarargs`
  rules (`AssertJThrowingCallableRules` 134, 305, 472, 638, 806).
- Both arguments identical, so that a swap goes unnoticed:
  `ChronoZonedDateTimeIsBefore` and `IsAfter` (`TimeRules` 404, 421).
- A matcher whose "shouldn't match" case is absent, or is excluded for another
  reason: `ComparatorRules` 56 and 240, `CollectionRules` 371, `ReactorRules`
  669, `StreamRules` 136, and one more.
- **A mistake in a test**: `JUnitToAssertJRules` 1256; the test case lacks the
  message argument, so it doesn't test what it's meant to.
- **A gap in a rule**: `ImmutableSortedSetCopyOf` (104). For a `Collection`,
  `copyOf(naturalOrder(), elements)` resolves to another overload, which the
  rule doesn't match. This probably explains the "WHY!?" comment in its test.

Changing the test input kills 21 of these; I tried each.

**40 overlap with another part of the same rule.** Of these, 31 can be dropped
at once, as far as Error Prone is concerned:

- `ComparatorRules`: 8 of the 16 ternaries of `ComparatorsMin2`, `Min3`, `Max2`
  and `Max3`. Refaster also matches the negated form of a ternary.
  OpenRewrite generates no recipe for these rules.
- `TestNGToAssertJRules`: 18 of the primitive overloads of
  `AssertThatIsNotEqualTo` and `AssertThatWithFailMessageIsNotEqualTo`, which
  `(Object, Object)` covers. They can't match anything else: TestNG 7.12.0's
  two-argument primitive and `String` overloads are package-private (`javap`).
- `EqualityRules`: 4, in `NotEqualTo` and `EqualToWithBoolean`.
- `StreamRules` 124: one ternary of `StreamOfNullable`. **Keep this one**:
  OpenRewrite's `JavaTemplate` doesn't match negated ternaries, so dropping it
  narrows the published recipe, and no test would tell.

I removed all 31 from the source: the collections compile and their regular
tests pass. That proves redundancy only as far as the tests go. The reviewer also
ran the `EqualityRules` and TestNG templates through OpenRewrite, for a handful of
types: redundant there, too.

### Are the verdicts right?

I applied 202 mutants to the source, recompiled, and ran the real
`RefasterRuleCollection` test. For the useful mutations all 62 survivors and all
60 sampled kills agree. Of the other 80, 44 don't compile and three differ. All
47 concern type variable bounds and parameter types, which I dropped.

## At which level

| Level | Correct | Speed per mutant | Verdict |
|---|---|---|---|
| Rule source, recompile | yes | 5-20 s | too slow; used to validate the results |
| **javac AST, in memory** | yes, see above | **about 10 ms** | **chosen**; uses `RefasterRuleBuilderScanner#extractRules` |
| Serialized `RefasterRule` | not tried | fast | internals change between Error Prone versions, and lines are lost |
| Bytecode | no | n/a | Refaster never runs the compiled templates |

The dependency on javac and Error Prone internals is small: `extractRules`,
`CodeTransformer#apply`, and the fields of a few `JCTree` types.

`RefasterRuleIndex` (#2551) doesn't conflict: the tool uses nothing from
`refaster-runner`.

## Why not Pitest

- Pitest mutates class files. Rules are read from `.refaster` resources, which
  are loaded once per JVM.
- Pitest selects tests by coverage. Rule classes have none.
- A plugin would thus need its own mutation engine, test selection and class
  loading, only to reuse the reports.

Reasoned from Pitest's source (`Mutater`, `MutationTestWorker`,
`DefaultTestPrioritiser`); I didn't build a plugin. If you want the PR
integration, then the tool could write a Pitest-style `mutations.csv`.

**Incremental runs** aren't needed at this speed. **Unkillable mutants**: none so
far. If one shows up, then follow `testing.instructions.md` (an `XXX` comment);
an always-on test would then also need a list of exceptions.

## Commands

From the worktree:

```sh
# All collections; 10 of the 78 fail.
mvn test -pl error-prone-contrib -am -Dverification.skip \
  -Dtest=RefasterRulesTest -Dsurefire.failIfNoSpecifiedTests=false \
  -Drefaster.mutation-testing

# The tool's own tests.
mvn test -pl refaster-test-support -am -Dverification.skip \
  -Dtest=RefasterMutationTesterTest -Dsurefire.failIfNoSpecifiedTests=false
```

| What | Time (busy laptop) |
|---|---|
| Prototype: 5,513 mutants, 78 collections, one thread | 54.5 s |
| `RefasterRulesTest` without mutation testing | 9 s |
| `RefasterRulesTest` with mutation testing (two runs) | 17 s, 19 s |

Checked: the self-check build of both modules (with only the affected tests)
passes, and Pitest kills all 39 mutants of the tool itself. A separate reviewer
reproduced the 44 findings, and confirmed about 25 judgements against the
source. Not run: `run-full-build.sh`, and the tests of other modules.

The branch has five commits, the last three of which are corrections: squash
them before opening a PR.

## Limitations

- It only considers Error Prone, not the OpenRewrite recipes generated from the
  same rules.
- Rerun it after resolving findings: a new test case can expose others. For
  example, `ReactorRules` 1192 and 1193 are hidden by the finding on 1189.
- A finding is relative to the test input. The tool can't see that a rule
  *should* match more, or that before and after behave differently.
- It doesn't check `@Repeated` and swapped parameters (7 of the 62 survivors).
- It checks each rule by itself, so it doesn't find rules made redundant by
  other rules.
- It needs the path of the rule source.

## Prior art

- Mutating the *rules* of a rewrite engine is established for model
  transformations: [Mottu et al., 2006][mottu] and later work on ATL. (Read:
  abstracts and excerpts only.)
- ESLint plugins use Stryker, as rules are ordinary code there. In
  [eslint-plugin-boundaries][boundaries] survivors are tested, removed or
  marked as equivalent; in [ofri-peretz/eslint][ofri] survivors exposed ten
  wrong verdicts in seven rules.
- [Descartes][descartes] is a Pitest engine that removes whole method bodies.
  Same idea as here: few, coarse mutants give less noise.
- Error Prone: nothing similar. [google/error-prone#6195][ep-6195] is related,
  as it concerns rules that match other rules' templates.
- I found nothing for Refaster, OpenRewrite, Semgrep or CodeQL.

The separate idea of generating tests and benchmarks from rules (T4) could share
the step that compiles a collection, but nothing else.

## Decisions to make

1. Adopt the tool? If so: opt-in (as on the branch), or resolve the findings in
   the same PR and always run it? The latter requires a way to exclude findings,
   for example a list in `RefasterRulesTest`.
2. May 30 of the 31 redundant fragments go (all but `StreamRules` 124)? I'd say
   yes.
3. Should `ImmutableSortedSetCopyOf` also match `Collection`s?
4. Extend the tool with `@Repeated` and swapped parameters? I'd wait: 7 findings
   now, for more code.
5. `RefasterRulesTest` is now a parameterized `record`, the only one here, as
   NullAway rejects `@Parameter` fields. It may conflict with branches that add
   a collection. Acceptable?
6. Should `testing.instructions.md` and the `refaster-rule` skill mention it? I
   didn't change them.

[boundaries]: https://github.com/javierbrea/eslint-plugin-boundaries/pull/566
[descartes]: https://github.com/STAMP-project/pitest-descartes
[ep-6195]: https://github.com/google/error-prone/pull/6195
[mottu]: https://www.irisa.fr/triskell/publis/2006/Mottu06a.pdf
[ofri]: https://github.com/ofri-peretz/eslint/pull/1235
