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
            "import reactor.core.publisher.Flux;",
            "import reactor.test.StepVerifier;",
            "import reactor.test.publisher.PublisherProbe;",
            "",
            "class A {",
            "  boolean wasSubscribed() {",
            "    return true;",
            "  }",
            "",
            "  boolean verifyLater() {",
            "    return true;",
            "  }",
            "",
            "  StepVerifier.Step<Integer> addStep(StepVerifier.Step<Integer> step) {",
            "    return step.expectNext(1);",
            "  }",
            "",
            "  void probe() {",
            "    PublisherProbe<Integer> probe = PublisherProbe.empty();",
            "    boolean wasSubscribed = probe.wasSubscribed();",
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
            "  void verifier() {",
            "    Flux<Integer> flux = Flux.empty();",
            "    StepVerifier.Step<Integer> step = StepVerifier.create(flux);",
            "    StepVerifier verifier = StepVerifier.create(flux).expectComplete();",
            "    verifyLater();",
            "",
            "    // BUG: Diagnostic contains:",
            "    verifier.verifyLater();",
            "",
            "    StepVerifier.create(flux).verifyComplete();",
            "    StepVerifier.create(flux).expectComplete().verifyThenAssertThat().hasNotDroppedErrors();",
            "    step.expectNext(1).expectNext(2);",
            "    step.expectComplete();",
            "    verifier.log();",
            "    addStep(step);",
            "",
            "    // BUG: Diagnostic contains:",
            "    StepVerifier.create(flux).expectNext(1);",
            "    // BUG: Diagnostic contains:",
            "    StepVerifier.create(flux).expectComplete();",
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
            "  void m() {",
            "    Flux<Integer> flux = Flux.empty();",
            "    PublisherProbe<Integer> probe = PublisherProbe.empty();",
            "    probe.wasSubscribed();",
            "    StepVerifier.create(flux).expectNext(1).expectComplete().verifyLater();",
            "    StepVerifier.create(flux).expectNext(2);",
            "    StepVerifier.create(flux).expectNext(3).expectComplete();",
            "  }",
            "}")
        .addOutputLines(
            "A.java",
            "import reactor.core.publisher.Flux;",
            "import reactor.test.StepVerifier;",
            "import reactor.test.publisher.PublisherProbe;",
            "",
            "class A {",
            "  void m() {",
            "    Flux<Integer> flux = Flux.empty();",
            "    PublisherProbe<Integer> probe = PublisherProbe.empty();",
            "    probe.assertWasSubscribed();",
            "    StepVerifier.create(flux).expectNext(1).expectComplete().verifyLater();",
            "    StepVerifier.create(flux).expectNext(2).verifyComplete();",
            "    StepVerifier.create(flux).expectNext(3).expectComplete().verify();",
            "  }",
            "}")
        .doTest();
  }
}
