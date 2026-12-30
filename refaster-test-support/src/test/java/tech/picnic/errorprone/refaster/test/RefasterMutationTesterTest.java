package tech.picnic.errorprone.refaster.test;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.google.errorprone.CompilationTestHelper;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

final class RefasterMutationTesterTest {
  @Test
  void identification() {
    CompilationTestHelper.newInstance(RefasterMutationTester.class, getClass())
        .addSourceLines(
            "FooRules.java",
            "import com.google.errorprone.matchers.CompileTimeConstantExpressionMatcher;",
            "import com.google.errorprone.refaster.Refaster;",
            "import com.google.errorprone.refaster.annotation.AfterTemplate;",
            "import com.google.errorprone.refaster.annotation.BeforeTemplate;",
            "import com.google.errorprone.refaster.annotation.Matches;",
            "import com.google.errorprone.refaster.annotation.NotMatches;",
            "import java.util.function.Supplier;",
            "import org.jspecify.annotations.Nullable;",
            "",
            "final class FooRules {",
            "  static final class Untested {",
            "    @BeforeTemplate",
            "    boolean before(String s) {",
            "      return Refaster.anyOf(s.length() == 0, s.length() < 1);",
            "    }",
            "  }",
            "",
            "  static final class BeforeTemplates {",
            "    @BeforeTemplate",
            "    boolean before(@Nullable String s) {",
            "      return \"\".equals(s);",
            "    }",
            "",
            "    @BeforeTemplate",
            "    boolean before2(String s) {",
            "      return s.equalsIgnoreCase(\"\");",
            "    }",
            "",
            "    @BeforeTemplate",
            "    // BUG: Diagnostic contains:",
            "    boolean before3(String s) {",
            "      return Refaster.anyOf(s.contentEquals(\"\"), \"\".contentEquals(s));",
            "    }",
            "",
            "    @BeforeTemplate",
            "    @SuppressWarnings(\"RefasterMutationTester\")",
            "    boolean before4(String s) {",
            "      return s.compareTo(\"\") == 0;",
            "    }",
            "",
            "    @AfterTemplate",
            "    boolean after(String s) {",
            "      return s.isEmpty();",
            "    }",
            "  }",
            "",
            "  static final class AnyOf {",
            "    @BeforeTemplate",
            "    String before(int i) {",
            "      return Refaster.anyOf(",
            "          Integer.toString(i),",
            "          // BUG: Diagnostic contains:",
            "          Refaster.anyOf(Integer.toString(i), Integer.toString(i, 10)).trim(),",
            "          Refaster.anyOf(Integer.toString(i), Integer.toString(i, 10))",
            "              // BUG: Diagnostic contains:",
            "              .strip());",
            "    }",
            "",
            "    @AfterTemplate",
            "    String after(int i) {",
            "      return String.valueOf(i);",
            "    }",
            "  }",
            "",
            "  static final class InterchangeableAnyOfArguments {",
            "    @BeforeTemplate",
            "    int before(int a, int b) {",
            "      return Refaster.anyOf(",
            "          a <= b ? a : b,",
            "          // BUG: Diagnostic contains:",
            "          a > b ? b : a);",
            "    }",
            "",
            "    @AfterTemplate",
            "    int after(int a, int b) {",
            "      return Math.min(a, b);",
            "    }",
            "  }",
            "",
            "  static final class AnonymousClass {",
            "    @BeforeTemplate",
            "    Supplier<String> before(int i) {",
            "      return new Supplier<String>() {",
            "        @Override",
            "        public String get() {",
            "          return Refaster.anyOf(",
            "              Integer.toString(i),",
            "              // BUG: Diagnostic contains:",
            "              String.valueOf(i));",
            "        }",
            "      };",
            "    }",
            "",
            "    @AfterTemplate",
            "    Supplier<String> after(int i) {",
            "      return () -> Integer.toString(i);",
            "    }",
            "  }",
            "",
            "  static final class LocalVariable {",
            "    @BeforeTemplate",
            "    void before(StringBuilder builder, int i) {",
            "      // BUG: Diagnostic contains:",
            "      String s = Refaster.anyOf(Integer.toString(i), String.valueOf(i));",
            "      builder.append(s);",
            "    }",
            "",
            "    @AfterTemplate",
            "    void after(StringBuilder builder, int i) {",
            "      builder.append(i);",
            "    }",
            "  }",
            "",
            "  static final class Constraints {",
            "    @BeforeTemplate",
            "    boolean before(",
            "        @NotMatches(CompileTimeConstantExpressionMatcher.class) String s,",
            "        // BUG: Diagnostic contains:",
            "        @Matches(CompileTimeConstantExpressionMatcher.class) String prefix) {",
            "      return s.indexOf(prefix) == 0;",
            "    }",
            "",
            "    @BeforeTemplate",
            "    boolean before2(",
            "        // BUG: Diagnostic contains:",
            "        @NotMatches(CompileTimeConstantExpressionMatcher.class) String s,",
            "        @Matches(CompileTimeConstantExpressionMatcher.class) String prefix) {",
            "      return s.lastIndexOf(prefix, 0) == 0;",
            "    }",
            "",
            "    @AfterTemplate",
            "    boolean after(String s, String prefix) {",
            "      return s.startsWith(prefix);",
            "    }",
            "  }",
            "}")
        .addSourceLines(
            "FooRulesTest.java",
            "import com.google.common.collect.ImmutableSet;",
            "import java.util.function.Supplier;",
            "",
            "final class FooRulesTest {",
            "  ImmutableSet<Boolean> testBeforeTemplates() {",
            "    return ImmutableSet.of(\"\".equals(\"foo\"), \"bar\".equalsIgnoreCase(\"\"));",
            "  }",
            "",
            "  ImmutableSet<String> testAnyOf() {",
            "    return ImmutableSet.of(Integer.toString(1), Integer.toString(2).trim());",
            "  }",
            "",
            "  ImmutableSet<Integer> testInterchangeableAnyOfArguments() {",
            "    return ImmutableSet.of(1 <= 2 ? 1 : 2, 3 > 4 ? 4 : 3);",
            "  }",
            "",
            "  Supplier<String> testAnonymousClass() {",
            "    return new Supplier<String>() {",
            "      @Override",
            "      public String get() {",
            "        return Integer.toString(1);",
            "      }",
            "    };",
            "  }",
            "",
            "  void testLocalVariable() {",
            "    String s = Integer.toString(1);",
            "    new StringBuilder().append(s);",
            "  }",
            "",
            "  ImmutableSet<Boolean> testConstraints() {",
            "    return ImmutableSet.of(",
            "        toString().indexOf(\"foo\") == 0,",
            "        \"bar\".indexOf(\"baz\") == 0,",
            "        toString().lastIndexOf(\"qux\", 0) == 0,",
            "        toString().lastIndexOf(toString(), 0) == 0);",
            "  }",
            "}")
        .doTest();
  }

  @Test
  void validate(@TempDir Path directory) throws IOException {
    Path source =
        Files.writeString(
            directory.resolve("ValidRules.java"),
            """
            package tech.picnic.errorprone.refaster.test;

            import com.google.errorprone.refaster.Refaster;
            import com.google.errorprone.refaster.annotation.BeforeTemplate;

            final class ValidRules {
              static final class StringIsEmpty2 {
                @BeforeTemplate
                boolean before(String str) {
                  return Refaster.anyOf(str.toCharArray().length == 0, str.length() == 0);
                }
              }
            }
            """);

    assertThatThrownBy(() -> RefasterMutationTester.validate(ValidRules.class, source))
        .isInstanceOf(AssertionError.class)
        .hasMessageContaining("[RefasterMutationTester]");
  }
}
