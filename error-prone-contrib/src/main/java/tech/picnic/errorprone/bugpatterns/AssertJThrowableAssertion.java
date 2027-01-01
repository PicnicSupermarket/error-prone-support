package tech.picnic.errorprone.bugpatterns;

import static com.google.errorprone.BugPattern.LinkType.CUSTOM;
import static com.google.errorprone.BugPattern.SeverityLevel.SUGGESTION;
import static com.google.errorprone.BugPattern.StandardTags.STYLE;
import static com.google.errorprone.matchers.Matchers.instanceMethod;
import static com.google.errorprone.matchers.Matchers.staticMethod;
import static java.util.Objects.requireNonNull;
import static tech.picnic.errorprone.utils.Documentation.BUG_PATTERNS_BASE_URL;

import com.google.auto.service.AutoService;
import com.google.common.collect.ImmutableMap;
import com.google.common.collect.Iterables;
import com.google.errorprone.BugPattern;
import com.google.errorprone.VisitorState;
import com.google.errorprone.annotations.Var;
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
import com.sun.tools.javac.code.Type;
import tech.picnic.errorprone.utils.SourceCode;

/**
 * A {@link BugChecker} that flags AssertJ exception assertions that do not use {@link
 * org.assertj.core.api.Assertions#assertThatThrownBy}.
 *
 * <p>This bug checker cannot be replaced with Refaster rules, as those match a fixed number of
 * method invocations. A rule that rewrites only the first part of an assertion may yield code that
 * does not compile.
 */
// XXX: Also flag assertions for which a description is specified prior to the `isThrownBy`
// invocation.
// XXX: Also flag assertions that start with a method not declared by `Assertions` itself, such as
// `BDDAssertions#thenExceptionOfType` and `WithAssertions#assertThatExceptionOfType`.
// XXX: The suggested fix drops any comments between the start of the assertion and the argument of
// `isThrownBy`.
// XXX: Some chains are skipped though they could be rewritten: those of which the value is used
// through a trailing `.actual()` invocation (using `asInstanceOf(throwable(..))` would retain the
// type), and those with a raw `Class` argument that don't require `throwable(..)`.
@AutoService(BugChecker.class)
@BugPattern(
    summary = "Prefer `assertThatThrownBy(...)` over less idiomatic exception assertions",
    link = BUG_PATTERNS_BASE_URL + "AssertJThrowableAssertion",
    linkType = CUSTOM,
    severity = SUGGESTION,
    tags = STYLE)
public final class AssertJThrowableAssertion extends BugChecker
    implements MethodInvocationTreeMatcher {
  private static final long serialVersionUID = 1L;
  private static final ImmutableMap<String, String> REPLACEMENT_METHODS =
      ImmutableMap.<String, String>builder()
          .put("havingCause", "cause")
          .put("havingRootCause", "rootCause")
          .put("withCause", "hasCause")
          .put("withCauseExactlyInstanceOf", "hasCauseExactlyInstanceOf")
          .put("withCauseInstanceOf", "hasCauseInstanceOf")
          .put("withMessage", "hasMessage")
          .put("withMessageContaining", "hasMessageContaining")
          .put("withMessageContainingAll", "hasMessageContainingAll")
          .put("withMessageEndingWith", "hasMessageEndingWith")
          .put("withMessageMatching", "hasMessageMatching")
          .put("withMessageNotContaining", "hasMessageNotContaining")
          .put("withMessageNotContainingAny", "hasMessageNotContainingAny")
          .put("withMessageStartingWith", "hasMessageStartingWith")
          .put("withNoCause", "hasNoCause")
          .put("withRootCauseExactlyInstanceOf", "hasRootCauseExactlyInstanceOf")
          .put("withRootCauseInstanceOf", "hasRootCauseInstanceOf")
          .put("withStackTraceContaining", "hasStackTraceContaining")
          .buildOrThrow();
  private static final Matcher<ExpressionTree> ASSERTIONS_METHOD =
      staticMethod().onClass("org.assertj.core.api.Assertions");
  private static final Matcher<ExpressionTree> IS_THROWN_BY =
      instanceMethod().onExactClass("org.assertj.core.api.ThrowableTypeAssert").named("isThrownBy");
  private static final Matcher<ExpressionTree> REPLACEABLE_METHOD =
      instanceMethod()
          .onExactClass("org.assertj.core.api.ThrowableAssertAlternative")
          .namedAnyOf(REPLACEMENT_METHODS.keySet());

  /** Instantiates a new {@link AssertJThrowableAssertion} instance. */
  public AssertJThrowableAssertion() {}

  @Override
  public Description matchMethodInvocation(MethodInvocationTree tree, VisitorState state) {
    if (!UnusedReturnValueMatcher.isReturnValueUnused(tree, state)) {
      /* Rewriting this expression would change the type of a value that's used elsewhere. */
      return Description.NO_MATCH;
    }

    SuggestedFix.Builder fix = SuggestedFix.builder();
    @Var boolean mayRequireExceptionType = false;
    @Var ExpressionTree current = tree;
    while (current instanceof MethodInvocationTree call && !IS_THROWN_BY.matches(call, state)) {
      if (REPLACEABLE_METHOD.matches(call, state)) {
        fix.merge(SuggestedFixes.renameMethodInvocation(call, getReplacementMethod(call), state));
      } else {
        /* This inherited method may accept e.g. a `Consumer` of the specific exception type. */
        mayRequireExceptionType = true;
      }
      current = ASTHelpers.getReceiver(call);
    }

    if (!(current instanceof MethodInvocationTree isThrownBy)
        || !(ASTHelpers.getReceiver(isThrownBy) instanceof MethodInvocationTree subject)
        || !ASSERTIONS_METHOD.matches(subject, state)
        || requireNonNull(ASTHelpers.getType(subject), "Missing type").isRaw()) {
      return Description.NO_MATCH;
    }

    String assertThatThrownBy =
        SuggestedFixes.qualifyStaticImport(
            "org.assertj.core.api.Assertions.assertThatThrownBy", fix, state);
    String exceptionType = getExceptionType(subject, fix, state);
    String typeAssertion =
        mayRequireExceptionType
            ? "asInstanceOf(%s(%s))"
                .formatted(
                    SuggestedFixes.qualifyStaticImport(
                        "org.assertj.core.api.InstanceOfAssertFactories.throwable", fix, state),
                    exceptionType)
            : "isInstanceOf(%s)".formatted(exceptionType);
    return describeMatch(
        tree,
        fix.replace(
                ASTHelpers.getStartPosition(subject),
                ASTHelpers.getStartPosition(Iterables.getOnlyElement(isThrownBy.getArguments())),
                assertThatThrownBy + '(')
            .postfixWith(isThrownBy, '.' + typeAssertion)
            .build());
  }

  private static String getReplacementMethod(MethodInvocationTree tree) {
    return requireNonNull(
        REPLACEMENT_METHODS.get(ASTHelpers.getSymbol(tree).getSimpleName().toString()),
        "Unexpected method name");
  }

  private static String getExceptionType(
      MethodInvocationTree subject, SuggestedFix.Builder fix, VisitorState state) {
    if (!subject.getArguments().isEmpty()) {
      return SourceCode.treeToString(Iterables.getOnlyElement(subject.getArguments()), state);
    }

    Type type =
        Iterables.getOnlyElement(
            requireNonNull(ASTHelpers.getType(subject), "Missing type").getTypeArguments());
    return SuggestedFixes.qualifyType(state, fix, type) + ".class";
  }
}
