package tech.picnic.errorprone.refaster.matchers;

import com.google.errorprone.VisitorState;
import com.google.errorprone.matchers.Matcher;
import com.google.errorprone.util.ASTHelpers;
import com.sun.source.tree.BindingPatternTree;
import com.sun.source.tree.ExpressionTree;
import com.sun.source.tree.IdentifierTree;
import com.sun.source.tree.Tree;
import com.sun.source.util.TreeScanner;
import com.sun.tools.javac.code.Symbol;
import java.util.HashSet;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/** A matcher of expressions that declare a pattern variable that is referenced elsewhere. */
public final class DeclaresEscapingPatternVariable implements Matcher<ExpressionTree> {
  private static final long serialVersionUID = 1L;

  /** Instantiates a new {@link DeclaresEscapingPatternVariable} instance. */
  public DeclaresEscapingPatternVariable() {}

  @Override
  public boolean matches(ExpressionTree tree, VisitorState state) {
    Set<Symbol> variables = new HashSet<>();
    new TreeScanner<@Nullable Void, @Nullable Void>() {
      @Override
      public @Nullable Void visitBindingPattern(
          BindingPatternTree bindingPattern, @Nullable Void unused) {
        variables.add(ASTHelpers.getSymbol(bindingPattern.getVariable()));
        return null;
      }
    }.scan(tree, null);

    // XXX: This condition merely avoids an expensive scan, causing a surviving mutant.
    if (variables.isEmpty()) {
      /* Fast path: the expression doesn't declare any pattern variables. */
      return false;
    }

    return new TreeScanner<Boolean, @Nullable Void>() {
      @Override
      public Boolean scan(@Nullable Tree t, @Nullable Void unused) {
        return !tree.equals(t) && Boolean.TRUE.equals(super.scan(t, null));
      }

      @Override
      public Boolean visitIdentifier(IdentifierTree identifier, @Nullable Void unused) {
        return variables.contains(ASTHelpers.getSymbol(identifier));
      }

      @Override
      public Boolean reduce(Boolean r1, Boolean r2) {
        return Boolean.TRUE.equals(r1) || Boolean.TRUE.equals(r2);
      }
    }.scan(state.getPath().getCompilationUnit(), null);
  }
}
