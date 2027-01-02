package tech.picnic.errorprone.bugpatterns;

import com.google.errorprone.BugCheckerRefactoringTestHelper;
import com.google.errorprone.CompilationTestHelper;
import org.junit.jupiter.api.Test;

final class RedundantSpringRequiredAttributeTest {
  @Test
  void identification() {
    CompilationTestHelper.newInstance(RedundantSpringRequiredAttribute.class, getClass())
        .addSourceLines(
            "A.java",
            "import org.springframework.messaging.handler.annotation.Header;",
            "import org.springframework.web.bind.annotation.CookieValue;",
            "import org.springframework.web.bind.annotation.MatrixVariable;",
            "import org.springframework.web.bind.annotation.RequestHeader;",
            "import org.springframework.web.bind.annotation.RequestParam;",
            "import org.springframework.web.bind.annotation.ValueConstants;",
            "",
            "interface A {",
            "  void otherAnnotation(@OtherAnnotation(required = false, defaultValue = \"foo\") String param);",
            "",
            "  void defaultValueOnly(@RequestParam(defaultValue = \"foo\") String param);",
            "",
            "  void requiredOnly(@RequestParam(required = false) String param);",
            "",
            "  void defaultNone(",
            "      @RequestParam(required = false, defaultValue = ValueConstants.DEFAULT_NONE) String param);",
            "",
            "  void requiredAndDefaultValue(",
            "      // BUG: Diagnostic contains:",
            "      @CookieValue(required = false, defaultValue = \"foo\") String cookie,",
            "      // BUG: Diagnostic contains:",
            "      @Header(required = false, defaultValue = \"bar\") String messageHeader,",
            "      // BUG: Diagnostic contains:",
            "      @MatrixVariable(required = false, defaultValue = \"baz\") String matrix,",
            "      // BUG: Diagnostic contains:",
            "      @RequestHeader(required = false, defaultValue = \"qux\") String header,",
            "      // BUG: Diagnostic contains:",
            "      @RequestParam(required = false, defaultValue = \"quux\") String param,",
            "      // BUG: Diagnostic contains:",
            "      @RequestParam(required = true, defaultValue = \"corge\") String requiredParam);",
            "",
            "  @interface OtherAnnotation {",
            "    String defaultValue();",
            "",
            "    boolean required();",
            "  }",
            "}")
        .doTest();
  }

  @Test
  void replacement() {
    BugCheckerRefactoringTestHelper.newInstance(RedundantSpringRequiredAttribute.class, getClass())
        .addInputLines(
            "A.java",
            "import org.springframework.web.bind.annotation.CookieValue;",
            "import org.springframework.web.bind.annotation.RequestHeader;",
            "import org.springframework.web.bind.annotation.RequestParam;",
            "",
            "interface A {",
            "  void m(",
            "      @CookieValue(defaultValue = \"foo\", required = true, name = \"bar\") String first,",
            "      @RequestHeader(name = \"baz\", defaultValue = \"qux\", required = false) String middle,",
            "      @RequestParam(required = false, defaultValue = \"quux\") String last);",
            "}")
        .addOutputLines(
            "A.java",
            "import org.springframework.web.bind.annotation.CookieValue;",
            "import org.springframework.web.bind.annotation.RequestHeader;",
            "import org.springframework.web.bind.annotation.RequestParam;",
            "",
            "interface A {",
            "  void m(",
            "      @CookieValue(defaultValue = \"foo\", name = \"bar\") String first,",
            "      @RequestHeader(name = \"baz\", defaultValue = \"qux\") String middle,",
            "      @RequestParam(defaultValue = \"quux\") String last);",
            "}")
        .doTest();
  }
}
