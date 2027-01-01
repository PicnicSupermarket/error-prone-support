package tech.picnic.errorprone.bugpatterns;

import static com.google.errorprone.BugPattern.LinkType.CUSTOM;
import static com.google.errorprone.BugPattern.SeverityLevel.WARNING;
import static com.google.errorprone.BugPattern.StandardTags.LIKELY_ERROR;
import static com.google.errorprone.matchers.Matchers.instanceMethod;
import static tech.picnic.errorprone.utils.Documentation.BUG_PATTERNS_BASE_URL;

import com.google.auto.service.AutoService;
import com.google.common.base.Ascii;
import com.google.common.collect.Iterables;
import com.google.errorprone.BugPattern;
import com.google.errorprone.ClassName;
import com.google.errorprone.ErrorProneFlags;
import com.google.errorprone.VisitorState;
import com.google.errorprone.bugpatterns.BugChecker;
import com.google.errorprone.bugpatterns.BugChecker.MethodInvocationTreeMatcher;
import com.google.errorprone.bugpatterns.TypeCompatibility;
import com.google.errorprone.matchers.Description;
import com.google.errorprone.matchers.Matcher;
import com.google.errorprone.scanner.ErrorProneInjector;
import com.google.errorprone.util.ASTHelpers;
import com.sun.source.tree.ExpressionTree;
import com.sun.source.tree.MethodInvocationTree;
import com.sun.source.tree.MethodTree;
import com.sun.tools.javac.code.Symbol;
import com.sun.tools.javac.code.Type;
import com.sun.tools.javac.code.Types;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/**
 * A {@link BugChecker} that flags AssertJ equality and {@code instanceof} assertions for which the
 * type of the value under test is incompatible with that of the value it is compared to, or with
 * (one of) the given class(es).
 *
 * <p>For example, {@code assertThat(BigInteger.ZERO).isNotEqualTo(0)} compares a {@link
 * java.math.BigInteger} to an {@code int}, and thus always passes.
 *
 * <p>Equality assertions in methods with a name that contains {@code equal} are ignored, as tests
 * of an {@link Object#equals(Object)} implementation tend to compare incompatible types on purpose.
 */
// XXX: This check assumes that `equals` implementations do not equate unrelated types. It may thus
// flag a comparison of e.g. two implementations of an interface that does not declare `equals`, or
// of two subtypes that bind a type parameter of their common supertype differently.
// XXX: The flagged values are equal if both are `null`.
// XXX: Arrays of distinct reference types are deemed incompatible, though AssertJ considers them
// equal if e.g. both are empty.
// XXX: Consider also flagging comparisons that hardly ever succeed, such as those between a `List`
// and a `Set`, or between a `List<Integer>` and a `List<String>`.
// XXX: Consider also flagging `isIn` and `isNotIn`.
// XXX: A custom comparator goes unnoticed if it is not registered as part of the same call chain.
@AutoService(BugChecker.class)
@BugPattern(
    summary = "Avoid AssertJ assertions that involve incompatible types",
    link = BUG_PATTERNS_BASE_URL + "AssertJIncompatibleType",
    linkType = CUSTOM,
    severity = WARNING,
    tags = LIKELY_ERROR)
@SuppressWarnings("java:S2160" /* Super class equality definition suffices. */)
public final class AssertJIncompatibleType extends BugChecker
    implements MethodInvocationTreeMatcher {
  private static final long serialVersionUID = 1L;
  private static final ClassName ASSERT = ClassName.of("org.assertj.core.api.Assert");
  private static final Matcher<ExpressionTree> EQUALITY_ASSERTION =
      instanceMethod()
          .onDescendantOf(ASSERT)
          .namedAnyOf("isEqualTo", "isNotEqualTo", "isNotSameAs", "isSameAs")
          .withParameters(Object.class.getCanonicalName());
  private static final Matcher<ExpressionTree> INSTANCE_ASSERTION =
      instanceMethod()
          .onDescendantOf(ASSERT)
          .namedAnyOf(
              "isExactlyInstanceOf",
              "isInstanceOf",
              "isInstanceOfAny",
              "isInstanceOfSatisfying",
              "isNotExactlyInstanceOf",
              "isNotInstanceOf",
              "isNotInstanceOfAny",
              "isNotOfAnyClassIn",
              "isOfAnyClassIn");
  private static final Matcher<ExpressionTree> CUSTOM_COMPARATOR =
      instanceMethod().onDescendantOf(ASSERT).withNameMatching(Pattern.compile("using.+"));

  @SuppressWarnings({"java:S1948", "serial"} /* Serialization is not supported. */)
  private final TypeCompatibility typeCompatibility =
      ErrorProneInjector.create()
          .addBinding(ErrorProneFlags.class, ErrorProneFlags.empty())
          .getInstance(TypeCompatibility.class);

  /** Instantiates a new {@link AssertJIncompatibleType} instance. */
  public AssertJIncompatibleType() {}

  @Override
  public Description matchMethodInvocation(MethodInvocationTree tree, VisitorState state) {
    if (EQUALITY_ASSERTION.matches(tree, state)) {
      return matchEqualityAssertion(tree, state);
    }

    return INSTANCE_ASSERTION.matches(tree, state)
        ? matchInstanceAssertion(tree, state)
        : Description.NO_MATCH;
  }

  private Description matchEqualityAssertion(MethodInvocationTree tree, VisitorState state) {
    if (!isDeclaredByAssertJ(tree) || usesCustomComparator(tree, state) || isInEqualsTest(state)) {
      return Description.NO_MATCH;
    }

    Types types = state.getTypes();
    Type actualType = getActualType(tree, state);
    Type otherType =
        types.erasure(ASTHelpers.getType(Iterables.getOnlyElement(tree.getArguments())));
    /* `TypeCompatibility` deems some types incompatible even with themselves. */
    if (types.isCastable(otherType, actualType)
        || typeCompatibility.compatibilityOfTypes(actualType, otherType, state).isCompatible()) {
      return Description.NO_MATCH;
    }

    return buildDescription(tree)
        .setMessage(
            "A value of type `%s` is never equal to one of type `%s`", actualType, otherType)
        .build();
  }

  private Description matchInstanceAssertion(MethodInvocationTree tree, VisitorState state) {
    Type actualType = getActualType(tree, state);
    return tree.getArguments().stream()
        .map(argument ->
            getErasedTypeArgument(
                ASTHelpers.getType(argument), state.getSymtab().classType.tsym, 0, state))
        // XXX: The castability of reference types is symmetric, so swapping the arguments of
        // `Types#isCastable` yields an unkillable mutant.
        .filter(type -> !state.getTypes().isCastable(type, actualType))
        .findFirst()
        .map(type ->
            buildDescription(tree)
                .setMessage("A value of type `%s` is never an instance of `%s`", actualType, type)
                .build())
        .orElse(Description.NO_MATCH);
  }

  /** Tells whether the method is not overridden by a custom assertion type. */
  private static boolean isDeclaredByAssertJ(MethodInvocationTree tree) {
    return ASTHelpers.enclosingPackage(ASTHelpers.getSymbol(tree))
        .orElseThrow()
        .getQualifiedName()
        .contentEquals("org.assertj.core.api");
  }

  private static boolean usesCustomComparator(MethodInvocationTree tree, VisitorState state) {
    return ASTHelpers.streamReceivers(tree).anyMatch(t -> CUSTOM_COMPARATOR.matches(t, state));
  }

  private static boolean isInEqualsTest(VisitorState state) {
    MethodTree method = state.findEnclosing(MethodTree.class);
    return method != null && Ascii.toLowerCase(method.getName()).contains("equal");
  }

  private static Type getActualType(MethodInvocationTree tree, VisitorState state) {
    return getErasedTypeArgument(ASTHelpers.getReceiverType(tree), ASSERT.symbol(state), 1, state);
  }

  /** Returns the erasure of the given type argument, or {@link Object} if it is unknown. */
  private static Type getErasedTypeArgument(
      @Nullable Type type, @Nullable Symbol superType, int index, VisitorState state) {
    Type typeArgument =
        ASTHelpers.extractTypeArgAsMemberOfSupertype(type, superType, index, state.getTypes());
    return typeArgument == null
        ? state.getSymtab().objectType
        : state.getTypes().erasure(typeArgument);
  }
}
