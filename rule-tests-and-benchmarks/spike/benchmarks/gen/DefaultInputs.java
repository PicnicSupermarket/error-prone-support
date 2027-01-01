package gen;

import java.util.*;
import java.util.stream.*;
import javax.lang.model.element.*;
import javax.lang.model.type.*;
import javax.lang.model.util.*;

/** Finds an expression for a type, by composing the methods of `bench.Defaults`. */
final class DefaultInputs {
  record Input(String expression, boolean fresh) {}
  private final Elements elements;
  private final Types types;
  private final List<ExecutableElement> providers;
  boolean usesSize;
  private boolean fresh;
  final Map<String, String> sources = new LinkedHashMap<>();

  DefaultInputs(Elements elements, Types types) { this.elements = elements; this.types = types; providers = ElementFilter.methodsIn(elements.getTypeElement("bench.Defaults").getEnclosedElements()); }

  /** @param index distinguishes parameters of the same type. */
  Input input(TypeMirror type, int index) { fresh = false; String e = expression(type, String.valueOf(index)); return new Input(e, fresh); }

  /** The type to use for a type variable: `String` if allowed, else a default for its bound. */
  TypeMirror bind(TypeParameterElement p, Map<Element, TypeMirror> bindings) {
    TypeMirror string = type("java.lang.String");
    if (p.getBounds().stream().allMatch(b -> types.isAssignable(string, types.erasure(b)) )) {
      return p.getBounds().stream().filter(b -> b.getKind() == TypeKind.TYPEVAR && bindings.containsKey(types.asElement(b))).map(b -> bindings.get(types.asElement(b))).findFirst().orElse(string);
    }
    TypeMirror b = p.getBounds().get(0);
    if (types.erasure(b).toString().equals("java.lang.Enum")) { return type("java.math.RoundingMode"); }
    return substitute(b, bindings);
  }
  TypeMirror type(String name) { return elements.getTypeElement(name).asType(); }

  TypeMirror substitute(TypeMirror t, Map<Element, TypeMirror> bindings) {
    return switch (t.getKind()) {
      case TYPEVAR -> bindings.getOrDefault(types.asElement(t), type("java.lang.String"));
      case ARRAY -> types.getArrayType(substitute(((ArrayType) t).getComponentType(), bindings));
      case WILDCARD -> { WildcardType w = (WildcardType) t; yield w.getSuperBound() != null ? types.getWildcardType(null, substitute(w.getSuperBound(), bindings)) : w.getExtendsBound() != null ? types.getWildcardType(substitute(w.getExtendsBound(), bindings), null) : t; }
      case DECLARED -> { DeclaredType d = (DeclaredType) t; if (d.getTypeArguments().isEmpty()) { yield d; }
        TypeMirror[] args = d.getTypeArguments().stream().map(a -> substitute(a, bindings)).toArray(TypeMirror[]::new);
        yield d.getEnclosingType() instanceof DeclaredType o && !o.getTypeArguments().isEmpty() ? types.getDeclaredType((DeclaredType) substitute(o, bindings), (TypeElement) d.asElement(), args) : types.getDeclaredType((TypeElement) d.asElement(), args); }
      default -> t;
    };
  }
  /** Drops type annotations, and wildcards at the top level of the arguments that Java can't infer. */
  String render(TypeMirror t) { return t.toString().replaceAll("@[\\w.]+(\\([^)]*\\))?\\s*", "").replace(",", ", "); }
  private TypeMirror bound(TypeMirror t) { return t instanceof WildcardType w ? w.getSuperBound() != null ? w.getSuperBound() : w.getExtendsBound() != null ? w.getExtendsBound() : type("java.lang.String") : t; }

  private int depth;
  String expression(TypeMirror t, String i) { if (++depth > 12) { throw new BenchmarkGenerator.Unsupported("cyclic default for " + t); } try { return expression0(t, i); } finally { depth--; } }
  private String expression0(TypeMirror t, String i) {
    t = bound(t);
    if (t.getKind() == TypeKind.VOID) { return ""; }
    if (t.getKind().isPrimitive()) { return call(provider(t).orElseThrow(), Map.of(), i); }
    TypeMirror erased = types.erasure(t);
    if (elements.getTypeElement(erased.toString()) instanceof TypeElement e) {
      if (primitive(t) instanceof PrimitiveType p) { return "(" + p + ") " + expression(p, i); }
      if (e.getKind() == ElementKind.INTERFACE && isOwnFunctional(e)) { return lambda((DeclaredType) t, i); }
    }
    Optional<ExecutableElement> provider = provider(t);
    if (provider.isPresent()) { return call(provider.orElseThrow(), unify(provider.orElseThrow().getReturnType(), t), i); }
    if (elements.getTypeElement(erased.toString()) instanceof TypeElement e) {
      if (e.getKind() == ElementKind.ENUM) { return e.getQualifiedName() + "." + e.getEnclosedElements().stream().filter(c -> c.getKind() == ElementKind.ENUM_CONSTANT).findFirst().orElseThrow().getSimpleName(); }
      if (types.isSubtype(erased, type("java.lang.Throwable"))) { return "new " + e.getQualifiedName() + "(\"message\")"; }
    }
    throw new BenchmarkGenerator.Unsupported("no default for " + render(erased));
  }
  private TypeMirror primitive(TypeMirror t) { try { return types.unboxedType(t); } catch (IllegalArgumentException e) { return null; } }

  private Optional<ExecutableElement> provider(TypeMirror t) {
    TypeMirror erased = types.erasure(t);
    return providers.stream().filter(p -> types.isSameType(types.erasure(p.getReturnType()), erased)).findFirst()
        .or(() -> providers.stream().filter(p -> !p.getReturnType().getKind().isPrimitive() && !t.getKind().isPrimitive() && (t.getKind() == TypeKind.ARRAY ? p.getReturnType() instanceof ArrayType a && !a.getComponentType().getKind().isPrimitive() && !((ArrayType) t).getComponentType().getKind().isPrimitive() : types.isSubtype(types.erasure(p.getReturnType()), erased))).findFirst());
  }

  private Map<Element, TypeMirror> unify(TypeMirror provided, TypeMirror target) {
    Map<Element, TypeMirror> r = new HashMap<>();
    if (provided instanceof ArrayType a && target instanceof ArrayType b) { if (a.getComponentType().getKind() == TypeKind.TYPEVAR) { r.put(types.asElement(a.getComponentType()), b.getComponentType()); } return r; }
    if (types.isSameType(types.erasure(provided), types.erasure(target))) {
      var a = ((DeclaredType) provided).getTypeArguments(); var b = ((DeclaredType) target).getTypeArguments();
      for (int k = 0; k < Math.min(a.size(), b.size()); k++) { if (a.get(k).getKind() == TypeKind.TYPEVAR) { r.put(types.asElement(a.get(k)), bound(b.get(k))); } }
      return r;
    }
    for (TypeMirror s : types.directSupertypes(provided)) { if (types.isSubtype(types.erasure(s), types.erasure(target))) { return unify(s, target); } }
    return r;
  }

  private String call(ExecutableElement p, Map<Element, TypeMirror> typeArgs, String i) {
    boolean isFresh = p.getAnnotationMirrors().stream().anyMatch(a -> a.getAnnotationType().asElement().getSimpleName().contentEquals("Fresh"));
    fresh |= isFresh;
    String args = p.getParameters().stream().map(a -> {
      String n = a.getSimpleName().toString(); TypeMirror t = substitute(a.asType(), typeArgs);
      if (n.equals("size")) { usesSize = true; return "defaultSize"; }
      if (n.equals("i") && a.asType().getKind() == TypeKind.INT) { return i; }
      if (n.equals("element")) { String v = "i" + i.replaceAll("\\W", ""); return v + " -> " + expression(((DeclaredType) t).getTypeArguments().get(0), v); }
      if (n.equals("type")) { return render(types.erasure(((DeclaredType) t).getTypeArguments().get(0))) + ".class"; }
      String e = expression(t, i);
      if (!isFresh || !i.matches("\\d+") || t.getKind().isPrimitive()) { return e; }
      // Created once; only what's derived from it is fresh.
      return sources.computeIfAbsent(render(t) + " %s = " + e, x -> "source" + (sources.size() + 1));
    }).collect(Collectors.joining(", "));
    String ts = p.getTypeParameters().stream().map(v -> render(typeArgs.getOrDefault(v, type("java.lang.String")))).collect(Collectors.joining(", "));
    return "bench.Defaults." + (ts.isEmpty() ? "" : "<" + ts + ">") + p.getSimpleName() + "(" + args + ")";
  }

  private boolean isOwnFunctional(TypeElement e) {
    return !e.getQualifiedName().toString().matches("java.util.Comparator|java.lang.(Comparable|Iterable|AutoCloseable|CharSequence)|java.io.Closeable|java.nio.file.Path|org.reactivestreams.Publisher") && sam(e).isPresent();
  }
  private Optional<ExecutableElement> sam(TypeElement e) {
    List<ExecutableElement> l = ElementFilter.methodsIn(elements.getAllMembers(e)).stream().filter(m -> m.getModifiers().contains(Modifier.ABSTRACT) && !m.getSimpleName().toString().matches("equals|hashCode|toString")).toList();
    return l.size() == 1 ? Optional.of(l.get(0)) : Optional.empty();
  }
  private String lambda(DeclaredType t, String i) {
    ExecutableElement m = sam((TypeElement) t.asElement()).orElseThrow();
    if (!t.getTypeArguments().isEmpty()) { t = types.getDeclaredType((TypeElement) t.asElement(), t.getTypeArguments().stream().map(this::bound).toArray(TypeMirror[]::new)); }
    ExecutableType x = (ExecutableType) types.asMemberOf(t, m); TypeMirror r = x.getReturnType();
    List<String> names = IntStream.range(0, x.getParameterTypes().size()).mapToObj(k -> "arg" + i.replaceAll("\\W", "") + k).toList();
    String body = r.getKind() == TypeKind.VOID ? "{}" : IntStream.range(0, names.size()).filter(k -> types.isAssignable(x.getParameterTypes().get(k), r)).mapToObj(names::get).findFirst().orElseGet(() -> expression(r, i));
    return "(" + String.join(", ", names) + ") -> " + body;
  }
}
