package tech.picnic.errorprone.guidelines.bugpatterns;

import static com.google.errorprone.BugPattern.LinkType.CUSTOM;
import static com.google.errorprone.BugPattern.SeverityLevel.WARNING;
import static com.google.errorprone.BugPattern.StandardTags.FRAGILE_CODE;
import static com.google.errorprone.matchers.ChildMultiMatcher.MatchType.AT_LEAST_ONE;
import static com.google.errorprone.matchers.Matchers.allOf;
import static com.google.errorprone.matchers.Matchers.annotations;
import static com.google.errorprone.matchers.Matchers.classLiteral;
import static com.google.errorprone.matchers.Matchers.hasAnnotation;
import static com.google.errorprone.matchers.Matchers.hasArgumentWithValue;
import static com.google.errorprone.matchers.Matchers.isSameType;
import static com.google.errorprone.matchers.Matchers.staticMethod;
import static java.util.Objects.requireNonNullElse;
import static tech.picnic.errorprone.utils.Documentation.BUG_PATTERNS_BASE_URL;

import com.google.auto.service.AutoService;
import com.google.errorprone.BugPattern;
import com.google.errorprone.VisitorState;
import com.google.errorprone.bugpatterns.BugChecker;
import com.google.errorprone.bugpatterns.BugChecker.VariableTreeMatcher;
import com.google.errorprone.matchers.Description;
import com.google.errorprone.matchers.Matcher;
import com.google.errorprone.matchers.MultiMatcher;
import com.google.errorprone.refaster.Refaster;
import com.google.errorprone.refaster.annotation.AfterTemplate;
import com.google.errorprone.refaster.annotation.BeforeTemplate;
import com.google.errorprone.refaster.annotation.NotMatches;
import com.google.errorprone.util.ASTHelpers;
import com.sun.source.tree.AnnotationTree;
import com.sun.source.tree.ClassTree;
import com.sun.source.tree.ExpressionTree;
import com.sun.source.tree.IdentifierTree;
import com.sun.source.tree.MethodInvocationTree;
import com.sun.source.tree.MethodTree;
import com.sun.source.tree.Tree;
import com.sun.source.tree.VariableTree;
import com.sun.source.util.TreePath;
import com.sun.source.util.TreeScanner;
import org.jspecify.annotations.Nullable;
import tech.picnic.errorprone.refaster.matchers.RequiresComputation;

/**
 * A {@link BugChecker} that flags {@code @AfterTemplate} parameters that are used more often than
 * in a corresponding {@code @BeforeTemplate} method.
 *
 * <p>Refaster replaces each use of a parameter with the matched expression, so such rules may cause
 * an expensive or side-effectful expression to be evaluated more often. {@code @BeforeTemplate}
 * parameters annotated {@code @NotMatches(RequiresComputation.class)} are disregarded.
 */
// XXX: Uses are counted irrespective of whether they are evaluated: each branch of a conditional
// contributes to the total, while a use inside a lambda expression counts once, even if the lambda
// expression may be invoked repeatedly.
@AutoService(BugChecker.class)
@BugPattern(
    summary = "Refaster rules should not cause expressions to be evaluated more often",
    link = BUG_PATTERNS_BASE_URL + "RefasterParameterReuse",
    linkType = CUSTOM,
    severity = WARNING,
    tags = FRAGILE_CODE)
public final class RefasterParameterReuse extends BugChecker implements VariableTreeMatcher {
  private static final long serialVersionUID = 1L;
  private static final Matcher<Tree> AFTER_TEMPLATE_METHOD = hasAnnotation(AfterTemplate.class);
  private static final Matcher<Tree> BEFORE_TEMPLATE_METHOD = hasAnnotation(BeforeTemplate.class);
  private static final Matcher<ExpressionTree> REFASTER_ANY_OF =
      staticMethod().onClass(Refaster.class.getCanonicalName()).named("anyOf");
  private static final MultiMatcher<VariableTree, AnnotationTree> REJECTS_COMPUTATION =
      annotations(
          AT_LEAST_ONE,
          allOf(
              isSameType(NotMatches.class),
              hasArgumentWithValue("value", classLiteral(isSameType(RequiresComputation.class)))));

  /** Instantiates a new {@link RefasterParameterReuse} instance. */
  public RefasterParameterReuse() {}

  @Override
  public Description matchVariable(VariableTree tree, VisitorState state) {
    TreePath parent = state.getPath().getParentPath();
    if (!AFTER_TEMPLATE_METHOD.matches(parent.getLeaf(), state)) {
      return Description.NO_MATCH;
    }

    int useCount = countUses(tree, parent.getLeaf(), state);
    return ((ClassTree) parent.getParentPath().getLeaf())
            .getMembers().stream()
                .filter(m -> BEFORE_TEMPLATE_METHOD.matches(m, state))
                .flatMap(m ->
                    ((MethodTree) m)
                        .getParameters().stream()
                            .filter(p -> p.getName().equals(tree.getName()))
                            .filter(p -> !REJECTS_COMPUTATION.matches(p, state))
                            .map(p -> countUses(p, m, state)))
                .anyMatch(count -> count < useCount)
        ? describeMatch(tree)
        : Description.NO_MATCH;
  }

  /** Returns the minimum use count across {@link Refaster#anyOf(Object[])} alternatives. */
  private static int countUses(VariableTree parameter, Tree method, VisitorState state) {
    return new TreeScanner<Integer, @Nullable Void>() {
      @Override
      public Integer visitIdentifier(IdentifierTree node, @Nullable Void unused) {
        return ASTHelpers.getSymbol(parameter).equals(ASTHelpers.getSymbol(node)) ? 1 : 0;
      }

      @Override
      public Integer visitMethodInvocation(MethodInvocationTree node, @Nullable Void unused) {
        return REFASTER_ANY_OF.matches(node, state)
            ? node.getArguments().stream()
                .mapToInt(a -> requireNonNullElse(scan(a, null), 0))
                .min()
                .orElse(0)
            : super.visitMethodInvocation(node, null);
      }

      @Override
      public Integer reduce(@Nullable Integer r1, @Nullable Integer r2) {
        return requireNonNullElse(r1, 0) + requireNonNullElse(r2, 0);
      }
    }.scan(method, null);
  }
}
