package tech.picnic.errorprone.bugpatterns;

import com.google.errorprone.BugCheckerRefactoringTestHelper;
import com.google.errorprone.CompilationTestHelper;
import org.junit.jupiter.api.Test;

final class EmptyMethodTest {
  @Test
  void identification() {
    CompilationTestHelper.newInstance(EmptyMethod.class, getClass())
        .addSourceLines(
            "A.java",
            "class A {",
            "  Object m1() {",
            "    return null;",
            "  }",
            "",
            "  void m2() {",
            "    System.out.println(42);",
            "  }",
            "",
            "  void m3() {}",
            "",
            "  // BUG: Diagnostic contains:",
            "  static void m4() {}",
            "",
            "  // BUG: Diagnostic contains:",
            "  private void m5() {}",
            "",
            "  void m6() {",
            "    m5();",
            "  }",
            "",
            "  interface F {",
            "    void fun();",
            "  }",
            "",
            "  final class MyTestClass {",
            "    void helperMethod() {}",
            "  }",
            "}")
        .addSourceLines(
            "B.java",
            "import java.io.ObjectOutputStream;",
            "import java.io.Serializable;",
            "import org.aspectj.lang.annotation.Pointcut;",
            "",
            "final class B implements A.F, Serializable {",
            "  @Override",
            "  public void fun() {}",
            "",
            "  // BUG: Diagnostic contains:",
            "  void m3() {}",
            "",
            "  /** Javadoc. */",
            "  // BUG: Diagnostic contains:",
            "  void m4() {}",
            "",
            "  void m5() {",
            "    // Single-line comment.",
            "  }",
            "",
            "  void m6() {",
            "    /* Multi-line comment. */",
            "  }",
            "",
            "  @Pointcut",
            "  void m7() {}",
            "",
            "  private void writeObject(ObjectOutputStream out) {}",
            "}")
        .doTest();
  }

  @Test
  void replacement() {
    BugCheckerRefactoringTestHelper.newInstance(EmptyMethod.class, getClass())
        .addInputLines(
            "A.java",
            "final class A {",
            "  void nonPrivateMethod() {}",
            "",
            "  private void instanceMethod() {}",
            "",
            "  private static void staticMethod() {}",
            "",
            "  private static void staticMethodWithComment() {",
            "    /* Foo. */",
            "  }",
            "",
            "  private void invokedMethod() {}",
            "",
            "  private void invokedMethod(String s) {}",
            "",
            "  @SuppressWarnings(\"unused\")",
            "  private void annotatedMethod() {}",
            "",
            "  private void referencedMethod() {}",
            "",
            "  Runnable m() {",
            "    invokedMethod();",
            "    new Nested().nestedMethod();",
            "    return this::referencedMethod;",
            "  }",
            "",
            "  static class Nested {",
            "    private void nestedMethod() {}",
            "  }",
            "}")
        .addOutputLines(
            "A.java",
            "final class A {",
            "  void nonPrivateMethod() {}",
            "",
            "  private static void staticMethodWithComment() {",
            "    /* Foo. */",
            "  }",
            "",
            "  private void invokedMethod() {}",
            "",
            "  @SuppressWarnings(\"unused\")",
            "  private void annotatedMethod() {}",
            "",
            "  private void referencedMethod() {}",
            "",
            "  Runnable m() {",
            "    invokedMethod();",
            "    new Nested().nestedMethod();",
            "    return this::referencedMethod;",
            "  }",
            "",
            "  static class Nested {",
            "    private void nestedMethod() {}",
            "  }",
            "}")
        .doTest();
  }
}
