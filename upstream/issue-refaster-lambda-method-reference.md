# Title

Refaster: match method references and equivalent lambda expressions interchangeably

# Body

A Refaster template that contains a method reference doesn't match the equivalent lambda expression, nor vice versa. For example, with Error Prone 2.54.0 this rule matches only the first of the four expressions below it:

```java
final class OptionalStream<T> {
  @BeforeTemplate
  Stream<T> before(Optional<T> optional) {
    return optional.map(Stream::of).orElseGet(Stream::empty);
  }

  @AfterTemplate
  Stream<T> after(Optional<T> optional) {
    return optional.stream();
  }
}
```

```java
optional.map(Stream::of).orElseGet(Stream::empty);               // Matched.
optional.map(v -> Stream.of(v)).orElseGet(Stream::empty);        // Not matched.
optional.map(Stream::of).orElseGet(() -> Stream.empty());        // Not matched.
optional.map(v -> Stream.of(v)).orElseGet(() -> Stream.empty()); // Not matched.
```

Rule authors can list both forms using `Refaster.anyOf`, but that's verbose and rarely done: of the 72 rules in [Error Prone Support](https://github.com/PicnicSupermarket/error-prone-support) that match a static, unbound or constructor reference, only four also list the lambda expression.

### Proposal

Let a static (`Stream::of`), unbound (`String::trim`) or constructor (`ArrayList::new`) reference in a `@BeforeTemplate` also match a lambda expression that does nothing but pass its parameters, in order, to the same method or constructor. The reverse would be the natural counterpart. The starting point would be to implement `UMemberReference#visitLambdaExpression` and `ULambda#visitMemberReference`; currently neither exists, so these combinations never match.

Some details to get right:

- **Bound receivers.** `foo()::bar` evaluates `foo()` once, while `x -> foo().bar(x)` does so on each call. I'd leave these out.
- **Overloads.** `UMemberReference` compares method names, not signatures. A template with `String::valueOf` on a `Stream<T>` thus already matches `String::valueOf` on a `Stream<char[]>`, which is a different overload. Comparison with a lambda expression requires the signature.
- **Type inference.** If an `@AfterTemplate` contains an implicitly typed lambda expression, then replacing a method reference with it may not compile: `Comparator.comparing(String::trim).reversed()` is valid, but `Comparator.comparing(x -> x.strip()).reversed()` isn't.

### On by default?

I'd prefer this to be the default, so that existing rules benefit and rule authors don't need to think about it. The downside is that a rule that rewrites one form into the other, such as `s -> s.isEmpty()` to `String::isEmpty` ([example](https://github.com/PicnicSupermarket/error-prone-support/blob/3dd2742c18e8192e3c182e0ba33bded9525f81b6/error-prone-contrib/src/main/java/tech/picnic/errorprone/refasterrules/StringRules.java#L99-L109)), would then also match its own output. Refaster doesn't suppress such matches: a rule that lists both forms today flags `String::isEmpty` and suggests replacing it with `String::isEmpty`.

That could be addressed with an annotation on the rule or template that enables or disables the behavior, or by skipping matches that already have the form of the `@AfterTemplate`.

### Questions

1. Would you accept a contribution for this?
2. Should it be the default, and if so, how should rules that convert between the two forms be handled?


This issue was written with the help of Claude Code.
