# Title

Have Refaster omit type arguments and annotations from class literals

# Body

Refaster inlines `Refaster.<T>clazz()` as the type bound to `T`, followed by `.class`. If that type has type arguments or annotations, then the result doesn't compile. Consider this rule:

```java
final class IsInstance<T> {
  @BeforeTemplate
  boolean before(Object o) {
    return Refaster.<T>isInstance(o);
  }

  @AfterTemplate
  boolean after(Object o) {
    return Refaster.<T>clazz().isInstance(o);
  }
}
```

It rewrote `o instanceof List<?>` to `List<?>.class.isInstance(o)`. Now it yields `List.class.isInstance(o)`. The same goes for types such as `Outer<?>.Inner`, `List<?>[]` and `@Nullable String`.

This resolves the `TODO`s that #6360 added.

Not solved:

- `List.class` is a `Class<List>`, so code that relies on the type arguments may still not compile, such as `List.class.cast(o).get(0).length()` for a `List<String>`.
- If the type is inferred or specified by the rule, then unused imports are still added for the omitted type arguments and annotations. Those fail to compile if the imported type is inaccessible.
- A type variable `T` is still inlined as `T.class`. Using its erasure isn't safe: given `K extends Enum<K>`, `new EnumMap<>(Refaster.<K>clazz())` would yield `new EnumMap<>(Enum.class)`, which compiles, but throws a `NullPointerException`.

# Separate comment

This PR was created using Claude Code. The issue also affects rules of [Error Prone Support](https://github.com/PicnicSupermarket/error-prone-support), such as [this one](https://github.com/PicnicSupermarket/error-prone-support/blob/05c942d96c2176f5f996453df9f5e60d5bb5c9c4/error-prone-contrib/src/main/java/tech/picnic/errorprone/refasterrules/AssertJObjectRules.java#L24-L35), which rewrites `assertThat(o instanceof List<?>).isTrue()` to `assertThat(o).isInstanceOf(List<?>.class)`.

This is an alternative to #6350, and presumably resembles the "unknown commit" mentioned there. #6350 doesn't match `instanceof` expressions with a parameterized type. With this change such expressions can still be rewritten, including by rules that don't introduce a class literal, such as one that simplifies `o != null && o instanceof Foo<?>`. It also covers annotated types, inferred types, and explicit ones, as in `Refaster.<List<String>>clazz()`. If there was a reason not to pursue that commit, then I'm happy to close this PR.

The two can also be combined. In that case `TemplateIntegrationTest#clazz` needs to be updated, as #6350 stops matching most of its `instanceof` expressions; that test currently also fails with just #6350 merged into `master`.
