package tech.picnic.errorprone.refaster.runner;

import static com.google.common.collect.MoreCollectors.onlyElement;
import static com.google.errorprone.BugPattern.SeverityLevel.ERROR;
import static org.assertj.core.api.Assertions.assertThat;

import com.google.common.collect.ImmutableClassToInstanceMap;
import com.google.common.collect.ImmutableList;
import com.google.errorprone.BugPattern;
import com.google.errorprone.CodeTransformer;
import com.google.errorprone.CompilationTestHelper;
import com.google.errorprone.CompositeCodeTransformer;
import com.google.errorprone.DescriptionListener;
import com.google.errorprone.VisitorState;
import com.google.errorprone.bugpatterns.BugChecker;
import com.google.errorprone.bugpatterns.BugChecker.CompilationUnitTreeMatcher;
import com.google.errorprone.matchers.Description;
import com.sun.source.tree.CompilationUnitTree;
import com.sun.source.util.TreePath;
import com.sun.tools.javac.util.Context;
import java.lang.annotation.Annotation;
import java.util.StringJoiner;
import org.junit.jupiter.api.Test;
import tech.picnic.errorprone.refaster.AnnotatedCompositeCodeTransformer;

final class IndexedCodeTransformerTest {
  @Test
  void apply() {
    CompilationTestHelper.newInstance(TestChecker.class, getClass())
        .expectErrorMessage(
            "Matches",
            message ->
                message.contains(
                    String.join(
                        ", ",
                        "WARNING: FooRules.StringOfSizeNonZeroRule",
                        "WARNING: tech.picnic.errorprone.refaster.runner.FooRules.StringOfSizeZeroVerboseRule",
                        "SUGGESTION: FooRules.StringOfSizeZeroRule",
                        "SUGGESTION: StringOfSizeOneRule")))
        .addSourceLines(
            "A.java",
            "// BUG: Diagnostic matches: Matches",
            "class A {",
            "  boolean b1 = \"foo\".toCharArray().length == 1;",
            "  boolean b2 = !(\"bar\".toCharArray().length == 0);",
            "}")
        .doTest();
  }

  @Test
  void annotations() {
    assertThat(IndexedCodeTransformer.create(ImmutableList.of()).annotations()).isEmpty();
  }

  /**
   * A {@link BugChecker} that reports the matches of an {@link IndexedCodeTransformer} that wraps
   * Refaster rules in various ways, one of which prevents indexing.
   */
  @BugPattern(summary = "Reports `IndexedCodeTransformer` matches", severity = ERROR)
  private static final class TestChecker extends BugChecker implements CompilationUnitTreeMatcher {
    private static final long serialVersionUID = 1L;

    @Override
    public Description matchCompilationUnit(CompilationUnitTree tree, VisitorState state) {
      StringJoiner matches = new StringJoiner(", ");
      IndexedCodeTransformer.create(
              ImmutableList.of(
                  annotatedComposite(
                      "FooRules",
                      CompositeCodeTransformer.compose(
                          annotatedComposite(
                              FooRules.class.getPackageName(),
                              new OpaqueCodeTransformer(rule("StringOfSizeOneRule"))))),
                  CompositeCodeTransformer.compose(rule("StringOfSizeZeroVerboseRule")),
                  annotatedComposite(
                      FooRules.class.getPackageName(),
                      rule("StringOfSizeZeroRule"),
                      rule("StringOfSizeNonZeroRule"))))
          .apply(
              state.getPath(), state.context, d -> matches.add(d.severity() + ": " + d.checkName));
      return buildDescription(tree.getTypeDecls().getFirst())
          .setMessage(matches.toString())
          .build();
    }

    private static CodeTransformer annotatedComposite(
        String packageName, CodeTransformer... transformers) {
      return new AnnotatedCompositeCodeTransformer(
          packageName, ImmutableList.copyOf(transformers), ImmutableClassToInstanceMap.of());
    }

    private static CodeTransformer rule(String name) {
      return CodeTransformers.getAllCodeTransformers().get("FooRules$" + name).stream()
          .map(AnnotatedCompositeCodeTransformer.class::cast)
          .flatMap(composite -> composite.transformers().stream())
          .collect(onlyElement());
    }
  }

  /** A {@link CodeTransformer} that hides that it wraps a Refaster rule. */
  private record OpaqueCodeTransformer(CodeTransformer delegate) implements CodeTransformer {
    @Override
    public void apply(TreePath path, Context context, DescriptionListener listener) {
      delegate.apply(path, context, listener);
    }

    @Override
    public ImmutableClassToInstanceMap<Annotation> annotations() {
      return ImmutableClassToInstanceMap.of();
    }
  }
}
