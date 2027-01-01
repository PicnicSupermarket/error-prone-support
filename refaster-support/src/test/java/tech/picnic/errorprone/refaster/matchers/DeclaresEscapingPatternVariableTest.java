package tech.picnic.errorprone.refaster.matchers;

import static com.google.errorprone.BugPattern.SeverityLevel.ERROR;

import com.google.errorprone.BugPattern;
import com.google.errorprone.CompilationTestHelper;
import com.google.errorprone.bugpatterns.BugChecker;
import org.junit.jupiter.api.Test;

final class DeclaresEscapingPatternVariableTest {
  @Test
  void matches() {
    CompilationTestHelper.newInstance(MatcherTestChecker.class, getClass())
        .addSourceLines(
            "A.java",
            "class A {",
            "  record R(Object a, Object b) {}",
            "",
            "  boolean negative() {",
            "    Object o = \"\";",
            "    if (!(o instanceof String)) {",
            "      return false;",
            "    }",
            "    if (!(o instanceof String s)) {",
            "      return false;",
            "    }",
            "    return true;",
            "  }",
            "",
            "  boolean negativeWithinExpression() {",
            "    Object o = \"\";",
            "    return Boolean.valueOf(",
            "        // BUG: Diagnostic contains:",
            "        o instanceof String s //",
            "            && s.isEmpty());",
            "  }",
            "",
            "  String negativeDistinctVariables() {",
            "    Object o = \"\";",
            "    if (o instanceof String s) {",
            "      return \"\";",
            "    }",
            "    String s = \"\";",
            "    return s;",
            "  }",
            "",
            "  String positiveWithinStatement() {",
            "    Object o = \"\";",
            "    // BUG: Diagnostic contains:",
            "    if (o instanceof String s) {",
            "      return s;",
            "    }",
            "    return \"\";",
            "  }",
            "",
            "  String positiveAfterStatement() {",
            "    Object o = \"\";",
            "    // BUG: Diagnostic contains:",
            "    if (!(o instanceof String s)) {",
            "      return \"\";",
            "    }",
            "    return s;",
            "  }",
            "",
            "  Object positiveDeconstruction() {",
            "    Object o = \"\";",
            "    // BUG: Diagnostic contains:",
            "    if (!(o instanceof R(Object a, Object b))) {",
            "      return \"\";",
            "    }",
            "    return b;",
            "  }",
            "}")
        .doTest();
  }

  /** A {@link BugChecker} that simply delegates to {@link DeclaresEscapingPatternVariable}. */
  @BugPattern(
      summary = "Flags expressions matched by `DeclaresEscapingPatternVariable`",
      severity = ERROR)
  private static final class MatcherTestChecker extends AbstractMatcherTestChecker {
    private static final long serialVersionUID = 1L;

    private MatcherTestChecker() {
      super(new DeclaresEscapingPatternVariable());
    }
  }
}
