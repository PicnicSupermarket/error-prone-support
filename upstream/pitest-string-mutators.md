# Two further mutator ideas for Pitest

Last checked 2026-12-30, against Pitest master (`6c4a1873`).

**Conclusion**: mutating individual strings in arrays works and is cheap, but fits
best in our own mutator plugin. A regex mutator is feasible too, but costs more,
and there are few regexes in EPS to benefit from it. Propose neither upstream
until the static-initializer change is settled: without it, both see next to none
of our code.

## Individual string arguments

The evaluation considered this infeasible in bytecode. That's wrong. For varargs
the compiler emits `LDC "printf"; AASTORE`, so a mutator can remember the constant
and, at the `AASTORE`, pop it and push another. The spike is 40 lines
(`"printf"` becomes `"printf$mutated"`), and was run on all 46 EPS classes with
static matchers:

| | Mutants | Survived | Mutation phase |
|---|---|---|---|
| `allOf`/`anyOf` operands and dropped `.named*`/`.with*` calls | 525 | 129 | 9-14 min |
| String array elements | 126 (+24%) | 12 | 1.5 min |

- 124 of the 126 are in `<clinit>`.
- 10 of the 12 survivors are in a single check.
- So the signal is good: 10% survives, against 25% for the matcher mutators.
- Not covered: a single argument, such as `.named("format")` (dropping the call
  already covers that), and collection factories with a fixed number of
  parameters, such as `ImmutableSet.of("a", "b")`. Mutating every string constant
  would cover those, at the cost of many mutants in exception and log messages.

**Upstream?** Stryker has a [string literal mutator][stryker] (`"foo"` becomes
`""`); Pitest and Arcmutate have none that I could find, nor an issue about it.
One for all strings would mostly change messages, which few people assert on, so
it would have to be off by default. The array variant is less noisy, but harder to
explain in general terms. Mutators are plugins, so nothing upstream is needed.

## Regular expressions

Neither [Pitest's mutators][pitest] nor Arcmutate's documentation mention one, and
there is no Pitest issue about it.

[weapon-regex][weapon-regex] is what StrykerJS and Stryker4s use: Apache 2.0,
active (2.0.6 is of October 2026), 22 mutators in three levels, and published to
Maven Central. But it's written in Scala, so it adds the Scala library and Cats to
the minion's class path. That rules it out for Pitest itself, and is unattractive
for a plugin unless shaded.

Mutants per regex, for a sample of those in EPS:

| Pattern | Level 1 | Levels 1-2 | All |
|---|---|---|---|
| `empty.*` | 1 | 2 | 4 |
| `.*(Input\|Output)\.java` | 1 | 3 | 5 |
| `([a-z])([A-Z])` | 2 | 4 | 10 |
| `,\s*}$` | 3 | 6 | 9 |
| the one in `MethodMatcherFactory` | 14 | 52 | 72 |

- Level 1 (which is what Stryker uses) is affordable: remove anchors, negate
  classes, drop quantifiers. Higher levels yield many near-duplicates, and some
  equivalent mutants (`(x)` to `(?:x)` if the group isn't used).
- One instruction can yield several mutants: `MutationContext.registerMutation`
  accepts an identifier with a suffix, and `MethodMutatorFactory.isMutatorFor` can be
  overridden to match. This was read in the source, not tried.
- The constant is recognised by the call that follows it: `Pattern.compile`,
  `String.matches`, `replaceAll`, `split`, and so on. A regex that arrives through a
  field or parameter is missed, except for compile-time constants, which are inlined.
- Nearly all of the 19 regexes in EPS are in static fields, so this too requires
  the static-initializer change.

**Upstream?** It is of more general use than the above, and would only add
mutants where a regex is used. But it needs a small regex parser, which the
maintainer would have to own. If pursued, build it as a separate plugin with the
level 1 mutators, and only then offer it.

[pitest]: https://pitest.org/quickstart/mutators/
[stryker]: https://stryker-mutator.io/docs/mutation-testing-elements/supported-mutators/#string-literal
[weapon-regex]: https://github.com/stryker-mutator/weapon-regex
