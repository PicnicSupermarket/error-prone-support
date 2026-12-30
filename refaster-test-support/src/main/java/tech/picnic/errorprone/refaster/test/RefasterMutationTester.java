package tech.picnic.errorprone.refaster.test;

import static com.google.errorprone.BugPattern.LinkType.NONE;
import static com.google.errorprone.BugPattern.SeverityLevel.ERROR;
import static com.google.errorprone.matchers.Matchers.anyOf;
import static com.google.errorprone.matchers.Matchers.hasAnnotation;
import static com.google.errorprone.matchers.Matchers.isType;
import static com.google.errorprone.matchers.Matchers.staticMethod;

import com.google.common.collect.ImmutableSet;
import com.google.errorprone.BugPattern;
import com.google.errorprone.CodeTransformer;
import com.google.errorprone.CompilationTestHelper;
import com.google.errorprone.VisitorState;
import com.google.errorprone.annotations.CanIgnoreReturnValue;
import com.google.errorprone.bugpatterns.BugChecker;
import com.google.errorprone.bugpatterns.BugChecker.ClassTreeMatcher;
import com.google.errorprone.fixes.ErrorProneEndPosTable;
import com.google.errorprone.fixes.Replacement;
import com.google.errorprone.matchers.Description;
import com.google.errorprone.matchers.Matcher;
import com.google.errorprone.refaster.Refaster;
import com.google.errorprone.refaster.RefasterRuleBuilderScanner;
import com.google.errorprone.refaster.annotation.BeforeTemplate;
import com.google.errorprone.refaster.annotation.Matches;
import com.google.errorprone.refaster.annotation.NotMatches;
import com.google.errorprone.util.ASTHelpers;
import com.sun.source.tree.AnnotationTree;
import com.sun.source.tree.ClassTree;
import com.sun.source.tree.ExpressionTree;
import com.sun.source.tree.Tree;
import com.sun.source.util.TreePath;
import com.sun.tools.javac.api.JavacTrees;
import com.sun.tools.javac.code.Symbol.ClassSymbol;
import com.sun.tools.javac.tree.JCTree;
import com.sun.tools.javac.tree.JCTree.JCAnnotation;
import com.sun.tools.javac.tree.JCTree.JCClassDecl;
import com.sun.tools.javac.tree.JCTree.JCExpression;
import com.sun.tools.javac.tree.JCTree.JCMethodInvocation;
import com.sun.tools.javac.tree.JCTree.JCVariableDecl;
import com.sun.tools.javac.tree.TreeScanner;
import com.sun.tools.javac.util.List;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import java.util.function.Consumer;

/**
 * A {@link BugChecker} that performs mutation testing of a Refaster rule collection, by flagging
 * code that can be dropped without affecting how the associated test input file is rewritten.
 *
 * <p>Any {@link BeforeTemplate} method, {@link Refaster#anyOf} argument, and {@link Matches} or
 * {@link NotMatches} constraint is considered. If such code can be dropped, then either the test
 * input file lacks a case for it, or it is redundant.
 */
// XXX: Consider also dropping `@Repeated` and swapping same-typed `@AfterTemplate` parameters.
// XXX: Code whose matches are all discarded by the `Refaster` check, due to overlap with other
// matches, isn't flagged. Consider covering this case.
@BugPattern(
    summary = "This code is untested or redundant, as dropping it does not fail any test",
    linkType = NONE,
    severity = ERROR)
public final class RefasterMutationTester extends BugChecker implements ClassTreeMatcher {
  private static final long serialVersionUID = 1L;
  private static final Matcher<Tree> IS_BEFORE_TEMPLATE =
      hasAnnotation(BeforeTemplate.class.getCanonicalName());
  private static final Matcher<AnnotationTree> IS_CONSTRAINT =
      anyOf(isType(Matches.class.getCanonicalName()), isType(NotMatches.class.getCanonicalName()));
  private static final Matcher<ExpressionTree> REFASTER_ANY_OF =
      staticMethod().onClass(Refaster.class.getCanonicalName()).named("anyOf");

  /** Instantiates a new {@link RefasterMutationTester} instance. */
  public RefasterMutationTester() {}

  /**
   * Verifies that no code can be dropped from the given Refaster rule collection without affecting
   * how its test input file is rewritten.
   *
   * <p>Rules without a test method are ignored; {@link RefasterRuleCollection#validate(Class)}
   * reports those.
   *
   * @param clazz The Refaster rule collection under test.
   * @param source The source file that defines the Refaster rule collection.
   * @throws IOException If the source file cannot be read.
   */
  public static void validate(Class<?> clazz, Path source) throws IOException {
    String inputResource = clazz.getSimpleName() + "TestInput.java";

    CompilationTestHelper.newInstance(RefasterMutationTester.class, clazz)
        .setArgs(
            "--add-exports=jdk.compiler/com.sun.tools.javac.tree=ALL-UNNAMED",
            "--add-exports=jdk.compiler/com.sun.tools.javac.util=ALL-UNNAMED")
        .addSourceLines(clazz.getSimpleName() + ".java", Files.readString(source))
        .addSourceLines(inputResource, RefasterRuleCollection.loadResource(clazz, inputResource))
        .doTest();
  }

  @Override
  public Description matchClass(ClassTree tree, VisitorState state) {
    findTestMethod(ASTHelpers.getSymbol(tree), state)
        .ifPresent(testMethod -> new RuleReducer((JCClassDecl) tree, testMethod, state).reduce());

    return Description.NO_MATCH;
  }

  private static Optional<TreePath> findTestMethod(ClassSymbol rule, VisitorState state) {
    return Optional.ofNullable(state.getSymbolFromString(rule.outermostClass().flatName() + "Test"))
        .map(testClass ->
            testClass.members().findFirst(state.getName("test" + rule.getSimpleName())))
        .map(JavacTrees.instance(state.context)::getPath);
  }

  /**
   * Drops code from a Refaster rule if this does not affect the rule's replacements.
   *
   * <p>Of multiple interchangeable templates or {@link Refaster#anyOf} arguments, the first is
   * retained.
   */
  private final class RuleReducer extends TreeScanner {
    private final JCClassDecl rule;
    private final TreePath testMethod;
    private final VisitorState state;
    private final ErrorProneEndPosTable endPositions;
    private final ImmutableSet<Replacement> replacements;

    RuleReducer(JCClassDecl rule, TreePath testMethod, VisitorState state) {
      this.rule = rule;
      this.testMethod = testMethod;
      this.state = state;
      endPositions = ErrorProneEndPosTable.create(testMethod.getCompilationUnit());
      replacements = getReplacements();
    }

    void reduce() {
      for (JCTree member : rule.defs.reverse()) {
        if (IS_BEFORE_TEMPLATE.matches(member, state)
            && !isSuppressed(member, state)
            && (isOnlyBeforeTemplate()
                || !drop(member, rule.defs, member, defs -> rule.defs = defs))) {
          scan(member);
        }
      }
    }

    @Override
    public void visitVarDef(JCVariableDecl tree) {
      for (JCAnnotation annotation : tree.mods.annotations) {
        if (IS_CONSTRAINT.matches(annotation, state)) {
          drop(
              annotation,
              tree.sym.getRawAttributes(),
              annotation.attribute,
              attributes -> {
                tree.sym.resetAnnotations();
                tree.sym.setDeclarationAttributes(attributes);
              });
        }
      }

      super.visitVarDef(tree);
    }

    @Override
    public void visitApply(JCMethodInvocation tree) {
      if (!REFASTER_ANY_OF.matches(tree, state)) {
        super.visitApply(tree);
        return;
      }

      for (JCExpression argument : tree.args.reverse()) {
        if (!drop(argument, tree.args, argument, args -> tree.args = args)) {
          scan(argument);
        }
      }
    }

    private boolean isOnlyBeforeTemplate() {
      return rule.defs.stream().filter(def -> IS_BEFORE_TEMPLATE.matches(def, state)).count() == 1;
    }

    @CanIgnoreReturnValue
    private <T> boolean drop(JCTree tree, List<T> elements, T element, Consumer<List<T>> updater) {
      updater.accept(List.filter(elements, element));
      if (!getReplacements().equals(replacements)) {
        updater.accept(elements);
        return false;
      }

      state.reportMatch(describeMatch(tree));
      return true;
    }

    private ImmutableSet<Replacement> getReplacements() {
      ImmutableSet.Builder<Replacement> result = ImmutableSet.builder();
      for (CodeTransformer transformer :
          RefasterRuleBuilderScanner.extractRules(rule, state.context)) {
        transformer.apply(
            testMethod,
            state.context,
            description ->
                description.fixes.forEach(fix -> result.addAll(fix.getReplacements(endPositions))));
      }
      return result.build();
    }
  }
}
