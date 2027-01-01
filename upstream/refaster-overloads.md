# Title

Have Refaster distinguish between overloads when matching constructor invocations

# Body

Refaster rules distinguish between overloads when matching method invocations, but not when matching constructor invocations. As a result they can match, and incorrectly rewrite, invocations of other constructors. Consider this rule:

```java
final class NewTreeSet {
  @BeforeTemplate
  TreeSet<String> before(Collection<String> collection) {
    return new TreeSet<>(collection);
  }

  @AfterTemplate
  TreeSet<String> after(Collection<String> collection) {
    return Sets.newTreeSet(collection);
  }
}
```

It also rewrote `new TreeSet<>(collection)` for a `SortedSet<String>`. There the expression invokes `TreeSet(SortedSet)`, which retains the comparator of the given set, while `Sets.newTreeSet` uses the natural ordering.

`UNewClass` now also records the type of the invoked constructor, and unifies it like `UMemberReference` does for method references. Anonymous classes are still matched irrespective of the overload, as javac associates those with a constructor of the anonymous class itself.

As a result some rules match less than before, also where the overloads are equivalent. For example, `new BigDecimal(d)` with a `double` parameter `d` no longer matches `new BigDecimal(1)`, which invokes `BigDecimal(int)`, and `new StringBuilder(charSequence)` no longer matches `new StringBuilder("foo")`, which invokes `StringBuilder(String)`. An additional `@BeforeTemplate` that accepts an `int` or `String`, respectively, restores those matches. Similarly, matching a varargs constructor with a `@Repeated` parameter may now require an additional `@BeforeTemplate` that uses `Refaster.asVarargs`, if there is also a constructor that accepts a single such argument.

Rules compiled by an earlier version of Error Prone lack the constructor type, and continue to match any overload. To keep loading rules compiled by 2.51.0-2.53.0, `ErrorProneOptions` now maps the old `serialVersionUID` of this class to the current one. (Rules compiled by even older versions already couldn't be loaded.)

# Separate comment

This PR was created using Claude Code. It's on top of #TODO, which fixes the same issue for method references; only the commits after that PR's are new.

With this change one rule of [Error Prone Support](https://github.com/PicnicSupermarket/error-prone-support) requires additional `@BeforeTemplate`s, for the `BigDecimal` case mentioned above. Could you check whether any of Google's internal rules lose matches? As with method references I didn't add a flag, because method invocations already work this way without one.
