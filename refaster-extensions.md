# Triage of "Refaster extension ideas" (`error-prone-contrib/README.md`)

Section dates from commit 553d3617 (2020-12-20). Line numbers are those of late
December 2026. `rr/` = error-prone-contrib/src/main/java/tech/picnic/errorprone/refasterrules,
`rm/` = refaster-support/src/main/java/tech/picnic/errorprone/refaster/matchers,
`EP/` = core/src/main/java/com/google/errorprone/refaster at tag v2.54.0-picnic-1 (pom.xml:198-199).

The fork's 5 commits on top of v2.54.0 contain no Refaster *matching* or *inlining* change; only "Collect
Refaster rules across all provided files" (compiler) touches Refaster. So "fork" == "upstream" below.

Claims marked [RUN] were checked by compiling small Refaster rules with plain `javac` against the EP 2.54.0
jars, without Maven.

## Bullets

### 1. Control which methods `@UseImportPolicy` statically imports: DROP-NOT-WORTH-IT
- Still true: the policy is one enum per `@AfterTemplate` (EP/annotation/UseImportPolicy.java), set once on the
  `Inliner` (EP/ExpressionTemplate.java:256, EP/BlockTemplate.java:265).
- EPS covers the result with `StaticImport` and `NonStaticImport`, which normalise afterwards.
- Would be an upstream API change for a cosmetic gain.

### 2. Lambda also matches equivalent method reference, and vice versa: UPSTREAM (merge with 3)
- Still a gap [RUN]: `s -> s.length()` does not match `String::length`; `String::trim` does not match
  `s -> s.trim()`. EP/ULambda.java:62 only visits lambdas, EP/UMemberReference.java:59 only method references.
- EPS works around it by listing both forms in `Refaster.anyOf` (about 10 single-line cases, e.g. rr/OptionalRules.java:399).
- EPS's other answer is canonicalisation by `MethodReferenceUsage`, still in error-prone-experimental.
  Promoting that is probably a better investment than changing Refaster.

### 3. Rewrite invocations also as method references: UPSTREAM (merge with 2)
- Same gap. An unfinished branch (2021) has templates named
  `TransformLambda`/`TransformMethodReference`.

### 4. Constrain a parameter to constants/variables/pure expressions: DROP-DONE
- Mechanism exists: `@Matches`/`@NotMatches` plus rm/RequiresComputation.java, used at rr/OptionalRules.java:255
  and rr/StreamRules.java:928.
- "Requires computation" is not "has side effects"; upstream google/error-prone#1497 (open) asks for the latter.

### 5. Constrain to non-`@Nullable` expressions: DROP-NOT-WORTH-IT
- Expressible as a custom `Matcher`; `IsNullLiteral` is the only one today (e.g. rr/AssertJObjectRules.java:123).
- Without reliable nullness annotations in user code, a general matcher is either noisy or useless. The concrete
  current case, #2509 (`OptionalMap` null semantics), already has PR #2510.

### 6. Generalise `@Placeholder` to "any unary method": DROP-NOT-WORTH-IT
- `@Placeholder` covers lambda bodies, e.g. `mono.flatMap(x -> Mono.just(transformation(x)))` at rr/ReactorRules.java:1084; 13 rule
  files use it. What is left of the example is `this::someFun`, i.e. bullet 2.

### 7. Lost generic type information: DROP-DONE in Refaster; EPS follow-up DO, S
- google/error-prone#2706 landed as 7f459e14cd (2023-01-06; GitHub shows the PR as closed, not merged) and is in
  2.54.0: EP/UMethodInvocation.java:119 inlines explicit type arguments.
- EPS doesn't use it. Nine "may drop generic type information" XXXs remain: ImmutableSetRules:32, ImmutableListRules:31,
  ImmutableMapRules:36, ImmutableMultisetRules:24, ImmutableTableRules:24, ImmutableListMultimapRules:39,
  ImmutableSetMultimapRules:32, ImmutableSortedMapRules:41 and 55. Commit 7daa39a0: "we have yet to decide how to proceed".
- [RUN] `new ImmutableList.Builder<String>().add("a").build()` becomes `ImmutableList.builder().add("a").build()`, which
  does not compile when assigned to `ImmutableList<String>`. With `ImmutableSet.<T>builder()` in the after-template the
  result compiles.
- Needs a maintainer decision: always emitting `<T>` is safe, but redundant where the target type suffices.
- "Add type information only when needed" would be upstream work; not worth it.

### 8. Match if (not) annotated, "see #1": DROP-OBSOLETE
- #1 is an unmerged 2020 PR (closed) with Refaster rules for "assign, then return"; the concern was that the rewrite
  drops annotations on the variable. The `DirectReturn` bug checker replaced it and requires an unannotated
  declaration (bugpatterns/DirectReturn.java:114).
- For expressions, a custom `Matcher` can inspect annotations.

### 9. Constraints on compile-time constants: DROP-DONE
- Any `Matcher` can call `ASTHelpers.constValue`, as RequiresComputation and IsEmpty do. The annotation takes only a
  class, so "less than 2" needs its own matcher class. Add one when a rule needs it.

### 10. Transform compile-time constants: DROP-NOT-WORTH-IT
- No hook exists in `@AfterTemplate`. Upstream #1496 (open, no comments) and rickie's PR #2246 `Refaster.concatLiterals` (open
  since 2021-03) cover the narrower concatenation case.
- EPS uses bug checkers for this: `FormatStringConcatenation` (bugpatterns/FormatStringConcatenation.java:146-155) picks `%s`/`{}`.
- The README example is wrong: `BigDecimal.valueOf` takes no `String`. The intended `new BigDecimal("...")` case is
  already an XXX at rr/BigDecimalRules.java:74, which says it needs a `BugChecker`.

### 11. Plug in arbitrary predicates/transformations: DROP-DONE
- Predicates: `@Matches`/`@NotMatches` accept any EP `Matcher`, which is the bullet's own concrete example; 13 matchers live
  in rm/. Transformations: see 10.

### 12. Extension API for functional properties: DROP-NOT-WORTH-IT
- A research project with no design or demand. The practical forms are `Refaster.anyOf` and dedicated matchers
  (`IsEmpty`, `ReturnsMono`). One narrow instance is noted at rr/ReactorRules.java:2531 (`MayDropElements`).

### 13. Expressions containing comments: UPSTREAM (best upstream candidate)
- Still true: `rejectMatchesWithComments()` returns a hard-coded `true` (EP/RefasterRule.java:147-149), used at
  EP/RefasterScanner.java:115 and EP/RefasterRuleIndex.java:1116. [RUN] `String.format("%s", /* c */ o)` is skipped.
- google/error-prone#4284 (open): cushon has no objection to making it configurable, or to a mode that keeps and moves comments
  (2024-02-10). Prepending the comments was proposed there.

### 14. Drop imports that become unnecessary: UPSTREAM, REFINE
- [RUN] Rewriting a statically imported TestNG `fail("x")` adds the AssertJ static import and keeps the TestNG one.
  Compiling that combination yields "reference to fail is ambiguous". XXXs in rr/TestNGToAssertJRules.java (`FailWithString` and
  the rule after it) say the same.
- Better fix than dropping imports: don't add a conflicting static import. Fork branch
  `bugfix/refaster-static-import-clash` (8185405bba, 2022-12) does that by falling back to a qualified reference. It is
  already upstream PR google/error-prone#3584 (still open), and not in 2.54.0 (EP/ImportPolicy.java:191-222).
  3c04430c46 (2026-11-18), a related upstream fix for shadowed *class* names, touched the same file.
- #3584 has changes requested: cushon found (2023-05-15) that it breaks Google-internal Truth rules, which rely on static
  imports of `assertThat` overloads from several classes. It needs a real ambiguity check instead of a name check.
  So the gap stays, but this is not a quick win.
- Wording: "`STATIC_IMPORT_ALWAYS` should fall back to a qualified reference if a different member with the same name is
  already statically imported."

### 15. `@Repeated` for non-varargs methods: DROP-NOT-WORTH-IT
- google/error-prone#568 is closed: varargs work through `@Repeated`; lowasser explained that `ImmutableSet.of(e1, e2, ...)` doesn't
  match because those are separate fixed-arity overloads.
- EPS enumerates the arities (`ImmutableListOf1`..`5`, rr/ImmutableListRules.java:219-288); `ExplicitArgumentEnumeration` handles some
  explicitly enumerated iterables.

### 16. Match super types of explicit type references: DROP-NOT-WORTH-IT
- `CollectionRemoveAllFromCollectionExpression` no longer exists; now `CollectionRemoveAllBlock` (rr/CollectionRules.java:219, renamed
  in #2225). The same workaround is in the `addAll` rule above it (line 190).
- [RUN] A `for (T e : ...)` template matches `for (Number x : integers)`, but not `for (Integer x : ...)` or `for (var x : ...)`. The
  second template (`for (S e : ...)`) exists for that. One duplicate method in two rules doesn't justify an upstream change; the XXXs at the
  code suffice.

### 17. Wrong generic overload (`AssertThatIterableHasOneComparableElementEqualTo`): DROP-OBSOLETE; EPS follow-up DO, S
- The rule was removed in dec22b86 (#1487, 2025-01), with the comment that it did not match for `Comparable` types.
- No longer reproducible [RUN]: the same rule body matches enums, a custom `Comparable` and a subclass of one, with EP 2.47.0 and
  2.54.0. I did not determine when or why this changed.
- Not matched: `List<? extends C>`, nor `String`, `Duration`, `YearMonth`, for which AssertJ has dedicated `assertThat` overloads.
- Follow-up: reintroduce the `Comparable` variant next to `AssertThatContainsExactly` (rr/AssertJIterableRules.java:136) and drop the XXX
  at rr/AssertJRules.java:54. Modest value: enums and custom comparables only.
- Upstream PR google/error-prone#6551 (opened 2026-12-26) is a different problem; it gave the same results here.

### `XXX: This section should live elsewhere`: DO, S
Delete the section; what survives fits elsewhere:
- 7, 17: do them, or file EPS issues. XXXs at the relevant code already cover most of them.
- 13: already google/error-prone#4284. 14: already google/error-prone#3584, blocked on reviewer feedback. 2+3: one upstream issue at most.
- Not a refaster-support/README.md: the file doesn't exist, and most leftovers aren't about that module. The fork has GitHub
  issues disabled.

## Not verified
- Whether `bugfix/refaster-static-import-clash` still applies or passes tests.
