# Pull request drafts

One section per `sschroevers/<name>` branch, with the description to use for its pull request.

## `assertj-throwable-assertion-check`

Suggested commit message:

```
Introduce `AssertJThrowableAssertion` check

This check replaces the Refaster rules that rewrite
`assertThatExceptionOfType(...).isThrownBy(...)` and similar
expressions. Those rules match a fixed number of method invocations, and
rewrite only the first part of any other assertion chain, yielding code
that doesn't compile. The new check rewrites such chains in full.
```

## `assertj-vacuous-assertion`

Suggested commit message:
```
Introduce `AssertJVacuousAssertion` check

This check flags assertions such as `allMatch` and `allSatisfy`, which
also pass if there are no elements.
```

## `check-flag-names`

:exclamation: This PR is on top of #{PR for `sschroevers/constant-naming-flag`}. :exclamation:

Suggested commit message:
```
Test that flags are prefixed with the name of their associated check

This was not the case for `ConstantNaming` and, previously,
`Slf4jLoggerDeclaration`. Tests of individual checks do not catch such
mistakes, as they tend to repeat the incorrect name.
```

## `class-is-instance-type-literals`

Suggested commit message:

```
Avoid Refaster rules that yield invalid class literals

Refaster inlines `Refaster.<T>clazz()` as `T.class`, also if this isn't a
valid class literal, such as `List<?>.class`.

- Drop the `ClassIsInstance` rule, as the `IsInstanceLambdaUsage` check
  handles the same lambda expressions, using the erased type.
- Have the `AssertThatIs{,Not}InstanceOfClass` rules skip such types,
  using the new `IsInstanceOfNonErasedType` matcher.
- Document that the `NewEnumMapClass` rule is still affected if the key
  type is a type variable.

See https://github.com/google/error-prone/pull/6350
```

## `constant-naming-flag`

Suggested commit message:
```
Fix `ConstantNaming:ExemptedNames` flag name

Prior to this change the check instead read the undocumented
`CanonicalConstantNaming:ExemptedNames` flag, causing the expected flag
to be silently ignored.
```

## `empty-method-used-methods`

Suggested commit message:
```
Prevent `EmptyMethod` from deleting methods that may be used (#XXX)

Previously the suggested fix also deleted methods that are still called or
used as a method reference, yielding code that doesn't compile. Such
methods are still flagged, but now only `private` methods without usages
in the same file are deleted: usages in other files can't be detected.

Serialization methods are no longer flagged, as they're invoked
reflectively.
```

## `guard-lazy-arguments`

Suggested commit message:
```
Have more Refaster rules preserve lazy and eager evaluation

The following rules no longer match expressions that require
computation, if the rewrite would change when or how often these are
evaluated:
- `EqualTo`
- `IteratorsGetNext`
- `ObjectEquals`
- `StreamGenerate`

The `PreconditionsRules` that replace an `if`-statement still match such
expressions, but now document that eagerly evaluating the exception
message may itself cause an exception.
```

## `integration-test-jdk`

Suggested commit message:
```
Require JDK 21 for running the integration tests

Some of the targeted projects' tests fail on JDK 25, irrespective of the
changes applied by Error Prone Support. The GitHub Actions workflow
already uses JDK 21, but when executed locally the scripts would use
whichever JDK is active.
```

## `jmh-param-order`

Suggested commit message:
```
Exempt order-sensitive JMH and JUnit attributes from reordering

Summary of changes:
- Exempt `Fork#jvmArgs{,Append,Prepend}`, as JVM options may depend on
  preceding ones, such as `-XX:+UnlockDiagnosticVMOptions`.
- Exempt `Param#value`, as JMH traverses benchmark parameter values in
  the order in which they are declared.
- Exempt `ExtendWith#value`, as JUnit registers extensions in the order
  in which they are declared.

See https://docs.junit.org/6.1.3/extensions/registering-extensions.html
```

## `nullness-matcher`

Suggested commit message:

```
Don't replace nullable expressions with ones that throw

Introduce a new `IsNullable` Refaster matcher, and use it to constrain
the `ImmutableListOf1`, `ImmutableMapOf2`, `ImmutableSetOf1`, `MapEntry`
and `RequireNonNullElse` Refaster rules. This prevents e.g.
`Collections.singletonList(null)` from being replaced with
`ImmutableList.of(null)`, which throws a `NullPointerException`.

The matcher assumes that unannotated parameters, fields and method
return values are non-`null`, such that these rules continue to apply to
most code.
```

## `prune-wishlist`

Suggested commit message:
```
Prune the `error-prone-contrib` wishlist

Summary of changes:
- Drop ideas that have been implemented, are obsolete or are not worth
  pursuing.
- Narrow the scope of several other ideas to the part that is still
  relevant.
- Drop the Refaster extension ideas, as these concern Refaster itself.
  Four of them are still open: matching lambda expressions and method
  references interchangeably, matching code containing comments,
  avoiding import clashes, and transforming compile-time constants.

See:
- https://github.com/google/error-prone/issues/1496
- https://github.com/google/error-prone/issues/4284
- https://github.com/google/error-prone/pull/2246
- https://github.com/google/error-prone/pull/3584
```

## `refaster-mutation-testing`

Suggested commit message:
```
Introduce `RefasterMutationTester`

Refaster rules are not covered by Pitest, as they are interpreted rather
than executed. This `BugChecker` instead makes one of the following
changes at a time, and flags those that do not influence how the rule
collection's test input file is rewritten:
- Dropping a `@BeforeTemplate` method, `Refaster#anyOf` argument, or
  `@AlsoNegation`, `@Matches`, `@NotMatches` or `@Repeated` annotation.
- Swapping two non-`@Repeated` parameters of the same type.

It also flags method invocations that do not match a more specific
overload of the method, unless any rule's test uses that overload.
Constructor overloads are not considered, as Refaster does not
distinguish these.

Changes to return types, parameter types and placeholder methods are
deliberately not considered, as these rarely point to a missing test.

Summary of changes:
- Run the new check against all Refaster rules in `error-prone-contrib`,
  by having `RefasterRulesTest` be a parameterized class.
- Extend the tests of a number of Refaster rules to cover previously
  untested code.
- Drop code from `ComparatorRules`, `EqualityRules` and
  `TestNGToAssertJRules` that matches only expressions that another
  template of the same rule also matches.
- Drop `@AlsoNegation` from `ReactorRules` templates that match
  statements, as it has no effect there.
- Have `ImmutableSortedSetCopyOf` also match `Collection`s, and extend
  `MapsToMap` and `MultimapGet` to cover additional overloads.
```

## `refaster-non-statements`

Suggested commit message:
```
Have `Refaster` not suggest fixes that yield invalid statements

Previously, rules that replace a method invocation with an arbitrary
expression introduced a compile error if the invocation's result was
unused. For example, `Duration.ofMillis(0);` became `Duration.ZERO;`,
and `Runnable r = () -> Duration.ofMillis(0);` became
`Runnable r = () -> Duration.ZERO;`. Such matches are now reported
without a fix.
```

## `refaster-parameter-reuse-check`

Suggested commit message:

```
Introduce `RefasterParameterReuse` check

This check flags Refaster rules whose `@AfterTemplate` method uses a
parameter more often than one of the `@BeforeTemplate` methods, as such
rules may cause expensive or side-effectful expressions to be evaluated
more often.

The check is not yet enabled for this project's own rules, as twelve of
them must first be reviewed.
```

## `refaster-unbound-type-variables`

Suggested commit message:
```
Prevent `Refaster` crash on copies of wildcard-typed maps

Given a variable of type `Map<String, ? extends Number>`, compilation of
`ImmutableMap.copyOf(map.entrySet())` could fail with "No binding for
Key{identifier=E}". The same goes for the list multimap, set multimap
and sorted map variants.

Refaster infers each type variable separately, so the wildcard captured
for `E` differs from the ones captured for `K2` and `V2`, and `E`
violates its bound. Error Prone then crashes while logging this. With a
bound that does not reference `K2` and `V2` this cannot happen. The new
bound matches the parameter types of the `copyOf` methods, so entries
that are themselves wildcard-typed are now supported as well.

Seven other rules, and `ImmutableSortedMapCopyOf` when given a raw map,
can still crash on raw types or `MapAssert<K, ?>` variables. Fixing that
requires the upstream change.

See https://github.com/google/error-prone/pull/6551.
```

## `release-from-github`

Suggested commit message:
```
Release from GitHub Actions using CI-friendly versions

The version is now `${revision}`, which defaults to `HEAD-SNAPSHOT` and is
resolved by `flatten-maven-plugin`. A release is thus built from a commit
on `master` using `-Drevision`, without modifying or creating any commit,
so releasing no longer requires pushing to the protected branch. The build
timestamp is derived from the commit being built.

The new `release.yml` workflow builds without secrets and, after approval,
signs the artifacts and publishes them to Maven Central. Only then does it
create the tag and GitHub release.

Snapshots are now versioned after the next minor release, and are uploaded
by a job that does not execute Maven.

Renovate is configured to not propose updates of `${revision}`.

While there, drop the `maven-release-plugin` configuration and the
references to undefined GPG secrets.

See https://maven.apache.org/guides/mini/guide-maven-ci-friendly.html
See https://central.sonatype.org/publish/publish-portal-api/
```

Before merging, the `maven-release` environment must exist with required reviewers and `master` as its only branch; otherwise GitHub creates it without any protection.

## `spring-mvc-annotation-class-level`

Suggested commit message:
```
Have `SpringMvcAnnotation` ignore class-level annotations

The suggested `@{Get,Put,Post,Delete,Patch}Mapping` annotations are
applicable only to methods, so the associated fixes did not compile.
```

## `spring-redundant-required`

Suggested commit message:
```
Introduce `RedundantRequiredAttribute` check
```

## `stream-to-immutable-list`

Suggested commit message:
```
Extend `StreamCollectToImmutableList` Refaster rule

The rule now also rewrites `Stream#toList()`, in line with the
preference for Guava's immutable collections expressed by other
Refaster rules and `CollectorMutability`.
```

To disable just this rule, pass `-XepOpt:Refaster:NamePattern=^(?!ImmutableListRules\$StreamCollectToImmutableList$).*`.

## `unchecked-io-exception`

Suggested commit message:
```
Introduce `NewUncheckedIOException{,WithString}` Refaster rules

These rules rewrite `IllegalStateException`s and `RuntimeException`s
that wrap an `IOException`. Code that handles `IllegalStateException`s,
but not `UncheckedIOException`s, may require a manual update.
```
