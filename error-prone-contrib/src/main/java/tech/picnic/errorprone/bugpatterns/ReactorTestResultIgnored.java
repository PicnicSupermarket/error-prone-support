package tech.picnic.errorprone.bugpatterns;

import static com.google.common.base.CaseFormat.LOWER_CAMEL;
import static com.google.common.base.CaseFormat.UPPER_CAMEL;
import static com.google.errorprone.BugPattern.LinkType.CUSTOM;
import static com.google.errorprone.BugPattern.SeverityLevel.WARNING;
import static com.google.errorprone.BugPattern.StandardTags.LIKELY_ERROR;
import static com.google.errorprone.matchers.Matchers.anyOf;
import static com.google.errorprone.matchers.Matchers.isSubtypeOf;
import static com.google.errorprone.matchers.method.MethodMatchers.instanceMethod;
import static tech.picnic.errorprone.utils.Documentation.BUG_PATTERNS_BASE_URL;

import com.google.auto.service.AutoService;
import com.google.errorprone.BugPattern;
import com.google.errorprone.VisitorState;
import com.google.errorprone.bugpatterns.BugChecker;
import com.google.errorprone.bugpatterns.BugChecker.MethodInvocationTreeMatcher;
import com.google.errorprone.fixes.SuggestedFix;
import com.google.errorprone.fixes.SuggestedFixes;
import com.google.errorprone.matchers.Description;
import com.google.errorprone.matchers.Matcher;
import com.google.errorprone.matchers.UnusedReturnValueMatcher;
import com.google.errorprone.util.ASTHelpers;
import com.sun.source.tree.ExpressionTree;
import com.sun.source.tree.MethodInvocationTree;

/**
 * A {@link BugChecker} that flags {@link reactor.test.StepVerifier}s that are never verified, and
 * {@link reactor.test.publisher.PublisherProbe} queries whose result is ignored.
 *
 * <p>Such code does not assert anything. Applying the suggested fix may thus cause a test to fail,
 * by uncovering a defect in either the test or the code under test. If a {@link
 * reactor.test.StepVerifier} lacks a final expectation, then the suggested fix assumes that the
 * publisher completes; the test may hang if it does not.
 */
// XXX: Also flag `StepVerifier`s and `PublisherProbe`s that are assigned to a variable, but never
// verified or queried.
@AutoService(BugChecker.class)
@BugPattern(
    summary = "Unverified `StepVerifier`s and ignored `PublisherProbe` results assert nothing",
    link = BUG_PATTERNS_BASE_URL + "ReactorTestResultIgnored",
    linkType = CUSTOM,
    severity = WARNING,
    tags = LIKELY_ERROR)
public final class ReactorTestResultIgnored extends BugChecker
    implements MethodInvocationTreeMatcher {
  private static final long serialVersionUID = 1L;
  private static final Matcher<ExpressionTree> IS_RESULT_UNUSED =
      UnusedReturnValueMatcher.get(/* allowInExceptionThrowers= */ true);
  private static final Matcher<ExpressionTree> IS_STEP_VERIFIER =
      isSubtypeOf("reactor.test.StepVerifier");
  private static final Matcher<ExpressionTree> IS_STEP_VERIFIER_OR_STEP =
      anyOf(IS_STEP_VERIFIER, isSubtypeOf("reactor.test.StepVerifier.LastStep"));
  private static final Matcher<ExpressionTree> PUBLISHER_PROBE_QUERY =
      instanceMethod()
          .onDescendantOf("reactor.test.publisher.PublisherProbe")
          .namedAnyOf("wasCancelled", "wasRequested", "wasSubscribed");

  /** Instantiates a new {@link ReactorTestResultIgnored} instance. */
  public ReactorTestResultIgnored() {}

  @Override
  public Description matchMethodInvocation(MethodInvocationTree tree, VisitorState state) {
    if (!IS_RESULT_UNUSED.matches(tree, state)) {
      return Description.NO_MATCH;
    }

    if (PUBLISHER_PROBE_QUERY.matches(tree, state)) {
      String assertion =
          "assert"
              + LOWER_CAMEL.to(UPPER_CAMEL, ASTHelpers.getSymbol(tree).getSimpleName().toString());
      return describeMatch(tree, SuggestedFixes.renameMethodInvocation(tree, assertion, state));
    }

    /* Steps mutate the scenario they belong to, so one held by a variable may be verified later. */
    if (!IS_STEP_VERIFIER_OR_STEP.matches(tree, state)
        || IS_STEP_VERIFIER_OR_STEP.matches(ASTHelpers.getRootAssignable(tree), state)) {
      return Description.NO_MATCH;
    }

    return describeMatch(
        tree,
        SuggestedFix.postfixWith(
            tree, IS_STEP_VERIFIER.matches(tree, state) ? ".verify()" : ".verifyComplete()"));
  }
}
