package tech.picnic.errorprone.refaster.runner;

import com.google.common.collect.ImmutableClassToInstanceMap;
import com.google.common.collect.ImmutableCollection;
import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableListMultimap;
import com.google.errorprone.CodeTransformer;
import com.google.errorprone.CompositeCodeTransformer;
import com.google.errorprone.DescriptionListener;
import com.google.errorprone.matchers.Description;
import com.google.errorprone.refaster.RefasterRule;
import com.google.errorprone.refaster.RefasterRuleIndex;
import com.google.errorprone.refaster.RefasterRuleIndex.RuleEntry;
import com.sun.source.util.TreePath;
import com.sun.tools.javac.util.Context;
import java.lang.annotation.Annotation;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.UnaryOperator;
import tech.picnic.errorprone.refaster.AnnotatedCompositeCodeTransformer;

/**
 * A {@link CodeTransformer} that reports the same matches as the given {@link CodeTransformer}s,
 * but that uses a {@link RefasterRuleIndex} to match Refaster rules in a single pass over the code
 * where possible.
 *
 * <p>Matches of indexed rules are reported first, in AST traversal order. For any given AST node,
 * those matches are reported in the order in which the rules were provided.
 *
 * @param index The indexed Refaster rules, each with a function that augments its matches.
 * @param unindexedTransformers Any other {@link CodeTransformer}s, by the function that augments
 *     their matches.
 */
// XXX: For any overlapping matches of equal size, `Refaster` selects the first. In practice such
// matches concern the same AST node, such that rule order is decisive. There are two known
// exceptions:
// 1. A multi-dimensional array type and its element type have the same source range. If distinct
//    rules match these types, then the former is selected. Only rules with a `@BeforeTemplate` that
//    merely returns one of its parameters can match such types, as other templates match specific
//    syntax, such as a method invocation.
// 2. A match of an unindexed `CodeTransformer` is never selected over that of an indexed rule. For
//    this to happen in practice would require a custom `CodeTransformer`, as Refaster rule
//    compilation yields only indexable rules.
record IndexedCodeTransformer(
    RefasterRuleIndex<UnaryOperator<Description>> index,
    ImmutableListMultimap<UnaryOperator<Description>, CodeTransformer> unindexedTransformers)
    implements CodeTransformer {
  /**
   * Creates an {@link IndexedCodeTransformer} for the given {@link CodeTransformer}s.
   *
   * @param transformers The {@link CodeTransformer}s to apply.
   * @return A non-{@code null} {@link IndexedCodeTransformer}.
   */
  static IndexedCodeTransformer create(ImmutableCollection<CodeTransformer> transformers) {
    ImmutableList.Builder<RuleEntry<UnaryOperator<Description>>> rules = ImmutableList.builder();
    ImmutableListMultimap.Builder<UnaryOperator<Description>, CodeTransformer>
        unindexedTransformers = ImmutableListMultimap.builder();
    for (CodeTransformer transformer : transformers) {
      collect(transformer, UnaryOperator.identity(), rules::add, unindexedTransformers::put);
    }

    return new IndexedCodeTransformer(
        RefasterRuleIndex.create(rules.build()), unindexedTransformers.build());
  }

  @Override
  public void apply(TreePath path, Context context, DescriptionListener listener) {
    index.apply(
        path,
        context,
        (augmenter, description) -> listener.onDescribed(augmenter.apply(description)));
    unindexedTransformers.forEach((augmenter, transformer) ->
        transformer.apply(
            path, context, description -> listener.onDescribed(augmenter.apply(description))));
  }

  @Override
  public ImmutableClassToInstanceMap<Annotation> annotations() {
    return ImmutableClassToInstanceMap.of();
  }

  /**
   * Unwraps any composite {@link CodeTransformer}s, such that the rules inside can be indexed.
   *
   * <p>The index matches these rules directly, thus bypassing {@link
   * AnnotatedCompositeCodeTransformer#apply}. The associated {@link Description} augmentation is
   * therefore tracked separately.
   */
  private static void collect(
      CodeTransformer transformer,
      UnaryOperator<Description> augmenter,
      Consumer<RuleEntry<UnaryOperator<Description>>> ruleSink,
      BiConsumer<UnaryOperator<Description>, CodeTransformer> unindexedTransformerSink) {
    switch (transformer) {
      case RefasterRule<?, ?> rule -> ruleSink.accept(new RuleEntry<>(augmenter, rule));
      case AnnotatedCompositeCodeTransformer composite -> {
        for (CodeTransformer delegate : composite.transformers()) {
          collect(
              delegate,
              description -> augmenter.apply(composite.augmentDescription(description, delegate)),
              ruleSink,
              unindexedTransformerSink);
        }
      }
      case CompositeCodeTransformer(ImmutableList<CodeTransformer> transformers) -> {
        for (CodeTransformer delegate : transformers) {
          collect(delegate, augmenter, ruleSink, unindexedTransformerSink);
        }
      }
      default -> unindexedTransformerSink.accept(augmenter, transformer);
    }
  }
}
