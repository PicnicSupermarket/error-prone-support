# Title

Have Refaster distinguish between overloads when matching method references

# Body

Refaster rules distinguish between overloads when matching method invocations, but not when matching method references. As a result they can match, and incorrectly rewrite, references to other overloads. Consider this rule:

```java
final class ObjectsToString<T> {
  @BeforeTemplate
  Stream<String> before(Stream<T> stream) {
    return stream.map(String::valueOf);
  }

  @AfterTemplate
  Stream<String> after(Stream<T> stream) {
    return stream.map(Objects::toString);
  }
}
```

It also rewrote `stream.map(String::valueOf)` for a `Stream<char[]>`. There `String::valueOf` refers to `valueOf(char[])` rather than `valueOf(Object)`, so the result changed from e.g. `ab` to something like `[C@534df152`.

`UMemberReference` now also records the type of the referenced method or constructor, and unifies it like `UStaticIdent` and `UMemberSelect` do for method invocations.

As a result some rules match less than before, also where the overloads are equivalent. For example, `sb::append` on a `Stream<T>` refers to `append(Object)`, so it no longer matches `sb::append` on a `Stream<String>`, which refers to `append(String)`. An additional `@BeforeTemplate` that accepts a `Stream<String>` restores that match. Likewise, a reference to a method no longer matches a reference to an override with a different signature, such as `map::computeIfAbsent` if `map` is a `Properties` rather than a `Map<K, V>`.

Rules compiled by an earlier version of Error Prone lack the method type, and continue to match any overload. To keep loading rules compiled by 2.51.0-2.53.0, `ErrorProneOptions` now maps the old `serialVersionUID` of this class to the current one. (Rules compiled by even older versions already couldn't be loaded.)

# Separate comment

This PR was created using Claude Code. The issue was found while investigating how Refaster could match method references and equivalent lambda expressions interchangeably.

The rules of [Error Prone Support](https://github.com/PicnicSupermarket/error-prone-support) don't lose any matches in their tests. Could you check whether any of Google's internal rules do? I didn't put this behind a flag, because method invocations already work this way without one, and an additional `@BeforeTemplate` restores matches that are lost.

Constructor invocations have the same issue. I have a similar change for those, but as it's more likely to affect existing rules, I'll submit it separately.
