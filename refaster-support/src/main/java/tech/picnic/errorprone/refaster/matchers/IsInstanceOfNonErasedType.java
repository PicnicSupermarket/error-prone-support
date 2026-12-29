package tech.picnic.errorprone.refaster.matchers;

import static com.google.errorprone.matchers.Matchers.contains;

import com.google.errorprone.VisitorState;
import com.google.errorprone.matchers.Matcher;
import com.google.errorprone.util.ASTHelpers;
import com.sun.source.tree.AnnotatedTypeTree;
import com.sun.source.tree.ExpressionTree;
import com.sun.source.tree.InstanceOfTree;
import com.sun.source.tree.ParameterizedTypeTree;
import com.sun.source.tree.Tree;
import com.sun.tools.javac.code.Type.TypeVar;

/**
 * A matcher of expressions that are part of an {@code instanceof} expression with a type that is
 * not supported by class literals, such as {@code List<?>}, {@code @Nullable String} or {@code T}.
 */
// XXX: Drop this matcher once `Refaster.<T>clazz()` yields a valid class literal for such types.
public final class IsInstanceOfNonErasedType implements Matcher<ExpressionTree> {
  private static final long serialVersionUID = 1L;
  private static final Matcher<Tree> IS_NON_ERASED_TYPE =
      contains((tree, state) ->
          tree instanceof AnnotatedTypeTree
              || tree instanceof ParameterizedTypeTree
              || ASTHelpers.getType(tree) instanceof TypeVar);

  /** Instantiates a new {@link IsInstanceOfNonErasedType} instance. */
  public IsInstanceOfNonErasedType() {}

  @Override
  public boolean matches(ExpressionTree tree, VisitorState state) {
    InstanceOfTree instanceOf = state.findEnclosing(InstanceOfTree.class);
    return instanceOf != null && IS_NON_ERASED_TYPE.matches(instanceOf.getType(), state);
  }
}
