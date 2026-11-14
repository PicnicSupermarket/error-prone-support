package tech.picnic.errorprone.bugpatterns;

import static com.google.errorprone.BugPattern.LinkType.CUSTOM;
import static com.google.errorprone.BugPattern.SeverityLevel.WARNING;
import static com.google.errorprone.BugPattern.StandardTags.SIMPLIFICATION;
import static com.google.errorprone.matchers.Matchers.allOf;
import static com.google.errorprone.matchers.Matchers.anyMethod;
import static com.google.errorprone.matchers.Matchers.anyOf;
import static com.google.errorprone.matchers.Matchers.instanceMethod;
import static com.google.errorprone.matchers.Matchers.isSameType;
import static com.google.errorprone.matchers.Matchers.not;
import static com.google.errorprone.matchers.Matchers.staticMethod;
import static com.google.errorprone.suppliers.Suppliers.STRING_TYPE;
import static java.util.stream.Collectors.joining;
import static tech.picnic.errorprone.utils.Documentation.BUG_PATTERNS_BASE_URL;
import com.google.auto.service.AutoService;
import com.google.common.base.Preconditions;
import com.google.common.base.Verify;
import com.google.errorprone.BugPattern;
import com.google.errorprone.VisitorState;
import com.google.errorprone.bugpatterns.BugChecker;
import com.google.errorprone.bugpatterns.BugChecker.MethodInvocationTreeMatcher;
import com.google.errorprone.fixes.SuggestedFix;
import com.google.errorprone.matchers.Description;
import com.google.errorprone.matchers.Matcher;
import com.google.errorprone.util.ASTHelpers;
import com.sun.source.tree.BinaryTree;
import com.sun.source.tree.ExpressionTree;
import com.sun.source.tree.LiteralTree;
import com.sun.source.tree.MethodInvocationTree;
import com.sun.source.tree.ParenthesizedTree;
import com.sun.source.tree.Tree;
import com.sun.source.util.SimpleTreeVisitor;
import java.util.ArrayList;
import java.util.Formatter;
import java.util.List;
import java.util.Optional;
import static com.google.common.collect.ImmutableList.toImmutableList;
import static com.google.errorprone.matchers.Matchers.isSubtypeOf;
import static com.google.errorprone.suppliers.Suppliers.OBJECT_TYPE_ARRAY;
import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableSet;
import java.util.Collections;
import java.util.Iterator;
import java.util.Locale;
import java.util.OptionalInt;
import java.util.regex.MatchResult;
import java.util.regex.Pattern;
import static java.util.Collections.frequency;
import static com.google.errorprone.matchers.Matchers.isArrayType;
import static com.google.errorprone.matchers.Matchers.typePredicateMatcher;
import tech.picnic.errorprone.utils.SourceCode;

/**
 * A {@link BugChecker} that flags string concatenations that produce a format string; in such cases
 * the string concatenation should instead be deferred to the invoked method.
 *
 * <p>A fix is suggested only if the literal parts of the concatenation retain their meaning: if the
 * invoked method formats them also without the fix, then their placeholders must consume the
 * existing format arguments, while otherwise they are escaped, if possible.
 *
 * @implNote This checker is based on the implementation of {@link
 *     com.google.errorprone.bugpatterns.flogger.FloggerStringConcatenation}.
 */
// XXX: Error Prone's `FormatStringShouldUsePlaceholders` check flags many of the same expressions,
// such as `String.format` and Guava `Preconditions` invocations, yielding duplicate warnings. That
// check could thus partially replace this one, also because only it covers `Verify#verifyNotNull`,
// `PrintStream`/`PrintWriter` `printf`/`format`, Truth and arbitrary `@FormatMethod`-annotated
// methods. However, it does not cover AssertJ and SLF4J, and its suggested fixes may change the
// formatted message; for example, it rewrites `"str %s" + x` (without format arguments) to
// `"str %s", x`. Consider no longer flagging the overlapping cases once these differences are
// resolved.
// XXX: For (explicit or delegated) invocations of `java.util.Formatter` _strictly speaking_ we
// should introduce special handling of `Formattable` arguments, as this check would replace a
// `Formattable#toString` invocation with a `Formattable#formatTo` invocation. But likely that
// should be considered a bug fix, too.
// XXX: Introduce a separate check that adds/removes the `Locale` parameter to `String.format`
// invocations, as necessary. See also a comment in the `StringJoin` check.
@AutoService(BugChecker.class)
@BugPattern(
    summary = "Defer string concatenation to the invoked method",
    link = BUG_PATTERNS_BASE_URL + "FormatStringConcatenation",
    linkType = CUSTOM,
    severity = WARNING,
    tags = SIMPLIFICATION)
public final class FormatStringConcatenation extends BugChecker
    implements MethodInvocationTreeMatcher {
  private static final long serialVersionUID = 1L;

  /**
   * AssertJ's {@code fail} methods, except for the {@link Throwable}-accepting overload, which does
   * not format its message.
   */
  private static final Matcher<ExpressionTree> ASSERTJ_FAIL_METHOD =
      allOf(
          anyOf(
              instanceMethod()
                  .onDescendantOfAny(
                      "org.assertj.core.api.AbstractSoftAssertions",
                      "org.assertj.core.api.WithAssertions")
                  .named("fail"),
              staticMethod()
                  .onClassAny(
                      "org.assertj.core.api.Assertions",
                      "org.assertj.core.api.BDDAssertions",
                      "org.assertj.core.api.Fail")
                  .named("fail")),
          not(
              anyMethod()
                  .anyClass()
                  .withAnyName()
                  .withParameters(
                      String.class.getCanonicalName(), Throwable.class.getCanonicalName())));

  private static final Matcher<ExpressionTree> ASSERTJ_FORMAT_IF_ARGS_METHOD =
      anyOf(
          instanceMethod()
              .onDescendantOf("org.assertj.core.api.AbstractAssert")
              .namedAnyOf("overridingErrorMessage", "withFailMessage"),
          instanceMethod()
              .onDescendantOf("org.assertj.core.api.Descriptable")
              .namedAnyOf("as", "describedAs"));
  // XXX: Drop some of these methods if we use Refaster to replace some with others.
  private static final Matcher<ExpressionTree> ASSERTJ_FORMAT_METHOD =
      anyOf(
          instanceMethod()
              .onDescendantOf("org.assertj.core.api.AbstractStringAssert")
              .named("isEqualTo"),
          instanceMethod()
              .onDescendantOf("org.assertj.core.api.AbstractThrowableAssert")
              .namedAnyOf(
                  "hasMessage",
                  "hasMessageContaining",
                  "hasMessageEndingWith",
                  "hasMessageStartingWith",
                  "hasRootCauseMessage",
                  "hasStackTraceContaining"),
          instanceMethod()
              .onDescendantOf("org.assertj.core.api.ThrowableAssertAlternative")
              .namedAnyOf(
                  "withMessage",
                  "withMessageContaining",
                  "withMessageEndingWith",
                  "withMessageStartingWith",
                  "withStackTraceContaining"));
  private static final Matcher<ExpressionTree> GUAVA_FORMAT_METHOD =
      anyOf(
          staticMethod()
              .onClass(Preconditions.class.getCanonicalName())
              .namedAnyOf("checkArgument", "checkNotNull", "checkState"),
          staticMethod().onClass(Verify.class.getCanonicalName()).named("verify"));
  // XXX: Add `PrintWriter`, maybe others.
  private static final Matcher<ExpressionTree> JDK_FORMAT_METHOD =
      anyOf(
          staticMethod().onClass(String.class.getCanonicalName()).named("format"),
          instanceMethod().onExactClass(Formatter.class.getCanonicalName()).named("format"));
  private static final Matcher<Tree> ARRAY = isArrayType();
  private static final Matcher<Tree> INTEGRAL =
      typePredicateMatcher((type, state) -> state.getTypes().unboxedTypeOrType(type).isIntegral());
  private static final Matcher<ExpressionTree> LOCALE = isSubtypeOf(Locale.class);
  private static final Matcher<Tree> NON_INTEGRAL_PRIMITIVE =
      typePredicateMatcher((type, state) -> type.isPrimitive() && !type.isIntegral());
  private static final Matcher<ExpressionTree> OBJECT_ARRAY = isSubtypeOf(OBJECT_TYPE_ARRAY);
  private static final Matcher<ExpressionTree> SLF4J_FORMAT_METHOD =
      instanceMethod()
          .onDescendantOf("org.slf4j.Logger")
          .namedAnyOf("debug", "error", "info", "trace", "warn");
  private static final Matcher<ExpressionTree> STRING = isSameType(STRING_TYPE);
  private static final Matcher<ExpressionTree> SLF4J_MARKER = isSubtypeOf("org.slf4j.Marker");
  private static final Matcher<Tree> THROWABLE = isSubtypeOf(Throwable.class);

  /** Instantiates a new {@link FormatStringConcatenation} instance. */
  public FormatStringConcatenation() {}

  @Override
  public Description matchMethodInvocation(MethodInvocationTree tree, VisitorState state) {
    List<? extends ExpressionTree> arguments = tree.getArguments();
    if (arguments.stream().noneMatch(arg -> isNonConstantStringConcatenation(arg, state))) {
      /* Fast path: none of the arguments is a non-constant string concatenation. */
      return Description.NO_MATCH;
    }

    if (ASSERTJ_FAIL_METHOD.matches(tree, state)) {
      return flagViolation(tree, 0, Syntax.ASSERTJ_FAIL, state);
    }

    if (ASSERTJ_FORMAT_IF_ARGS_METHOD.matches(tree, state)) {
      return flagViolation(tree, 0, Syntax.ASSERTJ_FORMAT_IF_ARGS, state);
    }

    if (ASSERTJ_FORMAT_METHOD.matches(tree, state)) {
      return flagViolation(tree, 0, Syntax.ASSERTJ, state);
    }

    if (GUAVA_FORMAT_METHOD.matches(tree, state)) {
      return flagViolation(tree, 1, Syntax.GUAVA, state);
    }

    if (JDK_FORMAT_METHOD.matches(tree, state)) {
      return flagViolation(
          tree, LOCALE.matches(arguments.getFirst(), state) ? 1 : 0, Syntax.JDK, state);
    }

    if (SLF4J_FORMAT_METHOD.matches(tree, state)) {
      return flagViolation(
          tree, SLF4J_MARKER.matches(arguments.getFirst(), state) ? 1 : 0, Syntax.SLF4J, state);
    }

    return Description.NO_MATCH;
  }

  /**
   * Flags the given method invocation if it passes a non-compile time constant string concatenation
   * as its format string.
   */
  private Description flagViolation(
      MethodInvocationTree tree, int formatStringIndex, Syntax syntax, VisitorState state) {
    List<? extends ExpressionTree> arguments = tree.getArguments();
    if (arguments.size() <= formatStringIndex
        || !isNonConstantStringConcatenation(arguments.get(formatStringIndex), state)) {
      return Description.NO_MATCH;
    }

    return describeMatch(
        tree,
        tryFix(arguments, formatStringIndex, syntax, state).orElseGet(SuggestedFix::emptyFix));
  }

  private static boolean isNonConstantStringConcatenation(ExpressionTree tree, VisitorState state) {
    ExpressionTree expression = ASTHelpers.stripParentheses(tree);
    return expression instanceof BinaryTree
        && STRING.matches(expression, state)
        && ASTHelpers.constValue(expression, String.class) == null;
  }

  private static Optional<SuggestedFix> tryFix(
      List<? extends ExpressionTree> arguments,
      int formatStringIndex,
      Syntax syntax,
      VisitorState state) {
    // XXX: `Throwable` arguments are identified by their static type, while e.g. Logback identifies
    // a trailing `Throwable` argument by its runtime type. So an `Object`-typed SLF4J operand or
    // argument that references a `Throwable` may be logged differently after the suggested fix, as
    // for `LOG.error("Failed: " + object)` or `LOG.info("{} " + x, (Object) throwable)`. Avoiding
    // this would require forgoing many fixes that involve `Object`-typed expressions.
    /*
     * SLF4J treats a trailing `Throwable` argument specially: it is not a format argument, and as a
     * lone argument it selects a non-formatting overload. The latter also holds for AssertJ's
     * `fail` methods. So such an argument must not be newly introduced (for AssertJ: as the sole
     * argument), while an existing one is retained as the last argument, such that placeholders
     * cannot consume it. (For AssertJ this is correct too, as the non-formatting overload is not
     * matched, and as `String#format` ignores an unconsumed trailing argument.)
     */
    boolean retainLastArgument =
        syntax.treatsTrailingThrowableSpecially && THROWABLE.matches(arguments.getLast(), state);
    List<? extends ExpressionTree> formatArguments =
        arguments.subList(formatStringIndex + 1, arguments.size() - (retainLastArgument ? 1 : 0));
    if (formatArguments.size() == 1 && OBJECT_ARRAY.matches(formatArguments.getFirst(), state)) {
      /* The format arguments are passed as an explicit array. */
      return Optional.empty();
    }

    ExpressionTree formatString = arguments.get(formatStringIndex);
    ReplacementArgumentsConstructor replacementConstructor =
        new ReplacementArgumentsConstructor(syntax, formatArguments);
    if (!replacementConstructor.construct(formatString, state)
        || (syntax.treatsTrailingThrowableSpecially
            && !retainLastArgument
            && (syntax == Syntax.SLF4J || replacementConstructor.formatArguments.size() == 1)
            && THROWABLE.matches(replacementConstructor.formatArguments.getLast(), state))
        || (syntax == Syntax.GUAVA
            && isAmbiguousGuavaInvocation(replacementConstructor.formatArguments, state))) {
      /*
       * The format string uses unsupported syntax or does not match the existing format arguments,
       * or the replacement would newly pass a trailing `Throwable` argument, or would not compile.
       */
      return Optional.empty();
    }

    return Optional.of(
        SuggestedFix.replace(
            ASTHelpers.getStartPosition(formatString),
            state.getEndPosition(
                formatArguments.isEmpty() ? formatString : formatArguments.getLast()),
            replacementConstructor.getReplacementArguments(state)));
  }

  /**
   * Tells whether a Guava method invocation with the given format arguments is ambiguous. Guava
   * declares overloads accepting two format arguments of type {@code char}, {@code int}, {@code
   * long} or {@link Object}, none of which is most specific if a {@code boolean}, {@code double} or
   * {@code float} argument is paired with an integral one.
   */
  private static boolean isAmbiguousGuavaInvocation(
      List<Tree> formatArguments, VisitorState state) {
    return formatArguments.size() == 2
        && formatArguments.stream().anyMatch(arg -> INTEGRAL.matches(arg, state))
        && formatArguments.stream().anyMatch(arg -> NON_INTEGRAL_PRIMITIVE.matches(arg, state));
  }

  /** The format string syntax and semantics of the targeted methods. */
  private enum Syntax {
    /**
     * AssertJ methods that format their message using {@link String#format}, but that emit it
     * verbatim if no format arguments are provided.
     */
    ASSERTJ(/* treatsTrailingThrowableSpecially= */ false),
    /**
     * AssertJ's {@code fail} methods, which are like {@link #ASSERTJ} methods, except that their
     * {@link Throwable}-accepting overload does not format its message.
     */
    ASSERTJ_FAIL(/* treatsTrailingThrowableSpecially= */ true),
    /**
     * AssertJ methods that format their message using {@link String#format}, but that only
     * interpret {@code %n} if no format arguments are provided.
     */
    ASSERTJ_FORMAT_IF_ARGS(/* treatsTrailingThrowableSpecially= */ false) {
      /* This mirrors AssertJ's `Strings#escapePercentExceptWhenFollowedBy_n`. */
      @Override
      Optional<String> escape(String text, boolean last) {
        return Optional.of(text.replace("%", "%%").replace("%%n", "%n"));
      }
    },
    /**
     * Guava formats its messages using {@link com.google.common.base.Strings#lenientFormat}, but
     * only if format arguments are provided.
     */
    GUAVA(/* treatsTrailingThrowableSpecially= */ false, "%s", "%s", "%s") {
      /* Placeholders cannot be escaped, but surplus placeholders are emitted as-is. */
      @Override
      Optional<String> escape(String text, boolean last) {
        return Optional.of(text).filter(t -> last || !t.contains("%s"));
      }
    },
    /** {@link Formatter} methods, which format their message even absent format arguments. */
    JDK(/* treatsTrailingThrowableSpecially= */ false),
    /**
     * SLF4J formats its messages only if non-{@link Throwable} format arguments are provided.
     * Escape sequences are not supported in existing format strings.
     */
    SLF4J(/* treatsTrailingThrowableSpecially= */ true, "{}", "\\{}", "\\{}|\\\\(?=\\{}|$)") {
      /*
       * Text following the last placeholder is emitted as-is. Other placeholders are escaped, as
       * is an escape character preceding the next placeholder; a placeholder already preceded by an
       * escape character cannot be represented.
       */
      @Override
      Optional<String> escape(String text, boolean last) {
        if (last) {
          return Optional.of(text);
        }

        return text.contains("\\{}")
            ? Optional.empty()
            : Optional.of(text.replace("{}", "\\{}") + (text.endsWith("\\") ? "\\" : ""));
      }
    };

    private final String placeholder;
    private final Pattern placeholderPattern;
    private final ImmutableSet<String> literalTokens;
    private final Pattern tokenPattern;
    private final boolean treatsTrailingThrowableSpecially;

    /**
     * Instantiates a {@link Formatter}-based syntax, restricted to {@code %%}, {@code %n} and
     * non-date/time format specifiers that consume the next argument.
     */
    Syntax(boolean treatsTrailingThrowableSpecially) {
      this(
          treatsTrailingThrowableSpecially,
          "%s",
          "%[-#+ 0,(]*\\d*(\\.\\d+)?[aAbBcCdeEfgGhHosSxX]",
          "%[^a-zA-Z%]*[a-zA-Z%]?",
          "%%",
          "%n");
    }

    Syntax(
        boolean treatsTrailingThrowableSpecially,
        String placeholder,
        String placeholderRegex,
        String tokenRegex,
        String... literalTokens) {
      this.placeholder = placeholder;
      this.placeholderPattern = Pattern.compile(placeholderRegex);
      this.literalTokens = ImmutableSet.copyOf(literalTokens);
      this.tokenPattern = Pattern.compile(tokenRegex);
      this.treatsTrailingThrowableSpecially = treatsTrailingThrowableSpecially;
    }

    /**
     * Returns format string text that yields the given text, as emitted by a method that is not
     * passed any format arguments, if possible. The text is followed by a placeholder, unless it is
     * the {@code last} text.
     *
     * <p>By default the text is assumed to be emitted verbatim, and is escaped for use with {@link
     * String#format}.
     */
    Optional<String> escape(String text, boolean last) {
      return Optional.of(text.replace("%", "%%"));
    }

    /** Returns the number of placeholders in the given format string text, if it is supported. */
    OptionalInt countPlaceholders(String text) {
      ImmutableList<String> tokens =
          tokenPattern.matcher(text).results().map(MatchResult::group).collect(toImmutableList());
      int placeholders =
          (int) tokens.stream().filter(placeholderPattern.asMatchPredicate()).count();
      return placeholders + tokens.stream().filter(literalTokens::contains).count() == tokens.size()
          ? OptionalInt.of(placeholders)
          : OptionalInt.empty();
    }
  }

  private static final class ReplacementArgumentsConstructor
      extends SimpleTreeVisitor<Boolean, VisitorState> {
    private final List<Tree> formatArguments = new ArrayList<>();
    private final StringBuilder formatString = new StringBuilder();
    private final StringBuilder literal = new StringBuilder();
    private final boolean escapeLiterals;
    private final Iterator<? extends ExpressionTree> existingFormatArguments;
    private final Syntax syntax;

    ReplacementArgumentsConstructor(
        Syntax syntax, List<? extends ExpressionTree> existingFormatArguments) {
      this.escapeLiterals = existingFormatArguments.isEmpty() && syntax != Syntax.JDK;
      this.existingFormatArguments = existingFormatArguments.iterator();
      this.syntax = syntax;
    }

    @Override
    public Boolean visitBinary(BinaryTree tree, VisitorState state) {
      return  STRING.matches(tree, state)
          ? tree.getLeftOperand().accept(this, state) && tree.getRightOperand().accept(this, state)
          : defaultAction(tree, state);
    }

    @Override
    public Boolean visitParenthesized(ParenthesizedTree tree, VisitorState state) {
      return tree.getExpression().accept(this, state);
    }

    @Override
    protected Boolean defaultAction(Tree tree, VisitorState state) {
      if (tree instanceof LiteralTree literalTree) {
        literal.append(literalTree.getValue());
        return true;
      }

      if (ARRAY.matches(tree, state) || !appendLiteral(/* last= */ false)) {
        /*
         * Array arguments may be interpreted as the array of format arguments, or be formatted
         * element by element.
         */
        return false;
      }

      formatString.append(syntax.placeholder);
      formatArguments.add(tree);
      return true;
    }

    /**
     * Constructs a format string and format arguments equivalent to the given format string
     * expression and existing format arguments, returning whether this succeeded.
     *
     * <p>Construction fails if this yields no format arguments (as for e.g. {@code "a" + null}),
     * because some methods format their message only if passed format arguments.
     */
    private boolean construct(ExpressionTree formatStringExpression, VisitorState state) {
      return formatStringExpression.accept(this, state)
          && appendLiteral(/* last= */ true)
          && !existingFormatArguments.hasNext()
          && !formatArguments.isEmpty();
    }

    /**
     * Appends the pending literal text to the format string, either escaped or along with the
     * existing format arguments consumed by its placeholders.
     */
    private boolean appendLiteral(boolean last) {
      String text = literal.toString();
      literal.setLength(0);
      if (escapeLiterals) {
        Optional<String> escapedText = syntax.escape(text, last);
        escapedText.ifPresent(formatString::append);
        return escapedText.isPresent();
      }

      OptionalInt placeholders = syntax.countPlaceholders(text);
      if (placeholders.isEmpty()) {
        return false;
      }

      formatString.append(text);
      for (int i = 0; i < placeholders.orElseThrow(); i++) {
        if (!existingFormatArguments.hasNext()) {
          return false;
        }
        formatArguments.add(existingFormatArguments.next());
      }

      return true;
    }

    private String getReplacementArguments(VisitorState state) {
      return state.getConstantExpression(formatString.toString())
          + ", "
          + formatArguments.stream()
              .map(tree -> SourceCode.treeToString(tree, state))
              .collect(joining(", "));
    }
  }
}
