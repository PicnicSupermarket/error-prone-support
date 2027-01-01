# Backlog

Ideas that haven't been investigated in any depth. Before starting on one, search for existing checks, rules, issues and pull
requests.

## Refaster rules

- `containsExactly(c.toArray())` -> `containsExactlyElementsOf(c)`, and likewise for the other `*ElementsOf` methods.
- `singleElement().isEqualTo(x)` -> `containsExactly(x)`.
- AssertJ's `entry(k, v)` as an alternative in the rules for map entries.
- Arrays and enum constants as sources of immutable collections.
- Immutable collection builders with only a few elements -> `of(..)`.
- `toUnmodifiable{List,Set,Map}()` -> `toImmutable{List,Set,Map}()`.
- `Collections.sort(list, cmp)` -> `list.sort(cmp)`.
- Flattening of nested `Streams.concat` calls, and `stream.map(f).flatMap(identity())` -> `stream.flatMap(f)`.
- Unboxing variants of the stream rules.
- `Boolean.TRUE.equals(b)` in its various forms.
- `Math.toIntExact(int)`; `Thread.sleep(Duration)`; `HexFormat` instead of hand-written conversions.
- Reactor: `mapNotNull` for map lookups, nested `flatMap` -> `zipWhen`, `using` with `X::close`, redundant operators, merging of
  subsequent `expectNext` calls.
- A `BugCheckerRules` collection for Error Prone's own API.

## Checks

- Avoid `ImmutableMultimap` as a declared type: prefer its list and set variants.
- Iteration over `keySet()` followed by a lookup -> iteration over `entrySet()`.
- `if (o.isPresent()) { .. o.get() .. }` -> a functional alternative.
- Canonical form of numeric literals.
- Redundant qualifiers of statically imported constants, and unnecessary uses of `this.`.
- `@Disabled` must state a reason.
- `EmptyMethod`: respect `@Keep`.
- Unasserted `PublisherProbe`s ([#421](https://github.com/PicnicSupermarket/error-prone-support/issues/421)).
- For Refaster rules: validate `elidedTypesAndStaticImports`.

## Tooling

- Fuzz the engine of the [cross-check](cross-check) with Jazzer.
- Mutation testing of regular expressions, and a Pitest plugin of our own with the [matcher mutators](static-matcher-mutation).
- Harvest rules from simplifications that are made by hand in pull requests.
- Checkstyle's `AtclauseOrder` and `InnerTypeLast`.
- Include the licence in the published JARs.
- Assess Maven 4.
