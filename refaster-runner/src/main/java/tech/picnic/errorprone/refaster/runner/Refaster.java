package tech.picnic.errorprone.refaster.runner;

import static com.google.common.collect.ImmutableList.toImmutableList;
import static com.google.common.collect.ImmutableRangeSet.toImmutableRangeSet;
import static com.google.errorprone.BugPattern.LinkType.NONE;
import static com.google.errorprone.BugPattern.SeverityLevel.ERROR;
import static com.google.errorprone.BugPattern.SeverityLevel.SUGGESTION;
import static com.google.errorprone.BugPattern.SeverityLevel.WARNING;
import static com.google.errorprone.BugPattern.StandardTags.SIMPLIFICATION;
import static java.util.function.Predicate.not;

import com.google.auto.service.AutoService;
import com.google.common.annotations.VisibleForTesting;
import com.google.common.collect.ImmutableCollection;
import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableListMultimap;
import com.google.common.collect.ImmutableRangeSet;
import com.google.common.collect.Range;
import com.google.common.collect.RangeSet;
import com.google.common.collect.TreeRangeSet;
import com.google.errorprone.BugPattern;
import com.google.errorprone.BugPattern.SeverityLevel;
import com.google.errorprone.CodeTransformer;
import com.google.errorprone.ErrorProneFlags;
import com.google.errorprone.ErrorProneOptions.Severity;
import com.google.errorprone.ErrorProneOptions.SeverityOverride;
import com.google.errorprone.ErrorProneOptions.SeverityOverride.BulkOverride;
import com.google.errorprone.ErrorProneOptions.SeverityOverride.CheckSeverity;
import com.google.errorprone.VisitorState;
import com.google.errorprone.annotations.CanIgnoreReturnValue;
import com.google.errorprone.annotations.Var;
import com.google.errorprone.bugpatterns.BugChecker;
import com.google.errorprone.bugpatterns.BugChecker.CompilationUnitTreeMatcher;
import com.google.errorprone.fixes.ErrorProneEndPosTable;
import com.google.errorprone.fixes.Replacement;
import com.google.errorprone.matchers.Description;
import com.google.errorprone.util.ErrorProneLog;
import com.google.errorprone.util.ErrorProneParser;
import com.sun.source.tree.CompilationUnitTree;
import com.sun.source.tree.ExpressionStatementTree;
import com.sun.source.tree.Tree;
import com.sun.source.util.TreePath;
import com.sun.tools.javac.code.TypeTag;
import com.sun.tools.javac.tree.JCTree.JCLambda;
import com.sun.tools.javac.tree.TreeInfo;
import com.sun.tools.javac.util.Log;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import javax.inject.Inject;

/**
 * A {@link BugChecker} that flags code that can be simplified using Refaster rules located on the
 * classpath.
 *
 * <p>This checker locates all {@code *.refaster} classpath resources and assumes that they contain
 * a {@link CodeTransformer}. The set of loaded Refaster rules can be restricted by passing {@code
 * -XepOpt:Refaster:NamePattern=<someRegex>}.
 */
@AutoService(BugChecker.class)
@BugPattern(
    summary = "Write idiomatic code when possible",
    linkType = NONE,
    severity = SUGGESTION,
    tags = SIMPLIFICATION)
@SuppressWarnings("java:S2160" /* Super class equality definition suffices. */)
public final class Refaster extends BugChecker implements CompilationUnitTreeMatcher {
  /** Flag to pass a pattern that restricts which Refaster rules are loaded. */
  public static final String INCLUDED_RULES_PATTERN_FLAG = "Refaster:NamePattern";

  private static final long serialVersionUID = 1L;

  @SuppressWarnings({"java:S1948", "serial"} /* Serialization is not supported. */)
  private final CodeTransformer codeTransformer;

  /** Instantiates a default {@link Refaster} instance. */
  public Refaster() {
    this(ErrorProneFlags.empty());
  }

  /**
   * Instantiates a customized {@link Refaster}.
   *
   * @param flags Any provided command line flags.
   */
  @Inject
  @VisibleForTesting
  public Refaster(ErrorProneFlags flags) {
    codeTransformer = createCodeTransformer(flags);
  }

  @CanIgnoreReturnValue
  @Override
  public Description matchCompilationUnit(CompilationUnitTree tree, VisitorState state) {
    ErrorProneEndPosTable endPositions = ErrorProneEndPosTable.create(tree);

    /* First, collect all matches of enabled Refaster rules. */
    List<Description> matches = new ArrayList<>();
    codeTransformer.apply(
        state.getPath(),
        state.context,
        match ->
            getSeverity(match.severity(), state)
                .ifPresent(severity ->
                    matches.add(augmentDescription(match, severity, endPositions, state))));

    /* Then apply them. */
    applyMatches(matches, endPositions, state);

    /* Any matches were already reported by the code above, directly to the `VisitorState`. */
    return Description.NO_MATCH;
  }

  /**
   * Returns the severity with which to report matches of a Refaster rule with the given default
   * severity, if the rule is enabled.
   *
   * <p>Each Refaster rule is treated as a separate check that is subject to the severity flags that
   * apply to this bug checker, with {@code -Xep:Refaster:DEFAULT} restoring the rule's own default
   * severity. Like {@link com.google.errorprone.scanner.ScannerSupplier#applyOverrides}, this
   * method applies these flags in command-line order.
   */
  private Optional<SeverityLevel> getSeverity(SeverityLevel ruleSeverity, VisitorState state) {
    @Var Optional<SeverityLevel> severity = Optional.of(ruleSeverity);
    for (SeverityOverride override : state.errorProneOptions().severityOverrides()) {
      severity =
          switch (override) {
            case BulkOverride.ALL_DISABLED_CHECKS_AS_WARNINGS ->
                severity.or(() -> Optional.of(WARNING));
            case BulkOverride.ALL_ERRORS_AS_WARNINGS -> severity.map(s -> s == ERROR ? WARNING : s);
            case BulkOverride.ALL_SUGGESTIONS_AS_WARNINGS ->
                severity.map(s -> s == SUGGESTION ? WARNING : s);
            case BulkOverride.DISABLE_ALL_WARNINGS -> severity.filter(s -> s != WARNING);
            case BulkOverride.DISABLE_ALL_CHECKS -> Optional.empty();
            case CheckSeverity(String checkName, Severity checkSeverity)
                when checkName.equals(canonicalName()) ->
                switch (checkSeverity) {
                  case OFF -> Optional.empty();
                  case DEFAULT -> Optional.of(ruleSeverity);
                  case WARN -> Optional.of(WARNING);
                  case ERROR -> Optional.of(ERROR);
                };
            case CheckSeverity otherCheckSeverity -> severity;
          };
    }
    return severity;
  }

  /**
   * Returns a copy of the given {@link Description} with the given severity, reported under the
   * check name "Refaster Rule" and with the Refaster rule name prepended to its message.
   *
   * <p>If the suggested replacement is not a valid statement, while the matched code is used as
   * such, then the copy does not suggest a fix, and its message explains why.
   */
  @SuppressWarnings("RestrictedApi" /* We create a heavily customized `Description` here. */)
  private static Description augmentDescription(
      Description description,
      SeverityLevel severity,
      ErrorProneEndPosTable endPositions,
      VisitorState state) {
    Optional<String> invalidStatement = findInvalidStatement(description, endPositions, state);
    return Description.builder(
            description.position,
            "Refaster Rule",
            description.getLink(),
            String.join(": ", description.checkName, description.getRawMessage())
                + invalidStatement
                    .map(" (but note that `%s` is not a valid statement)"::formatted)
                    .orElse(""))
        .overrideSeverity(severity)
        .addAllFixes(invalidStatement.isPresent() ? ImmutableList.of() : description.fixes)
        .build();
  }

  /**
   * Reports a subset of the given matches, such that no two reported matches suggest a replacement
   * of the same part of the source code.
   *
   * <p>In the common case all matches will be reported. In case of overlap the match that replaces
   * the largest piece of source code is preferred. In case two matches wish to replace exactly the
   * same piece of code, preference is given to the match that suggests the shortest replacement.
   */
  // XXX: This selection logic solves an issue described in
  // https://github.com/google/error-prone/issues/559. Consider contributing it back upstream.
  // XXX: Matches without a fix are always reported, even if the same code is also matched by
  // another rule. Consider dropping these if that other match does suggest a fix.
  private static void applyMatches(
      Iterable<Description> allMatches, ErrorProneEndPosTable endPositions, VisitorState state) {
    ImmutableList<Description> byReplacementSize =
        ImmutableList.sortedCopyOf(
            Comparator.<Description>comparingInt(d -> getReplacedCodeSize(d, endPositions))
                .reversed()
                .thenComparingInt(d -> getInsertedCodeSize(d, endPositions)),
            allMatches);

    RangeSet<Integer> replacedSections = TreeRangeSet.create();
    for (Description description : byReplacementSize) {
      ImmutableRangeSet<Integer> ranges = getReplacementRanges(description, endPositions);
      if (ranges.asRanges().stream().noneMatch(replacedSections::intersects)) {
        /*
         * This suggested fix does not overlap with any ("larger") replacement seen until now, so
         * apply it.
         */
        state.reportMatch(description);
        replacedSections.addAll(ranges);
      }
    }
  }

  /**
   * Returns the replacement suggested by the given match, if it is not a valid statement (such as
   * {@code Duration.ZERO}) and replaces an expression of which the value is unused.
   */
  private static Optional<String> findInvalidStatement(
      Description description, ErrorProneEndPosTable endPositions, VisitorState state) {
    Tree parent =
        TreePath.getPath(state.getPath(), description.position.getTree()).getParentPath().getLeaf();
    boolean isValueUnused =
        parent instanceof ExpressionStatementTree
            || (parent instanceof JCLambda lambda
                && lambda.getDescriptorType(state.getTypes()).getReturnType().hasTag(TypeTag.VOID));

    if (!isValueUnused) {
      return Optional.empty();
    }

    /* Rules without an `@AfterTemplate` replace nothing: they merely insert a comment. */
    return getReplacements(description, endPositions)
        .filter(r -> r.length() > 0)
        .map(Replacement::replaceWith)
        .filter(expression -> !isStatement(expression, state))
        .findFirst();
  }

  private static boolean isStatement(String expression, VisitorState state) {
    /* Refaster may suggest code that cannot be parsed; this should not fail the compilation. */
    Log log = Log.instance(state.context);
    Log.DiagnosticHandler diagnosticHandler = ErrorProneLog.discardDiagnosticHandler(log);
    try {
      return TreeInfo.isExpressionStatement(
          ErrorProneParser.newParser(
                  state.context,
                  expression,
                  /* keepDocComments= */ false,
                  /* keepEndPos= */ false,
                  /* keepLineMap= */ false)
              .parseExpression());
    } finally {
      log.popDiagnosticHandler(diagnosticHandler);
    }
  }

  private static int getReplacedCodeSize(
      Description description, ErrorProneEndPosTable endPositions) {
    return getReplacements(description, endPositions).mapToInt(Replacement::length).sum();
  }

  // XXX: It might be nicer to prefer the shortest replacement _post formatting_.
  private static int getInsertedCodeSize(
      Description description, ErrorProneEndPosTable endPositions) {
    return getReplacements(description, endPositions).mapToInt(r -> r.replaceWith().length()).sum();
  }

  private static ImmutableRangeSet<Integer> getReplacementRanges(
      Description description, ErrorProneEndPosTable endPositions) {
    return getReplacements(description, endPositions)
        .map(Replacement::range)
        .filter(not(Range::isEmpty))
        .collect(toImmutableRangeSet());
  }

  private static Stream<Replacement> getReplacements(
      Description description, ErrorProneEndPosTable endPositions) {
    return description.fixes.stream().flatMap(fix -> fix.getReplacements(endPositions).stream());
  }

  private static CodeTransformer createCodeTransformer(ErrorProneFlags flags) {
    ImmutableListMultimap<String, CodeTransformer> allTransformers =
        CodeTransformers.getAllCodeTransformers();
    return IndexedCodeTransformer.create(
        flags
            .get(INCLUDED_RULES_PATTERN_FLAG)
            .map(Pattern::compile)
            .<ImmutableCollection<CodeTransformer>>map(
                nameFilter -> filterCodeTransformers(allTransformers, nameFilter))
            .orElseGet(allTransformers::values));
  }

  private static ImmutableList<CodeTransformer> filterCodeTransformers(
      ImmutableListMultimap<String, CodeTransformer> transformers, Pattern nameFilter) {
    return transformers.entries().stream()
        .filter(e -> nameFilter.matcher(e.getKey()).matches())
        .map(Map.Entry::getValue)
        .collect(toImmutableList());
  }
}
