package gen;

import com.sun.source.util.*;
import java.nio.file.*;
import java.util.*;
import java.util.regex.*;
import javax.lang.model.element.*;
import javax.lang.model.util.ElementFilter;
import javax.tools.*;

/** The standalone program: `Main <output directory> <classpath> <sourcepath> <regex for rules> <rule collections>`. */
public final class Main {
  public static void main(String[] args) throws Exception {
    JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
    List<String> options = new ArrayList<>(List.of("-parameters", "-Xprefer:source", "-proc:none", "-cp", args[1], "-sourcepath", args[2]));
    for (String p : List.of("util", "code", "tree")) { options.addAll(List.of("--add-exports", "jdk.compiler/com.sun.tools.javac." + p + "=ALL-UNNAMED")); }
    JavacTask task = (JavacTask) compiler.getTask(null, null, null, options, null, null);
    var generator = new BenchmarkGenerator(Trees.instance(task), task.getElements(), task.getTypes());
    List<String> log = new ArrayList<>();
    for (String name : Arrays.asList(args).subList(4, args.length)) {
      TypeElement collection = task.getElements().getTypeElement(name);
      for (var f : Scenarios.in(collection, Trees.instance(task), task.getElements()).toList()) { write(args[0], generator.generate(f.rule(), f.scenario())); }
      for (TypeElement rule : ElementFilter.typesIn(collection.getEnclosedElements())) {
        String id = collection.getSimpleName() + "." + rule.getSimpleName();
        if (!BenchmarkGenerator.isRule(rule) || !Pattern.matches(args[3], id)) { continue; }
        try {
          var b = generator.generate(rule, null);
          write(args[0], b);
          log.add(id + "\tGENERATED");
        } catch (BenchmarkGenerator.Unsupported e) { log.add(id + "\tUNSUPPORTED " + e.getMessage()); }
      }
    }
    Files.createDirectories(Path.of(args[0]));
    Files.write(Path.of(args[0], "generated.tsv"), log);
  }

  private static void write(String root, BenchmarkGenerator.Benchmark b) throws java.io.IOException {
    Path dir = Files.createDirectories(Path.of(root, b.packageName().split("\\.")));
    Files.writeString(dir.resolve(b.className() + ".java"), b.source());
  }
}
