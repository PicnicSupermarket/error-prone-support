package tech.picnic.errorprone.bugpatterns;

import static com.google.common.collect.ImmutableList.toImmutableList;
import static com.google.errorprone.BugPattern.LinkType.CUSTOM;
import static com.google.errorprone.BugPattern.SeverityLevel.SUGGESTION;
import static com.google.errorprone.BugPattern.StandardTags.PERFORMANCE;
import static com.google.errorprone.BugPattern.StandardTags.SIMPLIFICATION;
import static com.google.errorprone.matchers.Matchers.allOf;
import static com.google.errorprone.matchers.Matchers.anyOf;
import static com.google.errorprone.matchers.Matchers.instanceMethod;
import static com.google.errorprone.matchers.Matchers.staticMethod;
import static com.google.errorprone.matchers.Matchers.symbolMatcher;
import static tech.picnic.errorprone.utils.Documentation.BUG_PATTERNS_BASE_URL;

import com.google.auto.service.AutoService;
import com.google.common.collect.ImmutableCollection;
import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMultiset;
import com.google.common.collect.ImmutableSet;
import com.google.common.collect.ImmutableTable;
import com.google.common.collect.Iterables;
import com.google.common.collect.Streams;
import com.google.errorprone.BugPattern;
import com.google.errorprone.VisitorState;
import com.google.errorprone.bugpatterns.BugChecker;
import com.google.errorprone.bugpatterns.BugChecker.MethodInvocationTreeMatcher;
import com.google.errorprone.fixes.SuggestedFix;
import com.google.errorprone.fixes.SuggestedFixes;
import com.google.errorprone.matchers.Description;
import com.google.errorprone.matchers.Matcher;
import com.google.errorprone.util.ASTHelpers;
import com.google.errorprone.util.Visibility;
import com.sun.source.tree.ExpressionTree;
import com.sun.source.tree.MethodInvocationTree;
import com.sun.source.tree.MethodTree;
import com.sun.tools.javac.code.Symbol.MethodSymbol;
import com.sun.tools.javac.code.Symbol.VarSymbol;
import com.sun.tools.javac.code.Type;
import com.sun.tools.javac.code.Types;
import com.sun.tools.javac.tree.JCTree.JCFunctionalExpression;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;
import javax.lang.model.element.Element;
import tech.picnic.errorprone.utils.SourceCode;

/**
 * A {@link BugChecker} that flags single-argument method invocations with an iterable of explicitly
 * enumerated values, for which a semantically equivalent varargs variant (appears to) exists as
 * well.
 *
 * <p>This check drops selected {@link ImmutableSet#of} and {@link Set#of} invocations, with the
 * assumption that these operations do not deduplicate the collection of explicitly enumerated
 * values. It also drops {@link ImmutableMultiset#of} and {@link Set#of} invocations, with the
 * assumption that these do not materially impact iteration order.
 *
 * <p>This checker attempts to identify {@link Iterable}-accepting methods for which a varargs
 * overload exists, and suggests calling the varargs overload instead. This is an imperfect
 * heuristic, but it e.g. allows invocations of <a
 * href="https://immutables.github.io/immutable.html#copy-methods">Immutables-generated {@code
 * with*}</a> methods to be simplified.
 */
// XXX: Besides explicitly enumerated iterables, consider also simplifying expressions that contain
// explicitly enumerated `Stream`s, defined using `Stream.of(...)` or `() -> Stream.of(...)`. This
// would allow simplifying e.g. invocations of `Flux#fromStream` to `Flux#just`.
// XXX: Consider also rewrites in the opposite direction, where `overload(collection.toArray(..))`
// can be simplified to `overload(collection)`, provided that a suitable overload exists.
// XXX: Unwrapping an empty iterable may yield an ambiguous call if there are multiple varargs
// overloads, and causes AssertJ's `containsAll(emptyList())` to fail for non-empty subjects.
@AutoService(BugChecker.class)
@BugPattern(
    summary = "Iterable creation can be avoided by using a varargs alternative method",
    link = BUG_PATTERNS_BASE_URL + "ExplicitArgumentEnumeration",
    linkType = CUSTOM,
    severity = SUGGESTION,
    tags = {PERFORMANCE, SIMPLIFICATION})
public final class ExplicitArgumentEnumeration extends BugChecker
    implements MethodInvocationTreeMatcher {
  private static final long serialVersionUID = 1L;
  private static final Matcher<ExpressionTree> EXPLICIT_ITERABLE_CREATOR =
      anyOf(
          staticMethod()
              .onClassAny(
                  ImmutableList.class.getCanonicalName(),
                  ImmutableMultiset.class.getCanonicalName(),
                  ImmutableSet.class.getCanonicalName(),
                  List.class.getCanonicalName(),
                  Set.class.getCanonicalName())
              .named("of"),
          allOf(
              staticMethod()
                  .onClassAny(
                      ImmutableList.class.getCanonicalName(),
                      ImmutableMultiset.class.getCanonicalName(),
                      ImmutableSet.class.getCanonicalName())
                  .named("copyOf"),
              symbolMatcher((symbol, state) ->
                  state.getTypes().isArray(((MethodSymbol) symbol).params().getFirst().type))),
          staticMethod().onClass(Arrays.class.getCanonicalName()).named("asList"));
  private static final Matcher<ExpressionTree> FLUX =
      allOf(
          staticMethod().onDescendantOf("reactor.core.publisher.Flux"),
          /* The alternative to a statically imported method is likely not imported. */
          (tree, state) -> ASTHelpers.getReceiver(tree) != null);
  private static final Matcher<ExpressionTree> IMMUTABLE_COLLECTION_BUILDER =
      instanceMethod().onDescendantOf(ImmutableCollection.Builder.class.getCanonicalName());
  private static final Matcher<ExpressionTree> OBJECT_ENUMERABLE_ASSERT =
      instanceMethod().onDescendantOf("org.assertj.core.api.ObjectEnumerableAssert");
  private static final Matcher<ExpressionTree> STEP_VERIFIER_STEP =
      instanceMethod().onDescendantOf("reactor.test.StepVerifier.Step");
  private static final ImmutableTable<Matcher<ExpressionTree>, String, String> ALTERNATIVE_METHODS =
      ImmutableTable.<Matcher<ExpressionTree>, String, String>builder()
          .put(FLUX, "fromIterable", "just")
          .put(IMMUTABLE_COLLECTION_BUILDER, "addAll", "add")
          .put(OBJECT_ENUMERABLE_ASSERT, "containsAnyElementsOf", "containsAnyOf")
          .put(OBJECT_ENUMERABLE_ASSERT, "containsAll", "contains")
          .put(OBJECT_ENUMERABLE_ASSERT, "containsExactlyElementsOf", "containsExactly")
          .put(
              OBJECT_ENUMERABLE_ASSERT,
              "containsExactlyInAnyOrderElementsOf",
              "containsExactlyInAnyOrder")
          .put(OBJECT_ENUMERABLE_ASSERT, "containsOnlyElementsOf", "containsOnly")
          .put(OBJECT_ENUMERABLE_ASSERT, "containsOnlyOnceElementsOf", "containsOnlyOnce")
          .put(OBJECT_ENUMERABLE_ASSERT, "doesNotContainAnyElementsOf", "doesNotContain")
          .put(OBJECT_ENUMERABLE_ASSERT, "hasSameElementsAs", "containsOnly")
          .put(STEP_VERIFIER_STEP, "expectNextSequence", "expectNext")
          .buildOrThrow();

  /** Instantiates a new {@link ExplicitArgumentEnumeration} instance. */
  public ExplicitArgumentEnumeration() {}

  @Override
  public Description matchMethodInvocation(MethodInvocationTree tree, VisitorState state) {
    MethodSymbol method = ASTHelpers.getSymbol(tree);
    if (!acceptsIterableAsFinalArg(method, state) || isLocalOverload(tree, method, state)) {
      /*
       * This isn't a method invocation we can simplify, or it's an invocation of a local or
       * inherited overload. The latter type of invocation we do not suggest replacing, as this is
       * fairly likely to introduce an unbounded recursive call chain.
       *
       * NB: Note that strictly speaking we don't need to check whether the invoked method's final
       * parameter is `Iterable`, as the `EXPLICIT_ITERABLE_CREATOR` matcher employed below will
       * only match `Iterable` arguments. However, this check serves as a cheap early filter.
       */
      return Description.NO_MATCH;
    }

    ExpressionTree argument = tree.getArguments().getLast();
    if (!(argument instanceof MethodInvocationTree methodInvocation)
        || !EXPLICIT_ITERABLE_CREATOR.matches(argument, state)
        || isUnwrappingUnsafe(method, methodInvocation, state)) {
      return Description.NO_MATCH;
    }

    return trySuggestCallingVarargsOverload(tree, methodInvocation, state)
        .or(() -> trySuggestCallingCustomAlternative(tree, methodInvocation, state))
        .map(fix -> describeMatch(tree, fix))
        .orElse(Description.NO_MATCH);
  }

  private static boolean acceptsIterableAsFinalArg(MethodSymbol method, VisitorState state) {
    List<VarSymbol> params = method.params();
    return !method.isVarArgs()
        && !params.isEmpty()
        && ASTHelpers.isSubtype(params.getLast().type, state.getSymtab().iterableType, state);
  }

  private static boolean isLocalOverload(
      MethodInvocationTree tree, MethodSymbol calledMethod, VisitorState state) {
    MethodTree enclosingMethod = state.findEnclosing(MethodTree.class);
    if (enclosingMethod == null) {
      return false;
    }

    MethodSymbol callingMethod = ASTHelpers.getSymbol(enclosingMethod);
    ExpressionTree receiver = ASTHelpers.getReceiver(tree);
    return callingMethod.getSimpleName().equals(calledMethod.getSimpleName())
        && (callingMethod.enclClass().equals(calledMethod.enclClass())
            || ((receiver == null
                    || callingMethod.enclClass().equals(ASTHelpers.getSymbol(receiver))
                    || SourceCode.treeToString(receiver, state).matches("(.*\\.)?(this|super)"))
                && callingMethod
                    .enclClass()
                    .isSubClass(calledMethod.enclClass(), state.getTypes())));
  }

  /** Tells whether unwrapping the given argument may change how the arguments are interpreted. */
  private static boolean isUnwrappingUnsafe(
      MethodSymbol method, MethodInvocationTree argument, VisitorState state) {
    List<? extends ExpressionTree> elements = argument.getArguments();
    if (!argument.getTypeArguments().isEmpty()
        && (!method.getTypeParameters().isEmpty()
            || elements.stream().anyMatch(JCFunctionalExpression.class::isInstance))) {
      /*
       * The explicit type arguments may influence inference of the method's type arguments, or
       * determine the type of a lambda expression or method reference.
       */
      return true;
    }

    Types types = state.getTypes();
    if (elements.isEmpty()
        || !types.isSubtype(
            ASTHelpers.getType(elements.getLast()),
            state.arrayTypeForType(state.getSymtab().objectType))) {
      return false;
    }

    /*
     * A varargs method enumerates the elements of a trailing array only if no other values precede
     * it. Unwrapping is safe only if the iterable creation method treats the array the same way.
     */
    List<VarSymbol> parameters = ASTHelpers.getSymbol(argument).params();
    boolean isEnumerated =
        elements.size() == parameters.size() && types.isArray(parameters.getLast().type);
    return isEnumerated != (elements.size() == 1);
  }

  private static Optional<SuggestedFix> trySuggestCallingVarargsOverload(
      MethodInvocationTree tree, MethodInvocationTree argument, VisitorState state) {
    MethodSymbol method = ASTHelpers.getSymbol(tree);

    /*
     * Collect all overloads of the given method that we are sure to be able to call. Note that the
     * `isAtLeastAsVisible` check is conservative heuristic.
     */
    ImmutableList<MethodSymbol> overloads =
        ASTHelpers.matchingMethods(
                method.getSimpleName(),
                m -> isAtLeastAsVisible(m, method),
                method.enclClass().type,
                state.getTypes())
            .collect(toImmutableList());

    if (!hasLikelySuitableVarargsOverload(tree, argument, overloads, state)) {
      return Optional.empty();
    }

    return Optional.of(
        argument.getArguments().isEmpty()
            ? SuggestedFixes.removeElement(argument, tree.getArguments(), state)
            : SourceCode.unwrapMethodInvocation(argument, state));
  }

  /**
   * Tells whether it is likely that, if the final argument to the given method is unwrapped, a
   * suitable varargs overload will be invoked instead.
   *
   * <p>Unless one of the guards below applies, we assume that the presence of a suitably-typed
   * varargs overload implies that unwrapping the iterable argument will cause a suitable overload
   * to be invoked. (Note that there may be multiple varargs overloads due to method overriding;
   * this check does not attempt to determine which exact method or overload will be invoked as a
   * result of the suggested simplification.)
   *
   * <p>Note that this is a (highly!) imperfect heuristic, but it is sufficient to prevent e.g.
   * unwrapping of arguments to `org.jooq.impl.DSL#row`, which can cause the expression's return
   * type to change from `RowN` to (e.g.) `Row2`.
   */
  // XXX: There are certainly cases where it _would_ be nice to unwrap the arguments to
  // `org.jooq.impl.DSL#row(Collection<?>)`. Look into this.
  private static boolean hasLikelySuitableVarargsOverload(
      MethodInvocationTree tree,
      MethodInvocationTree argument,
      ImmutableList<MethodSymbol> overloads,
      VisitorState state) {
    MethodSymbol method = ASTHelpers.getSymbol(tree);
    List<VarSymbol> parameters = method.getParameters();
    if (overloads.stream().anyMatch(m -> m.params().size() > parameters.size())) {
      /* Some overloads accept more parameters; back off, as this is an unusual setup. */
      return false;
    }

    if (argument.getArguments().isEmpty()
        && overloads.stream().anyMatch(m -> m.params().size() < parameters.size())) {
      /* Without elements to enumerate, an overload with fewer parameters may be invoked instead. */
      return false;
    }

    ImmutableList<Type> initialParameterTypes =
        parameters.stream()
            .limit(parameters.size() - 1)
            .map(p -> p.type)
            .collect(toImmutableList());

    // XXX: This logic is fragile, as it assumes that the method parameter's type is of the form
    // `X<T>`, where `T` is the type of the explicitly enumerated values passed to the expression to
    // be unwrapped. This should generally hold, given the types returned by the
    // `EXPLICIT_ITERABLE_CREATOR` expressions: `Iterable<T>`, `List<T>`, `Set<T>`, etc. For
    // example, we don't need to consider a `StringList` defined as
    // `class StringList extends ArrayList<String>` or a `ListMap<K, V>` defined as
    // `abstract ListMap<K, V> extends AbstractMap<K, V> implements List<V>`. Raw types are handled
    // by assuming `Object` as the parameter type.
    Type finalParameterType =
        Iterables.getOnlyElement(
            parameters.getLast().type.getTypeArguments(), state.getSymtab().objectType);
    ImmutableList<ExpressionTree> newArguments =
        Stream.concat(
                tree.getArguments().stream().limit(parameters.size() - 1),
                argument.getArguments().stream())
            .collect(toImmutableList());
    if (overloads.stream()
        .filter(m -> !m.isVarArgs() && m.params().size() == newArguments.size())
        .filter(m -> overloads.stream().noneMatch(o -> isOverriddenBy(m, o, state)))
        .anyMatch(m ->
            isIncompatibleElementOverload(
                m, method.getReturnType(), newArguments, finalParameterType, state))) {
      /* An overload that accepts the sole element itself would be invoked instead. */
      return false;
    }

    return overloads.stream()
        .anyMatch(m ->
            isCompatibleVarargsOverload(
                m, method.getReturnType(), initialParameterTypes, finalParameterType, state));
  }

  /**
   * Tells whether the overload accepts the given arguments, while its final parameter's type
   * differs from the iterable's element type, or its return type is incompatible.
   */
  private static boolean isIncompatibleElementOverload(
      MethodSymbol overload,
      Type returnType,
      ImmutableList<ExpressionTree> arguments,
      Type iterableElementType,
      VisitorState state) {
    Types types = state.getTypes();
    return Streams.zip(
                arguments.stream(),
                overload.params().stream(),
                (a, p) -> types.isConvertible(ASTHelpers.getType(a), types.erasure(p.type)))
            .allMatch(Boolean::booleanValue)
        && (!types.isSubtype(overload.getReturnType(), returnType)
            || !ASTHelpers.isSameType(
                types.boxedTypeOrType(overload.params().getLast().type),
                types.wildUpperBound(iterableElementType),
                state));
  }

  private static boolean isOverriddenBy(
      MethodSymbol method, MethodSymbol other, VisitorState state) {
    return !method.equals(other)
        && other.overrides(method, other.enclClass(), state.getTypes(), /* checkResult= */ false);
  }

  private static boolean isCompatibleVarargsOverload(
      MethodSymbol overload,
      Type returnType,
      ImmutableList<Type> initialParameterTypes,
      Type iterableElementType,
      VisitorState state) {
    Types types = state.getTypes();

    List<VarSymbol> parameters = overload.getParameters();
    if (!overload.isVarArgs()
        || parameters.size() != initialParameterTypes.size() + 1
        || !types.isSubtype(overload.getReturnType(), returnType)) {
      return false;
    }

    for (int i = 0; i < initialParameterTypes.size(); i++) {
      if (!types.isSubtype(initialParameterTypes.get(i), parameters.get(i).type)) {
        return false;
      }
    }

    Type actualVarargsType = types.elemtype(parameters.getLast().type);
    return types.isSubtype(types.wildUpperBound(iterableElementType), actualVarargsType);
  }

  private static Optional<SuggestedFix> trySuggestCallingCustomAlternative(
      MethodInvocationTree tree, MethodInvocationTree argument, VisitorState state) {
    return ALTERNATIVE_METHODS.rowMap().entrySet().stream()
        .filter(e -> e.getKey().matches(tree, state))
        .findFirst()
        .flatMap(e -> trySuggestCallingCustomAlternative(tree, argument, state, e.getValue()));
  }

  private static Optional<SuggestedFix> trySuggestCallingCustomAlternative(
      MethodInvocationTree tree,
      MethodInvocationTree argument,
      VisitorState state,
      Map<String, String> alternatives) {
    return Optional.ofNullable(
            alternatives.get(ASTHelpers.getSymbol(tree).getSimpleName().toString()))
        .map(replacement ->
            SuggestedFixes.renameMethodInvocation(tree, replacement, state).toBuilder()
                .merge(SourceCode.unwrapMethodInvocation(argument, state))
                .build());
  }

  private static boolean isAtLeastAsVisible(Element symbol, Element reference) {
    return Visibility.fromModifiers(symbol.getModifiers())
            .compareTo(Visibility.fromModifiers(reference.getModifiers()))
        >= 0;
  }
}
