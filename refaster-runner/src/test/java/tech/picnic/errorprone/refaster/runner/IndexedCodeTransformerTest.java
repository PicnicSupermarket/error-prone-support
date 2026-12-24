package tech.picnic.errorprone.refaster.runner;

import static com.google.common.collect.ImmutableList.toImmutableList;
import static com.google.errorprone.BugPattern.SeverityLevel.ERROR;
import static org.assertj.core.api.Assertions.assertThat;

import com.google.common.collect.ImmutableList;
import com.google.errorprone.BugPattern;
import com.google.errorprone.CodeTransformer;
import com.google.errorprone.CompilationTestHelper;
import com.google.errorprone.CompositeCodeTransformer;
import com.google.errorprone.VisitorState;
import com.google.errorprone.bugpatterns.BugChecker;
import com.google.errorprone.bugpatterns.BugChecker.CompilationUnitTreeMatcher;
import com.google.errorprone.matchers.Description;
import com.sun.source.tree.CompilationUnitTree;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

final class IndexedCodeTransformerTest {
  @Test
  void annotations() {
    assertThat(IndexedCodeTransformer.create(ImmutableList.of()).annotations()).isEmpty();
  }

  /**
   * Verifies that {@link IndexedCodeTransformer} reports the same matches as its delegates, in the
   * same order, irrespective of whether those delegates are indexed.
   */
  @Test
  void apply() {
    CompilationTestHelper.newInstance(EquivalenceChecker.class, getClass())
        .addSourceLines(
            "A.java",
            "// BUG: Diagnostic contains: 6 matches",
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

  /** Flags compilation units with the number of matches reported by the example Refaster rules. */
  @BugPattern(summary = "Reports the number of Refaster rule matches", severity = ERROR)
  public static final class EquivalenceChecker extends BugChecker
      implements CompilationUnitTreeMatcher {
    private static final long serialVersionUID = 1L;

    @Override
    public Description matchCompilationUnit(CompilationUnitTree tree, VisitorState state) {
      ImmutableList<CodeTransformer> transformers =
          CodeTransformers.getAllCodeTransformers().values().asList();
      ImmutableList<String> expected =
          collectMatches(CompositeCodeTransformer.compose(transformers), state);

      assertThat(collectMatches(IndexedCodeTransformer.create(transformers), state))
          .isEqualTo(expected);
      assertThat(collectMatches(reserialize(IndexedCodeTransformer.create(transformers)), state))
          .isEqualTo(expected);
      for (int i = 0; i < transformers.size(); i++) {
        assertThat(
                collectMatches(
                    IndexedCodeTransformer.create(withUnindexedElement(transformers, i)), state))
            .isEqualTo(expected);
      }

      return buildDescription(tree.getTypeDecls().getFirst())
          .setMessage(expected.size() + " matches")
          .build();
    }

    /**
     * Wraps the transformer at the given index, such that it is no longer eligible for indexing.
     */
    private static ImmutableList<CodeTransformer> withUnindexedElement(
        ImmutableList<CodeTransformer> transformers, int index) {
      List<CodeTransformer> result = new ArrayList<>(transformers);
      result.set(index, CompositeCodeTransformer.compose(ImmutableList.of(result.get(index))));
      return ImmutableList.copyOf(result);
    }

    private static ImmutableList<String> collectMatches(
        CodeTransformer transformer, VisitorState state) {
      List<Description> matches = new ArrayList<>();
      transformer.apply(state.getPath(), state.context, matches::add);
      return matches.stream()
          .map(d ->
              String.join(
                  "|",
                  String.valueOf(d.position.getStartPosition()),
                  d.severity().toString(),
                  d.getMessage(),
                  d.fixes.toString().replaceAll("@[0-9a-f]+", "")))
          .collect(toImmutableList());
    }

    @SuppressWarnings("BanSerializableRead" /* The deserialized data is trusted. */)
    private static CodeTransformer reserialize(CodeTransformer transformer) {
      ByteArrayOutputStream buffer = new ByteArrayOutputStream();
      try {
        try (ObjectOutputStream out = new ObjectOutputStream(buffer)) {
          out.writeObject(transformer);
        }
        try (ObjectInputStream in =
            new ObjectInputStream(new ByteArrayInputStream(buffer.toByteArray()))) {
          return (CodeTransformer) in.readObject();
        }
      } catch (IOException | ClassNotFoundException e) {
        throw new IllegalStateException("Failed to reserialize " + transformer, e);
      }
    }
  }
}
