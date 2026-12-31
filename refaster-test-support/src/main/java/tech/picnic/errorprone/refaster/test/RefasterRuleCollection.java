package tech.picnic.errorprone.refaster.test;

import static com.google.common.base.Preconditions.checkState;
import static com.google.common.collect.ImmutableList.toImmutableList;
import static com.google.common.collect.ImmutableListMultimap.toImmutableListMultimap;
import static com.google.common.collect.ImmutableSet.toImmutableSet;
import static com.google.common.collect.ImmutableSortedSet.toImmutableSortedSet;
import static com.google.errorprone.BugPattern.LinkType.NONE;
import static com.google.errorprone.BugPattern.SeverityLevel.ERROR;
import static java.nio.charset.StandardCharsets.UTF_8;
import static java.util.Comparator.comparingInt;
import static java.util.Comparator.naturalOrder;
import static tech.picnic.errorprone.refaster.runner.Refaster.INCLUDED_RULES_PATTERN_FLAG;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableListMultimap;
import com.google.common.collect.ImmutableMap;
import com.google.common.collect.ImmutableSet;
import com.google.common.collect.ImmutableSortedSet;
import com.google.common.collect.Range;
import com.google.common.collect.Sets;
import com.google.common.io.Resources;
import com.google.errorprone.BugCheckerRefactoringTestHelper;
import com.google.errorprone.BugPattern;
import com.google.errorprone.ErrorProneFlags;
import com.google.errorprone.VisitorState;
import com.google.errorprone.bugpatterns.BugChecker;
import com.google.errorprone.bugpatterns.BugChecker.CompilationUnitTreeMatcher;
import com.google.errorprone.fixes.SuggestedFix;
import com.google.errorprone.matchers.Description;
import com.google.errorprone.util.ASTHelpers;
import com.sun.source.tree.ClassTree;
import com.sun.source.tree.CompilationUnitTree;
import com.sun.source.tree.LineMap;
import com.sun.source.tree.MethodTree;
import com.sun.source.tree.Tree;
import com.sun.source.util.TreeScanner;
import com.sun.tools.javac.tree.JCTree.JCCompilationUnit;
import com.sun.tools.javac.util.Position;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;
import javax.inject.Inject;
import org.jspecify.annotations.Nullable;
import tech.picnic.errorprone.refaster.runner.CodeTransformers;
import tech.picnic.errorprone.refaster.runner.Refaster;

/**
 * A {@link BugChecker} that applies a Refaster rule collection to an associated test input file by
 * delegating to the {@link Refaster} checker, and subsequently validates that each rule modifies
 * exactly one distinct method, as indicated by each method's name.
 *
 * <p>The test input and output files must be classpath resources located in the same package as the
 * rule collection class. Their names are derived from the rule collection class by suffixing {@code
 * TestInput.java} and {@code TestOutput.java}, respectively. Each test method's name must be
 * derived from the rule that modifies said method by prefixing {@code test}.
 */
// XXX: This check currently only validates that one `Refaster.anyOf` branch in one
// `@BeforeTemplate` method is covered by a test. Review how we can make sure that _all_
// `@BeforeTemplate` methods and `Refaster.anyOf` branches are covered.
// XXX: Look into replacing this setup with another that allows test cases to be co-located
// with/nested within the rules. This way any rule change only requires modifications in a single
// place, rather than in three.
@BugPattern(summary = "Exercises a Refaster rule collection", linkType = NONE, severity = ERROR)
@SuppressWarnings("java:S2160" /* Super class equality definition suffices. */)
public final class RefasterRuleCollection extends BugChecker implements CompilationUnitTreeMatcher {
  private static final long serialVersionUID = 1L;
  private static final String RULE_COLLECTION_FLAG = "RefasterRuleCollection:RuleCollection";
  private static final String TEST_METHOD_NAME_PREFIX = "test";

  private final String ruleCollectionUnderTest;
  private final ImmutableSortedSet<String> rulesUnderTest;
  private final Refaster delegate;

  /**
   * Instantiates a {@link RefasterRuleCollection} instance.
   *
   * @param flags Any provided command line flags.
   */
  @Inject
  RefasterRuleCollection(ErrorProneFlags flags) {
    ruleCollectionUnderTest = getRuleCollectionUnderTest(flags);
    delegate = createRefasterChecker(ruleCollectionUnderTest);
    rulesUnderTest = getRulesUnderTest(ruleCollectionUnderTest);
  }

  private static String getRuleCollectionUnderTest(ErrorProneFlags flags) {
    return flags
        .get(RULE_COLLECTION_FLAG)
        .orElseThrow(() ->
            new IllegalStateException(
                "Error Prone flag `%s` must be specified".formatted(RULE_COLLECTION_FLAG)));
  }

  private static Refaster createRefasterChecker(String ruleCollectionUnderTest) {
    return new Refaster(
        ErrorProneFlags.fromMap(
            ImmutableMap.of(
                INCLUDED_RULES_PATTERN_FLAG, Pattern.quote(ruleCollectionUnderTest) + ".*")));
  }

  private static ImmutableSortedSet<String> getRulesUnderTest(String ruleCollectionUnderTest) {
    return CodeTransformers.getAllCodeTransformers().keySet().stream()
        .filter(k -> k.startsWith(ruleCollectionUnderTest))
        .map(k -> k.replace(ruleCollectionUnderTest + '$', ""))
        .collect(toImmutableSortedSet(naturalOrder()));
  }

  /**
   * Verifies that all Refaster rules in the given collection class are covered by precisely one
   * test method, defined explicitly for the purpose of exercising that rule.
   *
   * <p>Note that a passing test does not guarantee full coverage: this test does not ascertain that
   * all {@code com.google.errorprone.refaster.Refaster#anyOf} branches are tested. Likewise for
   * {@code com.google.errorprone.refaster.annotation.BeforeTemplate} methods in case there are
   * multiple.
   *
   * @param clazz The Refaster rule collection under test.
   */
  public static void validate(Class<?> clazz) {
    String className = clazz.getSimpleName();
    String inputResource = className + "TestInput.java";
    String outputResource = className + "TestOutput.java";

    BugCheckerRefactoringTestHelper.newInstance(RefasterRuleCollection.class, clazz)
        .setArgs(
            "--add-exports=jdk.compiler/com.sun.tools.javac.tree=ALL-UNNAMED",
            "--add-exports=jdk.compiler/com.sun.tools.javac.util=ALL-UNNAMED",
            "-XepOpt:" + RULE_COLLECTION_FLAG + '=' + className)
        .addInputLines(inputResource, loadResource(clazz, inputResource))
        .addOutputLines(outputResource, loadResource(clazz, outputResource))
        .doTest();
  }

  @Override
  public Description matchCompilationUnit(CompilationUnitTree tree, VisitorState state) {
    reportIncorrectClassName(tree, state);

    List<Description> matches = new ArrayList<>();
    delegate.matchCompilationUnit(
        tree,
        VisitorState.createForCustomFindingCollection(state.context, matches::add)
            .withPath(state.getPath()));

    matches.forEach(state::reportMatch);
    reportMissingMatches(tree, matches, state);
    reportUnexpectedMatches(tree, matches, state);

    return Description.NO_MATCH;
  }

  private void reportIncorrectClassName(CompilationUnitTree tree, VisitorState state) {
    String expectedClassName = ruleCollectionUnderTest + "Test";

    for (Tree typeDeclaration : tree.getTypeDecls()) {
      if (typeDeclaration instanceof ClassTree classTree) {
        if (!classTree.getSimpleName().contentEquals(expectedClassName)) {
          state.reportMatch(
              describeMatch(
                  typeDeclaration,
                  SuggestedFix.prefixWith(
                      typeDeclaration,
                      "/* ERROR: Class should be named `%s`. */%n".formatted(expectedClassName))));
        }
      } else {
        state.reportMatch(
            describeMatch(
                typeDeclaration,
                SuggestedFix.prefixWith(
                    typeDeclaration, "/* ERROR: Unexpected token. */%n".formatted())));
      }
    }
  }

  private void reportMissingMatches(
      CompilationUnitTree tree, List<Description> matches, VisitorState state) {
    ImmutableSet<String> rulesWithFix =
        matches.stream()
            .filter(match -> !match.fixes.isEmpty())
            .map(RefasterRuleCollection::extractRefasterRuleName)
            .collect(toImmutableSet());
    ImmutableSet<String> rulesWithoutMatch =
        Sets.difference(rulesUnderTest, rulesWithFix).immutableCopy();
    if (!rulesWithoutMatch.isEmpty()) {
      String sourceFile = ((JCCompilationUnit) tree).sourcefile.getName();
      reportViolations(
          tree,
          "Did not encounter a test in `%s` for the following rule(s)"
              .formatted(getSubstringAfterFinalDelimiter('/', sourceFile)),
          rulesWithoutMatch,
          state);
    }
  }

  private void reportUnexpectedMatches(
      CompilationUnitTree tree, List<Description> matches, VisitorState state) {
    UnexpectedMatchReporter unexpectedMatchReporter =
        new UnexpectedMatchReporter(
            ImmutableList.sortedCopyOf(
                comparingInt(match -> match.position.getStartPosition()), matches));
    unexpectedMatchReporter.scan(tree.getTypeDecls(), state);
  }

  private void reportViolations(
      Tree tree, String message, ImmutableSet<String> violations, VisitorState state) {
    String violationEnumeration = String.join("%n*  - ".formatted(), violations);
    String comment = "/*%n*  ERROR: %s:%n*  - %s%n*/%n".formatted(message, violationEnumeration);
    SuggestedFix fixWithComment =
        tree instanceof MethodTree
            ? SuggestedFix.prefixWith(tree, comment)
            : SuggestedFix.postfixWith(tree, "%n%s".formatted(comment));
    state.reportMatch(describeMatch(tree, fixWithComment));
  }

  private static String extractRefasterRuleName(Description description) {
    String message = description.getRawMessage();
    int index = message.indexOf(':');
    checkState(index >= 0, "Failed to extract Refaster rule name from string '%s'", message);
    return getSubstringAfterFinalDelimiter('.', message.substring(0, index));
  }

  private static String getSubstringAfterFinalDelimiter(char delimiter, String value) {
    int index = value.lastIndexOf(delimiter);
    checkState(index >= 0, "String '%s' does not contain character '%s'", value, delimiter);
    return value.substring(index + 1);
  }

  private static String loadResource(Class<?> contextClass, String resource) {
    URL url = Resources.getResource(contextClass, resource);
    try {
      return Resources.toString(url, UTF_8);
    } catch (IOException e) {
      throw new UncheckedIOException("Cannot find resource: " + url, e);
    }
  }

  private class UnexpectedMatchReporter extends TreeScanner<@Nullable Void, VisitorState> {
    private final ImmutableList<Description> matches;

    UnexpectedMatchReporter(ImmutableList<Description> matches) {
      this.matches = matches;
    }

    @Override
    public @Nullable Void visitMethod(MethodTree tree, VisitorState state) {
      if (!ASTHelpers.isGeneratedConstructor(tree)) {
        getRuleUnderTest(tree, state)
            .ifPresent(ruleUnderTest -> reportUnexpectedMatches(tree, ruleUnderTest, state));
      }

      return super.visitMethod(tree, state);
    }

    private void reportUnexpectedMatches(
        MethodTree tree, String ruleUnderTest, VisitorState state) {
      // XXX: Validate that `getMatchesInTree(tree, state)` returns a non-empty result (strictly
      // speaking one of the values should match `ruleUnderTest`, but we can skip that check).

      ImmutableListMultimap<Long, String> unexpectedMatchesByLineNumber =
          getUnexpectedMatchesByLineNumber(getMatchesInTree(tree, state), ruleUnderTest, state);

      if (!unexpectedMatchesByLineNumber.isEmpty()) {
        reportViolations(
            tree,
            "The following matches unexpectedly occurred in method `%s`".formatted(tree.getName()),
            unexpectedMatchesByLineNumber.entries().stream()
                .map(e ->
                    """
                    Rule `%s` matches on line %s, while it should match in a method named \
                    `test%s`.\
                    """
                        .formatted(e.getValue(), e.getKey(), e.getValue()))
                .collect(toImmutableSet()),
            state);
      }
    }

    private Optional<String> getRuleUnderTest(MethodTree tree, VisitorState state) {
      String methodName = tree.getName().toString();
      if (methodName.startsWith(TEST_METHOD_NAME_PREFIX)) {
        return Optional.of(methodName.substring(TEST_METHOD_NAME_PREFIX.length()));
      }

      /*
       * Unless this method is `RefasterRuleCollectionTestCase#elidedTypesAndStaticImports`, it's
       * misnamed.
       */
      if (!"elidedTypesAndStaticImports".equals(methodName)) {
        state.reportMatch(
            describeMatch(
                tree,
                SuggestedFix.prefixWith(
                    tree, "/* ERROR: Method names should start with `test`. */%n".formatted())));
      }

      return Optional.empty();
    }

    private ImmutableList<Description> getMatchesInTree(MethodTree tree, VisitorState state) {
      int startPosition = ASTHelpers.getStartPosition(tree);
      int endPosition = state.getEndPosition(tree);

      checkState(
          startPosition != Position.NOPOS && endPosition != Position.NOPOS,
          "Cannot determine location of method in source code");

      Range<Integer> methodRange = Range.closedOpen(startPosition, endPosition);
      return matches.stream()
          .filter(match -> methodRange.contains(match.position.getStartPosition()))
          .collect(toImmutableList());
    }

    private static ImmutableListMultimap<Long, String> getUnexpectedMatchesByLineNumber(
        ImmutableList<Description> matches, String ruleUnderTest, VisitorState state) {
      LineMap lineMap = state.getPath().getCompilationUnit().getLineMap();
      return matches.stream()
          .filter(match -> !extractRefasterRuleName(match).equals(ruleUnderTest))
          .collect(
              toImmutableListMultimap(
                  match -> lineMap.getLineNumber(match.position.getStartPosition()),
                  RefasterRuleCollection::extractRefasterRuleName));
    }
  }
}
