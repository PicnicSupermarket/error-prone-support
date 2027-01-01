import com.sun.source.tree.*;
import com.sun.source.util.*;
import java.nio.file.*;
import java.util.*;
import java.util.stream.*;
import javax.tools.*;
/** Copies rule sources, with `Refaster.anyOf(a, b)` replaced by a lazy `switch`; and extracts per-rule facts. */
public class Desugar {
  static String src; static SourcePositions sp; static CompilationUnitTree cu;
  static long s(Tree t) { return sp.getStartPosition(cu, t); } static long e(Tree t) { return sp.getEndPosition(cu, t); }
  static Set<Tree> stmts = new HashSet<>();
  static boolean isAnyOf(Tree t) { return t instanceof MethodInvocationTree m && m.getMethodSelect() instanceof MemberSelectTree x && x.toString().replaceAll("<.*>", "").equals("Refaster.anyOf"); }
  static String text(Tree t) { return text(t, s(t), e(t)); }
  static String text(Tree t, long from, long to) {
    List<MethodInvocationTree> top = new ArrayList<>();
    new TreeScanner<Void, Void>() { @Override public Void visitExpressionStatement(ExpressionStatementTree x, Void v) { if (isAnyOf(x.getExpression())) stmts.add(x.getExpression()); return super.visitExpressionStatement(x, v); }
      @Override public Void visitMethodInvocation(MethodInvocationTree m, Void v) { if (isAnyOf(m)) { top.add(m); return null; } return super.visitMethodInvocation(m, v); } }.scan(t, null);
    StringBuilder b = new StringBuilder(); long p = from; top.sort(Comparator.comparingLong(Desugar::s));
    for (MethodInvocationTree m : top) {
      b.append(src, (int) p, (int) s(m)); if (stmts.contains(m)) b.append("var ignored = "); var a = m.getArguments();
      if (a.size() == 1) b.append("(").append(text(a.get(0))).append(")");
      else { b.append("(switch (Refaster.pick(" + a.size() + ")) {"); for (int i = 0; i < a.size(); i++) b.append(i == a.size() - 1 ? " default" : " case " + i).append(" -> ").append(text(a.get(i))).append(";"); b.append(" })"); }
      p = e(m);
    }
    return b.append(src, (int) p, (int) to).toString();
  }
  public static void main(String[] a) throws Exception {
    JavaCompiler jc = ToolProvider.getSystemJavaCompiler(); Path out = Path.of(a[1]); Files.createDirectories(out); List<String> facts = new ArrayList<>();
    List<Path> ps; try (var x = Files.list(Path.of(a[0]))) { ps = x.filter(p -> p.toString().endsWith("Rules.java")).sorted().toList(); }
    for (Path p : ps) {
      src = Files.readString(p); JavacTask t = (JavacTask) jc.getTask(null, null, null, List.of("-proc:none"), null, jc.getStandardFileManager(null, null, null).getJavaFileObjects(p));
      cu = t.parse().iterator().next(); sp = Trees.instance(t).getSourcePositions();
      Files.writeString(out.resolve(p.getFileName()), text(cu, 0, src.length()));
      new TreeScanner<Void, String>() {
        @Override public Void visitClass(ClassTree c, String outer) {
          String n = outer == null ? c.getSimpleName().toString() : outer + "$" + c.getSimpleName();
          if (outer != null && c.getMembers().stream().anyMatch(m -> m.toString().contains("@BeforeTemplate"))) {
            Map<String, String> afterUse = new TreeMap<>(); Set<String> evalDiff = new TreeSet<>(), matches = new TreeSet<>(); 
            for (Tree m : c.getMembers()) if (m instanceof MethodTree mt && mt.toString().contains("@AfterTemplate")) afterUse = uses(mt);
            for (Tree m : c.getMembers()) if (m instanceof MethodTree mt && mt.toString().contains("@BeforeTemplate")) {
              var u = uses(mt); 
              for (VariableTree v : mt.getParameters()) { String mods = v.getModifiers().toString(); if (mods.contains("Matches(")) matches.add(mods.replaceAll("[\\s()]", "").replaceAll("value=", "")); }
              for (var e : u.entrySet()) { String q = afterUse.getOrDefault(e.getKey(), "0"); if (!Arrays.asList(e.getValue().split("/")).contains(q) || e.getValue().contains("/")) evalDiff.add(e.getValue() + "->" + q); }
            }
            facts.add(n + "\t" + evalDiff + "\t" + matches);
          }
          for (Tree m : c.getMembers()) if (m instanceof ClassTree) scan(m, n);
          return null; }
      }.scan(cu, null);
    }
    Files.write(Path.of(a[2]), facts);
  }
  /** Per parameter: how often it's referenced on a path, `?` if lazily or conditionally; alternatives separated by `/`. */
  static Map<String, String> uses(MethodTree m) {
    Map<String, String> r = new TreeMap<>();
    for (VariableTree v : m.getParameters()) { String n = v.getName().toString();
      Set<String> alts = count(m.getBody(), n, false); r.put(n, String.join("/", new TreeSet<>(alts))); }
    return r;
  }
  static Set<String> count(Tree t, String n, boolean lazy) {
    // Cartesian sum over children.
    class Sc extends TreeScanner<Void, Boolean> { Set<List<Integer>> acc = new HashSet<>(Set.of(List.of(0, 0)));
      void add(Set<List<Integer>> o) { Set<List<Integer>> z = new HashSet<>(); for (var x : acc) for (var y : o) z.add(List.of(x.get(0) + y.get(0), x.get(1) + y.get(1))); acc = z; }
      Set<List<Integer>> sub(Tree x, boolean l) { Sc q = new Sc(); q.scan(x, l); return q.acc; }
      @Override public Void visitIdentifier(IdentifierTree i, Boolean l) { if (i.getName().contentEquals(n)) add(Set.of(l ? List.of(0, 1) : List.of(1, 0))); return null; }
      @Override public Void visitLambdaExpression(LambdaExpressionTree x, Boolean l) { add(sub(x.getBody(), true)); return null; }
      @Override public Void visitConditionalExpression(ConditionalExpressionTree x, Boolean l) { scan(x.getCondition(), l); scan(x.getTrueExpression(), true); scan(x.getFalseExpression(), true); return null; }
      @Override public Void visitIf(IfTree x, Boolean l) { scan(x.getCondition(), l); scan(x.getThenStatement(), true); if (x.getElseStatement() != null) scan(x.getElseStatement(), true); return null; }
      @Override public Void visitForLoop(ForLoopTree x, Boolean l) { return super.visitForLoop(x, true); }
      @Override public Void visitWhileLoop(WhileLoopTree x, Boolean l) { return super.visitWhileLoop(x, true); }
      @Override public Void visitBinary(BinaryTree x, Boolean l) { scan(x.getLeftOperand(), l); scan(x.getRightOperand(), l || x.getKind() == Tree.Kind.CONDITIONAL_AND || x.getKind() == Tree.Kind.CONDITIONAL_OR); return null; }
      @Override public Void visitEnhancedForLoop(EnhancedForLoopTree x, Boolean l) { scan(x.getExpression(), l); scan(x.getStatement(), true); return null; }
      @Override public Void visitMethodInvocation(MethodInvocationTree x, Boolean l) { if (!isAnyOf(x)) return super.visitMethodInvocation(x, l); Set<List<Integer>> u = new HashSet<>(); for (Tree y : x.getArguments()) u.addAll(sub(y, l)); add(u); return null; }
    }
    Sc s = new Sc(); s.scan(t, lazy); return s.acc.stream().map(x -> x.get(0) + (x.get(1) > 0 ? "+" + x.get(1) + "?" : "")).collect(Collectors.toSet());
  }
}
