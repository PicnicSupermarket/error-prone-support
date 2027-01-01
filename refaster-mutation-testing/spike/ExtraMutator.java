import com.google.common.collect.*;
import com.google.errorprone.CodeTransformer;
import com.google.errorprone.matchers.Description;
import com.sun.source.tree.*;
import com.sun.tools.javac.api.*;
import com.sun.tools.javac.code.*;
import com.sun.tools.javac.tree.*;
import com.sun.tools.javac.tree.JCTree.*;
import com.sun.source.util.Trees;
import java.io.*;
import java.net.URI;
import java.nio.file.*;
import java.util.*;
import java.util.stream.*;
import javax.tools.*;

/** EXPERIMENT. Mutates types in Refaster rules at the source level. Usage: ExtraMutator <rules src dir> <test resources dir> <out.tsv> [name regex]. */
public final class ExtraMutator {
  record Edit(int start, int end, String by) {}
  record M(String op, JCTree at, String detail, List<Edit> edits) {}

  /** Refaster's direct subtypes that matter in this code base. */
  static final ImmutableListMultimap<String, String> SUBTYPES = ImmutableListMultimap.<String, String>builder()
      .put("java.lang.Iterable", "java.util.Collection")
      .putAll("java.util.Collection", "java.util.List", "java.util.Set", "com.google.common.collect.ImmutableCollection")
      .put("java.util.List", "com.google.common.collect.ImmutableList")
      .putAll("java.util.Set", "java.util.SortedSet", "com.google.common.collect.ImmutableSet")
      .put("java.util.SortedSet", "java.util.NavigableSet")
      .putAll("java.util.Map", "java.util.SortedMap", "com.google.common.collect.ImmutableMap")
      .putAll("com.google.common.collect.Multimap", "com.google.common.collect.ListMultimap", "com.google.common.collect.SetMultimap", "com.google.common.collect.ImmutableMultimap")
      .put("java.lang.CharSequence", "java.lang.String").put("java.lang.Object", "java.lang.String")
      .put("java.lang.Throwable", "java.lang.Exception").put("java.lang.Exception", "java.lang.RuntimeException")
      .build();

  static RefasterMutator.Unit compile(String name, String text) throws Exception {
    var errors = new ArrayList<String>();
    var fm = FM;
    var file = new SimpleJavaFileObject(URI.create("string:///" + name + ".java"), JavaFileObject.Kind.SOURCE) {
      @Override public CharSequence getCharContent(boolean i) { return text; }
    };
    var task = (BasicJavacTask) JavacTool.create().getTask(null, fm,
        d -> { if (d.getKind() == Diagnostic.Kind.ERROR) errors.add(d.getMessage(null).replaceAll("\\s+", " ")); },
        List.of("-proc:none", "-parameters", "-classpath", System.getProperty("java.class.path"),
            "--add-exports=jdk.compiler/com.sun.tools.javac.tree=ALL-UNNAMED",
            "--add-exports=jdk.compiler/com.sun.tools.javac.code=ALL-UNNAMED",
            "--add-exports=jdk.compiler/com.sun.tools.javac.util=ALL-UNNAMED"),
        null, List.of(file));
    var tree = Iterables.getOnlyElement(task.parse());
    task.analyze();
    if (!errors.isEmpty()) throw new IllegalStateException(errors.get(0));
    return new RefasterMutator.Unit(task.getContext(), tree, Trees.instance(task).getSourcePositions(), text);
  }
  static final StandardJavaFileManager FM = ToolProvider.getSystemJavaCompiler().getStandardFileManager(null, null, null);

  public static void main(String[] a) throws Exception {
    RefasterMutator.applyMatches = Class.forName("tech.picnic.errorprone.refaster.runner.Refaster")
        .getDeclaredMethod("applyMatches", Iterable.class, com.google.errorprone.fixes.ErrorProneEndPosTable.class, com.google.errorprone.VisitorState.class);
    RefasterMutator.applyMatches.setAccessible(true);
    try (var out = new PrintWriter(Files.newBufferedWriter(Path.of(a[2]))); var s = Files.list(Path.of(a[0]))) {
      for (Path f : s.filter(p -> p.toString().endsWith("Rules.java")).filter(p -> a.length < 4 || p.getFileName().toString().matches(a[3])).sorted().toList()) {
        long t = System.nanoTime();
        int n;
        try { n = run(f, Path.of(a[1]), out); } catch (Throwable e) { System.out.println("FAILED " + f.getFileName() + " " + e); continue; }
        out.flush();
        System.out.println(f.getFileName() + " " + n + " mutants " + (System.nanoTime() - t) / 1000000 + " ms");
      }
    }
  }

  static int run(Path file, Path tests, PrintWriter out) throws Exception {
    String coll = file.getFileName().toString().replace(".java", "");
    var rules = compile(coll, Files.readString(file));
    var in = compile(coll + "TestInput", Files.readString(tests.resolve(coll + "TestInput.java")));
    var classes = new LinkedHashMap<String, JCClassDecl>();
    var base = new LinkedHashMap<String, List<Description>>();
    for (var d : ((JCClassDecl) rules.tree().getTypeDecls().get(0)).defs) {
      if (!(d instanceof JCClassDecl c)) continue;
      var ts = RefasterMutator.extract(c, rules.context());
      if (ts.isEmpty()) continue;
      String n = c.getSimpleName().toString();
      classes.put(n, c);
      base.put(n, RefasterMutator.matches(n, ts, in));
    }
    var expected = RefasterMutator.observe(Iterables.concat(base.values()), in);
    int n = 0;
    for (var e : classes.entrySet()) {
      var others = classes.values().stream().filter(c -> c != e.getValue()).map(c -> edit(rules, c, "")).toList();
      for (M m : mutants(e.getValue(), rules)) {
        n++;
        String status, detail = "";
        try {
          var unit = compile(coll, apply(rules.src(), Stream.concat(others.stream(), m.edits.stream()).toList()));
          JCClassDecl c = (JCClassDecl) ((JCClassDecl) unit.tree().getTypeDecls().get(0)).defs.stream()
              .filter(x -> x instanceof JCClassDecl y && y.name.contentEquals(e.getKey())).findFirst().get();
          var all = new LinkedHashMap<>(base);
          all.put(e.getKey(), RefasterMutator.matches(e.getKey(), RefasterMutator.extract(c, unit.context()), in));
          var actual = RefasterMutator.observe(Iterables.concat(all.values()), in);
          int less = Multisets.difference(expected, actual).size(), more = Multisets.difference(actual, expected).size();
          status = less == 0 && more == 0 ? (sizes(all.get(e.getKey())) == sizes(base.get(e.getKey())) ? "SURVIVED" : "SURVIVED_OVERLAP") : "KILLED-" + less + "+" + more;
        } catch (Throwable x) {
          status = x instanceof IllegalStateException ? "UNCOMPILABLE" : "INVALID";
          detail = String.valueOf(x.getMessage()).replaceAll("\\s+", " ");
          if (detail.length() > 160) detail = detail.substring(0, 160);
        }
        out.println(String.join("\t", coll, e.getKey(), m.op, "" + rules.tree().getLineMap().getLineNumber(TreeInfo.getStartPos(m.at)), status, m.detail, detail));
      }
    }
    return n;
  }
  static int sizes(List<Description> l) { return l.size(); }

  static Edit edit(RefasterMutator.Unit u, Tree t, String by) {
    return new Edit((int) u.pos().getStartPosition(u.tree(), t), (int) u.pos().getEndPosition(u.tree(), t), by);
  }
  static String apply(String src, List<Edit> edits) {
    var es = new ArrayList<>(edits);
    es.sort(Comparator.comparingInt((Edit x) -> x.start).reversed());
    String r = src;
    for (var e : es) r = r.substring(0, e.start) + e.by + r.substring(e.end);
    return r;
  }

  static List<M> mutants(JCClassDecl c, RefasterMutator.Unit u) {
    var r = new ArrayList<M>();
    var types = Types.instance(u.context());
    var syms = Symtab.instance(u.context());
    var methods = c.defs.stream().filter(JCMethodDecl.class::isInstance).map(JCMethodDecl.class::cast).toList();
    var before = methods.stream().filter(m -> RefasterMutator.has(m.sym, "BeforeTemplate")).toList();
    var after = methods.stream().filter(m -> RefasterMutator.has(m.sym, "AfterTemplate")).toList();

    for (var m : before) {
      Type t = m.restype.type;
      if (!t.hasTag(TypeTag.VOID)) {
        for (var v : c.typarams) if (types.isSubtype(v.type, t) && !types.isSameType(v.type, t)) r.add(new M("RETURN_NARROW", m, t + " -> " + v.name, List.of(edit(u, m.restype, v.name + ""))));
        for (String s : SUBTYPES.get(types.erasure(t).tsym.getQualifiedName().toString())) {
          String args = t.getTypeArguments().isEmpty() || s.equals("java.lang.String") ? "" : "<" + t.getTypeArguments().stream().map(Type::toString).collect(Collectors.joining(",")) + ">";
          r.add(new M("RETURN_NARROW", m, t + " -> " + s + args, List.of(edit(u, m.restype, s + args))));
        }
      }
      var anyOfs = new ArrayList<JCMethodInvocation>();
      new TreeScanner() {
        @Override public void visitApply(JCMethodInvocation i) {
          if (i.meth.toString().endsWith("Refaster.anyOf")) anyOfs.add(i); else super.visitApply(i);
        }
      }.scan(m.body);
      var picks = new ArrayList<Map<JCMethodInvocation, JCExpression>>();
      if (anyOfs.isEmpty()) picks.add(Map.of());
      for (var x : anyOfs) for (var arg : x.args) {
        var pick = new HashMap<JCMethodInvocation, JCExpression>();
        for (var y : anyOfs) pick.put(y, y == x ? arg : y.args.head);
        picks.add(pick);
      }
      for (var pick : picks) for (var p : m.params) {
        if (RefasterMutator.has(p.sym, "Repeated")) continue;
        var uses = new ArrayList<JCIdent>();
        new TreeScanner() {
          @Override public void visitApply(JCMethodInvocation i) { if (pick.containsKey(i)) scan(pick.get(i)); else super.visitApply(i); }
          @Override public void visitIdent(JCIdent i) { if (i.sym == p.sym) uses.add(i); }
        }.scan(m.body);
        for (int k = 1; k < uses.size(); k++) {
          var use = edit(u, uses.get(k), p.name + "__2");
          var es = new ArrayList<Edit>();
          boolean[] inside = {false};
          pick.forEach((call, arg) -> {
            var whole = edit(u, call, ""); var part = edit(u, arg, "");
            String txt = u.src().substring(part.start, part.end);
            if (use.start >= part.start && use.end <= part.end) { inside[0] = true; txt = txt.substring(0, use.start - part.start) + use.by + txt.substring(use.end - part.start); }
            es.add(new Edit(whole.start, whole.end, txt));
          });
          if (!inside[0]) es.add(use);
          var pe = edit(u, p, "");
          es.add(new Edit(pe.end, pe.end, ", " + u.src().substring(pe.start, pe.end).replaceAll("\\b" + p.name + "$", p.name + "__2")));
          var nameEdit = new Edit(m.pos, m.pos + m.name.length(), m.name + "__2"); es.add(nameEdit);
          var me = edit(u, m, "");
          String copy = apply(u.src(), es);
          int delta = copy.length() - u.src().length();
          copy = copy.substring(me.start, me.end + delta);
          r.add(new M("SPLIT_PARAM", uses.get(k), p.name + " use " + k, List.of(new Edit(me.end, me.end, "\n" + copy))));
        }
      }
    }
    return r;
  }

  static List<String> supers(Type t, Types types, Symtab syms) {
    if (t.isPrimitive() || types.isSameType(t, syms.objectType)) return List.of();
    if (t.hasTag(TypeTag.TYPEVAR) || t.hasTag(TypeTag.ARRAY)) return List.of("Object");
    var r = new LinkedHashSet<String>();
    for (Type s : types.directSupertypes(t)) r.add(types.isSameType(s, syms.objectType) ? "Object" : s.stripMetadata().toString());
    if (r.isEmpty()) r.add("Object");
    return List.copyOf(r);
  }
}
