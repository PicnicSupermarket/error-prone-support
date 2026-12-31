package tech.picnic.errorprone.refaster.test;

import static com.google.common.collect.ImmutableList.toImmutableList;
import static com.google.errorprone.BugPattern.LinkType.NONE;
import static com.google.errorprone.BugPattern.SeverityLevel.ERROR;
import static com.google.errorprone.matchers.Matchers.anyOf;
import static com.google.errorprone.matchers.Matchers.hasAnnotation;
import static com.google.errorprone.matchers.Matchers.isType;
import static com.google.errorprone.matchers.Matchers.staticMethod;
import static java.util.Objects.requireNonNull;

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
import com.google.errorprone.refaster.annotation.AfterTemplate;
import com.google.errorprone.refaster.annotation.AlsoNegation;
import com.google.errorprone.refaster.annotation.BeforeTemplate;
import com.google.errorprone.refaster.annotation.Matches;
import com.google.errorprone.refaster.annotation.NotMatches;
import com.google.errorprone.refaster.annotation.Repeated;
import com.google.errorprone.suppliers.Supplier;
import com.google.errorprone.util.ASTHelpers;
import com.sun.source.tree.AnnotationTree;
import com.sun.source.tree.ClassTree;
import com.sun.source.tree.ExpressionTree;
import com.sun.source.tree.Tree;
import com.sun.source.util.TreePath;
import com.sun.tools.javac.api.JavacTrees;
import com.sun.tools.javac.code.Attribute;
import com.sun.tools.javac.code.Flags;
import com.sun.tools.javac.code.Symbol;
import com.sun.tools.javac.code.Symbol.ClassSymbol;
import com.sun.tools.javac.code.Symbol.MethodSymbol;
import com.sun.tools.javac.code.Symbol.VarSymbol;
import com.sun.tools.javac.code.Type;
import com.sun.tools.javac.tree.JCTree;
import com.sun.tools.javac.tree.JCTree.JCAnnotation;
import com.sun.tools.javac.tree.JCTree.JCClassDecl;
import com.sun.tools.javac.tree.JCTree.JCExpression;
import com.sun.tools.javac.tree.JCTree.JCIdent;
import com.sun.tools.javac.tree.JCTree.JCMethodDecl;
import com.sun.tools.javac.tree.JCTree.JCMethodInvocation;
import com.sun.tools.javac.tree.JCTree.JCModifiers;
import com.sun.tools.javac.tree.JCTree.JCNewClass;
import com.sun.tools.javac.tree.JCTree.JCVariableDecl;
import com.sun.tools.javac.tree.TreeMaker;
import com.sun.tools.javac.tree.TreeScanner;
import com.sun.tools.javac.tree.TreeTranslator;
import com.sun.tools.javac.util.List;
import com.sun.tools.javac.util.Name;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.stream.IntStream;

/**
 * A {@link BugChecker} that performs mutation testing of a Refaster rule collection, by flagging
 * code that can be changed without affecting how the associated test input file is rewritten.
 *
 * <p>The following changes are considered:
 *
 * <ul>
 *   <li>Dropping a {@link BeforeTemplate} method, a {@link Refaster#anyOf} argument, or an {@link
 *       AlsoNegation}, {@link Matches} or {@link NotMatches} annotation.
 *   <li>Having a {@link Repeated} parameter match exactly one argument.
 *   <li>Swapping two non-repeated parameters of the same erased type that the replacement also
 *       uses, within a {@link BeforeTemplate} method or {@link Refaster#anyOf} argument.
 * </ul>
 *
 * <p>If such a change has no effect, then either the test input file lacks a case for the code, or
 * the code is redundant.
 *
 * <p>Additionally flagged are {@link BeforeTemplate} method expressions that invoke a method or
 * constructor for which a more specific overload exists, if that overload applies to some of the
 * template's arguments. Such invocations are not matched. This does not concern deprecated
 * overloads, nor those that any rule's test uses.
 */
// XXX: Code whose matches are all discarded by the `Refaster` check, due to overlap with other
// matches, isn't flagged. Consider covering this case.
// XXX: Refaster treats all templates as blocks if an earlier one is a block. Dropping the latter
// may thus change how the others are matched, causing it to not be flagged, or an exception.
// Consider covering this case.
// XXX: `@Placeholder#allowsIdentity` and `@MayOptionallyUse` aren't flagged. Dropping these rarely
// affects a test, while a test for these would mostly cover Refaster itself.
// XXX: More specific overloads that are declared by a supertype, or that are invoked with a
// differing number of varargs elements, aren't flagged. Consider covering these cases.
@BugPattern(
    summary = "This code is untested or redundant, as changing it does not fail any test",
    linkType = NONE,
    severity = ERROR)
public final class RefasterMutationTester extends BugChecker implements ClassTreeMatcher {
  private static final long serialVersionUID = 1L;
  private static final Matcher<Tree> IS_BEFORE_TEMPLATE =
      hasAnnotation(BeforeTemplate.class.getCanonicalName());
  private static final Matcher<Tree> IS_AFTER_TEMPLATE =
      hasAnnotation(AfterTemplate.class.getCanonicalName());
  private static final Matcher<AnnotationTree> IS_ALSO_NEGATION_OR_CONSTRAINT =
      anyOf(
          isType(AlsoNegation.class.getCanonicalName()),
          isType(Matches.class.getCanonicalName()),
          isType(NotMatches.class.getCanonicalName()));
  private static final Matcher<ExpressionTree> REFASTER_ANY_OF =
      staticMethod().onClass(Refaster.class.getCanonicalName()).named("anyOf");
  private static final Matcher<ExpressionTree> REFASTER_AS_VARARGS =
      staticMethod().onClass(Refaster.class.getCanonicalName()).named("asVarargs");
  private static final Supplier<Symbol> REFASTER_ANY_OF_METHOD =
      VisitorState.memoize(state ->
          requireNonNull(
                  state.getSymbolFromString(Refaster.class.getCanonicalName()),
                  "`Refaster` not found")
              .members()
              .findFirst(state.getName("anyOf")));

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
    private List<VarSymbol> templateParameters = List.nil();

    RuleMutator(JCClassDecl rule, TreePath testMethod, VisitorState state) {
      this.rule = rule;
      this.testMethod = testMethod;
      this.state = state;
      endPositions = ErrorProneEndPosTable.create(testMethod.getCompilationUnit());
      replacements = getReplacements();
    }

    void mutate() {
      for (JCTree member : rule.defs.reverse()) {
        if (!(member instanceof JCMethodDecl method) || isSuppressed(method, state)) {
          continue;
        }

        dropAnnotations(method.mods, method.sym);
        if (IS_BEFORE_TEMPLATE.matches(method, state)
            && (isOnlyBeforeTemplate()
                || !drop(method, rule.defs, method, defs -> rule.defs = defs))) {
          templateParameters = method.sym.params();
          swapParameters(method);
          scan(method);
        }
      }
    }

    @Override
    public void visitVarDef(JCVariableDecl tree) {
      dropAnnotations(tree.mods, tree.sym);
      super.visitVarDef(tree);
    }

    @Override
    public void visitNewClass(JCNewClass tree) {
      checkOverloads(tree, tree.constructor, tree.args);
      super.visitNewClass(tree);
    }

    @Override
    public void visitApply(JCMethodInvocation tree) {
      if (REFASTER_AS_VARARGS.matches(tree, state)) {
        limitToOneArgument(tree);
        return;
      }

      if (!REFASTER_ANY_OF.matches(tree, state)) {
        checkOverloads(tree, ASTHelpers.getSymbol(tree), tree.args);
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

    @Override
    public void visitIdent(JCIdent tree) {
      if (ASTHelpers.hasAnnotation(tree.sym, Repeated.class.getCanonicalName(), state)) {
        limitToOneArgument(tree);
      }
    }

    private void checkOverloads(JCTree tree, Symbol method, List<JCExpression> arguments) {
      for (Symbol overload : method.owner.members().getSymbolsByName(method.name)) {
        if (overload.kind == method.kind
            && overload != method
            && overload.isPublic()
            && !overload.isDeprecated()
            && (overload.flags() & Flags.SYNTHETIC) == 0
            && isMoreSpecific(overload, method, arguments)
            && !getTestedMethods().contains(overload)) {
          state.reportMatch(
              buildDescription(tree).setMessage("No test covers overload `%s`", overload).build());
        }
      }
    }

    private boolean isMoreSpecific(Symbol overload, Symbol method, List<JCExpression> arguments) {
      List<Type> overloadTypes = overload.type.getParameterTypes();
      List<Type> types = method.type.getParameterTypes();
      return overloadTypes.size() == arguments.size()
          && types.size() == arguments.size()
          && IntStream.range(0, arguments.size())
              .allMatch(i ->
                  ASTHelpers.isSameType(overloadTypes.get(i), types.get(i), state)
                      || isNarrower(overloadTypes.get(i), arguments.get(i))
                      || (ASTHelpers.isSubtype(arguments.get(i).type, overloadTypes.get(i), state)
                          && ASTHelpers.isSubtype(overloadTypes.get(i), types.get(i), state)));
    }

    /**
     * Tells whether the type is a subtype of that of the given template parameter.
     *
     * <p>Parameters that accept any object are ignored, as the overloads that these don't match
     * tend to have different semantics.
     */
    private boolean isNarrower(Type type, JCExpression argument) {
      return argument instanceof JCIdent identifier
          && templateParameters.contains(identifier.sym)
          && !ASTHelpers.isSameType(identifier.type, state.getSymtab().objectType, state)
          && ASTHelpers.isSubtype(type, identifier.type, state);
    }

    /** Returns the methods used by any rule's test. */
    private ImmutableSet<Symbol> getTestedMethods() {
      ImmutableSet.Builder<Symbol> methods = ImmutableSet.builder();
      new TreeScanner() {
        @Override
        public void scan(JCTree tree) {
          if (ASTHelpers.getSymbol(tree) instanceof MethodSymbol method) {
            methods.add(method);
          }
          super.scan(tree);
        }
      }.scan((JCTree) testMethod.getParentPath().getLeaf());
      return methods.build();
    }

    private boolean isOnlyBeforeTemplate() {
      return rule.defs.stream().filter(def -> IS_BEFORE_TEMPLATE.matches(def, state)).count() == 1;
    }

    /**
     * Swaps any two same-typed, non-repeated parameters that the given code and the replacement
     * code use.
     */
    private void swapParameters(JCTree tree) {
      Set<Name> identifiers =
          Sets.intersection(
              getIdentifiers(List.of(tree)),
              getIdentifiers(getDefs(def -> !IS_BEFORE_TEMPLATE.matches(def, state))));
      ImmutableList<VarSymbol> parameters =
          templateParameters.stream()
              .filter(parameter -> identifiers.contains(parameter.name))
              .filter(parameter ->
                  !ASTHelpers.hasAnnotation(parameter, Repeated.class.getCanonicalName(), state))
              .collect(toImmutableList());

      for (VarSymbol first : parameters) {
        for (VarSymbol second : parameters) {
          if (first.pos < second.pos && ASTHelpers.isSameType(first.type, second.type, state)) {
            // XXX: Pitest exchanges `first` and `second` here. That mutant can't be killed, as the
            // swap is symmetric.
            Runnable swap =
                () ->
                    new TreeScanner() {
                      @Override
                      public void visitIdent(JCIdent tree) {
                        if (tree.sym == first || tree.sym == second) {
                          tree.sym = tree.sym == first ? second : first;
                          tree.name = tree.sym.name;
                        }
                      }
                    }.scan(tree);
            checkMutation(tree, "Swapping `%s` and `%s`".formatted(first, second), swap, swap);
          }
        }
      }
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

    /**
     * Wraps the given repeated parameter in {@link Refaster#anyOf}, such that it matches exactly
     * one argument.
     *
     * <p>The replacement code can't refer to such an argument, so only the matches are compared.
     */
    private void limitToOneArgument(JCExpression parameter) {
      TreeMaker maker = state.getTreeMaker();
      JCTree argument =
          maker.Apply(
              List.nil(), maker.QualIdent(REFASTER_ANY_OF_METHOD.get(state)), List.of(parameter));

      List<JCTree> defs = rule.defs;
      rule.defs = getDefs(def -> !IS_AFTER_TEMPLATE.matches(def, state));
      new RuleMutator(rule, testMethod, state)
          .checkMutation(
              parameter, "Matching one argument", () -> replace(parameter, argument), () -> {});
      replace(argument, parameter);
      rule.defs = defs;
    }

    private void replace(JCTree original, JCTree replacement) {
      new TreeTranslator() {
        @CanIgnoreReturnValue
        @Override
        @SuppressWarnings("unchecked" /* The replacement is an expression, like the original. */)
        public <T extends JCTree> T translate(T tree) {
          return tree == original ? (T) replacement : super.translate(tree);
        }
      }.translate(rule);
    }

    private void dropAnnotations(JCModifiers modifiers, Symbol symbol) {
      for (JCAnnotation annotation : modifiers.annotations) {
        if (IS_ALSO_NEGATION_OR_CONSTRAINT.matches(annotation, state)) {
          drop(
              annotation,
              symbol.getRawAttributes(),
              annotation.attribute,
              attributes -> setAttributes(symbol, attributes));
        }
      }
    }

    private static void setAttributes(Symbol symbol, List<Attribute.Compound> attributes) {
      symbol.resetAnnotations();
      symbol.setDeclarationAttributes(attributes);
    }

    @CanIgnoreReturnValue
    private <T> boolean drop(JCTree tree, List<T> elements, T element, Consumer<List<T>> setter) {
      return checkMutation(
          tree,
          "Dropping this code",
          () -> setter.accept(List.filter(elements, element)),
          () -> setter.accept(elements));
    }

    /** Applies the given mutation, and either reports or undoes it. */
    @CanIgnoreReturnValue
    private boolean checkMutation(
        JCTree tree, String description, Runnable mutation, Runnable undo) {
      mutation.run();
      if (!getReplacements().equals(replacements)) {
        undo.run();
        return false;
      }

      state.reportMatch(
          buildDescription(tree).setMessage(description + " does not fail any test").build());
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
