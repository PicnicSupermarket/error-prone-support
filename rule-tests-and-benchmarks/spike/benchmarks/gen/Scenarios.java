package gen;

import com.sun.source.tree.*;
import com.sun.source.util.*;
import java.io.IOException;
import java.util.*;
import java.util.stream.*;
import javax.lang.model.element.*;
import javax.lang.model.util.*;

/** Finds `@Scenario` methods: calls to a template, such as `new StringRules.StringStartsWith().before(...)`. Works without attribution, so also in an annotation processor. */
final class Scenarios {
  record Found(TypeElement rule, BenchmarkGenerator.Scenario scenario) {}

  static Stream<Found> in(TypeElement type, Trees trees, Elements elements) {
    return methods(type).map(m -> parse(type, m, trees, elements));
  }
  static Stream<ExecutableElement> methods(TypeElement type) {
    return ElementFilter.methodsIn(type.getEnclosedElements()).stream().filter(m -> m.getAnnotationMirrors().stream().anyMatch(a -> a.getAnnotationType().asElement().getSimpleName().contentEquals("Scenario")));
  }

  static Found parse(TypeElement type, ExecutableElement method, Trees trees, Elements elements) {
    CompilationUnitTree unit = trees.getPath(type).getCompilationUnit();
    List<? extends StatementTree> statements = trees.getTree(method).getBody().getStatements();
    int at = IntStream.range(0, statements.size()).filter(i -> rule(statements.get(i)) != null).findFirst().orElseThrow(() -> new BenchmarkGenerator.Unsupported(method + " does not call a template"));
    NewClassTree rule = rule(statements.get(at)); MethodInvocationTree call = call(statements.get(at)); MemberSelectTree select = (MemberSelectTree) call.getMethodSelect();
    List<String> typeArgs = rule.getIdentifier() instanceof ParameterizedTypeTree p ? p.getTypeArguments().stream().map(Object::toString).toList() : List.of();
    String name = (rule.getIdentifier() instanceof ParameterizedTypeTree p ? p.getType() : rule.getIdentifier()).toString();
    TypeElement element = elements.getTypeElement(elements.getPackageOf(type).getQualifiedName() + "." + name);
    if (element == null) { throw new BenchmarkGenerator.Unsupported("unknown rule " + name); }
    ExecutableElement template = ElementFilter.methodsIn(element.getEnclosedElements()).stream().filter(t -> t.getSimpleName().contentEquals(select.getIdentifier()) && t.getParameters().size() == call.getArguments().size()).findFirst().orElseThrow();
    Map<String, String> bindings = new HashMap<>();
    for (int i = 0; i < typeArgs.size(); i++) { bindings.put(element.getTypeParameters().get(i).getSimpleName().toString(), typeArgs.get(i)); }
    Map<String, String> placeholders = new LinkedHashMap<>();
    if (rule.getClassBody() != null) { for (Tree t : rule.getClassBody().getMembers()) { if (t instanceof MethodTree p && p.getReturnType() != null) { placeholders.put(p.getName().toString(), "  " + source(p, unit, trees).replace("@Override", "") + "\n"); } } }
    String imports = unit.getImports().stream().map(Object::toString).map(String::strip).collect(Collectors.joining("\n"));
    return new Found(element, new BenchmarkGenerator.Scenario(method.getSimpleName().toString(), type.getQualifiedName().toString(), bindings, call.getArguments().stream().map(a -> source(a, unit, trees)).toList(), template, placeholders, imports, source(statements.subList(0, at), unit, trees), source(statements.subList(at + 1, statements.size()), unit, trees)));
  }

  private static MethodInvocationTree call(StatementTree s) {
    return switch (s) { case ReturnTree r -> r.getExpression(); case ExpressionStatementTree e -> e.getExpression(); default -> null; } instanceof MethodInvocationTree m ? m : null;
  }
  private static NewClassTree rule(StatementTree s) { return call(s) instanceof MethodInvocationTree m && m.getMethodSelect() instanceof MemberSelectTree t && t.getExpression() instanceof NewClassTree n ? n : null; }

  private static String source(List<? extends Tree> l, CompilationUnitTree unit, Trees trees) { return l.stream().map(t -> "    " + source(t, unit, trees) + "\n").collect(Collectors.joining()); }
  private static String source(Tree t, CompilationUnitTree unit, Trees trees) {
    SourcePositions p = trees.getSourcePositions();
    try { return unit.getSourceFile().getCharContent(true).subSequence((int) p.getStartPosition(unit, t), (int) p.getEndPosition(unit, t)).toString(); } catch (IOException e) { throw new java.io.UncheckedIOException(e); }
  }
}
