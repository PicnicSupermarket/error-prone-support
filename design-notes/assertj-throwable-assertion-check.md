# `AssertJThrowableAssertion`: design

Checked against AssertJ 3.27.7 (`version` in `pom.xml`).

## API mapping

| From | To |
|---|---|
| `assertThat*Exception*(..).isThrownBy(c)` | `assertThatThrownBy(c).isInstanceOf(X.class)` |
| `with{Message*,Cause*,StackTraceContaining}` | `has{...}` |
| `withRootCause{,Exactly}InstanceOf`, `withNoCause` | `hasRootCause{,Exactly}InstanceOf`, `hasNoCause` |
| `havingCause`, `havingRootCause` | `cause`, `rootCause` |

- Every method declared by `ThrowableAssertAlternative` has a counterpart with
  the same overloads, to which it delegates. **Nothing is unmappable**; it's a
  table of 17 renames.
- `as` and `describedAs`, and all other methods, are inherited from
  `AbstractAssert`/`AbstractObjectAssert` on both sides, and need no rename.
- Two differences remain:
  - *Type*: `isInstanceOf` yields an assertion on `? extends Throwable`, so
    `satisfies(e -> e.getErrorCode())` would no longer compile.
    `asInstanceOf(throwable(X.class))` retains the type.
  - *Description*: `havingCause()` drops the description, while `cause()` keeps
    it. This only affects failure messages, for the better.

## Decisions

- **Flag from the outside in.** Match a call chain whose value is unused (a
  statement or `void` lambda body), and walk its receivers down to
  `isThrownBy`. One fix covers the full chain, so it can't be half applied.
- **Chains whose value is used** (returned, assigned, passed on): not flagged,
  as the expression's type changes. The same goes for `isThrownBy` split from
  its head, and for raw `Class` arguments.
- **Inherited calls**: if there are any, use `asInstanceOf(throwable(X.class))`;
  otherwise `isInstanceOf(X.class)`. This is coarser than needed (`isSameAs`
  doesn't depend on the type), but always compiles.
- **`as(..)` before `isThrownBy`**: not flagged, just like today. It could be
  supported, but `assertThatThrownBy(c).as(..)` doesn't use the description if
  nothing is thrown.
- **Exception type**: taken from the argument, or else from the head's
  `ThrowableTypeAssert<X>` type. This needs no table of head methods, and also
  covers e.g. `assertThatRuntimeException()`.
- **Imports**: `SuggestedFixes#qualifyStaticImport`, which falls back to a
  qualified name in case of a conflict.
- **Edits**: only the text around the `isThrownBy` argument changes, so that
  argument's formatting and comments survive, and fixes for code inside it
  don't conflict. A comment between the head and `isThrownBy` would be lost.

## Refaster rules

- **Deleted**: all rules that match an `assertThat*Exception*()` head.
- **Kept**: `AssertThatThrownByIsInstanceOf` (folds `asInstanceOf` in
  statements) and `AbstractThrowableAssert*`, which have other inputs.

## Rejected alternatives

- **Restrict the rules to complete chains**, by making the templates `void`
  statements. This is simple and safe, but keeps ~850 lines of rules and
  rewrites only a few chains.
- **More rules** (a stopgap) or **reordering** (PR
  #2091): each additional combination of calls needs its own rule.
- **One fix per call**: a partially applied set of fixes doesn't compile.
- **Deriving names** (`with` -> `has`): shorter than a table, but would turn
  methods added by a future AssertJ version into uncompilable code.
