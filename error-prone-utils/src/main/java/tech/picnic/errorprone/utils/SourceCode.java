package tech.picnic.errorprone.utils;

import static com.sun.tools.javac.parser.Tokens.TokenKind.RPAREN;
import static com.sun.tools.javac.util.Position.NOPOS;
import static java.util.stream.Collectors.joining;

import com.google.common.annotations.VisibleForTesting;
import com.google.common.base.CharMatcher;
import com.google.common.collect.Comparators;
import com.google.common.collect.ImmutableList;
import com.google.common.collect.Streams;
import com.google.errorprone.VisitorState;
import com.google.errorprone.fixes.SuggestedFix;
import com.google.errorprone.fixes.SuggestedFixes;
import com.google.errorprone.util.ErrorProneToken;
import com.google.errorprone.util.ErrorProneTokens;
import com.sun.source.tree.MethodInvocationTree;
import com.sun.source.tree.Tree;
import com.sun.source.util.TreePath;
import com.sun.tools.javac.util.Position;
import java.util.Collection;
import java.util.Comparator;
import java.util.Optional;
import javax.lang.model.SourceVersion;

/**
 * A collection of Error Prone utility methods for dealing with the source code representation of
 * AST nodes.
 */
public final class SourceCode {
  /** The complement of {@link CharMatcher#whitespace()}. */
  private static final CharMatcher NON_WHITESPACE_MATCHER = CharMatcher.whitespace().negate();

  private SourceCode() {}

  /**
   * Tells whether the given string is a valid identifier in the Java language.
   *
   * @param str The string of interest.
   * @return {@code true} if the given string is a valid identifier in the Java language.
   * @see <a href="https://docs.oracle.com/javase/specs/jls/se21/html/jls-3.html#jls-3.8">JDK 21 JLS
   *     section 3.8: Identifiers</a>
   */
  public static boolean isValidIdentifier(String str) {
    return str.indexOf('.') < 0 && SourceVersion.isName(str);
  }

  /**
   * Returns a string representation of the given {@link Tree}, preferring the original source code
   * (if available) over its prettified representation.
   *
   * @param tree The AST node of interest.
   * @param state A {@link VisitorState} describing the context in which the given {@link Tree} is
   *     found.
   * @return A non-{@code null} string.
   */
  public static String treeToString(Tree tree, VisitorState state) {
    String src = state.getSourceForNode(tree);
    return src != null ? src : tree.toString();
  }

  /**
   * Returns a Java string constant expression (i.e., a quoted string) representing the given input.
   *
   * @param value The value of interest.
   * @param state A {@link VisitorState} describing the context in which the given {@link Tree} is
   *     found.
   * @return A non-{@code null} string.
   * @apiNote This method differs from {@link com.sun.tools.javac.util.Constants#format(Object)} in
   *     that it does not superfluously escape single quote characters (the latter only does the
   *     "clean thing" starting from JDK 23). It is different from {@link
   *     VisitorState#getConstantExpression(Object)} in that it is more performant and accepts any
   *     {@link CharSequence} instance.
   * @see <a href="https://bugs.openjdk.org/browse/JDK-8325078">JDK-8325078</a>
   */
  // XXX: Drop this method if https://github.com/google/error-prone/pull/4586 is merged and released
  // with the proposed `CharSequence` compatibility change.
  public static String toStringConstantExpression(Object value, VisitorState state) {
    return state.getConstantExpression(value instanceof CharSequence ? value.toString() : value);
  }

  /**
   * Creates a {@link SuggestedFix} for the deletion of the given {@link Tree}, including any
   * whitespace that follows it and, if it is a class member, any comments directly preceding it.
   *
   * <p>Removing trailing whitespace may prevent the introduction of an empty line at the start of a
   * code block; such empty lines are not removed when formatting the code using Google Java Format.
   *
   * @param tree The AST node of interest.
   * @param state A {@link VisitorState} whose path leads to the given {@link Tree}, or to a tree
   *     that encloses it.
   * @return A non-{@code null} {@link SuggestedFix} similar to one produced by {@link
   *     SuggestedFix#delete(Tree)}.
   */
  // XXX: This also deletes a comment that trails the preceding class member, unless it is followed
  // by an empty line.
  public static SuggestedFix deleteWithTrailingWhitespace(Tree tree, VisitorState state) {
    int endPos = state.getEndPosition(tree);
    if (endPos == NOPOS) {
      /* We can't identify the trailing whitespace; delete just the tree. */
      return SuggestedFix.delete(tree);
    }

    CharSequence sourceCode = state.getSourceCode();
    int whitespaceEndPos = NON_WHITESPACE_MATCHER.indexIn(sourceCode, endPos);
    return SuggestedFix.merge(
        SuggestedFixes.replaceIncludingComments(TreePath.getPath(state.getPath(), tree), "", state),
        SuggestedFix.replace(
            endPos, whitespaceEndPos == -1 ? sourceCode.length() : whitespaceEndPos, ""));
  }

  /**
   * Creates a {@link SuggestedFix} for the replacement of the given {@link MethodInvocationTree}
   * with just the arguments to the method invocation, effectively "unwrapping" the method
   * invocation.
   *
   * <p>For example, given the method invocation {@code foo.bar(1, 2, 3)}, this method will return a
   * {@link SuggestedFix} that replaces the method invocation with {@code 1, 2, 3}.
   *
   * <p>This method aims to preserve the original formatting of the method invocation, including
   * whitespace and comments.
   *
   * @param tree The AST node to be unwrapped.
   * @param state A {@link VisitorState} describing the context in which the given {@link
   *     MethodInvocationTree} is found.
   * @return A non-{@code null} {@link SuggestedFix}.
   */
  public static SuggestedFix unwrapMethodInvocation(MethodInvocationTree tree, VisitorState state) {
    int startPosition = state.getEndPosition(tree.getMethodSelect());
    int endPosition = state.getEndPosition(tree);

    if (startPosition == Position.NOPOS || endPosition == Position.NOPOS) {
      return unwrapMethodInvocationDroppingWhitespaceAndComments(tree, state);
    }

    CharSequence sourceCode = state.getSourceCode();
    ImmutableList<ErrorProneToken> tokens =
        ErrorProneTokens.getTokens(
            sourceCode.subSequence(startPosition, endPosition).toString(), state.context);

    Optional<Integer> leftParenPosition =
        tokens.stream().findFirst().map(t -> startPosition + t.endPos());
    Optional<Integer> rightParenPosition =
        Streams.findLast(tokens.stream().filter(t -> t.kind() == RPAREN))
            .map(t -> startPosition + t.pos());
    if (leftParenPosition.isEmpty() || rightParenPosition.isEmpty()) {
      return unwrapMethodInvocationDroppingWhitespaceAndComments(tree, state);
    }

    return SuggestedFix.replace(
        tree,
        sourceCode
            .subSequence(leftParenPosition.orElseThrow(), rightParenPosition.orElseThrow())
            .toString());
  }

  @VisibleForTesting
  static SuggestedFix unwrapMethodInvocationDroppingWhitespaceAndComments(
      MethodInvocationTree tree, VisitorState state) {
    return SuggestedFix.replace(
        tree,
        tree.getArguments().stream().map(arg -> treeToString(arg, state)).collect(joining(", ")));
  }

  /**
   * Creates a {@link SuggestedFix} for the replacement of the given collection of {@link Tree}s
   * with the same collection, sorted according to the given {@link Comparator}.
   *
   * @param <T> The type of the given {@link Tree}s.
   * @param trees The AST nodes to be sorted.
   * @param comparator The {@link Comparator} according to which the given {@link Tree}s should be
   *     sorted.
   * @param state A {@link VisitorState} describing the context in which the given {@link Tree}s are
   *     found.
   * @return A non-{@code null} {@link SuggestedFix} that replaces the given collection of {@link
   *     Tree}s with the same collection, sorted according to the given {@link Comparator}; {@link
   *     SuggestedFix#emptyFix() empty} if the trees are already sorted.
   */
  public static <T extends Tree> SuggestedFix sortTrees(
      Collection<? extends T> trees, Comparator<? super T> comparator, VisitorState state) {
    if (Comparators.isInOrder(trees, comparator)) {
      /* Fast path: the trees are already sorted. */
      return SuggestedFix.emptyFix();
    }

    return Streams.zip(
            trees.stream(),
            trees.stream().sorted(comparator),
            (original, replacement) ->
                SuggestedFix.replace(original, treeToString(replacement, state)))
        .reduce(SuggestedFix.builder(), SuggestedFix.Builder::merge, SuggestedFix.Builder::merge)
        .build();
  }
}
