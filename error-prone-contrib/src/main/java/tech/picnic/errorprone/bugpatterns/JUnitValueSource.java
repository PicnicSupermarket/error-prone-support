package tech.picnic.errorprone.bugpatterns;

import static com.google.common.collect.ImmutableList.toImmutableList;
import static com.google.errorprone.BugPattern.LinkType.CUSTOM;
import static com.google.errorprone.BugPattern.SeverityLevel.SUGGESTION;
import static com.google.errorprone.BugPattern.StandardTags.SIMPLIFICATION;
import static com.google.errorprone.matchers.ChildMultiMatcher.MatchType.ALL;
import static com.google.errorprone.matchers.ChildMultiMatcher.MatchType.AT_LEAST_ONE;
import static com.google.errorprone.matchers.Matchers.allOf;
import static com.google.errorprone.matchers.Matchers.anyOf;
import static com.google.errorprone.matchers.Matchers.anything;
import static com.google.errorprone.matchers.Matchers.argument;
import static com.google.errorprone.matchers.Matchers.argumentCount;
import static com.google.errorprone.matchers.Matchers.classLiteral;
import static com.google.errorprone.matchers.Matchers.hasArguments;
import static com.google.errorprone.matchers.Matchers.isPrimitiveOrBoxedPrimitiveType;
import static com.google.errorprone.matchers.Matchers.isSameType;
import static com.google.errorprone.matchers.Matchers.methodHasParameters;
import static com.google.errorprone.matchers.Matchers.staticMethod;
import static com.google.errorprone.matchers.Matchers.toType;
import static com.google.errorprone.suppliers.Suppliers.CLASS_TYPE;
import static java.util.Objects.requireNonNull;
import static java.util.function.Predicate.not;
import static java.util.stream.Collectors.joining;
import static tech.picnic.errorprone.utils.Documentation.BUG_PATTERNS_BASE_URL;
import static tech.picnic.errorprone.utils.MoreJUnitMatchers.HAS_METHOD_SOURCE;
import static tech.picnic.errorprone.utils.MoreJUnitMatchers.getMethodSourceFactoryNames;

import com.google.auto.service.AutoService;
import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableSet;
import com.google.common.collect.Iterables;
import com.google.errorprone.BugPattern;
import com.google.errorprone.VisitorState;
import com.google.errorprone.bugpatterns.BugChecker;
import com.google.errorprone.bugpatterns.BugChecker.MethodTreeMatcher;
import com.google.errorprone.fixes.SuggestedFix;
import com.google.errorprone.fixes.SuggestedFixes;
import com.google.errorprone.matchers.Description;
import com.google.errorprone.matchers.Matcher;
import com.google.errorprone.util.ASTHelpers;
import com.sun.source.tree.AnnotationTree;
import com.sun.source.tree.ClassTree;
import com.sun.source.tree.ExpressionTree;
import com.sun.source.tree.IdentifierTree;
import com.sun.source.tree.MethodInvocationTree;
import com.sun.source.tree.MethodTree;
import com.sun.source.tree.NewArrayTree;
import com.sun.source.util.TreeScanner;
import com.sun.tools.javac.code.Symbol;
import com.sun.tools.javac.code.Symbol.MethodSymbol;
import com.sun.tools.javac.code.Type;
import com.sun.tools.javac.code.Types;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.DoubleStream;
import java.util.stream.IntStream;
import java.util.stream.LongStream;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;
import tech.picnic.errorprone.utils.MoreASTHelpers;
import tech.picnic.errorprone.utils.SourceCode;

/**
 * A {@link BugChecker} that flags JUnit tests with a {@link
 * org.junit.jupiter.params.provider.MethodSource} annotation that can be replaced with an
 * equivalent {@link org.junit.jupiter.params.provider.ValueSource} annotation.
 */
// XXX: Where applicable, also flag `@MethodSource` annotations that reference multiple value
// factory methods (or that repeat the same value factory method multiple times).
// XXX: Support inlining of overloaded value factory methods.
// XXX: Support inlining of value factory methods referenced by multiple `@MethodSource`
// annotations.
// XXX: Support value factory return expressions of the form
// `Stream.of(a, b, c).map(Arguments::argument)`.
// XXX: Support simplification of test methods that accept additional injected parameters such as
// `TestInfo`; such parameters should be ignored for the purpose of this check.
// XXX: Support simplification of `argumentSet("name", singleValue)` sequences. Consider making this
// togglable using a flag, as the removal of test case names may be controversial.
// XXX: Support test methods that rely on implicit conversion of `String` values to their parameter
// type, by populating `@ValueSource#strings`.
// XXX: Don't delete value factory methods that are also referenced by other means than a
// `@MethodSource` annotation in the same class.
@AutoService(BugChecker.class)
@BugPattern(
    summary = "Prefer `@ValueSource` over a `@MethodSource` where possible and reasonable",
    linkType = CUSTOM,
    link = BUG_PATTERNS_BASE_URL + "JUnitValueSource",
    severity = SUGGESTION,
    tags = SIMPLIFICATION)
public final class JUnitValueSource extends BugChecker implements MethodTreeMatcher {
  private static final long serialVersionUID = 1L;
  private static final Matcher<ExpressionTree> SUPPORTED_VALUE_FACTORY_VALUES =
      anyOf(
          isArrayArgumentValueCandidate(),
          toType(
              MethodInvocationTree.class,
              allOf(
                  staticMethod()
                      .onClass("org.junit.jupiter.params.provider.Arguments")
                      .namedAnyOf("arguments", "of"),
                  argumentCount(1),
                  argument(0, isArrayArgumentValueCandidate()))));
  private static final Matcher<ExpressionTree> ARRAY_OF_SUPPORTED_SINGLE_VALUE_ARGUMENTS =
      isSingleDimensionArrayCreationWithAllElementsMatching(SUPPORTED_VALUE_FACTORY_VALUES);
  private static final Matcher<ExpressionTree> ENUMERATION_OF_SUPPORTED_SINGLE_VALUE_ARGUMENTS =
      toType(
          MethodInvocationTree.class,
          allOf(
              staticMethod()
                  .onClassAny(
                      Stream.class.getCanonicalName(),
                      IntStream.class.getCanonicalName(),
                      LongStream.class.getCanonicalName(),
                      DoubleStream.class.getCanonicalName(),
                      List.class.getCanonicalName(),
                      Set.class.getCanonicalName(),
                      ImmutableList.class.getCanonicalName(),
                      ImmutableSet.class.getCanonicalName())
                  .named("of"),
              hasArguments(AT_LEAST_ONE, anything()),
              hasArguments(ALL, SUPPORTED_VALUE_FACTORY_VALUES)));
  private static final Matcher<MethodTree> IS_UNARY_METHOD_WITH_SUPPORTED_PARAMETER =
      methodHasParameters(
          anyOf(
              isPrimitiveOrBoxedPrimitiveType(), isSameType(String.class), isSameType(CLASS_TYPE)));

  /** Instantiates a new {@link JUnitValueSource} instance. */
  public JUnitValueSource() {}

  @Override
  public Description matchMethod(MethodTree tree, VisitorState state) {
    if (!IS_UNARY_METHOD_WITH_SUPPORTED_PARAMETER.matches(tree, state)) {
      return Description.NO_MATCH;
    }

    Type parameterType =
        requireNonNull(
            ASTHelpers.getType(Iterables.getOnlyElement(tree.getParameters())),
            "Missing type for method parameter");

    return findMethodSourceAnnotation(tree, state)
        .flatMap(methodSourceAnnotation ->
            getSoleLocalFactoryName(methodSourceAnnotation, tree)
                .filter(factory -> !hasSiblingReferencingValueFactory(tree, factory, state))
                .flatMap(factory -> findSiblingWithName(tree, factory, state))
                .flatMap(factoryMethod ->
                    tryConstructValueSourceFix(
                        parameterType, methodSourceAnnotation, factoryMethod, state))
                .map(fix -> describeMatch(methodSourceAnnotation, fix)))
        .orElse(Description.NO_MATCH);
  }

  /**
   * Returns the name of the value factory method pointed to by the given {@code @MethodSource}
   * annotation, if it (a) is the only one and (b) is a method in the same class as the annotated
   * method.
   */
  private static Optional<String> getSoleLocalFactoryName(
      AnnotationTree methodSourceAnnotation, MethodTree method) {
    return getElementIfSingleton(getMethodSourceFactoryNames(methodSourceAnnotation, method))
        .filter(name -> name.indexOf('#') < 0);
  }

  /**
   * Tells whether the given method has a sibling method in the same class that depends on the
   * specified value factory method.
   */
  private static boolean hasSiblingReferencingValueFactory(
      MethodTree tree, String valueFactory, VisitorState state) {
    return findMatchingSibling(tree, m -> hasValueFactory(m, valueFactory, state), state)
        .isPresent();
  }

  private static Optional<MethodTree> findSiblingWithName(
      MethodTree tree, String methodName, VisitorState state) {
    return findMatchingSibling(tree, m -> m.getName().contentEquals(methodName), state);
  }

  private static Optional<MethodTree> findMatchingSibling(
      MethodTree tree, Predicate<? super MethodTree> predicate, VisitorState state) {
    return requireNonNull(state.findEnclosing(ClassTree.class), "No class enclosing method")
        .getMembers()
        .stream()
        .filter(MethodTree.class::isInstance)
        .map(MethodTree.class::cast)
        .filter(not(tree::equals))
        .filter(predicate)
        .findFirst();
  }

  private static boolean hasValueFactory(
      MethodTree tree, String valueFactoryMethodName, VisitorState state) {
    return findMethodSourceAnnotation(tree, state).stream()
        .anyMatch(annotation ->
            getMethodSourceFactoryNames(annotation, tree).contains(valueFactoryMethodName));
  }

  private static Optional<AnnotationTree> findMethodSourceAnnotation(
      MethodTree tree, VisitorState state) {
    return HAS_METHOD_SOURCE.multiMatchResult(tree, state).matchingNodes().stream().findFirst();
  }

  private static Optional<SuggestedFix> tryConstructValueSourceFix(
      Type parameterType,
      AnnotationTree methodSourceAnnotation,
      MethodTree valueFactoryMethod,
      VisitorState state) {
    return getElementIfSingleton(MoreASTHelpers.findResultExpressions(valueFactoryMethod))
        .flatMap(expression ->
            tryExtractValueSourceAttributeValue(
                expression, parameterType, ASTHelpers.getSymbol(valueFactoryMethod), state))
        .map(valueSourceAttributeValue -> {
          SuggestedFix.Builder fix = SuggestedFix.builder();
          String valueSource =
              SuggestedFixes.qualifyType(
                  state, fix, "org.junit.jupiter.params.provider.ValueSource");
          return fix.replace(
                  methodSourceAnnotation,
                  "@%s(%s = %s)"
                      .formatted(
                          valueSource,
                          toValueSourceAttributeName(parameterType),
                          valueSourceAttributeValue))
              .delete(valueFactoryMethod)
              .build();
        });
  }

  private static Optional<String> tryExtractValueSourceAttributeValue(
      ExpressionTree tree,
      Type parameterType,
      MethodSymbol valueFactoryMethod,
      VisitorState state) {
    List<? extends ExpressionTree> arguments;
    if (ENUMERATION_OF_SUPPORTED_SINGLE_VALUE_ARGUMENTS.matches(tree, state)) {
      arguments = ((MethodInvocationTree) tree).getArguments();
    } else if (ARRAY_OF_SUPPORTED_SINGLE_VALUE_ARGUMENTS.matches(tree, state)) {
      arguments = ((NewArrayTree) tree).getInitializers();
    } else {
      return Optional.empty();
    }

    /* Unwrap `Arguments` factory method invocations, if applicable. */
    ImmutableList<ExpressionTree> values =
        arguments.stream()
            .map(arg ->
                arg instanceof MethodInvocationTree methodInvocation
                    ? Iterables.getOnlyElement(methodInvocation.getArguments())
                    : arg)
            .collect(toImmutableList());

    Types types = state.getTypes();
    Type elementType = types.erasure(types.unboxedTypeOrType(parameterType));
    if (!values.stream()
        .allMatch(value ->
            types.isAssignable(ASTHelpers.getType(value), elementType)
                && !referencesLocalDeclaration(value, valueFactoryMethod))) {
      /* The values can't be moved to a `@ValueSource` annotation as-is. */
      return Optional.empty();
    }

    String valueSource =
        values.stream().map(value -> SourceCode.treeToString(value, state)).collect(joining(", "));
    return Optional.of(values.size() > 1 ? "{%s}".formatted(valueSource) : valueSource);
  }

  /**
   * Tells whether the given expression references a variable or class local to the given method.
   */
  private static boolean referencesLocalDeclaration(ExpressionTree tree, MethodSymbol method) {
    return Boolean.TRUE.equals(
        new TreeScanner<Boolean, @Nullable Void>() {
          @Override
          public Boolean visitIdentifier(IdentifierTree node, @Nullable Void unused) {
            Symbol symbol = ASTHelpers.getSymbol(node);
            return symbol != null && method.equals(symbol.owner);
          }

          @Override
          public Boolean reduce(Boolean r1, Boolean r2) {
            return Boolean.TRUE.equals(r1) || Boolean.TRUE.equals(r2);
          }
        }.scan(tree, null));
  }

  private static String toValueSourceAttributeName(Type type) {
    String typeString = type.tsym.name.toString();

    return switch (typeString) {
      case "Class" -> "classes";
      case "Character" -> "chars";
      case "Integer" -> "ints";
      default -> typeString.toLowerCase(Locale.ROOT) + 's';
    };
  }

  private static <T> Optional<T> getElementIfSingleton(Collection<T> collection) {
    return Optional.of(collection)
        .filter(elements -> elements.size() == 1)
        .map(Iterables::getOnlyElement);
  }

  private static Matcher<ExpressionTree> isSingleDimensionArrayCreationWithAllElementsMatching(
      Matcher<? super ExpressionTree> elementMatcher) {
    return (tree, state) -> {
      if (!(tree instanceof NewArrayTree newArray)) {
        return false;
      }

      return newArray.getDimensions().isEmpty()
          && !newArray.getInitializers().isEmpty()
          && newArray.getInitializers().stream()
              .allMatch(element -> elementMatcher.matches(element, state));
    };
  }

  private static Matcher<ExpressionTree> isArrayArgumentValueCandidate() {
    return anyOf(classLiteral(anything()), (tree, state) -> ASTHelpers.constValue(tree) != null);
  }
}
