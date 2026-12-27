package tech.picnic.errorprone.bugpatterns;

import com.google.errorprone.BugCheckerRefactoringTestHelper;
import com.google.errorprone.CompilationTestHelper;
import org.junit.jupiter.api.Test;

final class ReactorTestResultIgnoredTest {
  @Test
  void identification() {
    CompilationTestHelper.newInstance(ReactorTestResultIgnored.class, getClass())
        .addSourceLines(
            "A.java",
            "import static org.assertj.core.api.Assertions.assertThatThrownBy;",
            "",
            "import java.util.function.Supplier;",
            "import reactor.core.publisher.Flux;",
            "import reactor.test.StepVerifier;",
            "import reactor.test.publisher.PublisherProbe;",
            "",
            "class A {",
            "  boolean wasSubscribed() {",
            "    return true;",
            "  }",
            "",
            "  void probe(PublisherProbe<Integer> probe) {",
            "    boolean wasSubscribed = probe.wasSubscribed();",
            "    Supplier<Boolean> supplier = () -> probe.wasSubscribed();",
            "    assertThatThrownBy(() -> probe.wasSubscribed());",
            "    wasSubscribed();",
            "    probe.subscribeCount();",
            "",
            "    // BUG: Diagnostic contains:",
            "    probe.wasCancelled();",
            "    // BUG: Diagnostic contains:",
            "    probe.wasRequested();",
            "    // BUG: Diagnostic contains:",
            "    probe.wasSubscribed();",
            "    // BUG: Diagnostic contains:",
            "    Runnable runnable = () -> probe.wasSubscribed();",
            "  }",
            "",
            "  void verifier(",
            "      Flux<Integer> flux, StepVerifier.Step<Integer> step, StepVerifier verifier) {",
            "    StepVerifier.create(flux).verifyComplete();",
            "    StepVerifier.create(flux).expectComplete().verify();",
            "    StepVerifier.create(flux).expectComplete().verifyThenAssertThat().hasNotDroppedErrors();",
            "    step.expectNext(1).expectNext(2);",
            "    step.expectComplete();",
            "    verifier.log();",
            "",
            "    // BUG: Diagnostic contains:",
            "    StepVerifier.create(flux);",
            "    // BUG: Diagnostic contains:",
            "    StepVerifier.create(flux).expectNext(1);",
            "    // BUG: Diagnostic contains:",
            "    StepVerifier.create(flux).expectComplete();",
            "    // BUG: Diagnostic contains:",
            "    StepVerifier.create(flux).expectComplete().verifyLater();",
            "    // BUG: Diagnostic contains:",
            "    flux.as(StepVerifier::create).expectNext(1);",
            "  }",
            "}")
        .doTest();
  }

  @Test
  void replacement() {
    BugCheckerRefactoringTestHelper.newInstance(ReactorTestResultIgnored.class, getClass())
        .addInputLines(
            "A.java",
            "import reactor.core.publisher.Flux;",
            "import reactor.test.StepVerifier;",
            "import reactor.test.publisher.PublisherProbe;",
            "",
            "class A {",
            "  void m(Flux<Integer> flux, PublisherProbe<Integer> probe) {",
            "    probe.wasSubscribed();",
            "    StepVerifier.create(flux).expectNext(1);",
            "    StepVerifier.create(flux).expectNext(2).expectComplete();",
            "  }",
            "}")
        .addOutputLines(
            "A.java",
            "import reactor.core.publisher.Flux;",
            "import reactor.test.StepVerifier;",
            "import reactor.test.publisher.PublisherProbe;",
            "",
            "class A {",
            "  void m(Flux<Integer> flux, PublisherProbe<Integer> probe) {",
            "    probe.assertWasSubscribed();",
            "    StepVerifier.create(flux).expectNext(1).verifyComplete();",
            "    StepVerifier.create(flux).expectNext(2).expectComplete().verify();",
            "  }",
            "}")
        .doTest();
  }
}
