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

/** EXPERIMENT. Mutates types in Refaster rules at the source level. Usage: TypeMutator <rules src dir> <test resources dir> <out.tsv> [name regex]. */
public final class TypeMutator {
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
        try { n = run(f, Path.of(a[1]), out); } catch (Exception e) { System.out.println("FAILED " + f.getFileName() + " " + e); continue; }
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
        } catch (Exception x) {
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
    var seen = new HashSet<String>();
    for (var m : before) {
      for (var p : m.params) {
        Type t = p.sym.type;
        for (String s : supers(t, types, syms)) {
          String d = p.name + ": " + t + " -> " + s;
          r.add(new M("WIDEN_ONE", p, d, List.of(edit(u, p.vartype, s))));
          if (seen.add(d)) {
            var all = methods.stream().flatMap(x -> x.params.stream()).filter(q -> q.name.equals(p.name) && q.sym.type.toString().equals(t.toString())).toList();
            if (all.size() > 1) r.add(new M("WIDEN_ALL", p, d, all.stream().map(q -> edit(u, q.vartype, s)).toList()));
          }
        }
        for (String s : SUBTYPES.get(types.erasure(t).tsym.getQualifiedName().toString())) {
          String args = t.getTypeArguments().isEmpty() || s.equals("java.lang.String") ? "" : "<" + t.getTypeArguments().stream().map(Type::toString).collect(Collectors.joining(",")) + ">";
          r.add(new M("NARROW", p, p.name + ": " + t + " -> " + s + args, List.of(edit(u, p.vartype, s + args))));
        }
        if (t.isPrimitive()) r.add(new M("BOX", p, p.name + ": " + t, List.of(edit(u, p.vartype, types.boxedClass(t).type.toString()))));
        else if (types.unboxedType(t).isPrimitive()) r.add(new M("UNBOX", p, p.name + ": " + t, List.of(edit(u, p.vartype, types.unboxedType(t).toString()))));
        if (t.isPrimitive()) for (var w : List.of(syms.intType, syms.longType, syms.doubleType)) {
          if (!types.isSameType(t, w) && types.isSubtype(t, w)) r.add(new M("WIDEN_PRIMITIVE", p, p.name + ": " + t + " -> " + w, List.of(edit(u, p.vartype, "" + w))));
          if (!types.isSameType(t, w) && types.isSubtype(w, t)) r.add(new M("NARROW_PRIMITIVE", p, p.name + ": " + t + " -> " + w, List.of(edit(u, p.vartype, "" + w))));
        }
      }
    }
    for (var m : methods) {
      if (!before.contains(m) && !after.contains(m) || m.restype.type.hasTag(TypeTag.VOID)) continue;
      String pre = after.contains(m) ? "AFTER_" : "";
      Type t = m.restype.type;
      for (String s : supers(t, types, syms)) r.add(new M(pre + "RETURN_SUPER", m, t + " -> " + s, List.of(edit(u, m.restype, s))));
      if (!types.isSameType(t, syms.objectType)) r.add(new M(pre + "RETURN_OBJECT", m, t + "", List.of(edit(u, m.restype, "Object"))));
      if (!t.getTypeArguments().isEmpty()) {
        r.add(new M(pre + "RETURN_RAW", m, t + "", List.of(edit(u, m.restype, types.erasure(t).toString()))));
        r.add(new M(pre + "RETURN_WILDCARD", m, t + "", List.of(edit(u, m.restype, types.erasure(t) + "<" + t.getTypeArguments().stream().map(x -> "?").collect(Collectors.joining(",")) + ">"))));
      }
      if (t.isPrimitive()) r.add(new M(pre + "RETURN_BOX", m, t + "", List.of(edit(u, m.restype, types.boxedClass(t).type.toString()))));
      else if (types.unboxedType(t).isPrimitive()) r.add(new M(pre + "RETURN_UNBOX", m, t + "", List.of(edit(u, m.restype, types.unboxedType(t).toString()))));
    }
    for (var t : c.typarams) {
      if (t.bounds.isEmpty()) continue;
      r.add(new M("BOUND_DROP", t, t + "", List.of(edit(u, t, t.name + ""))));
      if (t.bounds.size() == 1) for (String s : supers(t.bounds.head.type, types, syms)) if (!s.equals("Object")) r.add(new M("BOUND_WIDEN", t, t + " -> " + s, List.of(edit(u, t, t.name + " extends " + s))));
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
