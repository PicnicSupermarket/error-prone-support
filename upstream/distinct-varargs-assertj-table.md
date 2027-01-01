# AssertJ methods and duplicate arguments

Question: does passing the same argument twice ever make a difference?

## Method

- Enumerated by reflection: all public methods of `org.assertj.core.*` with an array, varargs or `Iterable` parameter, for AssertJ 3.27.7 (used by Error Prone; also the latest stable release) and 4.0.0-M1. The two sets are identical.
- Classified by reading the 3.27.7 source, then checked by a harness that ran each assertion for all argument lists of up to 3 elements that contain a duplicate, against many subjects (all lists of up to 3 elements, all primitive array types, atomic arrays, sets, maps, strings, classes, ...). For each it compared the outcome with that for the deduplicated argument list.
- The harness ran against 3.17.2, 3.22.0, 3.24.2, 3.27.7 and 4.0.0-M1. The classifications agree, except where noted. (3.9.0 couldn't be tested: the harness doesn't link against it.)

Classes:

- **Ignored**: the outcome is always the same as without the duplicate.
- **Always fails**: with a duplicate the assertion can never pass.
- **Meaningful**: the duplicate changes which subjects pass.

## Flagged (43 method names)

| Type (and subtypes) | Method | Duplicates |
| --- | --- | --- |
| `EnumerableAssert`: iterables, lists, all array types, atomic arrays | `contains`, `containsAnyOf`, `containsOnly`, `containsOnlyOnce`, `doesNotContain` | Ignored |
| `EnumerableAssert`: iterables, lists, object arrays, `AtomicReferenceArray` | `isSubsetOf`, `hasOnlyElementsOfTypes`, `doesNotHaveAnyElementsOfTypes` | Ignored |
| `EnumerableAssert`: strings | `contains`, `containsAnyOf`, `containsIgnoringNewLines`, `containsIgnoringWhitespaces`, `doesNotContain`, `doesNotContainIgnoringCase` | Ignored |
| `EnumerableAssert`: maps | `contains`, `containsAnyOf`, `containsOnly`, `doesNotContain` (entries), `containsKeys`, `containsValues`, `doesNotContainKeys` | Ignored (1) |
| `EnumerableAssert`: maps | `containsOnlyKeys` | Ignored; always fails in 3.17.2 |
| `AbstractMapAssert` | `containsExactly` | Always fails: the sizes are compared, but map entries are unique |
| `Assert` | `isIn`, `isNotIn` (all overloads), `isInstanceOfAny`, `isNotInstanceOfAny`, `isOfAnyClassIn`, `isNotOfAnyClassIn` | Ignored |
| `AbstractObjectAssert` | `hasAllNullFieldsOrPropertiesExcept`, `hasNoNullFieldsOrPropertiesExcept` | Ignored |
| `AbstractObjectAssert` | `hasOnlyFields` | Always fails |
| `AbstractClassAssert` | `hasAnnotations`, `hasDeclaredFields`, `hasDeclaredMethods`, `hasMethods`, `hasPermittedSubclasses`, `hasPublicFields`, `hasPublicMethods`, `hasRecordComponents`, `isAssignableFrom` | Ignored |
| `AbstractClassAssert` | `hasOnlyDeclaredFields`, `hasOnlyPublicFields` | Always fails |
| `AbstractThrowableAssert` | `doesNotThrowAnyExceptionExcept`, `hasMessageContainingAll`, `hasMessageNotContainingAny` | Ignored |
| `ThrowableAssertAlternative` | `withMessageContainingAll`, `withMessageNotContainingAny` | Ignored (delegate to the above; read, not run) |
| `AbstractSpliteratorAssert` | `hasCharacteristics`, `hasOnlyCharacteristics` | Ignored |

(1) In 3.17.2 `containsOnly(entry(a, 1), entry(a, 2), entry(a, 1))` differs from its deduplicated form, because the last entry for a key wins. Without conflicting entries, duplicates are ignored there too.

The BDD (`then`), soft (`SoftAssertions`) and assumption (`assumeThat`) variants return the same types or subtypes, so they are covered as well.

Contrary to what one might expect, `containsOnlyOnce(a, a)` doesn't always fail: it passes if the subject contains `a` once.

## Not flagged: duplicates are meaningful

| Method | Why |
| --- | --- |
| `containsExactly` (other than on maps), `containsExactlyInAnyOrder` | Compare the number of occurrences |
| `containsSequence`, `containsSubsequence`, `doesNotContainSequence`, `doesNotContainSubsequence`, `startsWith`, `endsWith` | Order and repetition matter |
| `hasExactlyElementsOfTypes`, `satisfiesExactly`, `satisfiesExactlyInAnyOrder` | One argument per element |
| `hasArray` (atomic arrays), `isDeepEqualTo` | Compare whole arrays |
| `extracting`, `flatExtracting`, `extractingByKeys`, `extractingFromEntries`, `elements`, `tuple` | Each argument yields a value |
| `as`, `describedAs`, `withFailMessage`, `overridingErrorMessage`, `hasMessage`, `hasMessageContaining`, `hasToString`, ... | Format arguments |

## Not flagged: duplicates are (nearly) always redundant

| Method | Why it's left out |
| --- | --- |
| `satisfies(Consumer...)` | Every consumer runs, and the subject may be stateful: `assertThat(iterator).satisfies(checkNext, checkNext)` |
| `satisfiesAnyOf(Consumer...)` | The consumers run until one passes, and the subject may be stateful. If `checkNext` verifies that `next()` returns 2, then `assertThat(List.of(1, 2).iterator()).satisfiesAnyOf(checkNext, checkNext)` passes, while it fails with a single `checkNext` |
| `accepts`, `rejects` | The predicate under test may be stateful |
| `Assertions.allOf`, `anyOf`, `in`, `notIn` | Factory methods, not assertions; no hits in open-source code. `allOf(ThrowingConsumer...)` is like `satisfies` |
| `usingComparatorForFields`, `withComparatorForFields`, `withEqualsForFields`, `withErrorMessageForFields`, ... | The first argument isn't part of the set |
| `RecursiveComparisonAssert`: `comparingOnlyFields`, `comparingOnlyFieldsOfTypes`, `ignoringCollectionOrderInFields`, `ignoringCollectionOrderInFieldsMatchingRegexes`, `ignoringFields`, `ignoringFieldsMatchingRegexes`, `ignoringFieldsOfTypes`, `ignoringFieldsOfTypesMatchingRegexes`, `ignoringOverriddenEqualsForFields`, `ignoringOverriddenEqualsForFieldsMatchingRegexes`, `ignoringOverriddenEqualsForTypes` | Configuration, not assertions; no hits in open-source code |
| `usingRecursiveFieldByFieldElementComparatorOnFields`, `usingRecursiveFieldByFieldElementComparatorIgnoringFields` | Idem |
| `RecursiveAssertionAssert`: `ignoringFields`, `ignoringFieldsMatchingRegexes`, `ignoringFieldsOfTypes` | Idem |
| `RecursiveComparisonConfiguration` and its builder | Idem |
| `hasFields`, `isEqualToComparingOnlyGivenFields`, `isEqualToIgnoringGivenFields`, `usingElementComparatorOnFields`, `usingElementComparatorIgnoringFields` | Deprecated |
| `containsAll`, `containsOnlyElementsOf`, `containsAnyElementsOf`, `hasSameElementsAs`, `isSubsetOf(Iterable)`, `isIn(Iterable)`, ... | A single `Iterable` argument; the check compares the arguments of one call |

## Why not match all subtypes of `Assert`?

Custom assertions often extend `AbstractAssert`, and may give these names another meaning. Trino's `QueryResultAssert.containsOnly(Row...)` compares the number of rows, and is called with duplicate rows in at least two test classes. It doesn't implement `EnumerableAssert`, so it isn't flagged. For AssertJ's own types the more specific receivers make no difference.

A theoretical false positive remains: assertj-guava's `MultisetAssert.contains(int expectedCount, T expected)`, when called as `contains(2, 2)`.

## Hits in open-source code

A syntactic scan of 27 open-source projects that use AssertJ (excluding AssertJ itself) found 55 calls that the check would flag, in 14 projects: `contains` (24), `containsOnly` (19), `hasMessageContainingAll` (10, all in Mockito) and `containsKeys` (2). Another 5 calls, in Mockito's `ReflectionMatchersTest`, are suppressed by `@SuppressWarnings("all")`. The other 39 methods have no hits. The actual check was run on six of the files, in which it flagged all 11 unsuppressed calls.
