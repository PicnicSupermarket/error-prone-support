package tech.picnic.errorprone.refaster.test;

import static com.google.common.collect.ImmutableList.toImmutableList;
import static com.google.errorprone.BugPattern.LinkType.NONE;
import static com.google.errorprone.BugPattern.SeverityLevel.ERROR;
import static com.google.errorprone.matchers.Matchers.anyOf;
import static com.google.errorprone.matchers.Matchers.hasAnnotation;
import static com.google.errorprone.matchers.Matchers.isType;
import static com.google.errorprone.matchers.Matchers.staticMethod;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableSet;
import com.google.common.collect.Sets;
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
import com.google.errorprone.refaster.annotation.Repeated;
import com.google.errorprone.util.ASTHelpers;
import com.sun.source.tree.AnnotationTree;
import com.sun.source.tree.ClassTree;
import com.sun.source.tree.ExpressionTree;
import com.sun.source.tree.Tree;
import com.sun.source.util.TreePath;
import com.sun.tools.javac.api.JavacTrees;
import com.sun.tools.javac.code.Attribute;
import com.sun.tools.javac.code.Symbol.ClassSymbol;
import com.sun.tools.javac.code.Symbol.VarSymbol;
import com.sun.tools.javac.tree.JCTree;
import com.sun.tools.javac.tree.JCTree.JCAnnotation;
import com.sun.tools.javac.tree.JCTree.JCClassDecl;
import com.sun.tools.javac.tree.JCTree.JCExpression;
import com.sun.tools.javac.tree.JCTree.JCIdent;
import com.sun.tools.javac.tree.JCTree.JCMethodDecl;
import com.sun.tools.javac.tree.JCTree.JCMethodInvocation;
import com.sun.tools.javac.tree.JCTree.JCVariableDecl;
import com.sun.tools.javac.tree.TreeScanner;
import com.sun.tools.javac.tree.TreeTranslator;
import com.sun.tools.javac.util.List;
import com.sun.tools.javac.util.Name;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Predicate;

/**
 * A {@link BugChecker} that performs mutation testing of a Refaster rule collection, by flagging
 * code that can be changed without affecting how the associated test input file is rewritten.
 *
 * <p>The following changes are considered:
 *
 * <ul>
 *   <li>Dropping a {@link BeforeTemplate} method, a {@link Refaster#anyOf} argument, or a {@link
 *       Matches}, {@link NotMatches} or {@link Repeated} annotation.
 *   <li>Swapping two parameters of the same type, within a {@link BeforeTemplate} method or {@link
 *       Refaster#anyOf} argument.
 * </ul>
 *
 * <p>If such a change has no effect, then either the test input file lacks a case for the code, or
 * the code is redundant.
 */
// XXX: Code whose matches are all discarded by the `Refaster` check, due to overlap with other
// matches, isn't flagged. Consider covering this case.
@BugPattern(
    summary = "This code is untested or redundant, as changing it does not fail any test",
    linkType = NONE,
    severity = ERROR)
public final class RefasterMutationTester extends BugChecker implements ClassTreeMatcher {
  private static final long serialVersionUID = 1L;
  private static final Matcher<Tree> IS_BEFORE_TEMPLATE =
      hasAnnotation(BeforeTemplate.class.getCanonicalName());
  private static final Matcher<AnnotationTree> IS_CONSTRAINT =
      anyOf(isType(Matches.class.getCanonicalName()), isType(NotMatches.class.getCanonicalName()));
  private static final Matcher<AnnotationTree> IS_REPEATED =
      isType(Repeated.class.getCanonicalName());
  private static final Matcher<ExpressionTree> REFASTER_ANY_OF =
      staticMethod().onClass(Refaster.class.getCanonicalName()).named("anyOf");
  private static final Matcher<ExpressionTree> REFASTER_AS_VARARGS =
      staticMethod().onClass(Refaster.class.getCanonicalName()).named("asVarargs");

  /** Instantiates a new {@link RefasterMutationTester} instance. */
  public RefasterMutationTester() {}

  /**
   * Verifies that no code of the given Refaster rule collection can be changed without affecting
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
        .ifPresent(testMethod -> new RuleMutator((JCClassDecl) tree, testMethod, state).mutate());

    return Description.NO_MATCH;
  }

  private static Optional<TreePath> findTestMethod(ClassSymbol rule, VisitorState state) {
    return Optional.ofNullable(state.getSymbolFromString(rule.outermostClass().flatName() + "Test"))
        .map(testClass ->
            testClass.members().findFirst(state.getName("test" + rule.getSimpleName())))
        .map(JavacTrees.instance(state.context)::getPath);
  }

  /**
   * Flags changes to a Refaster rule that do not affect the rule's replacements.
   *
   * <p>Of multiple interchangeable templates or {@link Refaster#anyOf} arguments, the first is not
   * flagged.
   */
  private final class RuleMutator extends TreeScanner {
    private final JCClassDecl rule;
    private final TreePath testMethod;
    private final VisitorState state;
    private final ErrorProneEndPosTable endPositions;
    private final ImmutableSet<Replacement> replacements;
    private final Deque<Runnable> undoActions = new ArrayDeque<>();
    private JCMethodDecl template;

    RuleMutator(JCClassDecl rule, TreePath testMethod, VisitorState state) {
      this.rule = rule;
      this.testMethod = testMethod;
      this.state = state;
      endPositions = ErrorProneEndPosTable.create(testMethod.getCompilationUnit());
      replacements = getReplacements();
    }

    void mutate() {
      for (JCTree member : rule.defs.reverse()) {
        if (IS_BEFORE_TEMPLATE.matches(member, state)
            && !isSuppressed(member, state)
            && (isOnlyBeforeTemplate()
                || !drop(member, rule.defs, member, defs -> rule.defs = defs))) {
          template = (JCMethodDecl) member;
          swapParameters(template);
          scan(template);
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
              attributes -> setAttributes(tree.sym, attributes));
        } else if (IS_REPEATED.matches(annotation, state)) {
          List<JCTree> defs = rule.defs;
          rule.defs = getDefs(def -> def == template || !IS_BEFORE_TEMPLATE.matches(def, state));
          new RuleMutator(rule, testMethod, state).dropRepeated(annotation, tree.name);
          rule.defs = defs;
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
          swapParameters(argument);
          scan(argument);
        }
      }
    }

    private boolean isOnlyBeforeTemplate() {
      return rule.defs.stream().filter(def -> IS_BEFORE_TEMPLATE.matches(def, state)).count() == 1;
    }

    /** Swaps any two same-typed parameters that the given code and the replacement code use. */
    private void swapParameters(JCTree tree) {
      Set<Name> identifiers =
          Sets.intersection(
              getIdentifiers(List.of(tree)),
              getIdentifiers(getDefs(def -> !IS_BEFORE_TEMPLATE.matches(def, state))));
      ImmutableList<VarSymbol> parameters =
          template.sym.params().stream()
              .filter(parameter -> identifiers.contains(parameter.name))
              .filter(parameter -> !ASTHelpers.hasAnnotation(parameter, Repeated.class, state))
              .collect(toImmutableList());

      for (VarSymbol first : parameters) {
        for (VarSymbol second : parameters) {
          if (first.pos < second.pos && ASTHelpers.isSameType(first.type, second.type, state)) {
            mutate(
                tree,
                String.format("Swapping `%s` and `%s`", first, second),
                () -> swapParameters(tree, first, second));
          }
        }
      }
    }

    private void swapParameters(JCTree tree, VarSymbol first, VarSymbol second) {
      new TreeScanner() {
        @Override
        public void visitIdent(JCIdent tree) {
          if (tree.sym == first || tree.sym == second) {
            set(
                tree.sym,
                tree.sym == first ? second : first,
                symbol -> {
                  tree.sym = symbol;
                  tree.name = symbol.name;
                });
          }
        }
      }.scan(tree);
    }

    private static ImmutableSet<Name> getIdentifiers(List<JCTree> trees) {
      ImmutableSet.Builder<Name> identifiers = ImmutableSet.builder();
      new TreeScanner() {
        @Override
        public void visitIdent(JCIdent tree) {
          identifiers.add(tree.name);
        }
      }.scan(trees);
      return identifiers.build();
    }

    private List<JCTree> getDefs(Predicate<JCTree> filter) {
      return List.from(rule.defs.stream().filter(filter).collect(toImmutableList()));
    }

    /** Drops {@link Repeated} from the named parameter of all templates. */
    private void dropRepeated(JCAnnotation annotation, Name parameter) {
      mutate(
          annotation,
          "Dropping this code",
          () ->
              new TreeTranslator() {
                @Override
                public void visitVarDef(JCVariableDecl tree) {
                  super.visitVarDef(tree);
                  if (tree.name.equals(parameter)) {
                    List<Attribute.Compound> attributes = tree.sym.getRawAttributes();
                    set(
                        attributes,
                        List.from(
                            attributes.stream()
                                .filter(attribute -> attribute.type.tsym != annotation.type.tsym)
                                .collect(toImmutableList())),
                        newAttributes -> setAttributes(tree.sym, newAttributes));
                  }
                }

                @Override
                public void visitApply(JCMethodInvocation tree) {
                  super.visitApply(tree);
                  if (REFASTER_AS_VARARGS.matches(tree, state)
                      && ((JCIdent) tree.args.head).name.equals(parameter)) {
                    result = tree.args.head;
                    undoActions.push(() -> replace(tree.args.head, tree));
                  }
                }
              }.translate(rule));
    }

    private void replace(JCTree identifier, JCTree replacement) {
      new TreeTranslator() {
        @Override
        public void visitIdent(JCIdent tree) {
          result = tree == identifier ? replacement : tree;
        }
      }.translate(rule);
    }

    private void setAttributes(VarSymbol symbol, List<Attribute.Compound> attributes) {
      symbol.resetAnnotations();
      symbol.setDeclarationAttributes(attributes);
    }

    @CanIgnoreReturnValue
    private <T> boolean drop(JCTree tree, List<T> elements, T element, Consumer<List<T>> setter) {
      List<T> otherElements = List.filter(elements, element);
      if (!mutate(tree, "Dropping this code", () -> set(elements, otherElements, setter))) {
        return false;
      }

      setter.accept(otherElements);
      return true;
    }

    private <T> void set(T oldValue, T newValue, Consumer<T> setter) {
      setter.accept(newValue);
      undoActions.push(() -> setter.accept(oldValue));
    }

    /** Tells whether the given mutation survives, and if so, reports it. */
    @CanIgnoreReturnValue
    private boolean mutate(JCTree tree, String description, Runnable mutation) {
      mutation.run();
      boolean survives = getReplacements().equals(replacements);
      undoActions.forEach(Runnable::run);
      undoActions.clear();

      if (survives) {
        state.reportMatch(
            buildDescription(tree).setMessage(description + " does not fail any test").build());
      }
      return survives;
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
