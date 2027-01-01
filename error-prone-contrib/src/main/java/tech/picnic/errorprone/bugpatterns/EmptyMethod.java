package tech.picnic.errorprone.bugpatterns;

import static com.google.errorprone.BugPattern.LinkType.CUSTOM;
import static com.google.errorprone.BugPattern.SeverityLevel.SUGGESTION;
import static com.google.errorprone.BugPattern.StandardTags.SIMPLIFICATION;
import static com.google.errorprone.matchers.ChildMultiMatcher.MatchType.AT_LEAST_ONE;
import static com.google.errorprone.matchers.Matchers.SERIALIZATION_METHODS;
import static com.google.errorprone.matchers.Matchers.annotations;
import static com.google.errorprone.matchers.Matchers.anyOf;
import static com.google.errorprone.matchers.Matchers.contains;
import static com.google.errorprone.matchers.Matchers.enclosingClass;
import static com.google.errorprone.matchers.Matchers.isType;
import static tech.picnic.errorprone.utils.Documentation.BUG_PATTERNS_BASE_URL;

import com.google.auto.service.AutoService;
import com.google.errorprone.BugPattern;
import com.google.errorprone.VisitorState;
import com.google.errorprone.bugpatterns.BugChecker;
import com.google.errorprone.bugpatterns.BugChecker.MethodTreeMatcher;
import com.google.errorprone.matchers.Description;
import com.google.errorprone.matchers.Matcher;
import com.google.errorprone.util.ASTHelpers;
import com.sun.source.tree.ExpressionTree;
import com.sun.source.tree.MethodTree;
import com.sun.source.tree.Tree;
import com.sun.tools.javac.code.Symbol.MethodSymbol;
import tech.picnic.errorprone.utils.SourceCode;

/** A {@link BugChecker} that flags empty methods that seemingly can simply be deleted. */
@AutoService(BugChecker.class)
@BugPattern(
    summary = "Empty method can likely be deleted",
    link = BUG_PATTERNS_BASE_URL + "EmptyMethod",
    linkType = CUSTOM,
    severity = SUGGESTION,
    tags = SIMPLIFICATION)
public final class EmptyMethod extends BugChecker implements MethodTreeMatcher {
  private static final long serialVersionUID = 1L;
  private static final Matcher<Tree> PERMITTED_ANNOTATION =
      annotations(
          AT_LEAST_ONE,
          anyOf(
              isType(Override.class.getCanonicalName()),
              isType("org.aspectj.lang.annotation.Pointcut")));
  private static final Matcher<Tree> IN_POSSIBLE_TEST_HELPER_CLASS =
      enclosingClass((tree, state) -> tree.getSimpleName().toString().contains("Test"));

  /** Instantiates a new {@link EmptyMethod} instance. */
  public EmptyMethod() {}

  @Override
  @SuppressWarnings("java:S1067" /* Chaining disjunctions like this does not impact readability. */)
  public Description matchMethod(MethodTree tree, VisitorState state) {
    if (tree.getBody() == null
        || !tree.getBody().getStatements().isEmpty()
        || ASTHelpers.containsComments(tree, state)
        || PERMITTED_ANNOTATION.matches(tree, state)
        || SERIALIZATION_METHODS.matches(tree, state)
        || IN_POSSIBLE_TEST_HELPER_CLASS.matches(tree, state)) {
      return Description.NO_MATCH;
    }

    MethodSymbol method = ASTHelpers.getSymbol(tree);
    if (ASTHelpers.methodCanBeOverridden(method)) {
      return Description.NO_MATCH;
    }

    Description.Builder description = buildDescription(tree);
    /* Annotated methods may be invoked reflectively, e.g. by a serialization framework. */
    if (method.isPrivate()
        && tree.getModifiers().getAnnotations().isEmpty()
        && !isUsedInCompilationUnit(method, state)) {
      description.addFix(SourceCode.deleteWithTrailingWhitespace(tree, state));
    }

    return description.build();
  }

  // XXX: Reflective usages, such as through `MethodHandles.Lookup#findStatic`, are detected only if
  // the same file contains a constant expression equal to the method's name. Usages by native code
  // aren't detected.
  private static boolean isUsedInCompilationUnit(MethodSymbol method, VisitorState state) {
    String name = method.getSimpleName().toString();
    return contains(
            ExpressionTree.class,
            (t, s) ->
                method.equals(ASTHelpers.getSymbol(t)) || name.equals(ASTHelpers.constValue(t)))
        .matches(state.getPath().getCompilationUnit(), state);
  }
}
