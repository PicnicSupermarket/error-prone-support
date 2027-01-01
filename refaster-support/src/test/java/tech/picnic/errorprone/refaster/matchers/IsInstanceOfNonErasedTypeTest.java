package tech.picnic.errorprone.refaster.matchers;

import static com.google.errorprone.BugPattern.SeverityLevel.ERROR;

import com.google.errorprone.BugPattern;
import com.google.errorprone.CompilationTestHelper;
import com.google.errorprone.bugpatterns.BugChecker;
import org.junit.jupiter.api.Test;

final class IsInstanceOfNonErasedTypeTest {
  @Test
  void matches() {
    CompilationTestHelper.newInstance(MatcherTestChecker.class, getClass())
        .addSourceLines(
            "A.java",
            "import java.util.List;",
            "import java.util.Map;",
            "import org.jspecify.annotations.Nullable;",
            "",
            "class A<T> {",
            "  class Inner {}",
            "",
            "  Object negative1() {",
            "    Object o = \"\";",
            "    return o;",
            "  }",
            "",
            "  boolean negative2() {",
            "    Object o = \"\";",
            "    return o instanceof String;",
            "  }",
            "",
            "  boolean negative3() {",
            "    Object o = \"\";",
            "    return o instanceof Map.Entry;",
            "  }",
            "",
            "  boolean negative4() {",
            "    Object o = \"\";",
            "    return o instanceof String[];",
            "  }",
            "",
            "  boolean negative5() {",
            "    Object o = \"\";",
            "    return o instanceof int[];",
            "  }",
            "",
            "  boolean negative6() {",
            "    Inner o = new Inner();",
            "    return o instanceof Inner;",
            "  }",
            "",
            "  boolean negative7() {",
            "    Object o = \"\";",
            "    return o instanceof String s && s.isEmpty();",
            "  }",
            "",
            "  boolean negative8() {",
            "    T t = null;",
            "    return t instanceof String;",
            "  }",
            "",
            "  boolean positive1() {",
            "    Object o = \"\";",
            "    // BUG: Diagnostic contains:",
            "    return o instanceof List<?>;",
            "  }",
            "",
            "  boolean positive2() {",
            "    Object o = \"\";",
            "    // BUG: Diagnostic contains:",
            "    return o instanceof Map.Entry<?, ?>;",
            "  }",
            "",
            "  boolean positive3() {",
            "    Object o = \"\";",
            "    // BUG: Diagnostic contains:",
            "    return o instanceof A<?>.Inner;",
            "  }",
            "",
            "  boolean positive4() {",
            "    Object o = \"\";",
            "    // BUG: Diagnostic contains:",
            "    return o instanceof List<?>[];",
            "  }",
            "",
            "  boolean positive5() {",
            "    Object o = \"\";",
            "    // BUG: Diagnostic contains:",
            "    return o instanceof @Nullable String;",
            "  }",
            "",
            "  boolean positive6() {",
            "    Object o = \"\";",
            "    // BUG: Diagnostic contains:",
            "    return o instanceof @Nullable String[];",
            "  }",
            "",
            "  boolean positive7() {",
            "    Object o = \"\";",
            "    // BUG: Diagnostic contains:",
            "    return o instanceof String @Nullable [];",
            "  }",
            "",
            "  boolean positive8() {",
            "    T t = null;",
            "    // BUG: Diagnostic contains:",
            "    return t instanceof T;",
            "  }",
            "",
            "  boolean positive9() {",
            "    T[] ts = null;",
            "    // BUG: Diagnostic contains:",
            "    return ts instanceof T[];",
            "  }",
            "",
            "  boolean positive10() {",
            "    Object o = \"\";",
            "    // BUG: Diagnostic contains:",
            "    return (o) instanceof List<?>;",
            "  }",
            "}")
        .doTest();
  }

  /** A {@link BugChecker} that simply delegates to {@link IsInstanceOfNonErasedType}. */
  @BugPattern(
      summary = "Flags expressions matched by `IsInstanceOfNonErasedType`",
      severity = ERROR)
  private static final class MatcherTestChecker extends AbstractMatcherTestChecker {
    private static final long serialVersionUID = 1L;

    private MatcherTestChecker() {
      super(new IsInstanceOfNonErasedType());
    }
  }
}
