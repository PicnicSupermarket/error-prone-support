import com.google.common.collect.*;
import com.google.errorprone.*;
import com.google.errorprone.fixes.*;
import com.google.errorprone.matchers.Description;
import com.google.errorprone.refaster.*;
import com.google.errorprone.util.*;
import com.sun.source.tree.*;
import com.sun.source.util.*;
import com.sun.tools.javac.api.*;
import com.sun.tools.javac.code.*;
import com.sun.tools.javac.code.Symbol.*;
import com.sun.tools.javac.tree.*;
import com.sun.tools.javac.tree.JCTree.*;
import com.sun.tools.javac.util.Context;
import java.io.*;
import java.lang.reflect.Method;
import java.nio.file.*;
import java.util.*;
import java.util.function.*;
import java.util.stream.*;
import javax.tools.*;

/** PROTOTYPE. Usage: RefasterMutator <rules src dir> <test resources dir> <out.csv> [name regex]. */
public final class RefasterMutator {
  record Unit(Context context, CompilationUnitTree tree, SourcePositions pos, String src) {}

  /** A mutation: {@code apply} changes the AST/symbols in place and returns an undo action. */
  record Mutant(String mutator, Tree at, String detail, Supplier<Runnable> apply, Supplier<Runnable> only, int keep) {}

  static final String PFX = "com.google.errorprone.refaster.annotation.";
  static Method applyMatches;
  static PrintWriter csv;

  public static void main(String[] a) throws Exception {
    applyMatches = Class.forName("tech.picnic.errorprone.refaster.runner.Refaster")
        .getDeclaredMethod("applyMatches", Iterable.class, ErrorProneEndPosTable.class, VisitorState.class);
    applyMatches.setAccessible(true);
    csv = new PrintWriter(Files.newBufferedWriter(Path.of(a[2])));
    csv.println("collection\trule\tmutator\tline\tstatus\tsolo\tmicros\tdetail\tedits");
    List<Path> files;
    try (var s = Files.list(Path.of(a[0]))) {
      files = s.filter(p -> p.toString().endsWith("Rules.java"))
          .filter(p -> a.length < 4 || p.getFileName().toString().matches(a[3])).sorted().toList();
    }
    long t0 = System.nanoTime();
    for (Path f : files) {
      try { run(f, Path.of(a[1])); }
      catch (Throwable t) { System.err.println("FAILED " + f.getFileName()); t.printStackTrace(); }
      csv.flush();
    }
    System.out.printf("total %.1f s%n", (System.nanoTime() - t0) / 1e9);
  }

  static Unit compile(Path file) throws IOException {
    var fm = ToolProvider.getSystemJavaCompiler().getStandardFileManager(null, null, null);
    var errors = new ArrayList<String>();
    var task = (BasicJavacTask) JavacTool.create().getTask(null, fm,
        d -> { if (d.getKind() == Diagnostic.Kind.ERROR) errors.add(d.toString()); },
        List.of("-proc:none", "-parameters", "-classpath", System.getProperty("java.class.path"),
            "--add-exports=jdk.compiler/com.sun.tools.javac.tree=ALL-UNNAMED",
            "--add-exports=jdk.compiler/com.sun.tools.javac.code=ALL-UNNAMED",
            "--add-exports=jdk.compiler/com.sun.tools.javac.util=ALL-UNNAMED"),
        null, fm.getJavaFileObjects(file));
    var tree = Iterables.getOnlyElement(task.parse());
    task.analyze();
    if (!errors.isEmpty()) throw new IllegalStateException(errors.size() + " errors, first: " + errors.get(0));
    return new Unit(task.getContext(), tree, Trees.instance(task).getSourcePositions(), Files.readString(file));
  }

  static List<CodeTransformer> extract(ClassTree c, Context ctx) {
    try {
      // The serialization round trip mirrors production, and detaches the rule from the context.
      var bytes = new ByteArrayOutputStream();
      try (var o = new ObjectOutputStream(bytes)) {
        o.writeObject(ImmutableList.copyOf(RefasterRuleBuilderScanner.extractRules(c, ctx)));
      }
      try (var i = new ObjectInputStream(new ByteArrayInputStream(bytes.toByteArray()))) {
        @SuppressWarnings("unchecked") var r = (List<CodeTransformer>) i.readObject();
        return r;
      }
    } catch (IOException | ClassNotFoundException e) { throw new IllegalStateException(e); }
  }

  static List<Description> matches(String rule, List<CodeTransformer> ts, Unit in) {
    var r = new ArrayList<Description>();
    for (var t : ts) {
      t.apply(new TreePath(in.tree), in.context, d -> r.add(Description
          .builder(d.position, rule, null, rule).overrideSeverity(BugPattern.SeverityLevel.ERROR).addAllFixes(d.fixes).build()));
    }
    return r;
  }

  /** What the test would observe: rule name, replacements and import changes, after overlap filtering. */
  static Multiset<String> observe(Iterable<Description> all, Unit in) throws Exception {
    var ends = ErrorProneEndPosTable.create(in.tree);
    var result = HashMultiset.<String>create();
    var state = VisitorState.createForCustomFindingCollection(in.context, d -> {
      for (Fix f : d.fixes) result.add(d.checkName + "|" + f.getReplacements(ends) + "|" + f.getImportsToAdd() + "|" + f.getImportsToRemove());
    }).withPath(new TreePath(in.tree));
    applyMatches.invoke(null, all, ends, state);
    return result;
  }

  static void run(Path file, Path tests) throws Exception {
    long t0 = System.nanoTime();
    String coll = file.getFileName().toString().replace(".java", "");
    Unit rules = compile(file), in = compile(tests.resolve(coll + "TestInput.java"));
    long t1 = System.nanoTime();
    var classes = new LinkedHashMap<String, JCClassDecl>();
    var base = new LinkedHashMap<String, List<Description>>();
    new com.sun.source.util.TreeScanner<Void, Void>() {
      @Override public Void visitClass(ClassTree c, Void v) {
        var ts = extract(c, rules.context);
        if (!ts.isEmpty()) {
          String n = c.getSimpleName().toString();
          classes.put(n, (JCClassDecl) c);
          base.put(n, matches(n, ts, in));
        }
        return super.visitClass(c, v);
      }
    }.scan(rules.tree, null);
    var expected = observe(Iterables.concat(base.values()), in);
    long t2 = System.nanoTime();
    int n = 0, survived = 0, invalid = 0;
    for (var e : classes.entrySet()) {
      var redundant = new ArrayList<Mutant>();
      for (Mutant m : mutants(e.getValue(), rules)) {
        long s = System.nanoTime();
        String status; int solo = -1;
        try {
          List<Description> ds = applied(m.apply, m.keep, e, rules, in);
          var all = new LinkedHashMap<>(base);
          all.put(e.getKey(), ds);
          status = observe(Iterables.concat(all.values()), in).equals(expected) ? "SURVIVED" : "KILLED";
          if (status.equals("SURVIVED") && m.only != null) solo = applied(m.only, m.keep < 0 ? -1 : 1 - m.keep, e, rules, in).size();
        } catch (RuntimeException x) {
          Throwable r = x; while (r.getCause() != null) r = r.getCause();
          status = "INVALID " + r.getClass().getSimpleName() + " " + String.valueOf(r.getMessage()).replaceAll("\\s+", " ");
        }
        if (status.equals("SURVIVED") && solo > 0 && m.keep < 0) redundant.add(m);
        n++; if (status.equals("SURVIVED")) survived++; else if (!status.equals("KILLED")) invalid++;
        long line = rules.tree.getLineMap().getLineNumber(TreeInfo.getStartPos((JCTree) m.at));
        csv.println(String.join("\t", coll, e.getKey(), m.mutator, "" + line, status, "" + solo, "" + (System.nanoTime() - s) / 1000,
            m.detail.replaceAll("\\s+", " "), edits(m, e.getValue(), rules)));
      }
      // One-at-a-time survivors may cover each other. Greedily find a set that can be dropped at once, last ones first.
      var dropped = new ArrayList<Mutant>();
      for (Mutant m : Lists.reverse(redundant)) {
        dropped.add(m);
        boolean same;
        try {
          var all = new LinkedHashMap<>(base);
          all.put(e.getKey(), applied(() -> {
            var undo = dropped.stream().map(d -> d.apply.get()).toList();
            return () -> Lists.reverse(undo).forEach(Runnable::run); }, -1, e, rules, in));
          same = observe(Iterables.concat(all.values()), in).equals(expected);
        } catch (RuntimeException x) { same = false; }
        if (!same) dropped.removeLast();
      }
      if (!dropped.isEmpty()) {
        csv.println(String.join("\t", coll, e.getKey(), "JOINT", "" + dropped.size() + "/" + redundant.size(), "SURVIVED", "-1", "0",
            dropped.stream().map(d -> rules.tree.getLineMap().getLineNumber(TreeInfo.getStartPos((JCTree) d.at)) + "").collect(Collectors.joining(",")),
            dropped.stream().map(d -> edits(d, e.getValue(), rules)).collect(Collectors.joining(";"))));
      }
    }
    // Everything must have been restored.
    var after = new LinkedHashMap<String, List<Description>>();
    classes.forEach((k, c) -> after.put(k, matches(k, extract(c, rules.context), in)));
    if (!observe(Iterables.concat(after.values()), in).equals(expected)) throw new IllegalStateException("state not restored");
    System.out.printf("%s: %d rules, %d mutants, %d survived, %d invalid; compile %d ms, baseline %d ms, mutants %d ms%n", coll,
        classes.size(), n, survived, invalid, (t1 - t0) / 1000000, (t2 - t1) / 1000000, (System.nanoTime() - t2) / 1000000);
  }

  static List<Description> applied(Supplier<Runnable> change, int keep, Map.Entry<String, JCClassDecl> e, Unit rules, Unit in) {
    Runnable undo = change.get();
    List<CodeTransformer> ts;
    try { ts = extract(e.getValue(), rules.context); } finally { undo.run(); }
    return matches(e.getKey(), keep < 0 ? ts : ts.subList(keep, keep + 1), in);
  }

  // ---- Mutators.

  static List<Mutant> mutants(JCClassDecl c, Unit u) {
    var r = new ArrayList<Mutant>();
    var syms = Symtab.instance(u.context);
    var types = Types.instance(u.context);
    var methods = c.defs.stream().filter(JCMethodDecl.class::isInstance).map(JCMethodDecl.class::cast).toList();
    var before = methods.stream().filter(m -> has(m.sym, "BeforeTemplate")).toList();
    var after = methods.stream().filter(m -> has(m.sym, "AfterTemplate")).toList();

    if (before.size() > 1) {
      for (var m : before) {
        r.add(new Mutant("DROP_BEFORE", m, m.name + "", () -> defs(c, d -> d != m), () -> defs(c, d -> d == m || !before.contains(d)), -1));
      }
    }
    for (var m : before) {
      var path = new ArrayDeque<Supplier<Runnable>>();
      new com.sun.source.util.TreeScanner<Void, Void>() {
        @Override public Void visitMethodInvocation(MethodInvocationTree t, Void v) {
          Symbol s = ASTHelpers.getSymbol(t);
          if (s.name.contentEquals("anyOf") && s.owner.getQualifiedName().contentEquals("com.google.errorprone.refaster.Refaster")
              && t.getArguments().size() > 1) {
            var call = (JCMethodInvocation) t;
            for (var arg : call.args) {
              path.addLast(() -> args(call, y -> y == arg));
              var steps = List.copyOf(path);
              r.add(new Mutant("DROP_ANYOF", arg, arg + "", () -> args(call, x -> x != arg), () -> {
                var undo = new ArrayList<Runnable>();
                if (before.size() > 1) undo.add(defs(c, d -> d == m || !before.contains(d)));
                steps.forEach(x -> undo.add(x.get()));
                return () -> Lists.reverse(undo).forEach(Runnable::run); }, -1));
              scan(arg, null);
              path.removeLast();
            }
            return scan(t.getMethodSelect(), null);
          }
          return super.visitMethodInvocation(t, v);
        }
      }.scan(m, null);
      for (var p : m.params) {
        for (String an : List.of("Matches", "NotMatches")) {
          if (has(p.sym, an)) r.add(new Mutant("DROP_" + an.toUpperCase(), p, p + "", () -> without(p.sym, an), null, -1));
        }
        if (has(p.sym, "Repeated")) r.add(new Mutant("REPEATED_TO_ONE", p, p + "", () -> notRepeated(c, p, methods), null, -1));
        if (!types.isSameType(p.sym.type, syms.objectType) && !p.sym.type.hasTag(TypeTag.TYPEVAR)) {
          r.add(new Mutant("WIDEN_PARAM", p, p + "", () -> { var old = p.sym.type; p.sym.type = syms.objectType; return () -> p.sym.type = old; }, null, -1));
        }
      }
    }
    for (var m : methods) {
      if (!has(m.sym, "Placeholder")) continue;
      for (var p : m.params) {
        if (has(p.sym, "MayOptionallyUse")) r.add(new Mutant("DROP_MAY_OPTIONALLY_USE", p, m.name + ": " + p, () -> without(p.sym, "MayOptionallyUse"), null, -1));
      }
      if (m.mods.annotations.toString().contains("allowsIdentity = true")) {
        r.add(new Mutant("DROP_ALLOWS_IDENTITY", m, m.name + "", () -> {
          var old = m.sym.getRawAttributes();
          set(m.sym, map(old, x -> named(x, "Placeholder") ? new Attribute.Compound(x.type, com.sun.tools.javac.util.List.nil()) : x));
          return () -> set(m.sym, old); }, null, -1));
      }
    }
    for (var m : after) {
      if (has(m.sym, "AlsoNegation")) {
        r.add(new Mutant("DROP_NEGATION", m, "keep only the non-negated form", () -> () -> {}, () -> () -> {}, 0));
        r.add(new Mutant("DROP_POSITIVE", m, "keep only the negated form", () -> () -> {}, () -> () -> {}, 1));
      }
      if (has(m.sym, "UseImportPolicy")) r.add(new Mutant("DROP_IMPORT_POLICY", m, "" + m.mods.annotations, () -> without(m.sym, "UseImportPolicy"), null, -1));
      for (int i = 0; i < m.params.size(); i++) {
        for (int j = i + 1; j < m.params.size(); j++) {
          var p = m.params.get(i); var q = m.params.get(j);
          if (types.isSameType(p.sym.type, q.sym.type)) r.add(new Mutant("SWAP_AFTER_PARAMS", m, p.name + " <-> " + q.name, () -> { swap(m, p.sym, q.sym); return () -> swap(m, p.sym, q.sym); }, null, -1));
        }
      }
    }
    if (has(c.sym, "UseImportPolicy")) r.add(new Mutant("DROP_IMPORT_POLICY", c, "class", () -> without(c.sym, "UseImportPolicy"), null, -1));
    for (var t : c.typarams) {
      var tv = (Type.TypeVar) t.type;
      if (!t.bounds.isEmpty()) r.add(new Mutant("DROP_TYPEVAR_BOUND", t, t + "", () -> { var old = tv.getUpperBound(); tv.setUpperBound(syms.objectType); return () -> tv.setUpperBound(old); }, null, -1));
    }
    return r;
  }

  static boolean named(Attribute.Compound a, String n) { return a.type.tsym.getQualifiedName().contentEquals(PFX + n); }
  static boolean has(Symbol s, String n) { return s.getRawAttributes().stream().anyMatch(a -> named(a, n)); }
  static void set(Symbol s, com.sun.tools.javac.util.List<Attribute.Compound> as) { s.resetAnnotations(); s.setDeclarationAttributes(as); }
  static Runnable without(Symbol s, String n) { var old = s.getRawAttributes(); set(s, filter(old, a -> !named(a, n))); return () -> set(s, old); }
  static Runnable defs(JCClassDecl c, Predicate<JCTree> p) { var old = c.defs; c.defs = filter(old, p); return () -> c.defs = old; }
  static Runnable args(JCMethodInvocation c, Predicate<JCExpression> p) { var old = c.args; c.args = filter(old, p); return () -> c.args = old; }
  static <T> com.sun.tools.javac.util.List<T> filter(com.sun.tools.javac.util.List<T> l, Predicate<? super T> p) {
    return l.stream().filter(p).collect(com.sun.tools.javac.util.List.collector());
  }
  static <T> com.sun.tools.javac.util.List<T> map(com.sun.tools.javac.util.List<T> l, UnaryOperator<T> f) {
    return l.stream().map(f).collect(com.sun.tools.javac.util.List.collector());
  }

  static void swap(JCMethodDecl m, VarSymbol p, VarSymbol q) {
    new com.sun.tools.javac.tree.TreeScanner() {
      @Override public void visitIdent(JCIdent i) {
        if (i.sym == p) { i.sym = q; i.name = q.name; } else if (i.sym == q) { i.sym = p; i.name = p.name; }
      }
    }.scan(m.body);
  }

  /** Drops `@Repeated` from all same-named parameters, unwrapping any `Refaster.asVarargs`. */
  static Runnable notRepeated(JCClassDecl c, JCVariableDecl p, List<JCMethodDecl> methods) {
    var undo = new ArrayList<Runnable>();
    for (var m : methods) {
      for (var q : m.params) {
        if (!q.name.equals(p.name) || !has(q.sym, "Repeated")) continue;
        undo.add(without(q.sym, "Repeated"));
        new com.sun.tools.javac.tree.TreeScanner() {
          @Override public void visitApply(JCMethodInvocation t) {
            super.visitApply(t);
            var old = t.args;
            t.args = map(old, x -> x instanceof JCMethodInvocation i && TreeInfo.name(i.meth).contentEquals("asVarargs")
                && TreeInfo.symbol(i.args.head) == q.sym ? i.args.head : x);
            undo.add(() -> t.args = old);
          }
        }.scan(m.body);
      }
    }
    return () -> Lists.reverse(undo).forEach(Runnable::run);
  }

  // ---- Source-level equivalents, as `start:end:replacement` joined by `;`; for validation only.

  static String edits(Mutant m, JCClassDecl c, Unit u) {
    var r = new ArrayList<String>();
    switch (m.mutator) {
      case "DROP_BEFORE" -> r.add(del(m.at, u, ""));
      case "DROP_ANYOF" -> {
        int s = (int) u.pos.getStartPosition(u.tree, m.at), e = (int) u.pos.getEndPosition(u.tree, m.at);
        int n = skip(u.src, e, 1);
        if (u.src.charAt(n) == ',') e = n + 1; else s = skip(u.src, s - 1, -1);
        r.add(s + ":" + e + ":");
      }
      case "DROP_MATCHES" -> r.add(annotation(((JCVariableDecl) m.at).mods, "Matches", u));
      case "DROP_NOTMATCHES" -> r.add(annotation(((JCVariableDecl) m.at).mods, "NotMatches", u));
      case "DROP_MAY_OPTIONALLY_USE" -> r.add(annotation(((JCVariableDecl) m.at).mods, "MayOptionallyUse", u));
      case "DROP_ALLOWS_IDENTITY" -> r.add(del(((JCMethodDecl) m.at).mods.annotations.stream().filter(a -> a.toString().contains("allowsIdentity")).findFirst().get(), u, "@Placeholder"));
      case "DROP_NEGATION" -> r.add(annotation(((JCMethodDecl) m.at).mods, "AlsoNegation", u));
      case "DROP_IMPORT_POLICY" -> r.add(annotation(m.at instanceof JCMethodDecl d ? d.mods : c.mods, "UseImportPolicy", u));
      case "WIDEN_PARAM" -> r.add(del(((JCVariableDecl) m.at).vartype, u, "Object"));
      case "DROP_TYPEVAR_BOUND" -> r.add(del(m.at, u, ((JCTypeParameter) m.at).name + ""));
      case "SWAP_AFTER_PARAMS" -> {
        var ns = m.detail.split(" <-> ");
        new com.sun.tools.javac.tree.TreeScanner() {
          @Override public void visitIdent(JCIdent i) {
            if (i.sym instanceof VarSymbol && i.sym.owner == ((JCMethodDecl) m.at).sym) {
              if (i.name.contentEquals(ns[0])) r.add(del(i, u, ns[1])); else if (i.name.contentEquals(ns[1])) r.add(del(i, u, ns[0]));
            }
          }
        }.scan(((JCMethodDecl) m.at).body);
      }
      case "REPEATED_TO_ONE" -> new com.sun.tools.javac.tree.TreeScanner() {
        @Override public void visitVarDef(JCVariableDecl v) {
          if (v.name.equals(((JCVariableDecl) m.at).name) && has(v.sym, "Repeated")) r.add(annotation(v.mods, "Repeated", u));
        }
        @Override public void visitApply(JCMethodInvocation t) {
          if (TreeInfo.name(t.meth).contentEquals("asVarargs") && t.args.head.toString().equals(((JCVariableDecl) m.at).name + "")) r.add(del(t, u, t.args.head + ""));
          else super.visitApply(t);
        }
      }.scan(c);
      default -> { return ""; }
    }
    return String.join(";", r);
  }
  static int skip(String s, int i, int d) { while (Character.isWhitespace(s.charAt(i))) i += d; return i; }
  static String del(Tree t, Unit u, String by) { return u.pos.getStartPosition(u.tree, t) + ":" + u.pos.getEndPosition(u.tree, t) + ":" + by; }
  static String annotation(JCModifiers m, String n, Unit u) {
    return del(m.annotations.stream().filter(a -> TreeInfo.name(a.annotationType).contentEquals(n)).findFirst().get(), u, "");
  }
}
