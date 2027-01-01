# Title

Allow static initializer mutants to run in their own JVM

# Body

## Before you submit

**Pull requests that do not meet ALL of the requirements below are closed automatically without review.**
Please read [CONTRIBUTING.md](../CONTRIBUTING.md) first.

## Description

**This is a draft. The code was written with Claude Code. I had a cursory look at it, but have NOT fully reviewed it yet.**

Follow-up to #1291. `FSTATI` filters mutants in static initializers, because that code runs only once per JVM. For code bases that declare much of their logic in static fields, this hides real gaps in the tests.

This change adds a parameter to that feature. With `+FSTATI(isolate[true])` these mutants are kept, and each runs in a new JVM, as you suggested in [#379](https://github.com/hcoles/pitest/issues/379#issuecomment-351717676). The default doesn't change, and with the parameter set the other mutants are still grouped and tested as before.

- `StaticInitializerInterceptor` marks the mutants that it would otherwise filter, using a new flag on `MutationDetails` (which had a similar one until 2021). This includes those in private methods and lambdas called only from a static initializer.
- `DefaultGrouper` puts each marked mutant in its own unit.
- `DefaultTestPrioritiser` selects all tests of every test class with a test that covers the mutated class. Only the first test to load a class is recorded as covering its static initializer, and a test that only reads a static field covers nothing, so otherwise mutants survive that another test would kill. This needs a list of all tests, hence `CoverageDatabase.getAllTests()`, implemented in `CoverageData` and `NoCoverage`.
- `MutationTestMinion` inserts marked mutants before it looks for tests. The JUnit 5 plugin runs the tests to find them, so otherwise the original static initializer has already run by then. As the mutant may cause this step to hang, it's subject to a generous timeout (by default 40 seconds on top of the usual one, as the first use of a test plugin in a new JVM is slow), for which `MutationTimeoutDecorator.createFuture` is now static.

The grouper and minion have no extension point for this, so the change can't be contained in the plugin.

I tested this on [Error Prone Support](https://github.com/PicnicSupermarket/error-prone-support), which has 46 classes that define `static final Matcher` fields.

With a custom mutator that replaces the operands of `anyOf`/`allOf` and drops calls such as `.named(...)`, this yields 525 mutants, of which 129 survive. The analysis takes 9 to 14 minutes with four threads on my laptop, depending on its load, or 4 to 6 seconds per mutant per thread.

Known limitations:

- Which code counts as a static initializer is unchanged. So a private method that returns a type listed in `functional_interfaces.txt` isn't isolated, even if only a static initializer calls it.
- A plugin that replaces the test prioritiser has to select the tests for marked mutants itself, and one that recreates `MutationDetails` after filtering has to keep the flag. Other implementations of `CoverageDatabase` have to add `getAllTests()`; I didn't make it a default method, as returning no tests would silently give wrong results.
- Mutants in parts of a static initializer that no test executes are reported as survived rather than as having no coverage, and still each get their own JVM.
- Some mutants are still wrongly reported as survived, as you pointed out in #1291: those that are only detected by a test class that isn't recorded as covering the mutated class. See the measurements below.
- The same happens if only a test that isn't found with the mutant in place would notice it, e.g. because a JUnit 4 `@Parameters` method now fails, or returns other parameters. Pitest ignores tests that it expected but didn't find, and the other way around. I reproduced this with a small example, but saw no sign of it in the projects below. Reporting such mutants as killed isn't an option, as test names can also differ between JVMs for other reasons.
- With the JUnit 5 plugin, a mutant that makes the static initializer throw is often reported as non-viable instead of killed (37 of 180 mutants in commons-codec, 51 of 327 in commons-text). By the time it's inserted for the actual test run, the class has already failed to initialize, and the JVM refuses to redefine such a class. It still counts as detected.
- Test durations are measured in a warm JVM, in which another test may already have paid for shared setup. So `timeoutConstant` may still need to be raised to avoid mutants being incorrectly reported as timed out.

To see how many mutants are wrongly reported as survived, I ran the survivors against the entire suite as well:

| | Mutants | Survived with covering tests | Of those, killed by the entire suite | Of those, killed with this PR |
|---|---|---|---|---|
| commons-codec | 180 | 49 | 8 | 7 |
| commons-text, without `EntityArrays` | 327 | 74 | 8 | 6 |
| Error Prone Support, 37 classes | 426 | 112 | 0 | 0 |

The time spent on mutation analysis:

| | Covering tests | This PR | Entire suite |
|---|---|---|---|
| commons-codec | 8:45 | 5:31 | 59:27, survivors only |
| commons-text, without `EntityArrays` | 6:50 | 6:28 | 36:12, survivors only |
| Error Prone Support, 37 classes | 7:16 | 8:12 | 1:28:48, with 4 threads instead of 2 |

These are single runs on a laptop with a varying load, so the differences between the first two columns mean little. For the Commons projects I used the default mutators, `NON_VOID_METHOD_CALLS` and `CONSTRUCTOR_CALLS`, looked at static initializers only, and assumed that killed mutants stay killed with more tests. The fields in Error Prone Support are private, which makes this problem less likely there. I reproduced all 16 extra kills outside Pitest, by running the killing test against the original and the mutated class.

The 3 mutants that are still missed are in the nested classes `PhoneticEngine$1` and `NumericEntityUnescaper$OPTION`. Those were first initialized by a different test class than the one that detects the mutant.

## AI use disclosure

The code, tests and this description were written using Claude Code.

## Confirmation

All boxes must be ticked by a human.

- [ ] The **problem** being addressed is clearly described
- [ ] A human has verified that the desribed problem is real and valid
- [ ] A human has tested that this PR fixes the issue and described how they have assesed this
- [ ] A human has reviewed all of the code in this PR
- [ ] I have disclosed any use of AI above
- [ ] I understand that by creating this PR I transfer copyright of my contribution to the project owner (see CONTRIBUTING.md)
