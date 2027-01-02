package tech.picnic.errorprone.bugpatterns;

import static com.google.errorprone.BugPattern.LinkType.CUSTOM;
import static com.google.errorprone.BugPattern.SeverityLevel.SUGGESTION;
import static com.google.errorprone.BugPattern.StandardTags.SIMPLIFICATION;
import static tech.picnic.errorprone.utils.Documentation.BUG_PATTERNS_BASE_URL;

import com.google.auto.service.AutoService;
import com.google.common.collect.ImmutableList;
import com.google.errorprone.BugPattern;
import com.google.errorprone.VisitorState;
import com.google.errorprone.bugpatterns.BugChecker;
import com.google.errorprone.bugpatterns.BugChecker.AnnotationTreeMatcher;
import com.google.errorprone.fixes.SuggestedFixes;
import com.google.errorprone.matchers.AnnotationMatcherUtils;
import com.google.errorprone.matchers.Description;
import com.google.errorprone.util.ASTHelpers;
import com.sun.source.tree.AnnotationTree;
import com.sun.source.tree.ExpressionTree;
import java.util.Optional;
import org.springframework.web.bind.annotation.ValueConstants;
import tech.picnic.errorprone.utils.AnnotationAttributeMatcher;

/**
 * A {@link BugChecker} that flags Spring {@code @CookieValue}, {@code @Header},
 * {@code @MatrixVariable}, {@code @RequestHeader} and {@code @RequestParam} annotations that
 * specify both {@code required} and {@code defaultValue}, as a default value implies that the
 * parameter is not required.
 */
@AutoService(BugChecker.class)
@BugPattern(
    summary = "Omit the `required` attribute if `defaultValue` is specified, as it is redundant",
    link = BUG_PATTERNS_BASE_URL + "RedundantSpringRequiredAttribute",
    linkType = CUSTOM,
    severity = SUGGESTION,
    tags = SIMPLIFICATION)
public final class RedundantSpringRequiredAttribute extends BugChecker
    implements AnnotationTreeMatcher {
  private static final long serialVersionUID = 1L;
  private static final AnnotationAttributeMatcher REQUIRED_ATTRIBUTE =
      AnnotationAttributeMatcher.create(
          Optional.of(
              ImmutableList.of(
                  "org.springframework.messaging.handler.annotation.Header#required",
                  "org.springframework.web.bind.annotation.CookieValue#required",
                  "org.springframework.web.bind.annotation.MatrixVariable#required",
                  "org.springframework.web.bind.annotation.RequestHeader#required",
                  "org.springframework.web.bind.annotation.RequestParam#required")),
          ImmutableList.of());

  /** Instantiates a new {@link RedundantSpringRequiredAttribute} instance. */
  public RedundantSpringRequiredAttribute() {}

  @Override
  public Description matchAnnotation(AnnotationTree tree, VisitorState state) {
    return REQUIRED_ATTRIBUTE
        .extractMatchingArguments(tree)
        .findFirst()
        .filter(arg -> hasDefaultValue(tree))
        .map(arg ->
            describeMatch(tree, SuggestedFixes.removeElement(arg, tree.getArguments(), state)))
        .orElse(Description.NO_MATCH);
  }

  private static boolean hasDefaultValue(AnnotationTree tree) {
    ExpressionTree defaultValue = AnnotationMatcherUtils.getArgument(tree, "defaultValue");
    return defaultValue != null
        && !ValueConstants.DEFAULT_NONE.equals(ASTHelpers.constValue(defaultValue));
  }
}
