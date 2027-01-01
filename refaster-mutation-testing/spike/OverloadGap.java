import com.sun.source.tree.*;
import com.sun.source.util.*;
import com.sun.tools.javac.api.*;
import com.sun.tools.javac.code.*;
import com.sun.tools.javac.code.Symbol.*;
import com.sun.tools.javac.tree.*;
import com.sun.tools.javac.tree.JCTree.*;
import java.nio.file.*;
import java.util.*;
import javax.tools.*;

/** Reports calls in `@BeforeTemplate`s for which a more specific overload exists that callers with a narrower argument type resolve to. */
public class OverloadGap {
  public static void main(String[] a) throws Exception {
    var tool = ToolProvider.getSystemJavaCompiler();
    var fm = tool.getStandardFileManager(null, null, null);
    List<Path> files = new ArrayList<>();
    try (var s = Files.list(Path.of(a[0]))) { s.filter(p -> p.toString().endsWith("Rules.java")).sorted().forEach(files::add); }
    JavacTaskImpl task = (JavacTaskImpl) tool.getTask(null, fm, d -> { if (d.getKind() == Diagnostic.Kind.ERROR) System.err.println(d); },
        List.of("-proc:none", "-cp", System.getProperty("java.class.path"), "--add-exports=jdk.compiler/com.sun.tools.javac.tree=ALL-UNNAMED","--add-exports=jdk.compiler/com.sun.tools.javac.util=ALL-UNNAMED","--add-exports=jdk.compiler/com.sun.tools.javac.code=ALL-UNNAMED"), null, fm.getJavaFileObjectsFromPaths(files));
    var units = task.parse(); task.analyze();
    Types types = Types.instance(task.getContext());
    for (var u : units) new TreePathScanner<Void, Void>() {
      String rule = ""; boolean before;
      @Override public Void visitClass(ClassTree t, Void v) { rule = t.getSimpleName().toString(); return super.visitClass(t, v); }
      @Override public Void visitMethod(MethodTree t, Void v) {
        before = t.getModifiers().getAnnotations().stream().anyMatch(x -> x.getAnnotationType().toString().equals("BeforeTemplate"));
        return super.visitMethod(t, v);
      }
      @Override public Void visitMethodInvocation(MethodInvocationTree t, Void v) {
        check((JCTree) t, (MethodSymbol) TreeInfo.symbol(((JCMethodInvocation) t).meth), ((JCMethodInvocation) t).args); return super.visitMethodInvocation(t, v);
      }
      @Override public Void visitNewClass(NewClassTree t, Void v) {
        check((JCTree) t, (MethodSymbol) ((JCNewClass) t).constructor, ((JCNewClass) t).args); return super.visitNewClass(t, v);
      }
      void check(JCTree t, MethodSymbol m, com.sun.tools.javac.util.List<JCExpression> args) {
        if (!before || m == null || m.owner.toString().endsWith("refaster.Refaster")) return;
        Type site = m.owner.type;
        Set<String> seen = new LinkedHashSet<>();
        for (Type c : types.closure(site)) for (Symbol o : c.tsym.members().getSymbolsByName(m.name)) {
          if (o == m || !(o instanceof MethodSymbol n) || n.isConstructor() && c.tsym != m.owner || (n.flags() & Flags.PUBLIC) == 0 || (n.flags() & Flags.SYNTHETIC) != 0) continue;
          var p = m.type.getParameterTypes(); var q = n.type.getParameterTypes();
          if (p.size() != q.size() || p.size() != args.size()) continue;
          boolean ok = true, strict = false; StringBuilder why = new StringBuilder();
          for (int i = 0; i < p.size(); i++) {
            Type x = types.erasure(p.get(i)), y = types.erasure(q.get(i)), g = types.erasure(args.get(i).type);
            if (types.isSameType(x, y)) continue;
            boolean narrower = types.isSubtype(y, x) && !x.isPrimitive() || y.isPrimitive() && types.isSubtype(types.boxedClass(y).type, x);
            boolean reachable = !types.isSubtype(g, y) && (y.isPrimitive() ? types.isSubtype(types.boxedClass(y).type, g) : types.isCastable(g, y)) && args.get(i) instanceof JCIdent id && id.sym.kind == Kinds.Kind.VAR;
            // Primitive template parameters: narrower primitives.
            if (x.isPrimitive() && y.isPrimitive()) { narrower = types.isSubtype(y, x); reachable = !types.isSubtype(g, y) && args.get(i) instanceof JCIdent id && id.sym.kind == Kinds.Kind.VAR; }
            if (!narrower || !reachable) { ok = false; break; }
            strict = true; why.append(' ').append(g.tsym.name).append("->").append(y);
          }
          if (ok && strict) seen.add(why.toString().trim());
        }
        if (!seen.isEmpty()) System.out.println(Path.of(u.getSourceFile().getName()).getFileName() + ":" + u.getLineMap().getLineNumber(t.pos) + "\t" + rule + "\t" + m.owner.name + "." + m + "\t" + seen);
      }
    }.scan(u, null);
  }
}
