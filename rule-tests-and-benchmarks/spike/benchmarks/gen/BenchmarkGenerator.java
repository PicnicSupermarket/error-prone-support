package gen;

import com.sun.source.tree.*;
import com.sun.source.util.*;
import java.io.IOException;
import java.util.*;
import java.util.function.Function;
import java.util.stream.*;
import javax.lang.model.element.*;
import javax.lang.model.type.*;
import javax.lang.model.util.*;

/** Generates the source code of a JMH benchmark for a Refaster rule. Used by processor and program alike. */
final class BenchmarkGenerator {
  /** Inputs chosen by the user: the source code of a call to one of the templates, and of the statements around it. */
  record Scenario(String name, String superclass, Map<String, String> typeArgs, List<String> args, ExecutableElement template, Map<String, String> placeholders, String imports, String before, String after) {}
  record Benchmark(String packageName, String className, String source) {}
  static final class Unsupported extends RuntimeException { Unsupported(String m) { super(m); } }

  private final Trees trees;
  private final Elements elements;
  private final Types types;

  BenchmarkGenerator(Trees trees, Elements elements, Types types) { this.trees = trees; this.elements = elements; this.types = types; }

  Benchmark generate(TypeElement rule, Scenario scenario) { return new Rule(rule, scenario).generate(); }

  static boolean isRule(Element e) { return e.getKind() == ElementKind.CLASS && templates(e, "BeforeTemplate").findAny().isPresent(); }
  static Stream<ExecutableElement> templates(Element rule, String annotation) {
    return ElementFilter.methodsIn(rule.getEnclosedElements()).stream().filter(m -> m.getAnnotationMirrors().stream().anyMatch(a -> a.getAnnotationType().asElement().getSimpleName().contentEquals(annotation)));
  }

  private final class Rule {
    final TypeElement rule; final Scenario scenario; final CompilationUnitTree unit; final CharSequence src;
    final Map<Element, TypeMirror> bindings = new LinkedHashMap<>();
    final Map<String, String> fields = new LinkedHashMap<>(); // Declaration by name.
    final Set<String> placeholderMethods = new LinkedHashSet<>();
    final DefaultInputs defaults = new DefaultInputs(elements, types);

    Rule(TypeElement rule, Scenario scenario) {
      this.rule = rule; this.scenario = scenario;
      TreePath path = trees.getPath(rule);
      if (path == null) { throw new Unsupported("no source code for " + rule); }
      unit = path.getCompilationUnit();
      try { src = unit.getSourceFile().getCharContent(true); } catch (IOException e) { throw new java.io.UncheckedIOException(e); }
      rule.getTypeParameters().forEach(this::bind);
    }

    void bind(TypeParameterElement p) { bindings.put(p, defaults.bind(p, bindings)); }

    Benchmark generate() {
      StringBuilder methods = new StringBuilder();
      for (String kind : List.of("BeforeTemplate", "AfterTemplate")) {
        for (ExecutableElement m : templates(rule, kind).toList()) {
          m.getTypeParameters().forEach(this::bind);
          List<int[]> alternatives = new ArrayList<>(List.of(new int[0]));
          for (int i = 0; i < alternatives.size() && i < 20; i++) {
            Template t = new Template(m, alternatives.get(i));
            String body = t.body();
            if (scenario != null && !(scenario.before + scenario.after).isEmpty()) { body = "{\n" + scenario.before + body + scenario.after + "}"; }
            if (i == 0) { alternatives = t.allAlternatives(); }
            methods.append("  @Benchmark public ").append(scenario != null && !scenario.after.isEmpty() ? "Object" : t.returnType()).append(" ").append(name(m, alternatives.size() > 1 ? "_" + i : "")).append("() throws Throwable ").append(body).append("\n");
          }
        }
      }
      String name = rule.getEnclosingElement().getSimpleName() + "_" + rule.getSimpleName() + (scenario == null ? "" : "_" + scenario.name) + "_Benchmark";
      String pkg = elements.getPackageOf(rule).getQualifiedName().toString();
      String imports = unit.getImports().stream().map(Object::toString).map(String::strip).collect(Collectors.joining("\n"));
      if (scenario != null) { imports = Stream.concat(imports.lines(), scenario.imports.lines()).distinct().collect(Collectors.joining("\n")); }
      return new Benchmark(pkg, name, """
          package %s;

          %s
          import org.openjdk.jmh.annotations.*;

          @State(Scope.Benchmark)
          @BenchmarkMode(Mode.AverageTime)
          @OutputTimeUnit(java.util.concurrent.TimeUnit.NANOSECONDS)
          @SuppressWarnings({"unchecked", "rawtypes"})
          public class %s%s {
          %s
          %s
          %s}
          """.formatted(pkg, imports, name, scenario == null ? "" : " extends " + scenario.superclass,
              defaults.usesSize ? "  @Param({\"10\", \"1000\"}) public int defaultSize;" : "",
              setup() + String.join("\n", placeholderMethods), methods));
    }

    /** Parameters of different templates that share a name share a value. */
    final List<String> parameters = new ArrayList<>();
    int index(String name) { if (!parameters.contains(name)) { parameters.add(name); } return parameters.indexOf(name); }

    final Set<String> names = new HashSet<>();
    /** Templates may be overloaded; benchmarks may not. */
    String name(ExecutableElement m, String suffix) {
      String name = m.getSimpleName() + suffix;
      for (int i = 2; !names.add(name); i++) { name = m.getSimpleName() + "_overload" + i + suffix; }
      return name;
    }

    String setup() {
      defaults.sources.forEach((declaration, name) -> fields.put(name, declaration.formatted(name)));
      if (fields.isEmpty()) { return ""; }
      return fields.values().stream().map(f -> "  " + f.substring(0, f.indexOf(" = ")) + ";\n").collect(Collectors.joining()) + "\n  @Setup public void setUp() {\n" + fields.values().stream().map(f -> "    this." + f.substring(f.substring(0, f.indexOf(" = ")).lastIndexOf(' ') + 1) + ";\n").collect(Collectors.joining()) + "  }\n";
    }

    /** One template, with a choice of alternative for each `Refaster.anyOf`. */
    private final class Template {
      final ExecutableElement method; final MethodTree tree; final int[] choice; final List<Integer> sizes = new ArrayList<>();
      final Map<String, String> params = new HashMap<>();

      Template(ExecutableElement method, int[] choice) {
        this.method = method; this.choice = choice; this.tree = trees.getTree(method);
        for (VariableElement p : method.getParameters()) {
          String n = p.getSimpleName().toString();
          params.put(n, argument(n, defaults.substitute(p.asType(), bindings)));
        }
      }

      String argument(String name, TypeMirror type) {
        if (scenario != null) {
          List<String> names = scenario.template.getParameters().stream().map(p -> p.getSimpleName().toString()).toList();
          if (names.contains(name)) { String a = scenario.args.get(names.indexOf(name)); return a.contains("->") || a.contains("::") ? "((" + scenarioTypes(name) + ") " + a + ")" : a.matches("[\\w.]+") ? a : "(" + a + ")"; }
        }
        DefaultInputs.Input input = defaults.input(type, index(name));
        if (input.fresh()) { return input.expression(); }
        String declaration = defaults.render(type) + " %s = " + input.expression();
        String field = name;
        while (fields.containsKey(field) && !fields.get(field).equals(declaration.formatted(field))) { field += "_"; }
        fields.put(field, declaration.formatted(field));
        return field;
      }
      String scenarioTypes(String name) { return replaceNames(((VariableTree) tree.getParameters().stream().filter(p -> p.getName().contentEquals(name)).findFirst().orElseThrow()).getType(), false); }

      List<int[]> allAlternatives() {
        List<int[]> r = new ArrayList<>(List.of(new int[0]));
        for (int n : sizes) { r = r.stream().flatMap(a -> IntStream.range(0, n).mapToObj(i -> { int[] b = Arrays.copyOf(a, a.length + 1); b[a.length] = i; return b; })).collect(Collectors.toCollection(ArrayList::new)); }
        return r;
      }

      String returnType() { TypeMirror r = method.getReturnType(); return r.getKind() == TypeKind.VOID || r.getKind().isPrimitive() ? r.getKind().name().toLowerCase(Locale.ROOT) : "Object"; }
      String body() { return replaceNames(tree.getBody(), true).replace("\n  ", "\n"); }

      long start(Tree t) { return trees.getSourcePositions().getStartPosition(unit, t); }
      long end(Tree t) { return trees.getSourcePositions().getEndPosition(unit, t); }

      /** The source code of `t`, with parameters, type variables, placeholders and `Refaster` calls replaced. */
      String replaceNames(Tree t, boolean top) {
        NavigableMap<Long, Map.Entry<Long, String>> edits = new TreeMap<>();
        new TreeScanner<Void, Void>() {
          void edit(Tree from, String to) { edits.put(start(from), Map.entry(end(from), to)); }
          @Override public Void scan(Tree x, Void v) { return x == t || x == null || !(rewrite(x) instanceof String s) ? super.scan(x, v) : editAndStop(x, s); }
          Void editAndStop(Tree x, String s) { edit(x, s); return null; }
          String rewrite(Tree x) {
            return switch (x) {
              case IdentifierTree i -> name(i.getName().toString());
              case MethodInvocationTree m -> call(m);
              case LambdaExpressionTree l -> { lambdas++; yield null; }
              case ReturnTree r when returnType().equals("Object") && lambdas == 0 -> "{ " + (r.getExpression() instanceof LambdaExpressionTree || r.getExpression() instanceof MemberReferenceTree ? defaults.render(defaults.substitute(method.getReturnType(), bindings)) : "var") + " result = " + replaceNames(r.getExpression(), false) + "; return bench.Results.consume(" + "result); }";
              default -> null;
            };
          }
          int lambdas;
          @Override public Void visitLambdaExpression(LambdaExpressionTree l, Void v) { super.visitLambdaExpression(l, v); lambdas--; return null; }
          @Override public Void visitNewClass(NewClassTree n, Void v) { if (n.getClassBody() != null) { throw new Unsupported("anonymous class"); } return super.visitNewClass(n, v); }
        }.scan(t, null);
        if (t instanceof IdentifierTree i && name(i.getName().toString()) instanceof String s) { return s; }
        if (t instanceof MethodInvocationTree m && call(m) instanceof String s) { return s; }
        StringBuilder r = new StringBuilder(); long at = start(t);
        for (var e : edits.entrySet()) { r.append(src, (int) at, e.getKey().intValue()).append(e.getValue().getValue()); at = e.getValue().getKey(); }
        return r.append(src, (int) at, (int) end(t)).toString();
      }

      String name(String n) {
        if (params.containsKey(n)) { return params.get(n); }
        if (scenario != null && scenario.typeArgs.containsKey(n)) { return scenario.typeArgs.get(n); }
        return bindings.entrySet().stream().filter(e -> e.getKey().getSimpleName().contentEquals(n)).map(e -> defaults.render(e.getValue())).findFirst().orElse(null);
      }

      final Map<Tree, Integer> chosen = new IdentityHashMap<>();
      String call(MethodInvocationTree m) {
        List<String> args = null;
        if (m.getMethodSelect() instanceof MemberSelectTree s && s.getExpression().toString().equals("Refaster")) {
          Function<Integer, String> arg = i -> replaceNames(m.getArguments().get(i), false);
          String type = m.getTypeArguments().isEmpty() ? null : replaceNames(m.getTypeArguments().get(0), false);
          return switch (s.getIdentifier().toString()) {
            case "anyOf" -> { int k = chosen.computeIfAbsent(m, x -> { sizes.add(m.getArguments().size()); return sizes.size() - 1; }); yield "(" + arg.apply(k < choice.length ? choice[k] : 0) + ")"; }
            case "asVarargs" -> arg.apply(0);
            case "emitCommentBefore" -> arg.apply(1);
            case "clazz" -> type.replaceAll("<.*>", "") + ".class";
            case "isInstance" -> "(" + arg.apply(0) + " instanceof " + type + ")";
            default -> throw new Unsupported("Refaster." + s.getIdentifier());
          };
        }
        if (m.getMethodSelect() instanceof IdentifierTree i) {
          for (ExecutableElement p : templates(rule, "Placeholder").toList()) {
            if (p.getSimpleName().contentEquals(i.getName())) { placeholder(p); }
          }
        }
        return null;
      }

      void placeholder(ExecutableElement p) {
        String name = p.getSimpleName().toString();
        if (scenario != null && scenario.placeholders.containsKey(name)) { placeholderMethods.add(scenario.placeholders.get(name)); return; }
        TypeMirror result = defaults.substitute(p.getReturnType(), bindings);
        List<String> ps = p.getParameters().stream().map(v -> defaults.render(defaults.substitute(v.asType(), bindings)) + " " + v.getSimpleName()).toList();
        String value = p.getParameters().stream().filter(v -> types.isAssignable(defaults.substitute(v.asType(), bindings), result)).map(v -> v.getSimpleName().toString()).findFirst().orElseGet(() -> defaults.expression(result, "0"));
        placeholderMethods.add("  private " + defaults.render(result) + " " + name + "(" + String.join(", ", ps) + ") { " + (result.getKind() == TypeKind.VOID ? "" : "return " + value + "; ") + "}\n");
      }
    }
  }
}
