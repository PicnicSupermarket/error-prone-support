package tech.picnic.errorprone.bugpatterns;

import static com.google.errorprone.BugPattern.LinkType.CUSTOM;
import static com.google.errorprone.BugPattern.SeverityLevel.WARNING;
import static com.google.errorprone.BugPattern.StandardTags.FRAGILE_CODE;
import static com.google.errorprone.matchers.Matchers.allOf;
import static com.google.errorprone.matchers.Matchers.anyOf;
import static com.google.errorprone.matchers.Matchers.argument;
import static com.google.errorprone.matchers.Matchers.argumentCount;
import static com.google.errorprone.matchers.Matchers.instanceMethod;
import static com.google.errorprone.matchers.Matchers.not;
import static com.google.errorprone.matchers.Matchers.staticMethod;
import static com.google.errorprone.matchers.Matchers.toType;
import static tech.picnic.errorprone.utils.Documentation.BUG_PATTERNS_BASE_URL;

import com.google.auto.service.AutoService;
import com.google.common.collect.ImmutableSet;
import com.google.common.collect.Iterables;
import com.google.common.collect.Streams;
import com.google.errorprone.BugPattern;
import com.google.errorprone.VisitorState;
import com.google.errorprone.bugpatterns.BugChecker;
import com.google.errorprone.bugpatterns.BugChecker.MethodInvocationTreeMatcher;
import com.google.errorprone.fixes.SuggestedFix;
import com.google.errorprone.matchers.CompileTimeConstantExpressionMatcher;
import com.google.errorprone.matchers.Description;
import com.google.errorprone.matchers.Matcher;
import com.google.errorprone.util.ASTHelpers;
import com.sun.source.tree.ExpressionTree;
import com.sun.source.tree.LambdaExpressionTree;
import com.sun.source.tree.MethodInvocationTree;
import com.sun.source.tree.MethodTree;
import com.sun.source.util.TreeScanner;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;
import tech.picnic.errorprone.utils.SourceCode;

/**
 * A {@link BugChecker} that flags AssertJ assertions that hold for all elements of a collection,
 * array, map or stream, but that also pass if there are no elements.
 *
 * <p>Assertions are not flagged if the subject is evidently non-empty, or if the enclosing method
 * also asserts this. No fix is suggested inside methods and lambda expressions with parameters,
 * such as parameterized tests, shared helper methods and per-element assertions, as for some
 * arguments the absence of elements may be legitimate.
 */
// XXX: `isSubsetOf` and negative assertions such as `noneMatch` also pass if there are no elements.
// These are not flagged, because generally that is intentional.
// XXX: `extracting` may yield a property of a non-enumerable object, in which case assertions about
// the object itself, such as `hasNoNullFieldsOrProperties`, say nothing about these elements.
// XXX: Some assertions that are deemed to establish the presence of elements don't do so, such as
// `hasSize(0)`, `hasSizeGreaterThanOrEqualTo(0)` and `hasSameClassAs`. Likewise, `Stream.of(array)`
// may yield an empty stream.
// XXX: A fix is also suggested inside loops and parameterized test classes, though for some
// iterations or arguments the absence of elements may be legitimate.
// XXX: The suggested fix breaks assertions on an `Iterable` that can be iterated only once, such as
// a `DirectoryStream`.
// XXX: Subjects are compared by source code. An assertion is thus not flagged if the enclosing
// method asserts the presence of elements for an equally named variable in another block, or for an
// earlier value of the same variable.
// XXX: An assertion is also flagged if the presence of elements is asserted only inside another
// lambda expression with parameters, even if the subject is unrelated to those parameters.
@AutoService(BugChecker.class)
@BugPattern(
    summary = "This assertion also passes if there are no elements; assert that there are some",
    link = BUG_PATTERNS_BASE_URL + "AssertJVacuousAssertion",
    linkType = CUSTOM,
    severity = WARNING,
    tags = FRAGILE_CODE)
public final class AssertJVacuousAssertion extends BugChecker
    implements MethodInvocationTreeMatcher {
  private static final long serialVersionUID = 1L;
  private static final Matcher<ExpressionTree> VACUOUS_ASSERTION =
      instanceMethod()
          .onDescendantOf("org.assertj.core.api.EnumerableAssert")
          .namedAnyOf(
              "allMatch",
              "allSatisfy",
              "are",
              "hasOnlyElementsOfType",
              "hasOnlyElementsOfTypes",
              "have");
  private static final Matcher<ExpressionTree> NON_EMPTINESS_ASSERTION =
      allOf(
          instanceMethod()
              .anyClass()
              .withNameMatching(
                  Pattern.compile(
                      """
                      any.*|\
                      (are|have)(AtLeast|Exactly).*|\
                      contains.*|\
                      elements?|\
                      endsWith|\
                      first|\
                      has(?!OnlyElements|SizeLess).*|\
                      isNotEmpty|\
                      last|\
                      satisfies(Exactly|Only).*|\
                      singleElement|\
                      startsWith|\
                      zipSatisfy\
                      """)),
          not(
              toType(
                  MethodInvocationTree.class,
                  allOf(
                      instanceMethod().anyClass().named("hasSizeBetween"),
                      argument(
                          0,
                          (tree, state) ->
                              Integer.valueOf(0).equals(ASTHelpers.constValue(tree)))))));
  private static final Matcher<ExpressionTree> SAME_ELEMENTS_ASSERTION =
      allOf(
          instanceMethod().onDescendantOf("org.assertj.core.api.Assert"),
          not(VACUOUS_ASSERTION),
          not(
              instanceMethod()
                  .anyClass()
                  .withNameMatching(
                      Pattern.compile(
                          "element|extractingByKey|filteredOn.*|first|flat.*|last|singleElement"))));
  private static final Matcher<ExpressionTree> NON_EMPTY_EXPRESSION =
      anyOf(
          toType(
              MethodInvocationTree.class,
              allOf(
                  staticMethod()
                      .onDescendantOfAny(
                          Iterable.class.getCanonicalName(),
                          Map.class.getCanonicalName(),
                          Stream.class.getCanonicalName())
                      .named("of"),
                  not(argumentCount(0)))),
          staticMethod().onDescendantOf(Enum.class.getCanonicalName()).named("values"),
          toType(
              MethodInvocationTree.class,
              allOf(
                  instanceMethod().onDescendantOf(List.class.getCanonicalName()).named("subList"),
                  argument(1, CompileTimeConstantExpressionMatcher.instance()))));
  private static final Matcher<ExpressionTree> ASSUMPTION =
      anyOf(
          staticMethod()
              .onClassAny(
                  "org.assertj.core.api.Assumptions", "org.assertj.core.api.BDDAssumptions"),
          instanceMethod()
              .onDescendantOf("org.assertj.core.api.WithAssumptions")
              .withNameMatching(Pattern.compile("assumeThat.*")));
  private static final Matcher<ExpressionTree> EXEMPT_SUBJECT =
      anyOf(
          /* Subsequent assertions are covered by the first one, which is flagged if necessary. */
          VACUOUS_ASSERTION,
          /* Like invocations without a receiver, these occur inside custom assertion classes. */
          (tree, state) ->
              ImmutableSet.of("super", "this").contains(SourceCode.treeToString(tree, state)),
          toType(MethodInvocationTree.class, argument(0, NON_EMPTY_EXPRESSION)));

  /** Instantiates a new {@link AssertJVacuousAssertion} instance. */
  public AssertJVacuousAssertion() {}

  @Override
  public Description matchMethodInvocation(MethodInvocationTree tree, VisitorState state) {
    if (!VACUOUS_ASSERTION.matches(tree, state)
        /* A stricter assumption could cause a test to be silently skipped. */
        || ASTHelpers.streamReceivers(tree).anyMatch(r -> ASSUMPTION.matches(r, state))) {
      return Description.NO_MATCH;
    }

    MethodTree method = state.findEnclosing(MethodTree.class);
    if (method == null) {
      return Description.NO_MATCH;
    }

    return ASTHelpers.streamReceivers(tree)
        .filter(receiver -> !SAME_ELEMENTS_ASSERTION.matches(receiver, state))
        .findFirst()
        .filter(subject -> !EXEMPT_SUBJECT.matches(subject, state))
        .filter(subject -> !isAssertedNonEmpty(subject, method, state))
        .map(subject ->
            describeMatch(
                tree,
                method.getParameters().isEmpty() && !isInParameterizedLambda(state)
                    ? SuggestedFix.postfixWith(ASTHelpers.getReceiver(tree), ".isNotEmpty()")
                    : SuggestedFix.emptyFix()))
        .orElse(Description.NO_MATCH);
  }

  private static boolean isInParameterizedLambda(VisitorState state) {
    return Streams.stream(state.getPath())
        .anyMatch(tree ->
            tree instanceof LambdaExpressionTree lambda && !lambda.getParameters().isEmpty());
  }

  private static boolean isAssertedNonEmpty(
      ExpressionTree subject, MethodTree method, VisitorState state) {
    String subjectSource = SourceCode.treeToString(subject, state);

    return Boolean.TRUE.equals(
        new TreeScanner<Boolean, @Nullable Void>() {
          @Override
          public Boolean visitLambdaExpression(LambdaExpressionTree tree, @Nullable Void unused) {
            /* Parameters of unrelated lambda expressions may have the same name as the subject. */
            return (tree.getParameters().isEmpty() || Iterables.contains(state.getPath(), tree))
                && super.visitLambdaExpression(tree, null);
          }

          @Override
          public Boolean visitMethodInvocation(MethodInvocationTree tree, @Nullable Void unused) {
            return (NON_EMPTINESS_ASSERTION.matches(tree, state)
                    && ASTHelpers.streamReceivers(tree)
                        .anyMatch(receiver ->
                            SourceCode.treeToString(receiver, state).equals(subjectSource)))
                || super.visitMethodInvocation(tree, null);
          }

          @Override
          public Boolean reduce(Boolean r1, Boolean r2) {
            return Boolean.TRUE.equals(r1) || Boolean.TRUE.equals(r2);
          }
        }.scan(method, null));
  }
}
