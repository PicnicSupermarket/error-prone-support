---
applyTo: '**/bugpatterns/**'
---

# Bug Checker Conventions

This document describes the conventions for `BugChecker` implementations and
tests in this project. It serves as the canonical reference for all AI coding
agents and human contributors.

For general Java style conventions (collections, nullability, imports, etc.),
see [`java-style.instructions.md`][java-style]. For general testing
conventions, see [`testing.instructions.md`][testing].

## Overview

A [`BugChecker`][bug-checker] is an Error Prone analysis pass that visits
specific AST node types and optionally suggests a fix. This project extends
Error Prone with additional checkers for code quality, maintainability, and
consistency. See Error Prone's [criteria for new checks][error-prone-criteria]
for general guidance; this project additionally focuses on style enforcement.

Note that a [Refaster rule][refaster-rule-or-bugchecker] may be more practical
than a `BugChecker`.

## File locations

<!-- check: Checker is in the correct module (contrib vs experimental vs guidelines) -->

| Purpose        | Path                                                                                           |
| -------------- | ---------------------------------------------------------------------------------------------- |
| Checker source | `{module}/src/main/java/tech/picnic/errorprone/bugpatterns/{CheckName}.java`                   |
| Test class     | `{module}/src/test/java/tech/picnic/errorprone/bugpatterns/{CheckName}Test.java`               |
| Package info   | `{module}/src/main/java/tech/picnic/errorprone/bugpatterns/package-info.java` (already exists) |

Where `{module}` is one of:

| Module                     | Use for                                                      |
| -------------------------- | ------------------------------------------------------------ |
| `error-prone-contrib`      | General-purpose checks applicable to any Java codebase       |
| `error-prone-experimental` | Experimental checks not yet ready for general use            |
| `error-prone-guidelines`   | Checks enforcing conventions specific to this project itself |

The same conventions apply to all three modules.

## Checker file structure

<!-- check: Checker name describes the flagged code, in line with similar checks -->
<!-- check: `serialVersionUID` is `1L` -->
<!-- check: Constructor Javadoc follows the documented format -->
<!-- check: `SourceCode#treeToString` is used instead of `Tree#toString()` -->
<!-- check: Class Javadoc starts with "A {@link BugChecker} that" -->
<!-- check: `@BugPattern` summary is a concise sentence, preferably imperative, without trailing period -->

Checker files are placed in the appropriate module's `bugpatterns/` directory
as `{CheckName}.java`. A complete checker looks like this:

```java
package tech.picnic.errorprone.bugpatterns;

import static com.google.errorprone.BugPattern.LinkType.CUSTOM;
import static com.google.errorprone.BugPattern.SeverityLevel.SUGGESTION;
import static com.google.errorprone.BugPattern.StandardTags.SIMPLIFICATION;
import static tech.picnic.errorprone.utils.Documentation.BUG_PATTERNS_BASE_URL;

import com.google.auto.service.AutoService;
import com.google.errorprone.BugPattern;
import com.google.errorprone.VisitorState;
import com.google.errorprone.bugpatterns.BugChecker;
import com.google.errorprone.bugpatterns.BugChecker.XxxTreeMatcher;
import com.google.errorprone.fixes.SuggestedFix;
import com.google.errorprone.matchers.Description;
import com.sun.source.tree.XxxTree;

/** A {@link BugChecker} that flags {description}. */
@AutoService(BugChecker.class)
@BugPattern(
    summary = "Imperative sentence describing what to do instead",
    link = BUG_PATTERNS_BASE_URL + "{CheckName}",
    linkType = CUSTOM,
    severity = SUGGESTION,
    tags = SIMPLIFICATION)
public final class {CheckName} extends BugChecker implements XxxTreeMatcher {
  private static final long serialVersionUID = 1L;

  /** Instantiates a new {@link {CheckName}} instance. */
  public {CheckName}() {}

  @Override
  public Description matchXxx(XxxTree tree, VisitorState state) {
    if (!shouldFlag(tree, state)) {
      return Description.NO_MATCH;
    }

    return describeMatch(tree, SuggestedFix.replace(tree, "replacement"));
  }
}
```

Conventions:

- **Name**: Concisely describe the code that is flagged, in line with similar
  checks. For example, `ClassCastLambdaUsage` follows `IsInstanceLambdaUsage`.
- **Class-level Javadoc**:
  `/** A {@link BugChecker} that flags {description}. */`
- **`@AutoService(BugChecker.class)`**: Provides auto-registration on the
  classpath (no manual registration step needed, unlike Refaster rules).
- **`@BugPattern` fields**:
  - `summary`: A concise sentence, preferably imperative, without trailing
    period (e.g., "Prefer X over Y"). This is the message shown to users.
  - `link`: Always `BUG_PATTERNS_BASE_URL + "{CheckName}"`.
    `BUG_PATTERNS_BASE_URL` is defined in
    [`Documentation.java`][documentation-java].
  - `linkType`: Always `CUSTOM`.
  - `severity`: One of `ERROR`, `WARNING`, or `SUGGESTION`.
  - `tags`: One or more from `StandardTags`: `CONCURRENCY`, `FRAGILE_CODE`,
    `LIKELY_ERROR`, `PERFORMANCE`, `SIMPLIFICATION`, `STYLE` and `REFACTORING`.
- **`private static final long serialVersionUID = 1L;`**: Required because
  `BugChecker` is `Serializable`.
- **Explicit public nullary constructor** with Javadoc:
  `/** Instantiates a new {@link CheckName} instance. */`
- **`matchXxx()` return values**: `Description.NO_MATCH` for non-matches, and
  generally `describeMatch(tree, fix)` for matches.

For a small but complete example, see
[`IsInstanceLambdaUsage`][is-instance-lambda-usage].

## Advanced patterns

### Static `Matcher<>` / `MultiMatcher<>` fields

<!-- check: skip -->

Define static matcher fields to check for AST nodes that represent specific
types or symbols. Example from `AutowiredConstructor`:

```java
private static final MultiMatcher<Tree, AnnotationTree> AUTOWIRED_ANNOTATION =
    annotations(AT_LEAST_ONE, isType("org.springframework.beans.factory.annotation.Autowired"));
```

### Multiple matcher interfaces

<!-- check: skip -->

A checker can implement multiple matcher interfaces to visit different node
types. Simply implement each interface and provide the corresponding
`matchXxx()` method:

```java
public final class MyCheck extends BugChecker implements ClassTreeMatcher, MethodTreeMatcher {
  @Override
  public Description matchClass(ClassTree tree, VisitorState state) { ... }

  @Override
  public Description matchMethod(MethodTree tree, VisitorState state) { ... }
}
```

### `SuggestedFix` options

<!-- check: skip -->

Common fix patterns:

```java
// Simple replacement.
SuggestedFix.replace(tree, "newCode");

// Delete a node and its trailing whitespace.
SourceCode.deleteWithTrailingWhitespace(tree, state);

// Rename a variable (updates all references).
SuggestedFixes.renameVariable(tree, "newName", state);

// Compose multiple fixes.
SuggestedFix.builder().merge(fix1).merge(fix2).build();
```

### `buildDescription(tree)` for custom messages or multiple fixes

<!-- check: skip -->

Use the builder API when you need a custom message or want to offer multiple
fix alternatives:

```java
return buildDescription(tree)
    .setMessage("Custom message: %s".formatted(detail))
    .addFix(primaryFix)
    .addFix(alternativeFix)
    .build();
```

Add the preferred fix first: that is the one `-XepPatchChecks` applies.

### `@SuppressWarnings` on the checker class

<!-- check: skip -->

When the checker class itself triggers a static analysis warning that cannot be
resolved properly, suppress it on the class. For example, checkers with fields
(beyond `serialVersionUID`) may need:

```java
@SuppressWarnings("java:S2160" /* Super class equality definition suffices. */)
public final class ConstantNaming extends BugChecker implements VariableTreeMatcher {
```

### `ErrorProneFlags` for user-configurable behaviour

<!-- check: skip -->

For checkers that accept user-provided flags, use the two-constructor pattern:

```java
/** Instantiates a default {@link CheckName} instance. */
public CheckName() {
  this(ErrorProneFlags.empty());
}

@Inject
CheckName(ErrorProneFlags flags) {
  this.values = Flags.getSet(flags, "CheckName:FlagName");
}
```

Flag-based tests then use `.setArgs("-XepOpt:CheckName:FlagName=value")`.

### `ThirdPartyLibrary` guard

<!-- check: skip -->

When a fix introduces a dependency on a third-party library, guard it:

```java
if (!ThirdPartyLibrary.GUAVA.isIntroductionAllowed(state)) {
  return Description.NO_MATCH;
}
```

## Test file structure

<!-- check: `// BUG: Diagnostic contains:` is on the line before the flagged code -->
<!-- check: `// BUG: Diagnostic contains:` has no message fragment, unless messages differ between cases -->
<!-- check: New cases extend the existing `identification()` and `replacement()` methods where possible -->

Test files are placed in the corresponding module's test `bugpatterns/`
directory as `{CheckName}Test.java`. A complete test class looks like this:

```java
package tech.picnic.errorprone.bugpatterns;

import com.google.errorprone.BugCheckerRefactoringTestHelper;
import com.google.errorprone.CompilationTestHelper;
import org.junit.jupiter.api.Test;

final class {CheckName}Test {
  @Test
  void identification() {
    CompilationTestHelper.newInstance({CheckName}.class, getClass())
        .addSourceLines(
            "A.java",
            "class A {",
            "  void m() {",
            "    compliantCode();",
            "",
            "    // BUG: Diagnostic contains:",
            "    flaggedCode();",
            "  }",
            "}")
        .doTest();
  }

  @Test
  void replacement() {
    BugCheckerRefactoringTestHelper.newInstance({CheckName}.class, getClass())
        .addInputLines(
            "A.java",
            "class A {",
            "  void m() {",
            "    flaggedCode();",
            "  }",
            "}")
        .addOutputLines(
            "A.java",
            "class A {",
            "  void m() {",
            "    fixedCode();",
            "  }",
            "}")
        .doTest();
  }
}
```

Conventions:

- **Standalone class**: `final class {CheckName}Test`; no base class or shared
  infrastructure.
- **`identification()` test**: Uses `CompilationTestHelper`. Include both
  positive and negative cases. Use `// BUG: Diagnostic contains:` on the line
  **before** the flagged code. Append a message fragment
  (`// BUG: Diagnostic contains: exact text`) only if the message differs
  between cases.
- **`replacement()` test**: Uses `BugCheckerRefactoringTestHelper` with
  `.doTest()`.
- **Extend existing tests**: Use a single `identification()` and
  `replacement()` method per test class, each with a single `A.java` file that
  declares one top-level class. Add new cases to these. Introduce additional
  methods or files only when required (e.g., to test different flag
  configurations or multi-file scenarios). Inline source as varargs strings.

### Testing multiple suggested fixes

<!-- check: skip -->

When a check provides multiple fix alternatives, use `.setFixChooser()` to
select which fix to test:

```java
BugCheckerRefactoringTestHelper.newInstance(MyCheck.class, getClass())
    .setFixChooser(SECOND)
    .addInputLines("A.java", ...)
    .addOutputLines("A.java", ...)
    .doTest();
```

### Testing flag-based configuration

<!-- check: skip -->

For `BugChecker`s that accept flags (see the `ErrorProneFlags` section above),
use `.setArgs()` to test behaviour under different flag values:

```java
@Test
void replacementWithCustomFlag() {
  BugCheckerRefactoringTestHelper.newInstance(MyCheck.class, getClass())
      .setArgs("-XepOpt:MyCheck:FlagName=value")
      .addInputLines("A.java", ...)
      .addOutputLines("A.java", ...)
      .doTest();
}
```

### Diagnostic matching with predicates

<!-- check: skip -->

For checks that produce multiple distinct messages, use `expectErrorMessage()`
with a key and a lambda predicate:

```java
CompilationTestHelper.newInstance(MyCheck.class, getClass())
    .expectErrorMessage("key1", m -> m.contains("Prefer X"))
    .expectErrorMessage("key2", m -> m.contains("Prefer Y"))
    .addSourceLines(
        "A.java",
        "class A {",
        "  // BUG: Diagnostic matches: key1",
        "  ...",
        "}")
    .doTest();
```

Note the `// BUG: Diagnostic matches: key1` syntax (instead of
`// BUG: Diagnostic contains:`).

### Test ordering and completeness

<!-- check: `identification()` test cases follow checker validation logic -->
<!-- check: `identification()` lists the negative cases of each checker validation step before its positive ones -->
<!-- check: Removing any single condition from the checker causes a test to fail -->
<!-- check: `replacement()` exercises each distinct way of rewriting code once -->

Order the `identification()` cases by the checker's validation logic, from
early exits to the final decision, so that a reviewer can walk through checker
and test in tandem. Within each step, list negative (non-flagged) cases before
positive (flagged) ones, and simple cases before complex ones. Code without a
`// BUG:` comment is implicitly a negative case.

The `identification()` test covers all supported code patterns and edge cases.
Each condition in the checker needs its own negative case: one that meets all
other conditions, so that removing this one makes the test fail. For example, a
checker that flags `Optional#get` invocations needs an `AtomicInteger#get`
invocation (only the type differs) and an `Optional#isPresent` invocation (only
the method name differs).

The `replacement()` test only verifies that fixes are correct and yield valid
code. Include each distinct way of rewriting code once, in the same order.

## Verification

To confirm that the checker compiles and produces the expected diagnostics,
run:

```sh
mvn test -pl error-prone-contrib -Dtest=MyCheckerTest -Dverification.skip
```

Replace the module (`-pl`) as needed for `error-prone-experimental` or
`error-prone-guidelines`.

## Reference: Matcher interfaces

Common `BugChecker.*Matcher` interfaces and their `matchXxx()` methods:

| Interface                     | Tree type              | Method                  |
| ----------------------------- | ---------------------- | ----------------------- |
| `AnnotationTreeMatcher`       | `AnnotationTree`       | `matchAnnotation`       |
| `ClassTreeMatcher`            | `ClassTree`            | `matchClass`            |
| `CompilationUnitTreeMatcher`  | `CompilationUnitTree`  | `matchCompilationUnit`  |
| `LambdaExpressionTreeMatcher` | `LambdaExpressionTree` | `matchLambdaExpression` |
| `MemberReferenceTreeMatcher`  | `MemberReferenceTree`  | `matchMemberReference`  |
| `MethodInvocationTreeMatcher` | `MethodInvocationTree` | `matchMethodInvocation` |
| `MethodTreeMatcher`           | `MethodTree`           | `matchMethod`           |
| `VariableTreeMatcher`         | `VariableTree`         | `matchVariable`         |

There are many more matcher interfaces; one for each Java AST node type.

## Reference: `error-prone-utils` utilities

The [`error-prone-utils`][error-prone-utils] module
(`tech.picnic.errorprone.utils`) provides these classes:

| Class                        | Use for                                                                  |
| ---------------------------- | ------------------------------------------------------------------------ |
| `AnnotationAttributeMatcher` | Matching configurable sets of annotation attributes                      |
| `ConflictDetection`          | Detecting conflicts that a fix would cause                               |
| `Documentation`              | The base URL of check documentation                                      |
| `Flags`                      | Reading list and set flag values                                         |
| `MethodMatcherFactory`       | Matching methods specified as signature strings                          |
| `MoreASTHelpers`             | AST helpers beyond `com.google.errorprone.util.ASTHelpers`               |
| `MoreJUnitMatchers`          | JUnit-specific matchers and helpers                                      |
| `MoreMatchers`               | Matchers beyond `com.google.errorprone.matchers.Matchers`                |
| `MoreTypePredicates`         | Type predicates beyond `com.google.errorprone.predicates.TypePredicates` |
| `MoreTypes`                  | Composing `Supplier<Type>`s that describe (generic) types                |
| `SourceCode`                 | Reading source code and building fixes from it                           |
| `ThirdPartyLibrary`          | Deciding whether a fix may use a library                                 |

## Avoid suggesting breaking changes in fixes

<!-- check: Suggested fixes do not introduce compilation errors -->

Suggested fixes must not introduce compilation errors. If a fix might break
compilation (e.g., renaming a public method, making a field `final`), either
restrict the check to `private` members only, flag the issue without suggesting
a fix, or introduce a flag to control behavior.

[bug-checker]: https://errorprone.info/docs/plugins
[documentation-java]:
  ../../error-prone-utils/src/main/java/tech/picnic/errorprone/utils/Documentation.java
[error-prone-criteria]: https://errorprone.info/docs/criteria
[error-prone-utils]:
  ../../error-prone-utils/src/main/java/tech/picnic/errorprone/utils
[is-instance-lambda-usage]:
  ../../error-prone-contrib/src/main/java/tech/picnic/errorprone/bugpatterns/IsInstanceLambdaUsage.java
[java-style]: java-style.instructions.md
[refaster-rule-or-bugchecker]:
  refaster-rules.instructions.md#refaster-rule-or-bugchecker
[testing]: testing.instructions.md
