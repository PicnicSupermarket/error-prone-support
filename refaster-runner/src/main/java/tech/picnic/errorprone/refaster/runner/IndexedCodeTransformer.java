package tech.picnic.errorprone.refaster.runner;

import static java.util.Comparator.naturalOrder;

import com.google.common.collect.ImmutableClassToInstanceMap;
import com.google.common.collect.ImmutableCollection;
import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableListMultimap;
import com.google.common.collect.ImmutableMap;
import com.google.errorprone.CodeTransformer;
import com.google.errorprone.DescriptionListener;
import com.google.errorprone.annotations.Var;
import com.google.errorprone.matchers.Description;
import com.google.errorprone.refaster.RefasterRule;
import com.google.errorprone.refaster.RefasterRuleIndex;
import com.google.errorprone.refaster.RefasterRuleIndex.RuleEntry;
import com.sun.source.util.TreePath;
import com.sun.tools.javac.util.Context;
import java.lang.annotation.Annotation;
import tech.picnic.errorprone.refaster.AnnotatedCompositeCodeTransformer;

/**
 * A {@link CodeTransformer} that is functionally equivalent to applying each of the given {@link
 * CodeTransformer}s in sequence, but that uses a {@link RefasterRuleIndex} to match Refaster rules
 * in a single pass over the code where possible.
 */
final class IndexedCodeTransformer implements CodeTransformer {
  private final RefasterRuleIndex<RuleKey> index;
  private final ImmutableMap<Integer, CodeTransformer> unindexedTransformers;

  private IndexedCodeTransformer(
      RefasterRuleIndex<RuleKey> index,
      ImmutableMap<Integer, CodeTransformer> unindexedTransformers) {
    this.index = index;
    this.unindexedTransformers = unindexedTransformers;
  }

  /**
   * Creates an {@link IndexedCodeTransformer} for the given {@link CodeTransformer}s.
   *
   * @param transformers The {@link CodeTransformer}s to apply.
   * @return A non-{@code null} {@link IndexedCodeTransformer}.
   */
  static IndexedCodeTransformer create(ImmutableCollection<CodeTransformer> transformers) {
    ImmutableList.Builder<RuleEntry<RuleKey>> ruleEntries = ImmutableList.builder();
    ImmutableMap.Builder<Integer, CodeTransformer> unindexedTransformers = ImmutableMap.builder();
    @Var int position = 0;
    for (CodeTransformer transformer : transformers) {
      // XXX: Indexing is purely a performance optimization, so mutants that cause a
      // `CodeTransformer` not to be indexed survive.
      if (transformer instanceof AnnotatedCompositeCodeTransformer composite
          && composite.transformers().stream().allMatch(RefasterRule.class::isInstance)) {
        for (CodeTransformer delegate : composite.transformers()) {
          RefasterRule<?, ?> rule = (RefasterRule<?, ?>) delegate;
          ruleEntries.add(new RuleEntry<>(new RuleKey(position++, composite, rule), rule));
        }
      } else {
        unindexedTransformers.put(position++, transformer);
      }
    }

    return new IndexedCodeTransformer(
        RefasterRuleIndex.create(ruleEntries.build()), unindexedTransformers.buildOrThrow());
  }

  @Override
  public void apply(TreePath path, Context context, DescriptionListener listener) {
    /*
     * The index reports matches of distinct rules in AST traversal order. Here we restore the order
     * in which the rules were provided, as `Refaster` uses it to select between otherwise equally
     * suitable replacements of the same code.
     */
    ImmutableListMultimap.Builder<Integer, Description> matches =
        ImmutableListMultimap.<Integer, Description>builder().orderKeysBy(naturalOrder());
    index.apply(
        path,
        context,
        (key, description) ->
            matches.put(
                key.position(), key.composite().augmentDescription(description, key.rule())));
    unindexedTransformers.forEach((position, transformer) ->
        transformer.apply(path, context, description -> matches.put(position, description)));
    matches.build().values().forEach(listener::onDescribed);
  }

  @Override
  public ImmutableClassToInstanceMap<Annotation> annotations() {
    return ImmutableClassToInstanceMap.of();
  }

  private record RuleKey(
      int position, AnnotatedCompositeCodeTransformer composite, RefasterRule<?, ?> rule) {}
}
