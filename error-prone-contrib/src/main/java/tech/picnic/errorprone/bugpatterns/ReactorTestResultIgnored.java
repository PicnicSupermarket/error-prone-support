package tech.picnic.errorprone.bugpatterns;

import static com.google.common.base.CaseFormat.LOWER_CAMEL;
import static com.google.common.base.CaseFormat.UPPER_CAMEL;
import static com.google.errorprone.BugPattern.LinkType.CUSTOM;
import static com.google.errorprone.BugPattern.SeverityLevel.WARNING;
import static com.google.errorprone.BugPattern.StandardTags.LIKELY_ERROR;
import static com.google.errorprone.matchers.ChildMultiMatcher.MatchType.AT_LEAST_ONE;
import static com.google.errorprone.matchers.Matchers.anyOf;
import static com.google.errorprone.matchers.Matchers.hasArguments;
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
// XXX: Also flag unverified chains that end with `StepVerifier.ContextExpectations`.
// XXX: Also flag ignored results in lambda expressions passed to AssertJ's `assertThatCode`, and to
// JUnit's `assertAll`, `assertDoesNotThrow` and `assertTimeout*`. These are currently exempt, just
// like those passed to `assertThatThrownBy`.
// XXX: Don't flag `StepVerifier`s and steps that are verified elsewhere, such as those returned by
// a method that also verifies them, those retrieved from a collection, and those held by a variable
// that is parenthesized or cast.
@AutoService(BugChecker.class)
@BugPattern(
    summary =
        """
        Verify `StepVerifier`s and assert `PublisherProbe` results, as otherwise the test asserts \
        nothing; use a timeout, and investigate any test that subsequently fails or hangs\
        """,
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
  private static final Matcher<MethodInvocationTree> HAS_STEP_VERIFIER_OR_STEP_ARGUMENT =
      hasArguments(AT_LEAST_ONE, IS_STEP_VERIFIER_OR_STEP);
  private static final Matcher<ExpressionTree> PUBLISHER_PROBE_QUERY =
      instanceMethod()
          .onDescendantOf("reactor.test.publisher.PublisherProbe")
          .namedAnyOf("wasCancelled", "wasRequested", "wasSubscribed");
  private static final Matcher<ExpressionTree> STEP_VERIFIER_VERIFY_LATER =
      instanceMethod().onDescendantOf("reactor.test.StepVerifier").named("verifyLater");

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

    if (STEP_VERIFIER_VERIFY_LATER.matches(tree, state)) {
      /* Calling `verify()` right away may hang, as subsequent code may yet have to emit signals. */
      return describeMatch(tree);
    }

    /*
     * Steps mutate the scenario they belong to, so one held by a variable or passed as an argument
     * may be verified later.
     */
    if (!IS_STEP_VERIFIER_OR_STEP.matches(tree, state)
        || IS_STEP_VERIFIER_OR_STEP.matches(ASTHelpers.getRootAssignable(tree), state)
        || HAS_STEP_VERIFIER_OR_STEP_ARGUMENT.matches(tree, state)) {
      return Description.NO_MATCH;
    }

    return describeMatch(
        tree,
        SuggestedFix.postfixWith(
            tree, IS_STEP_VERIFIER.matches(tree, state) ? ".verify()" : ".verifyComplete()"));
  }
}
