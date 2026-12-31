package tech.picnic.errorprone.refaster.matchers;

import com.google.errorprone.VisitorState;
import com.google.errorprone.dataflow.nullnesspropagation.Nullness;
import com.google.errorprone.dataflow.nullnesspropagation.TrustingNullnessAnalysis;
import com.google.errorprone.matchers.Matcher;
import com.sun.source.tree.ExpressionTree;

/**
 * A matcher of expressions that, according to a flow-sensitive analysis, may evaluate to {@code
 * null}, such as the {@code null} literal and references to {@code @Nullable} variables.
 *
 * <p>Parameters, fields and method return values that are not annotated {@code @Nullable} are
 * assumed not to be {@code null}. The absence of a match is thus no guarantee that the expression
 * is non-{@code null}.
 */
// XXX: This matcher also matches non-`null` `switch` expressions, as well as invocations of generic
// methods such as `requireNonNull` with a nullable argument.
// XXX: This matcher does not match nullable variables captured by a lambda expression or class, nor
// elements of arrays with nullable elements.
public final class IsNullable implements Matcher<ExpressionTree> {
  private static final long serialVersionUID = 1L;

  /** Instantiates a new {@link IsNullable} instance. */
  public IsNullable() {}

  @Override
  public boolean matches(ExpressionTree tree, VisitorState state) {
    Nullness nullness =
        TrustingNullnessAnalysis.instance(state.context)
            .getNullness(state.getPath(), state.context);
    return nullness == Nullness.NULLABLE || nullness == Nullness.NULL;
  }
}
