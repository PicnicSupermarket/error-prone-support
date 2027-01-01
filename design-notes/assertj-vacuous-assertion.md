# `AssertJVacuousAssertion`: design

**Flagged** (AssertJ 3.27.7; each confirmed to pass on empty input by running
it): `allMatch`, `allSatisfy`, `are`, `have`, `hasOnlyElementsOfType` and
`hasOnlyElementsOfTypes`, on iterables, streams, (atomic) arrays and maps, i.e.
on `EnumerableAssert`.

**Also vacuous, but not flagged**: `noneMatch`, `noneSatisfy`, `areNot`,
`doNotHave`, `areAtMost`, `doesNot*` (negative or an upper bound: empty is
usually fine); `isSubsetOf` (empty is a proper answer); `isSorted*`
and `doesNotHaveDuplicates` (one element is as vacuous as none, so
`isNotEmpty()` doesn't help). `containsOnlyNulls`, `satisfiesExactly(..)` and
`zipSatisfy` on non-empty input fail on empty input.

**What establishes elements:**

- Same chain, before or after: `isNotEmpty`, `hasSize*`, `contains*`,
  `any*`, `first()`, etc., but not `satisfiesAnyOf` or `hasSizeBetween(0, n)`.
  This doesn't carry over a later `filteredOn`, `flatExtracting`, `flatMap`,
  `extractingByKey`, or navigation to an element: `hasSize(2)
  .filteredOn(..).allMatch(..)` is flagged.
- Another assertion on the same subject in the same method, before or after.
  Compared by source text.
- A subject that is non-empty by construction: `ImmutableList.of(a, b)`,
  `subList` with a constant upper bound, `SomeEnum.values()`.
- After an earlier vacuous assertion in the chain, only that first one is
  flagged.
- Not worth it: tracking how a local variable was populated.

**Fix**: insert `.isNotEmpty()` directly before the assertion.
`EnumerableAssert` declares it and returns the same assertion type, so this
compiles for soft and BDD assertions, custom assertion classes, and after
`extracting`, `filteredOn` and `as`, whose description it then also gets.

**Warning only**: if the enclosing method or an enclosing lambda expression has
parameters. This covers parameterised and property-based tests, shared helper
methods and per-element assertions: for some of the arguments, empty may be
legitimate. The same holds inside loops, but there a fix is still suggested
(`XXX`).

**Not flagged**: `assumeThat(..)` (the fix would silently skip tests), and calls
without explicit receiver (within a custom assertion class).

**Prior art**: nothing in Error Prone or EPS. SonarJava's S5841 covers
`allMatch`, `allSatisfy` and `doesNotContain*`, without a fix.

**Name**: in line with `AssertJ{Nullness,Optional}Assertion`. Severity
`WARNING`, tag `FRAGILE_CODE`.
