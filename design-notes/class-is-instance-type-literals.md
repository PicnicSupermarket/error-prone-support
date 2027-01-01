# `List<?>.class::isInstance`: design notes

## Whose bug

Refaster's. `UTemplater` templates `Refaster.<T>clazz()` as `UMemberSelect(T, "class")`, and
`UMemberSelect#inline` appends `.class` to whatever tree `T` was bound to. Class literals support neither
type arguments, nor type variables, nor type annotations. `UMemberSelect`, `UTypeVarIdent` and
`UInstanceOf` are identical in 2.54.0 (used by EPS) and `master` (b0cb60f6c, 28 Dec 2026).

Upstream knows: google/error-prone#6360 (merged) pins the broken output in tests, with a
`TODO(b/583393246)`. google/error-prone#6350 (open since 12 Nov 2026) makes `UInstanceOf` refuse types
with type arguments. Judging by its diff (not run), it covers neither `T`, `@Nullable X`, nor
`NewEnumMapClass`.

## Upstream patch

`../upstream/refaster-class-literal.patch`, against b0cb60f6c. Not submitted.

- Fix: `UMemberSelect#inline` copies the tree bound to `T` without type arguments and type annotations, if
  the selected member is `class`.
- Failing tests: `TemplateIntegrationTest#clazz` (the expected output now has to compile) and
  `UMemberSelectTest#inlineClassStripsTypeArguments`. This resolves their `TODO(b/583393246)`s, including
  the one for an explicit `Refaster.<List<String>>clazz()`.
- All 346 tests in `com.google.errorprone.refaster` pass.
- Type variables still yield `T.class` and `T[].class`. Rejected alternative: erasing the bound type. With
  `K extends Enum<K>`, `NewEnumMapClass` would then suggest `new EnumMap<>(Enum.class)`, which compiles, but
  throws a `NullPointerException`. The review also showed that rendering the type instead of the original
  tree crashes on local classes in a named package.
- Alternative to #6350, not an addition: it keeps matches such as `o != null && o instanceof Foo<?>`.

## EPS

- **`ClassIsInstance`: dropped.** `IsInstanceLambdaUsage` matches a superset (also `s instanceof Integer i`
  and `Function<Object, Boolean>` targets) and uses the erased type. Same choice as #1381, in which
  `ClassCastLambdaUsage` replaced `ClassLiteralCast`. The check dates from #323, the rule from #811;
  nothing explains why both exist. Users who disable the check, but not Refaster, lose the rewrite.
- **`AssertThatIs{,Not}InstanceOfClass`: constrained** by a new matcher, since no check covers these and
  `isInstanceOf(List<?>.class)` doesn't compile. With the upstream patch
  only type variables would still need it.
  - The matcher inspects the type tree. Comparing the type to its erasure, as `ClassCastLambdaUsage`
    does, misses `@Nullable Number`.
  - Rejected: only an `XXX` comment, as the generated code doesn't compile; rewriting to the erased type,
    as Refaster can't express that.
- **`NewEnumMapClass`: only an `XXX` comment.** It has no parameter to put a matcher on. With a type
  variable as key it still suggests `new EnumMap<>(K.class)`.
- Not affected: `RefasterIsInstance`, `MonoCastClass`, `FluxCastClass`, `InvocationOnMockGetArgumentObject`
  (the class literal is in the original code already).
