# `EmptyMethod`: don't delete methods that may be used

## Behaviour

- Reports: unchanged, except that serialization methods (`Matchers#SERIALIZATION_METHODS`) are no longer flagged.
- Fix: only for `private` methods without a usage (call, method reference) in the same compilation unit.
- Cost: one short-circuiting scan (`Matchers#contains`) per flagged `private` method, not per method.

## Evidence

Parse-only approximation of the check (no attribution, so usages are matched by name; for usages in
other files, the class name must occur there too). Constructors, commented bodies, `@Override`, `@Pointcut` and `*Test*`
classes are excluded, as in the check. "Same file" and "other file" are visible usages; "none" may still have some.

| Code base | Non-private: none / same file / other file | (Effectively) private: none / same file |
|---|---|---|
| JDK `src` | 109 / 20 / 60 | 59 / 22 |
| New Relic Java agent | 14 / 2 / 34 | 12 / 13 |
| Guava | 2 / 2 / 5 | 21 / 0 |
| Error Prone | 4 / 0 / 0 | 0 / 3 |
| Checkstyle | 0 / 0 / 0 | 0 / 0 |
| Metrics, Prometheus client | 0 / 1 / 0 | 2 / 0 |
| Total | 129 / 25 / 99 | 94 / 38 |

So the old fix would break roughly 124 of the 253 non-private cases (49%), and up to 38 of the 132 others (matching by
name overcounts, for example for `run`).

The expected results of the integration tests contain no `EmptyMethod` report or fix at all, so they don't change.

## Fixes given up

- Non-private methods that turn out to be unused: at most 129 of the 253 above. They're still flagged.
- Non-`private` members of private, local and anonymous classes: 69 unused by name above, but 51 are in anonymous
  classes (mostly interface methods without `@Override`), and the other 18 are likewise such implementations or
  reflection test fixtures. No clearly valid fix was seen among them.
- Methods with only calls that could be deleted along with them.

The only reports given up are those of serialization methods, which were wrong: deletion changes what gets (de)serialized.

## Alternatives rejected

- No report for used methods: a call to an empty method is as pointless as the method, so this loses valid reports. A
  comment in the method body already silences the check.
- A fix that also deletes the calls: arguments may have side effects, calls may be the body of an expression lambda, and
  method references need a replacement. Too much code for a rare case.
- Deleting non-private methods without a usage in the same file, with a documented limitation: wrong in roughly 99 of
  the remaining 228 cases (43%).
- `ASTHelpers#canBeRemoved`, as used by `UnusedMethod`: also accepts non-`private` members of private classes. A visible
  subclass can expose those to other files (`private static class B { static void m() {} }`,
  `static class C extends B {}`; elsewhere `C.m()`), which was confirmed to break. It found no extra valid fixes.
- A custom message if there's no fix, as in `ConstantNaming`: extra code for little information.

## Precedents

- `UnusedMethod` handles effectively private methods only, and scans the compilation unit for usages. It exempts
  serialization methods, many annotations, and files with `native` methods.
- `ConstantNaming` reports non-private constants, but only renames private ones.
- No earlier issue or pull request about this was found, in either repository.

## Limitations (all pre-existing)

- Reflective usages aren't detected (`XXX` comment), nor are calls from native code. Known case in the JDK: `noOp` in
  `jdk.dynalink`'s `BeanLinker` is `private`, looked up by name for a `MethodHandle`, and annotated with
  `@SuppressWarnings("unused")`. Its deletion compiles, but fails at runtime.
- `{@link}` references to a deleted method aren't updated.
- Methods that implement an interface method without `@Override` are still flagged, though they can't be deleted.

## Decision: drop the fix altogether?

Raised by the reviewer. Of the 94 unused cases, 25 are declared `private` and so still get a fix; 8 of those are outside
tests, all in the JDK, and one of them is `BeanLinker#noOp`. `UnusedMethod` is on by default and, judging by its source,
suggests the same deletions with more exemptions. Only reporting would drop the scan, the helper method and the `XXX`
comment. The fix was kept, as dropping it gives up up to 24 valid fixes in this corpus, for users who run only
Error Prone Support's checks in patch mode.

**Decision, 2026-12-29:** keep the fix.
