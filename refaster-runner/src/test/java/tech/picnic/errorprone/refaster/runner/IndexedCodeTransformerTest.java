package tech.picnic.errorprone.refaster.runner;

import static com.google.common.collect.ImmutableList.toImmutableList;
import static com.google.errorprone.BugPattern.SeverityLevel.ERROR;
import static org.assertj.core.api.Assertions.assertThat;

import com.google.common.collect.ImmutableList;
import com.google.errorprone.BugPattern;
import com.google.errorprone.BugPattern.SeverityLevel;
import com.google.errorprone.CodeTransformer;
import com.google.errorprone.CompilationTestHelper;
import com.google.errorprone.CompositeCodeTransformer;
import com.google.errorprone.VisitorState;
import com.google.errorprone.bugpatterns.BugChecker;
import com.google.errorprone.bugpatterns.BugChecker.CompilationUnitTreeMatcher;
import com.google.errorprone.matchers.Description;
import com.sun.source.tree.CompilationUnitTree;
import java.util.ArrayList;
import java.util.List;
import java.util.function.UnaryOperator;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import tech.picnic.errorprone.refaster.AnnotatedCompositeCodeTransformer;

final class IndexedCodeTransformerTest {
  @Test
  void apply() {
    CompilationTestHelper.newInstance(MatchReporter.class, getClass())
        .addSourceLines(
            "A.java",
            "// BUG: Diagnostic contains: Found 6 matches",
            "class A {",
            "  boolean b1 = \"foo\".toCharArray().length == 3;",
            "",
            "  void m() {",
            "    boolean b2 = \"bar\".toCharArray().length == 2;",
            "    boolean b3 = \"baz\".toCharArray().length == 1;",
            "    boolean b4 = !(\"qux\".toCharArray().length == 0);",
            "  }",
            "}")
        .doTest();
  }

  @Test
  void annotations() {
    assertThat(IndexedCodeTransformer.create(ImmutableList.of()).annotations()).isEmpty();
  }

  /**
   * A {@link BugChecker} that reports the number of Refaster rule matches, after verifying that
   * {@link IndexedCodeTransformer} reports the same matches as the {@link CodeTransformer}s it
   * wraps, in the same order.
   */
  @BugPattern(summary = "Reports the number of Refaster rule matches", severity = ERROR)
  public static final class MatchReporter extends BugChecker implements CompilationUnitTreeMatcher {
    private static final long serialVersionUID = 1L;

    @Override
    public Description matchCompilationUnit(CompilationUnitTree tree, VisitorState state) {
      ImmutableList<CodeTransformer> transformers =
          CodeTransformers.getAllCodeTransformers().values().asList();
      ImmutableList<Match> matches =
          collectMatches(CompositeCodeTransformer.compose(transformers), state);

      assertThat(collectMatches(IndexedCodeTransformer.create(transformers), state))
          .containsExactlyElementsOf(matches);
      for (int i = 0; i < transformers.size(); i++) {
        assertThat(
                collectMatches(
                    replaceAndIndex(transformers, i, MatchReporter::wrapInComposite), state))
            .containsExactlyElementsOf(matches);
        assertThat(
                collectMatches(
                    replaceAndIndex(transformers, i, MatchReporter::addNonRefasterRule), state))
            .containsExactlyElementsOf(matches);
      }

      return buildDescription(tree.getTypeDecls().getFirst())
          .setMessage("Found %s matches", matches.size())
          .build();
    }

    private static CodeTransformer replaceAndIndex(
        ImmutableList<CodeTransformer> transformers,
        int position,
        UnaryOperator<CodeTransformer> replacement) {
      List<CodeTransformer> result = new ArrayList<>(transformers);
      result.set(position, replacement.apply(result.get(position)));
      return IndexedCodeTransformer.create(ImmutableList.copyOf(result));
    }

    private static CodeTransformer wrapInComposite(CodeTransformer transformer) {
      return CompositeCodeTransformer.compose(transformer);
    }

    private static CodeTransformer addNonRefasterRule(CodeTransformer transformer) {
      AnnotatedCompositeCodeTransformer composite = (AnnotatedCompositeCodeTransformer) transformer;
      return new AnnotatedCompositeCodeTransformer(
          composite.packageName(),
          ImmutableList.<CodeTransformer>builder()
              .addAll(composite.transformers())
              .add(CompositeCodeTransformer.compose())
              .build(),
          composite.annotations());
    }

    private static ImmutableList<Match> collectMatches(
        CodeTransformer transformer, VisitorState state) {
      ImmutableList.Builder<Description> descriptions = ImmutableList.builder();
      transformer.apply(state.getPath(), state.context, descriptions::add);
      return descriptions.build().stream()
          .map(d ->
              new Match(d.position.getStartPosition(), d.severity(), d.getLink(), d.getMessage()))
          .collect(toImmutableList());
    }

    private record Match(
        int position, SeverityLevel severity, @Nullable String link, String message) {}
  }
}
