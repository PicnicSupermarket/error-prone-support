package tech.picnic.errorprone.refaster.runner;

import com.google.common.collect.ImmutableClassToInstanceMap;
import com.google.common.collect.ImmutableCollection;
import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import com.google.common.collect.ListMultimap;
import com.google.common.collect.MultimapBuilder;
import com.google.errorprone.CodeTransformer;
import com.google.errorprone.DescriptionListener;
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
 * CodeTransformer}s in sequence, but that uses a {@link RefasterRuleIndex} to match all Refaster
 * rules in a single pass over the code.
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
    ImmutableList<CodeTransformer> allTransformers = transformers.asList();
    ImmutableList.Builder<RuleEntry<RuleKey>> ruleEntries = ImmutableList.builder();
    ImmutableMap.Builder<Integer, CodeTransformer> unindexedTransformers = ImmutableMap.builder();
    for (int i = 0; i < allTransformers.size(); i++) {
      CodeTransformer transformer = allTransformers.get(i);
      // XXX: Indexing is purely a performance optimization, so mutants that cause a
      // `CodeTransformer` not to be indexed survive.
      if (transformer instanceof AnnotatedCompositeCodeTransformer composite
          && composite.transformers().stream().allMatch(RefasterRule.class::isInstance)) {
        for (CodeTransformer delegate : composite.transformers()) {
          RefasterRule<?, ?> rule = (RefasterRule<?, ?>) delegate;
          ruleEntries.add(new RuleEntry<>(new RuleKey(i, composite, rule), rule));
        }
      } else {
        unindexedTransformers.put(i, transformer);
      }
    }

    return new IndexedCodeTransformer(
        RefasterRuleIndex.create(ruleEntries.build()), unindexedTransformers.buildOrThrow());
  }

  @Override
  public void apply(TreePath path, Context context, DescriptionListener listener) {
    /*
     * The index reports matches in source code order. By instead reporting them in
     * `CodeTransformer` order, `Refaster` consistently selects the same match if multiple rules
     * suggest an equally suitable replacement of the same code.
     */
    ListMultimap<Integer, Description> matches =
        MultimapBuilder.treeKeys().arrayListValues().build();
    index.apply(
        path,
        context,
        (key, description) ->
            matches.put(
                key.position(), key.composite().augmentDescription(description, key.rule())));
    unindexedTransformers.forEach((position, transformer) ->
        transformer.apply(path, context, description -> matches.put(position, description)));
    matches.values().forEach(listener::onDescribed);
  }

  @Override
  public ImmutableClassToInstanceMap<Annotation> annotations() {
    return ImmutableClassToInstanceMap.of();
  }

  private record RuleKey(
      int position, AnnotatedCompositeCodeTransformer composite, RefasterRule<?, ?> rule) {}
}
