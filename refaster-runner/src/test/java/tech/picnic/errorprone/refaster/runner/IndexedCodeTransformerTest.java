package tech.picnic.errorprone.refaster.runner;

import static com.google.common.collect.MoreCollectors.onlyElement;
import static com.google.errorprone.BugPattern.SeverityLevel.WARNING;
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
import com.google.errorprone.util.ASTHelpers;
import com.sun.source.tree.CompilationUnitTree;
import com.sun.source.tree.Tree;
import com.sun.source.util.TreePath;
import com.sun.tools.javac.util.Context;
import java.lang.annotation.Annotation;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import tech.picnic.errorprone.refaster.AnnotatedCompositeCodeTransformer;

final class IndexedCodeTransformerTest {
  @Test
  void apply() {
    CompilationTestHelper.newInstance(TestChecker.class, getClass())
        .addSourceLines(
            "A.java",
            "class A {",
            "  // BUG: Diagnostic contains: [3, SUGGESTION, StringOfSizeOneRule, 103, 134]",
            "  boolean b1 = \"foo\".toCharArray().length == 1;",
            "",
            "  // BUG: Diagnostic contains: [0, WARNING, FooRules.StringOfSizeNonZeroRule, 407, 441]",
            "  // [1, WARNING, tech.picnic.errorprone.refaster.runner.FooRules.StringOfSizeZeroRule, 409, 440]",
            "  // [2, SUGGESTION, FooRules.StringOfSizeZeroVerboseRule, 409, 440]",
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
   *
   * <p>Matches are reported as warnings, as {@code javac} reports at most one error per position.
   */
  @BugPattern(summary = "Reports `IndexedCodeTransformer` matches", severity = WARNING)
  private static final class TestChecker extends BugChecker implements CompilationUnitTreeMatcher {
    private static final long serialVersionUID = 1L;

    @Override
    public Description matchCompilationUnit(CompilationUnitTree tree, VisitorState state) {
      List<Description> matches = new ArrayList<>();
      IndexedCodeTransformer.create(
              ImmutableList.of(
                  annotatedComposite(
                      "FooRules",
                      CompositeCodeTransformer.compose(
                          annotatedComposite(
                              FooRules.class.getPackageName(),
                              new OpaqueCodeTransformer(rule("StringOfSizeOneRule"))))),
                  CompositeCodeTransformer.compose(rule("StringOfSizeZeroRule")),
                  annotatedComposite(
                      FooRules.class.getPackageName(),
                      rule("StringOfSizeZeroVerboseRule"),
                      rule("StringOfSizeNonZeroRule"))))
          .apply(state.getPath(), state.context, matches::add);

      for (int i = 0; i < matches.size(); i++) {
        Description match = matches.get(i);
        Tree matchedTree = match.position.getTree();
        state.reportMatch(
            buildDescription(matchedTree)
                .setMessage(
                    ImmutableList.of(
                            i,
                            match.severity(),
                            match.checkName,
                            ASTHelpers.getStartPosition(matchedTree),
                            state.getEndPosition(matchedTree))
                        .toString())
                .build());
      }

      return Description.NO_MATCH;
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
