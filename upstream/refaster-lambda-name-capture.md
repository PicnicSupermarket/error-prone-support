# Title

Have Refaster rename introduced variables that clash with other variables

# Body

Refaster copies the names of variables introduced by an `@AfterTemplate` verbatim, even if the matched code uses the same name for another variable. Consider this rule:

```java
final class IsEqual<T extends Enum<T>> {
  @BeforeTemplate
  Predicate<T> before(T value) {
    return Predicate.isEqual(value);
  }

  @AfterTemplate
  Predicate<T> after(T value) {
    return v -> v == value;
  }
}
```

If `v` is a field, then `Predicate.isEqual(v)` was rewritten to `v -> v == v`. That compiles, but always yields `true`. If `v` is a local variable or parameter, then the result didn't compile, even if the matched expression doesn't reference it. The same goes for arguments that contain a lambda expression with a parameter named `v`. Other variables declared by an `@AfterTemplate`, such as those of enhanced `for` loops, had the same problem.

`Inliner` now adds a numeric suffix to the name of an introduced variable if that name is also used by code bound to a template parameter or placeholder, or by a local variable in scope. The example becomes `v2 -> v2 == v`. This is the numbering scheme that `SuggestedFixes.VariableNamer` uses. Unlike that class, `Inliner` ignores fields that the matched code doesn't reference, so that rules don't needlessly yield different names.

A variable is sometimes renamed when that's not strictly necessary: if `f` is a field, then a rule that rewrites `f.foo()` to `f.bar(f -> ...)` now yields `f.bar(f2 -> ...)`. The same happens if the name is that of a lambda parameter matched by the `@BeforeTemplate` which the `@AfterTemplate` does not declare: a rule that rewrites `s.map(v -> f(v)).map(w -> g(w))` to `s.map(x -> g(f(x)))`, with placeholders `f` and `g`, turns `s.map(x -> x.a()).map(y -> y.b())` into `s.map(x2 -> x2.a().b())`.

Not covered:

- Statements that follow the match. If an `@AfterTemplate` with multiple statements declares a local variable, then later statements in the same block can still clash with it, or refer to it rather than to a field.
- Capture by a lambda parameter of the matched code, which happens without this change too. If a rule rewrites `o.filter(v -> p(v)).orElse(other)` to `o.map(v -> p(v) ? v : other).orElse(other)`, then with a field `x`, `o.filter(x -> x.isEmpty()).orElse(x)` becomes `o.map(x -> x.isEmpty() ? x : x).orElse(x)`. That compiles, but `other` no longer refers to the field.
- Variables in scope that `FindIdentifiers#findAllIdents` doesn't find, such as those declared by a `case` pattern. If the matched code doesn't reference these, the result still doesn't compile.

# Separate comment

This PR was created using Claude Code. The issue was found while reviewing a rule of [Error Prone Support](https://github.com/PicnicSupermarket/error-prone-support) that rewrites `Predicate.isEqual(value)` to `v -> v == value` for enums.

This is similar to #6381, which made `ImportPolicy` take into account which class names are shadowed at the match site.

An alternative is to not suggest a fix in case of a clash. That requires the same analysis, so renaming the variable seemed preferable.
