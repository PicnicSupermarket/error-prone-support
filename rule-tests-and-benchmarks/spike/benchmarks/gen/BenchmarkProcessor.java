package gen;

import com.sun.source.util.Trees;
import java.io.*;
import java.util.*;
import java.util.function.Supplier;
import java.util.stream.*;
import javax.annotation.processing.*;
import javax.lang.model.SourceVersion;
import javax.lang.model.element.*;
import javax.lang.model.util.*;
import javax.tools.Diagnostic;

/** The annotation processor: generates benchmarks for `@Scenario` methods, and default ones for the rules named by `-Abenchmark.rules=<rule or collection>,...`. */
@SupportedAnnotationTypes("*")
@SupportedOptions("benchmark.rules")
public final class BenchmarkProcessor extends AbstractProcessor {
  @Override public SourceVersion getSupportedSourceVersion() { return SourceVersion.latest(); }

  @Override public boolean process(Set<? extends TypeElement> annotations, RoundEnvironment round) {
    Trees trees = Trees.instance(processingEnv);
    Elements elements = processingEnv.getElementUtils();
    var generator = new BenchmarkGenerator(trees, elements, processingEnv.getTypeUtils());
    for (TypeElement type : ElementFilter.typesIn(round.getRootElements())) {
      Scenarios.methods(type).forEach(m -> generate(m, Diagnostic.Kind.ERROR, () -> { var f = Scenarios.parse(type, m, trees, elements); return generator.generate(f.rule(), f.scenario()); }));
    }
    String rules = processingEnv.getOptions().get("benchmark.rules");
    if (rules != null && !round.processingOver() && !requested) {
      requested = true;
      for (String name : rules.split(",")) {
        TypeElement type = elements.getTypeElement("tech.picnic.errorprone.refasterrules." + name);
        if (type == null) { report(Diagnostic.Kind.ERROR, "unknown rule " + name, null); continue; }
        (BenchmarkGenerator.isRule(type) ? Stream.of(type) : ElementFilter.typesIn(type.getEnclosedElements()).stream().filter(BenchmarkGenerator::isRule)).forEach(r -> generate(r, Diagnostic.Kind.WARNING, () -> generator.generate(r, null)));
      }
    }
    return false;
  }
  private boolean requested;

  private void generate(Element origin, Diagnostic.Kind kind, Supplier<BenchmarkGenerator.Benchmark> s) {
    try { write(s.get(), origin); } catch (BenchmarkGenerator.Unsupported x) { report(kind, origin + ": " + x.getMessage(), origin); }
  }
  private void write(BenchmarkGenerator.Benchmark b, Element origin) {
    try (Writer w = processingEnv.getFiler().createSourceFile(b.packageName() + "." + b.className(), origin).openWriter()) { w.write(b.source()); } catch (IOException x) { report(Diagnostic.Kind.ERROR, x.toString(), origin); }
  }
  private void report(Diagnostic.Kind kind, String message, Element e) { processingEnv.getMessager().printMessage(kind, message, e); }
}
