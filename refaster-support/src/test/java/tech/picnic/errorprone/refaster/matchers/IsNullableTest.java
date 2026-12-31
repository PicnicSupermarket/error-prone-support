package tech.picnic.errorprone.refaster.matchers;

import static com.google.errorprone.BugPattern.SeverityLevel.ERROR;

import com.google.errorprone.BugPattern;
import com.google.errorprone.CompilationTestHelper;
import com.google.errorprone.bugpatterns.BugChecker;
import org.junit.jupiter.api.Test;

final class IsNullableTest {
  @Test
  void matches() {
    CompilationTestHelper.newInstance(MatcherTestChecker.class, getClass())
        .addSourceLines(
            "A.java",
            "import static java.util.Objects.requireNonNull;",
            "",
            "import java.util.function.Supplier;",
            "import org.jspecify.annotations.Nullable;",
            "",
            "class A {",
            "  @Nullable String nullableField;",
            "  String field = \"foo\";",
            "  // BUG: Diagnostic contains:",
            "  @Nullable String initializedField = null;",
            "",
            "  @Nullable String nullableMethod() {",
            "    // BUG: Diagnostic contains:",
            "    return null;",
            "  }",
            "",
            "  String negative1() {",
            "    return \"foo\";",
            "  }",
            "",
            "  int negative2() {",
            "    return 1;",
            "  }",
            "",
            "  A negative3() {",
            "    return this;",
            "  }",
            "",
            "  String negative4(String unannotated) {",
            "    return unannotated;",
            "  }",
            "",
            "  String negative5() {",
            "    return field;",
            "  }",
            "",
            "  String negative6() {",
            "    return negative1();",
            "  }",
            "",
            "  String negative7(@Nullable String nullable) {",
            "    // BUG: Diagnostic contains:",
            "    if (nullable == null) {",
            "      return \"foo\";",
            "    }",
            "    return nullable;",
            "  }",
            "",
            "  Supplier<String> negative8(@Nullable String nullable) {",
            "    return () -> {",
            "      return \"foo\" + nullable;",
            "    };",
            "  }",
            "",
            "  @Nullable String negative9(@Nullable String[] nullableElements) {",
            "    return nullableElements[0];",
            "  }",
            "",
            "  String positive1(@Nullable String nullable) {",
            "    // BUG: Diagnostic contains:",
            "    return nullable;",
            "  }",
            "",
            "  String positive2() {",
            "    // BUG: Diagnostic contains:",
            "    return nullableField;",
            "  }",
            "",
            "  String positive3() {",
            "    // BUG: Diagnostic contains:",
            "    return nullableMethod();",
            "  }",
            "",
            "  Object positive4() {",
            "    // BUG: Diagnostic contains:",
            "    return (Object) null;",
            "  }",
            "",
            "  String positive5(boolean condition, @Nullable String nullable) {",
            "    // BUG: Diagnostic contains:",
            "    return condition ? \"foo\" : nullable;",
            "  }",
            "",
            "  String positive6() {",
            "    // BUG: Diagnostic contains:",
            "    String local = null;",
            "    // BUG: Diagnostic contains:",
            "    return local;",
            "  }",
            "",
            "  String positive7(int value) {",
            "    // BUG: Diagnostic contains:",
            "    return switch (value) {",
            "      case 1 -> \"foo\";",
            "      default -> \"bar\";",
            "    };",
            "  }",
            "",
            "  String positive8(@Nullable String nullable) {",
            "    // BUG: Diagnostic contains:",
            "    return requireNonNull(nullable);",
            "  }",
            "}")
        .doTest();
  }

  /** A {@link BugChecker} that simply delegates to {@link IsNullable}. */
  @BugPattern(summary = "Flags expressions matched by `IsNullable`", severity = ERROR)
  private static final class MatcherTestChecker extends AbstractMatcherTestChecker {
    private static final long serialVersionUID = 1L;

    private MatcherTestChecker() {
      super(new IsNullable());
    }
  }
}
