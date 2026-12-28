package tech.picnic.errorprone.refaster;

import static com.google.common.base.Preconditions.checkState;
import static com.google.errorprone.BugPattern.SeverityLevel.SUGGESTION;
import static tech.picnic.errorprone.refaster.annotation.OnlineDocumentation.NESTED_CLASS_URL_PLACEHOLDER;
import static tech.picnic.errorprone.refaster.annotation.OnlineDocumentation.TOP_LEVEL_CLASS_URL_PLACEHOLDER;

import com.google.common.base.Splitter;
import com.google.common.collect.ImmutableClassToInstanceMap;
import com.google.common.collect.ImmutableList;
import com.google.common.collect.Iterators;
import com.google.errorprone.BugPattern.SeverityLevel;
import com.google.errorprone.CodeTransformer;
import com.google.errorprone.CompositeCodeTransformer;
import com.google.errorprone.DescriptionListener;
import com.google.errorprone.matchers.Description;
import com.sun.source.util.TreePath;
import com.sun.tools.javac.util.Context;
import java.io.Serializable;
import java.lang.annotation.Annotation;
import java.util.Iterator;
import java.util.Optional;
import java.util.function.BiConsumer;
import java.util.function.Function;
import java.util.function.UnaryOperator;
import tech.picnic.errorprone.refaster.annotation.OnlineDocumentation;
import tech.picnic.errorprone.refaster.annotation.Severity;

/**
 * A {@link CompositeCodeTransformer} that augments the {@link Description} of Refaster rule
 * matches.
 *
 * <p>The content is augmented based on custom {@link tech.picnic.errorprone.refaster.annotation
 * annotations} available on the matching {@link CodeTransformer} or on this {@link
 * CompositeCodeTransformer} as a fallback, if any.
 *
 * @param packageName The package in which the wrapped {@link CodeTransformer}s reside.
 * @param transformers The {@link CodeTransformer}s to which to delegate.
 * @param annotations The annotations that are applicable to this {@link CodeTransformer}.
 */
public record AnnotatedCompositeCodeTransformer(
    String packageName,
    ImmutableList<CodeTransformer> transformers,
    ImmutableClassToInstanceMap<Annotation> annotations)
    implements CodeTransformer, Serializable {
  private static final long serialVersionUID = 1L;
  private static final Splitter CLASS_NAME_SPLITTER = Splitter.on('.').limit(2);

  @Override
  public void apply(TreePath path, Context context, DescriptionListener listener) {
    forEachTransformer((transformer, augmenter) ->
        transformer.apply(
            path, context, description -> listener.onDescribed(augmenter.apply(description))));
  }

  /**
   * Passes each wrapped {@link CodeTransformer} to the given consumer, together with the function
   * that augments the {@link Description}s of its matches.
   *
   * @param consumer The operation to perform for each wrapped {@link CodeTransformer}.
   */
  public void forEachTransformer(BiConsumer<CodeTransformer, UnaryOperator<Description>> consumer) {
    transformers.forEach(transformer ->
        consumer.accept(transformer, description -> augmentDescription(description, transformer)));
  }

  @SuppressWarnings("RestrictedApi" /* We create a heavily customized `Description` here. */)
  private Description augmentDescription(Description description, CodeTransformer delegate) {
    String shortCheckName = getShortCheckName(description.checkName);
    return Description.builder(
            description.position,
            shortCheckName,
            getLinkPattern(delegate, shortCheckName).orElse(null),
            getDescription(delegate))
        .overrideSeverity(getSeverity(delegate))
        .addAllFixes(description.fixes)
        .build();
  }

  private String getShortCheckName(String fullCheckName) {
    if (packageName().isEmpty()) {
      return fullCheckName;
    }

    String prefix = packageName() + '.';
    checkState(
        fullCheckName.startsWith(prefix),
        "Refaster rule class '%s' is not located in package '%s'",
        fullCheckName,
        packageName());

    return fullCheckName.substring(prefix.length());
  }

  private Optional<String> getLinkPattern(CodeTransformer delegate, String checkName) {
    Iterator<String> nameComponents = CLASS_NAME_SPLITTER.splitToStream(checkName).iterator();
    return getAnnotationValue(OnlineDocumentation.class, OnlineDocumentation::value, delegate)
        .map(url -> url.replace(TOP_LEVEL_CLASS_URL_PLACEHOLDER, nameComponents.next()))
        .map(url ->
            url.replace(NESTED_CLASS_URL_PLACEHOLDER, Iterators.getNext(nameComponents, "")));
  }

  private SeverityLevel getSeverity(CodeTransformer delegate) {
    /*
     * The default severity should be kept in sync with the default severity of the
     * `tech.picnic.errorprone.refaster.runner.Refaster` bug checker. (The associated
     * `RefasterTest#severityAssignment` test verifies this invariant.)
     */
    return getAnnotationValue(Severity.class, Severity::value, delegate).orElse(SUGGESTION);
  }

  private String getDescription(CodeTransformer delegate) {
    return getAnnotationValue(
            tech.picnic.errorprone.refaster.annotation.Description.class,
            tech.picnic.errorprone.refaster.annotation.Description::value,
            delegate)
        .orElse("Refactoring opportunity");
  }

  private <A extends Annotation, T> Optional<T> getAnnotationValue(
      Class<A> annotation, Function<A, T> extractor, CodeTransformer delegate) {
    return getAnnotationValue(delegate, annotation)
        .or(() -> getAnnotationValue(this, annotation))
        .map(extractor);
  }

  private static <A extends Annotation> Optional<A> getAnnotationValue(
      CodeTransformer codeTransformer, Class<A> annotation) {
    return Optional.ofNullable(codeTransformer.annotations().getInstance(annotation));
  }
}
