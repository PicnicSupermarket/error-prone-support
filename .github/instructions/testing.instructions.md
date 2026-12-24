---
applyTo: "**/src/test/**"
---

# Testing Conventions

This document serves as the canonical reference for testing conventions in this
repository, for both AI coding agents and human contributors. It covers the
different testing patterns used across modules.

For domain-specific testing conventions, see also:

- The test file structure of [Bug checkers][bug-checkers].
- The test input/output file structure of [Refaster rules][refaster-rules].

## General conventions

### Hold tests to the same bar as the code under test
<!-- check: Each new test case is clear and minimal, and covers something no other case does -->
<!-- check: Each new test case fails if the logic it covers is removed -->
<!-- check: New tests match existing ones in every aspect, also implicit ones -->

Each test case must be clear and minimal: it covers something that no other
case does, fails if the logic it covers is removed, and contains nothing that
can be left out. Before writing one, study the existing tests and match them
very carefully in every aspect, even (and especially) where the convention they
follow is written down nowhere.

### Order test cases
<!-- check: New test cases are inserted where the existing order places them -->
<!-- check: Sequential values are renumbered after inserting a test case -->
<!-- check: Parallel groups of test cases are kept symmetric -->
<!-- check: Ambiguity about the existing test case order is raised for discussion -->

Give test cases a clear order wherever possible. That order is often not
documented: identify it before adding test cases, then insert each case where
it belongs instead of at the end. Renumber sequential values, and keep parallel
groups of cases symmetric. If the existing test cases admit several
interpretations, follow the most likely one, but raise the ambiguity for
discussion.

### Test class structure
<!-- check: Test classes are `final` and named `{ClassName}Test` -->

- All test classes must be `final`.
- Test class naming: `{ClassName}Test`.
- Use JUnit 5 (`@Test`, `@ParameterizedTest`, `@ValueSource`, `@MethodSource`).
- Avoid `@BeforeEach` / `@AfterEach` lifecycle methods; prefer self-contained
  tests without shared mutable state.
- Test code follows the same style conventions as production code (immutable
  collections, functional style, etc.). See
  [java-style.instructions.md][java-style].

### Test method naming
<!-- check: skip -->

- `BugChecker` tests use `identification()` and `replacement()`.
- Refaster rule tests use `test{RuleName}()` methods.
- Other tests use descriptive method names.

### Prefer parameterized tests over multiple similar test methods

When multiple test methods differ only in their input values or configuration,
use `@ParameterizedTest` with `@MethodSource` or `@ValueSource` instead of
separate methods. This reduces duplication and makes it easier to add new test
cases.

### Use distinct values per test line

This applies to Refaster tests and `BugChecker` replacement tests.

Use different numbers and strings on each line in test cases so that
correctness of rewriting is verifiable. If two lines use the same values, a
faulty rewrite that swaps arguments or applies to the wrong line would go
undetected.

**Do:**

```java
ImmutableSet.of(
    Math.clamp(1, 2, 3),
    Math.clamp(4, 5, 6));
```

**Don't:**

```java
ImmutableSet.of(
    Math.clamp(1, 2, 3),
    Math.clamp(1, 2, 3));
```

### Use metasyntactic variable names

For string test values, use `"foo"`, `"bar"`, `"baz"`, `"qux"`, `"quux"`,
`"corge"`, `"grault"`, `"garply"`, `"waldo"`, `"fred"`, `"plugh"`, `"xyzzy"`
and `"thud"`, in that order. For integers, use `1`, `2`, `3`, etc.

<!-- XXX: Drop all uses of `quuz` from the tests. -->

### Format test source strings with Google Java Format

Source code embedded in test strings must follow Google Java Format (2-space
indentation). Apply the same formatting rules as production code.

## Utility and matcher testing

Utilities and matchers in `error-prone-utils` and `refaster-support` require a
different testing approach because they are not `BugChecker`s themselves.

### Wrapper `BugChecker` pattern for matchers
<!-- check: skip -->

To test a `Matcher<ExpressionTree>` implementation, create a private inner
`BugChecker` that wraps it using `AbstractMatcherTestChecker`:

```java
final class IsEmptyTest {
  @Test
  void matches() {
    CompilationTestHelper.newInstance(MatcherTestChecker.class, getClass())
        .addSourceLines(
            "A.java",
            "import com.google.common.collect.ImmutableList;",
            "",
            "class A {",
            "  Object negative1() {",
            "    return ImmutableList.of(1);",
            "  }",
            "",
            "  Object positive1() {",
            "    // BUG: Diagnostic contains:",
            "    return ImmutableList.of();",
            "  }",
            "}")
        .doTest();
  }

  /** A {@link BugChecker} that simply delegates to {@link IsEmpty}. */
  @BugPattern(summary = "Flags expressions matched by `IsEmpty`", severity = ERROR)
  private static final class MatcherTestChecker extends AbstractMatcherTestChecker {
    private static final long serialVersionUID = 1L;

    private MatcherTestChecker() {
      super(new IsEmpty());
    }
  }
}
```

### Testing utility methods
<!-- check: skip -->

Utility methods that operate on AST nodes (e.g., `MoreASTHelpers`) are tested
using the same `CompilationTestHelper` approach with a custom wrapper
`BugChecker` that exercises the utility method and reports results as
diagnostics.

## Documentation module testing
<!-- check: `documentation-support` tests use `Compilation.compileWithDocumentationGenerator()` -->
<!-- check: `documentation-support` tests verify JSON output with `Json.read()` and AssertJ -->
<!-- check: `documentation-support` tests use `@TempDir` for temporary output directories -->

Tests in `documentation-support` verify documentation generation from Java
source annotations. They typically:

- Compile test source code using
  `Compilation.compileWithDocumentationGenerator()`.
- Verify generated JSON files using `Json.read()` and AssertJ assertions.
- Use `@TempDir` for temporary output directories.

## Mutation testing

### Run mutation tests

After all tests pass, run mutation tests to verify coverage:

```sh
./run-branch-mutation-tests.sh
```

This runs Pitest with `EXTENDED` and `STRONGER` mutator sets. Results are
written to `<module>/target/pit-reports/mutations.csv`.

### Kill every killable mutant

Every mutant that can be killed must be killed. If a surviving mutant indicates
a gap in test coverage, add a test case; even if the test case seems contrived.
High mutation test coverage is a hard requirement.

### Interpreting mutation results
<!-- check: Each condition in a composed `static final` matcher is covered by a test -->

Each line in `mutations.csv` describes a mutation and its status:

- `KILLED`: a test detected the mutation (good).
- `SURVIVED`: no test detected the mutation (fix this).
- `NO_COVERAGE`: no test covers this line (fix this).
- `TIMED_OUT`: mutation caused infinite loop (usually acceptable).

For each `SURVIVED` and `NO_COVERAGE` entry, add a test that detects the
mutation, remove the mutated code if it is redundant, or else
[document][unkillable-mutants] why the mutant cannot be killed.

Pitest does not mutate static initializers, except for the bodies of lambda
expressions and referenced methods. A clean report thus says nothing about
matchers composed in `static final` fields, such as `allOf(...)`: check by hand
that dropping any of their conditions fails a test.

### Document unkillable mutants

When a surviving mutant is genuinely unkillable, add an `// XXX:` comment next
to the code explaining why the mutant survives and why the code is intentional.

Exception: if the code is a short-circuit guard that merely improves
performance, start the guarded branch with a `/* Fast path: <reason>. */`
comment instead.

[bug-checkers]: bug-checkers.instructions.md
[java-style]: java-style.instructions.md
[refaster-rules]: refaster-rules.instructions.md
[unkillable-mutants]: #document-unkillable-mutants
