package tech.picnic.errorprone.refaster.runner;

import static com.google.common.collect.ImmutableList.toImmutableList;
import static com.google.errorprone.BugPattern.SeverityLevel.ERROR;
import static org.assertj.core.api.Assertions.assertThat;

import com.google.common.collect.ImmutableClassToInstanceMap;
import com.google.common.collect.ImmutableList;
import com.google.common.collect.Streams;
import com.google.errorprone.BugPattern;
import com.google.errorprone.BugPattern.SeverityLevel;
import com.google.errorprone.CodeTransformer;
import com.google.errorprone.CompilationTestHelper;
import com.google.errorprone.CompositeCodeTransformer;
import com.google.errorprone.VisitorState;
import com.google.errorprone.annotations.CanIgnoreReturnValue;
import com.google.errorprone.bugpatterns.BugChecker;
import com.google.errorprone.bugpatterns.BugChecker.CompilationUnitTreeMatcher;
import com.google.errorprone.fixes.ErrorProneEndPosTable;
import com.google.errorprone.fixes.Replacement;
import com.google.errorprone.matchers.Description;
import com.sun.source.tree.CompilationUnitTree;
import java.util.function.UnaryOperator;
import org.junit.jupiter.api.Test;
import tech.picnic.errorprone.refaster.AnnotatedCompositeCodeTransformer;

final class IndexedCodeTransformerTest {
  @Test
  void apply() {
    CompilationTestHelper.newInstance(MatchReporter.class, getClass())
        .addSourceLines(
            "A.java",
            "// BUG: Diagnostic contains: Found 7 matches",
            "class A {",
            "  boolean b1 = \"foo\".toCharArray().length == 3;",
            "",
            "  void m() {",
            "    boolean b2 = \"bar\".toCharArray().length == 2;",
            "    boolean b3 = \"baz\".toCharArray().length == 1;",
            "    boolean b4 = !(\"qux\".toCharArray().length == 0);",
            "    boolean b5 = \"quux\".toCharArray().length == 2;",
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
   * wraps, in the same order, irrespective of whether those can be indexed.
   */
  @BugPattern(summary = "Reports the number of Refaster rule matches", severity = ERROR)
  public static final class MatchReporter extends BugChecker implements CompilationUnitTreeMatcher {
    private static final long serialVersionUID = 1L;

    @Override
    public Description matchCompilationUnit(CompilationUnitTree tree, VisitorState state) {
      ImmutableList<CodeTransformer> transformers =
          CodeTransformers.getAllCodeTransformers().values().asList();

      verifyEquivalence(replaceAlternating(transformers, CompositeCodeTransformer::compose), state);
      verifyEquivalence(replaceAlternating(transformers, MatchReporter::addNonRefasterRule), state);
      verifyEquivalence(ImmutableList.of(merge(transformers)), state);

      return buildDescription(tree.getTypeDecls().getFirst())
          .setMessage("Found %s matches", verifyEquivalence(transformers, state))
          .build();
    }

    /** Returns the number of matches reported by the given {@link CodeTransformer}s. */
    @CanIgnoreReturnValue
    private static int verifyEquivalence(
        ImmutableList<CodeTransformer> transformers, VisitorState state) {
      ImmutableList<Match> matches =
          collectMatches(CompositeCodeTransformer.compose(transformers), state);
      assertThat(collectMatches(IndexedCodeTransformer.create(transformers), state))
          .containsExactlyElementsOf(matches);
      return matches.size();
    }

    private static ImmutableList<Match> collectMatches(
        CodeTransformer transformer, VisitorState state) {
      ErrorProneEndPosTable endPositions =
          ErrorProneEndPosTable.create(state.getPath().getCompilationUnit());
      ImmutableList.Builder<Match> matches = ImmutableList.builder();
      transformer.apply(
          state.getPath(),
          state.context,
          d ->
              matches.add(
                  new Match(
                      d.position.getStartPosition(),
                      d.severity(),
                      d.getMessage(),
                      d.fixes.stream()
                          .flatMap(fix -> fix.getReplacements(endPositions).stream())
                          .collect(toImmutableList()))));
      return matches.build();
    }

    private static ImmutableList<CodeTransformer> replaceAlternating(
        ImmutableList<CodeTransformer> transformers, UnaryOperator<CodeTransformer> replacement) {
      return Streams.mapWithIndex(
              transformers.stream(), (t, i) -> i % 2 == 0 ? replacement.apply(t) : t)
          .collect(toImmutableList());
    }

    /** Adds a {@link CodeTransformer} that reports matches, but that cannot be indexed. */
    private static CodeTransformer addNonRefasterRule(CodeTransformer transformer) {
      AnnotatedCompositeCodeTransformer composite = (AnnotatedCompositeCodeTransformer) transformer;
      return new AnnotatedCompositeCodeTransformer(
          composite.packageName(),
          ImmutableList.<CodeTransformer>builder()
              .addAll(composite.transformers())
              .add(CompositeCodeTransformer.compose(composite.transformers()))
              .build(),
          composite.annotations());
    }

    /** Combines all rules, such that a single {@link CodeTransformer} wraps multiple rules. */
    private static CodeTransformer merge(ImmutableList<CodeTransformer> transformers) {
      return new AnnotatedCompositeCodeTransformer(
          IndexedCodeTransformerTest.class.getPackageName(),
          transformers.stream()
              .map(AnnotatedCompositeCodeTransformer.class::cast)
              .flatMap(composite -> composite.transformers().stream())
              .collect(toImmutableList()),
          ImmutableClassToInstanceMap.of());
    }

    private record Match(
        int position,
        SeverityLevel severity,
        String message,
        ImmutableList<Replacement> replacements) {}
  }
}
