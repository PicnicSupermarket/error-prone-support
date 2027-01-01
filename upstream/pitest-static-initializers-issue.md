Coming back to this: on our side the remaining gap is mostly code that really does run only once, such as `static final Matcher<...> X = anyOf(...)`. Above you said that you'd ideally like to mutate this, and in #379 that process isolation would be the way to do it. I tried that, and it turns out to need little code (~90 lines, excluding tests):

- `FSTATI` gets a parameter, say `+FSTATI(isolate[true])`. If set, it marks the mutants that it would otherwise filter. The default stays as is.
- Each marked mutant gets its own unit, and thus a new JVM. Other mutants are grouped as before.
- Marked mutants are run against all tests that cover the class, as only the first test to load it is recorded as covering the static initializer.
- Marked mutants are inserted before the minion looks for tests. The JUnit 5 plugin runs the tests to find them, so afterwards is too late.

This also covers the lambdas and private methods reached only through a type that isn't on the list of delayed-execution types.

On Error Prone Support, with a custom mutator for these matchers, this yields 525 mutants in 46 classes, and takes 9 to 14 minutes with four threads on my laptop. 129 survive.

Would you accept a PR along these lines? And would you prefer a parameter on `FSTATI`, or something else?
