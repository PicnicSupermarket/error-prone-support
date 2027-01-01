# Which mutations of Refaster rules are possible, and which are worthwhile?

Last updated 2026-12-30, on `master` at 2316b1ea1 (Error Prone 2.54.0), plus
the local branch `sschroevers/refaster-mutation-testing`. For consideration
only: nothing listed here is implemented beyond what the first section says.

**Background.** The branch adds `RefasterMutationTester`. It drops one part of a
Refaster rule at a time, and applies what's left to the rule's `*TestInput`. If
the resulting replacements stay the same, the mutant _survives_: that part is
untested or redundant. The tester drops `@BeforeTemplate` methods,
`Refaster.anyOf` arguments, and `@Matches` and `@NotMatches`.

## Conclusions

1. **`@Repeated` and swapped parameters: 87 more lines** (207 to 294). They find
   7 more untested parts on `master`, without noise.
2. **Type changes are possible, but mostly noise.** Two kinds of survivor are
   worth a one-off look: `Iterable` templates tested only with a `Collection`
   (26 rules), and rules that would become wrong if their type were wider, but
   have no test for that (3 rules).
3. **No mutation finds the `ImmutableSortedSetCopyOf` problem.** Mutation testing
   judges the code that is there; a rule that misses input lacks code. Comparing
   the overloads of the methods that a template calls does find it.
4. **The return type matters in at least 18 rules**, but mutating it tells
   nothing: the existing tests already fail wherever a mutant makes a difference.
5. I found no other mutation that is worth adding to the build. A few may be
   worth a one-off run; the tables at the end mark them as "one-off".

Confidence: high for what was measured, medium for the rows marked "not
measured".

## `@Repeated` and swapped parameters

I implemented both on top of the final tester. (The branch has since adopted
this.) It passes on the branch, and doesn't make the test measurably slower.

- **Extra lines: 87**, a bit under half of them for swapping. Tests for the
  tester itself would come on top; I didn't write those.
- **Why so many?** Dropping `@Repeated` is not a local change: it must also go
  from the same parameter of the other templates, and `Refaster.asVarargs(x)`
  must become `x`. Otherwise Refaster throws. Swapping must skip pairs of which
  only one parameter is `@Repeated`, for the same reason.

The 7 survivors, with line numbers on `master`:

| Rules | Line | Problem in the test |
|---|---|---|
| Five `*HasMessageVarargs` rules in `AssertJThrowingCallableRules` | 134, 305, 472, 638, 806 | A single format argument, so `@Repeated` isn't tested |
| `TimeRules.ChronoZonedDateTimeIsBefore`, `...IsAfter` | 406, 423 | Both arguments are the same expression, so swapping them goes unnoticed |

The branch fixes these 7 tests, so what remains is protection for new rules.
That's a modest gain for 40% more code. I'd leave it out, unless new rules turn
out to have this problem.

## Parameter type changes

I mutated the source of every rule, recompiled it, and applied it to the test
input ([`TypeMutator.java`](spike/TypeMutator.java)). This takes 50-170 ms per mutant, or
27 minutes for all of these mutations, against 10 ms per mutant for the tester.

| Mutation | Killed | Survived | Doesn't compile |
|---|---|---|---|
| Widen in one template, to each direct supertype | 359 | 138 | 4974 |
| Widen in all templates of the rule at once | 128 | 32 | 3809 |
| Narrow to a common subtype | 217 | 334 | 204 |
| Primitive to its box | 96 | 334 | 66 |
| Box to its primitive | 0 | 0 | 66 |
| Widen a primitive (`int` to `long`) | 82 | 50 | 538 |
| Narrow a primitive (`double` to `int`) | 189 | 32 | 84 |
| Drop a type variable's bound | 1 | 10 | 318 |
| Widen a type variable's bound | 1 | 3 | 74 |

"Common subtype" is a fixed list, such as `Collection` to `List`, `Set` and
`ImmutableCollection`, as javac can't enumerate subtypes.

### Widening

Over 90% of these mutants doesn't compile, also when going one supertype at a
time: a template calls methods that the supertype lacks. The compiler thus
already prevents most needless narrow types. What survives:

- **Widened in one template**: mostly useless. A widened `@BeforeTemplate`
  parameter no longer fits the `@AfterTemplate`, so the mutant would generate
  code that doesn't compile. Example: `Deque` to `Queue` in `DequeRules`.
- **Widened in all templates**: 32 survivors.
  - 3 rules would become **wrong**, and no test shows that:
    `CollectionRules.SetStream` (dropping `distinct()` from the stream of any
    `Collection`), `AssertJRules.AssertThatContainsExactlySet` and
    `AssertThatContainsExactlyInAnyOrderElementsOfMultiset`. Here a test with a
    `Collection` that must stay as-is is missing.
  - Most others replace a type variable by `Object`, as in `MapRules.MapGet`.
    That's a style question, not a testing one.

### Narrowing

A survivor means that the test only uses the narrower type. That's true, but
seldom a problem: it reports `Collection` to `Set` for nearly each rule that is
tested with a set.

The exception is `Iterable` to `Collection`. It survives in 38 of the 45 places
where it compiles, in 26 rules (13 in `AssertJRules`, 6 in `ReactorRules`). The
JDK, Guava and AssertJ often have separate overloads for these two, so that a
template can match one and not the other.

### Boxing and primitives

Noise. Refaster accepts `int` where a template declares `Integer`, so boxing a
parameter seldom matters. The primitive survivors are overload sets such as
`AssertThatIsEqualTo`, where another template covers the same input.

### Would these have found the `ImmutableSortedSetCopyOf` problem?

**No.** On `master`, `ImmutableSortedSet.copyOf(naturalOrder(), iterable)` was
matched only for arguments of type `Iterable`. With a `Collection`, javac picks
the overload `copyOf(Comparator, Collection)`, and Refaster compares the exact
method, so there's no match. I ran all type mutations on that version:

- `Iterable` to `Object` doesn't compile.
- `Iterable` to `Collection` doesn't compile, as that `before` method already
  exists. If it did, the existing test would kill it, as it passes an `Iterable`.
- Others survive, such as `Collection` to `List`, but are unrelated.

This isn't specific to types. A mutant changes existing code, and is judged by
existing tests. If neither knows about an input, nothing reports it.

What does find it: for each method that a template calls, list its overloads
that accept a subtype of the declared parameter type, and flag those that no
template of the rule covers. [`OverloadGap.java`](spike/OverloadGap.java)
does this. It gives about 136 reports, mostly noise, and these real gaps:

- `MultimapRules.MultimapGet`: `Multimaps.asMap` for a `ListMultimap`,
  `SetMultimap` or `SortedSetMultimap`.
- `ImmutableMapRules.MapsToMap`: `Maps.asMap` for a `SortedSet` or
  `NavigableSet`.
- `Streams.stream(Iterable)`, in 18 places: the deprecated
  `Streams.stream(Collection)` isn't matched. One new rule could cover all.

So it's useful as a one-off, or for a reviewer; not as a build check.

## The template's return type

Refaster treats the return type as one more parameter, to which the type of the
matched expression must conform (`ExpressionTemplate#unify`). It therefore
matters only if the parameters don't determine all type variables. It doesn't
matter for the `@AfterTemplate`: none of the 4,131 compiling mutants there made
a difference.

I changed the return type to `Object`, to each direct supertype, to the raw type,
to wildcards, and to and from primitives. Of the 5,414 compiling `@BeforeTemplate`
mutants, 37 were killed. They're in the first 11 rules below. The other 7 follow
from a separate run in which I made the return type more specific
([`ExtraMutator.java`](spike/ExtraMutator.java)):

| Rule | Return type | What breaks it |
|---|---|---|
| `EqualityRules.EqualTo` | `Predicate<T>`, `T extends Enum<T>` | Anything else. It then matches _more_: also non-enums |
| `MapRules.NewEnumMapClass` | `HashMap<K, V>`, `K extends Enum<K>` | Anything else: `K` occurs nowhere but in the return type |
| `NullRules.ObjectsIsNull`, `ObjectsNonNull` | `Predicate<T>` | Anything else: there are no parameters |
| `ImmutableListRules.ImmutableListOf1`, `ImmutableSetRules.ImmutableSetOf1` | `List<T>`, `Set<T>` | Anything else |
| `ReactorRules.MonoFlatMapIterableIdentity` | `Flux<T>` | Anything else: `T` follows only from `S extends Iterable<T>` |
| `ClassRules.ClassIsInstance`, `ClassIsInstanceWithClass`, `ClassCast` | `Predicate<S>`, `Function<T, S>` | The raw type or wildcards; `Object` doesn't compile |
| `EqualityRules.ObjectEquals` | `Predicate<T>` | The raw type or wildcards |
| `WebClientRules.RequestHeadersUriSpecUri` | `RequestHeadersSpec<?>` | The more specific `S`; anything wider is fine |
| `Fail` and three `FailWith*` rules in `JUnitToAssertJRules`; `ObjectMapperConvertValueJavaType` in `Jackson2Rules` and `Jackson3Rules` | `T` | A concrete type such as `String`, as `T` is chosen by the caller |

The first 11 are all lambdas, method references, diamonds or nested generic
calls: expressions whose type depends on their context.

`WebClientRules` is the case where the most specific type is wrong. Its two
`RefasterReturnType` suppressions say that the "generic return type influences
matching". That's correct: with `S`, neither template matches the test input.

**Does mutating the return type help?** No. About 99% of the wider types survives because the type
truly doesn't matter, and the rest is already tested. A more specific type is
better for the reader, and the `RefasterReturnType` check already asks for that.
The remark in `refaster-rules.instructions.md` that return types "generally do
not influence Refaster matching" is accurate.

## All possible mutations

The list goes over each element of a rule, and per element over: remove,
replace, widen, narrow, swap, duplicate, reorder. Operations without an
interpretation for an element are left out, such as narrowing a statement.

Three observations limit what's worth trying. A mutant can only:

- **match less.** If it no longer matches anything that the original part does,
  then dropping that part gives the same result, and the tester already does
  that. Changing a method, operator or literal in a `@BeforeTemplate` is of this
  kind. Only _partly_ matching less (a narrower type) is new.
- **match more.** This is killed only by input that must _not_ be rewritten. Few
  tests have that, so survivors are common.
- **produce other code.** This is always killed if the template is tested, as
  tests compare the exact output. The exception is swapping equal values.

Cost: **A** changes the attributed tree in memory (about 10 ms per mutant).
**B** needs recompilation of the changed source (about 100 ms), still within the
test's JVM. Numbers are survivors out of compiling mutants.

### Rule collection and rule class

| Mutation | A survivor means | Expected noise | Cost | Verdict |
|---|---|---|---|---|
| Remove a rule | It's untested | None; `RefasterRuleCollection` already checks this | - | no |
| Remove a rule, and apply all others | Another rule covers it | Unknown; not measured. Rules may overlap on purpose | A | maybe, one-off |
| Duplicate or reorder rules | Nothing: the order only affects ties | All | A | no |
| Change `@OnlineDocumentation`, `@Description`, `@Severity`, `@SuppressWarnings` | Nothing: they don't affect replacements | All | A | no |
| Change `@TypeMigration` | Nothing: another check uses it | All | - | no |
| Change modifiers or the name | Nothing | All, or doesn't compile | B | no |

### Type parameters

| Mutation | A survivor means | Expected noise | Cost | Verdict |
|---|---|---|---|---|
| Drop a bound | The bound is redundant, or a test that must not match is missing | 10 of 11; 97% doesn't compile | B | no |
| Widen a bound | Same | 3 of 4 | B | no |
| Narrow a bound | Only a subtype is tested | High, as for parameters; not measured | B | no |
| Drop one of several bounds (`A & B`) | As for dropping | Too few cases | B | no |
| Merge two parameters (`S`, `T` to `T`) | Not tested with different types, or needlessly general | High; not measured | B | maybe, one-off |
| Split one (`T` to `S` and `T`) | No test shows that the types must be equal | High: often doesn't compile; not measured | B | no |
| Replace by its bound | It could be simpler: a style question | 18+ cases of `T` to `Object` | B | no |
| Remove an unused one, reorder | Nothing | All; javac or a check can report unused ones | - | no |

### `@BeforeTemplate`

| Mutation | A survivor means | Expected noise | Cost | Verdict |
|---|---|---|---|---|
| Remove | Untested or redundant | None: all 20 survivors were real | A | **implemented** |
| Duplicate or reorder | Nothing | All | A | no |
| Turn an expression into a statement, or back | Only used as a statement in tests | High; not measured. Changes which code can be matched at all | B | no |

### `@AfterTemplate`

| Mutation | A survivor means | Expected noise | Cost | Verdict |
|---|---|---|---|---|
| Remove | Impossible: no replacement is left | - | A | no |
| Drop `@AlsoNegation`, or only match the negation | The negated or plain form is untested | 0 of 54 | A | no: no yield |
| Add `@AlsoNegation` | The rule could also support the negation | High; not measured. A static check does this better | A | no |
| Drop `@UseImportPolicy` | Imports aren't tested | 187 of 317; `assertThat` is always imported statically | A | no |
| Change the import policy's value | Same | Same | A | no |

### Parameters

| Mutation | A survivor means | Expected noise | Cost | Verdict |
|---|---|---|---|---|
| Drop `@Matches`, `@NotMatches` | Redundant, or a test that must not match is missing | None: all 7 were real | A | **implemented** |
| Negate them | Same as dropping | - | A | no: covered by dropping |
| Drop `@Repeated` | Not tested with several arguments | None: 5 of 46, all real | A | maybe: about 45 lines |
| Add `@Repeated` | Nothing: the template would need `asVarargs` | All; invalid | B | no |
| Swap in the `@AfterTemplate` | Tested with equal arguments | None: 2 of 360, both real | A | maybe: about 40 lines |
| Swap in the `@BeforeTemplate` | Same | Same | A | no: covered by the above |
| Merge two parameters (use `a` for `b`) | Same | Same | A | no: covered by swapping |
| Allow different arguments where one is used twice | No test shows that they must be equal | All: 82 of 82, in 52 rules. It would mostly test Refaster itself | B | no |
| Remove | Impossible: used parameters are needed | Doesn't compile | - | no |
| Reorder the declarations | Nothing | All | A | no |
| Widen the type, one template | See above | 138 of 497 | B | no |
| Widen the type, all templates | The rule could be wider, or a test that must not match is missing | 32 of 160; 3 real | B | maybe, one-off |
| Narrow the type | Only a subtype is tested | 334 of 551; mainly `Iterable` to `Collection` is real | B | maybe, only that pair |
| Box, unbox, change the primitive | Nothing, mostly | Nearly all | B | no |
| Change `@Nullable` or other type annotations | Nothing: Refaster ignores them | All | A | no |
| Change type arguments (`List<S>` to `List<?>`, or raw) | As for type parameters | High; not measured separately | B | no |

### Return type

| Mutation | A survivor means | Expected noise | Cost | Verdict |
|---|---|---|---|---|
| Widen, make raw, box | Nothing | 99% | B | no |
| Narrow | A more specific type is possible | 9 of 17; 92 don't compile. `RefasterReturnType` covers this already | B | no |
| Change in the `@AfterTemplate` | Nothing: it's unused | All | B | no |

### `Refaster.*` methods

| Mutation | A survivor means | Expected noise | Cost | Verdict |
|---|---|---|---|---|
| Drop an `anyOf` argument | Untested or redundant | None: 28 of 1025, all real, though one is needed by OpenRewrite | A | **implemented** |
| Reorder or duplicate `anyOf` arguments | Nothing | All | A | no |
| Unwrap `asVarargs` | Part of dropping `@Repeated` | - | A | see above |
| Change `clazz`, `newArray`, `enumValueOf`, `isInstance` | - | Another type changes the output or the match, as for expressions | B | no |
| Drop `emitComment`, `emitCommentBefore` | Impossible: the output changes | - | A | no |

### Placeholder methods

| Mutation | A survivor means | Expected noise | Cost | Verdict |
|---|---|---|---|---|
| Drop `@Placeholder` or the method | Impossible | Doesn't compile | - | no |
| Drop `allowsIdentity = true` | Not tested with an identity | 24 of 33, mostly noise | A | no |
| Add `allowsIdentity = true` | No test shows that an identity must be left alone | Medium; not measured | A | maybe |
| Drop `@MayOptionallyUse` | Nothing: replacements stay equal | 60 of 60 | A | no |
| Add `@MayOptionallyUse` | No test shows that the argument must be used | High; not measured | A | no |
| Drop a parameter | The placeholder needn't depend on it | Medium; not measured | B | no |
| Drop `@Matches` on a parameter | As for other parameters | None | A | **implemented** |
| Change a parameter or return type | As for other types | High | B | no |

### Expressions in a `@BeforeTemplate`

| Mutation | A survivor means | Expected noise | Cost | Verdict |
|---|---|---|---|---|
| Change a method, operator, literal or constant | The expression is untested | None, but equal to dropping it | A | no: covered |
| Swap operands or arguments | Same | Same | A | no: covered |
| Drop a call from a chain (`a.b().c()` to `a.c()`) | Same | Same; often doesn't compile | B | no: covered |
| Negate a condition of a ternary | Same | Refaster also matches the negated ternary | A | no |
| Replace a literal by a parameter | The rule could be more general, or a test that must not match is missing | High; not measured | B | no |
| Call another overload | Same as dropping | Finds no missing overload: use `OverloadGap` | B | no |
| Drop explicit type arguments or a cast | They're redundant | Low, I expect; not measured. Few cases | B | maybe, one-off |
| Turn a lambda into a method reference, or back | One of the two forms isn't covered | That's a missing alternative: not found by mutation | B | no |

### Statements in a `@BeforeTemplate`

| Mutation | A survivor means | Expected noise | Cost | Verdict |
|---|---|---|---|---|
| Drop a statement | No test shows that it must be present | Low, I expect, but very few rules have several statements | A | no: too few cases |
| Reorder or duplicate statements | Same as dropping the template | - | A | no: covered |
| Add `@AllowCodeBetweenLines` | No test shows that the statements must be adjacent | Same; the annotation is unused here | A | no |

### Contents of the `@AfterTemplate`

| Mutation | A survivor means | Expected noise | Cost | Verdict |
|---|---|---|---|---|
| Change, remove, reorder or duplicate any expression or statement | Impossible if the rule is tested: the output changes | - | A | no |
| Drop explicit type arguments or a cast | Impossible: same | - | A | no |

### The test input

Not part of a rule, but the same technique applies:

| Mutation | A survivor means | Expected noise | Cost | Verdict |
|---|---|---|---|---|
| Drop a test expression | No mutant needs it, so it may be redundant | High; not measured: expressions that must _not_ match are often there for a reason that no mutant shows | A | maybe, one-off |

## Limits

- Widening and narrowing used a fixed set of types, for all 78 collections.
- Error Prone and OpenRewrite match differently. All of this concerns Error
  Prone; a part that is redundant here can be needed by a published recipe.
- I judged the survivors of the noisy type mutations per group and by sampling,
  not one by one.
