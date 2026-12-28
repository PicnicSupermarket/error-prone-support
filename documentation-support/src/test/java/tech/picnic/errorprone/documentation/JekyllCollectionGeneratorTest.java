package tech.picnic.errorprone.documentation;

import static com.google.errorprone.BugPattern.SeverityLevel.SUGGESTION;
import static com.google.errorprone.BugPattern.SeverityLevel.WARNING;
import static java.nio.charset.StandardCharsets.UTF_8;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.params.provider.Arguments.arguments;
import static tech.picnic.errorprone.documentation.JekyllCollectionGenerator.BUGPATTERNS_ROOT;
import static tech.picnic.errorprone.documentation.JekyllCollectionGenerator.REFASTER_RULES_ROOT;
import static tech.picnic.errorprone.documentation.JekyllCollectionGenerator.WEBSITE_ROOT;
import static tech.picnic.errorprone.utils.Documentation.BUG_PATTERNS_BASE_URL;

import com.google.common.collect.ImmutableList;
import com.google.errorprone.BugPattern.SeverityLevel;
import com.google.errorprone.annotations.Var;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.function.BiFunction;
import java.util.stream.Stream;
import org.assertj.core.api.AbstractStringAssert;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import tech.picnic.errorprone.documentation.ProjectInfo.BugPatternInfo;
import tech.picnic.errorprone.documentation.ProjectInfo.BugPatternTestCases;
import tech.picnic.errorprone.documentation.ProjectInfo.BugPatternTestCases.BugPatternTestCase;
import tech.picnic.errorprone.documentation.ProjectInfo.BugPatternTestCases.TestEntry;
import tech.picnic.errorprone.documentation.ProjectInfo.BugPatternTestCases.TestEntry.Identification;
import tech.picnic.errorprone.documentation.ProjectInfo.BugPatternTestCases.TestEntry.Replacement;
import tech.picnic.errorprone.documentation.ProjectInfo.RefasterRuleCollection;
import tech.picnic.errorprone.documentation.ProjectInfo.RefasterTestCases;
import tech.picnic.errorprone.documentation.ProjectInfo.RefasterTestCases.RefasterTestCase;

// XXX: `Beta` -> `BetaRules`. And likewise `Alpha` -> `AlphaCheck` or something.
final class JekyllCollectionGeneratorTest {
  private static Stream<Arguments> mainWithInvalidArgsTestCases() {
    return Stream.of(arguments(ImmutableList.of()), arguments(ImmutableList.of("foo", "bar")));
  }

  @MethodSource("mainWithInvalidArgsTestCases")
  @ParameterizedTest
  void mainWithInvalidArgs(ImmutableList<String> args) {
    assertThatThrownBy(() -> JekyllCollectionGenerator.main(args.toArray(String[]::new)))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void homePage(@TempDir Path projectRoot) throws IOException {
    runGenerator(
        projectRoot,
        """
        # Test Readme

        Some content with link src="website/img.png" and [reference][ref].

        [ref]:
          https://example.com/foo
        """);

    assertThat(projectRoot.resolve(WEBSITE_ROOT).resolve("index.md"))
        .content(UTF_8)
        .contains("layout: default")
        .contains("title: Home")
        .contains("nav_order: 1")
        .contains("# Test Readme")
        /* Image references are rewritten, as the home page lives inside the `website` directory. */
        .contains("src=\"img.png\"")
        .doesNotContain("src=\"website/img.png\"")
        /* Unlike GitHub, Jekyll does not support link definitions that span two lines. */
        .contains("[ref]: https://example.com/foo\n");
  }

  @Test
  void bugPatternAndRefaster(@TempDir Path projectRoot) throws IOException {
    writeExtractedData(projectRoot, "module-a", JekyllCollectionGeneratorTest::bugPatternAlpha);
    writeExtractedData(
        projectRoot, "module-a", JekyllCollectionGeneratorTest::bugPatternTestCasesAlpha);
    writeExtractedData(
        projectRoot, "module-b", JekyllCollectionGeneratorTest::refasterRuleCollectionBeta);
    writeExtractedData(
        projectRoot, "module-b", JekyllCollectionGeneratorTest::refasterTestCasesBetaInput);
    writeExtractedData(
        projectRoot, "module-b", JekyllCollectionGeneratorTest::refasterTestCasesBetaOutput);

    runGenerator(projectRoot, "# Test Readme\n");

    assertThatPage(projectRoot, BUGPATTERNS_ROOT, "Alpha")
        .isEqualTo(
            """
            ---
            title: Alpha
            name: Alpha
            summary: Alpha summary
            severity: WARNING
            tags:
            - AlphaTag
            source: module-a/src/main/java/alpha/Alpha.java
            identification:
            - |
              // BUG: Diagnostic contains:
              class A {}
            replacement:
            - "-class B {}\\n+class B { /* changed */ }\\n "
            ---
            """);
    assertThatPage(projectRoot, REFASTER_RULES_ROOT, "Beta")
        .isEqualTo(
            """
            ---
            title: Beta
            name: Beta
            description: Beta description
            severity: SUGGESTION
            tags:
            - Simplification
            source: module-b/src/main/java/beta/Beta.java
            rules:
            - name: Rule1
              description: Rule1 description
              severity: WARNING
              tags:
              - Simplification
              diff: "-void testRule1() {}\\n+void testRule1() { /* changed */ }\\n "
            - name: Rule2
              description: ""
              severity: SUGGESTION
              tags:
              - Simplification
              diff: "-void testRule2() {}\\n+void testRule2() { /* changed */ }\\n "
            ---
            """);
  }

  @Test
  void onlyBugPattern(@TempDir Path projectRoot) throws IOException {
    writeExtractedData(projectRoot, "module-d", JekyllCollectionGeneratorTest::bugPatternGamma);
    writeExtractedData(
        projectRoot, "module-d", JekyllCollectionGeneratorTest::bugPatternTestCasesGamma);

    runGenerator(projectRoot, "# Test Readme\n");

    assertThatPage(projectRoot, BUGPATTERNS_ROOT, "Gamma")
        .isEqualTo(
            """
            ---
            title: Gamma
            name: Gamma
            summary: Gamma summary
            severity: SUGGESTION
            tags: []
            source: module-d/src/main/java/pkg/Gamma.java
            identification:
            - |
              // BUG: Diagnostic contains:
              class G {}
            replacement: []
            ---
            """);
  }

  @Test
  void samplesAreSortedBySourceFile(@TempDir Path projectRoot) throws IOException {
    writeExtractedData(projectRoot, "module-a", JekyllCollectionGeneratorTest::bugPatternAlpha);
    for (String module : ImmutableList.of("module-d", "module-b", "module-e", "module-c")) {
      writeExtractedData(
          projectRoot,
          module,
          (root, m) ->
              bugPatternTestCases(root, m, "Alpha", new Identification("A.java", "// " + m)));
    }

    runGenerator(projectRoot, "# Test Readme\n");

    assertThatPage(projectRoot, BUGPATTERNS_ROOT, "Alpha")
        .contains(
            """
            identification:
            - // module-b
            - // module-c
            - // module-d
            - // module-e
            """);
  }

  @Test
  void nestedCheckoutsAreIgnored(@TempDir Path projectRoot) throws IOException {
    writeExtractedData(projectRoot, "module-b", JekyllCollectionGeneratorTest::bugPatternAlpha);
    writeExtractedData(
        projectRoot.resolve("nested"), "module-d", JekyllCollectionGeneratorTest::bugPatternGamma);

    runGenerator(projectRoot, "# Test Readme\n");

    assertThat(projectRoot.resolve(BUGPATTERNS_ROOT))
        .isDirectoryContaining("glob:**/Alpha.md")
        .isDirectoryNotContaining("glob:**/Gamma.md");
  }

  @Test
  void stalePagesAreRemoved(@TempDir Path projectRoot) throws IOException {
    Path stalePage = projectRoot.resolve(BUGPATTERNS_ROOT).resolve("Stale.md");
    Files.createDirectories(stalePage.getParent());
    Files.createFile(stalePage);

    runGenerator(projectRoot, "# Test Readme\n");

    assertThat(projectRoot.resolve(BUGPATTERNS_ROOT)).isEmptyDirectory();
  }

  private static void writeExtractedData(
      Path projectRoot, String module, BiFunction<Path, String, ProjectInfo> projectInfoFactory)
      throws IOException {
    ProjectInfo projectInfo = projectInfoFactory.apply(projectRoot, module);
    Path directory = resolvePath(projectRoot, module, "target", "docs");
    Files.createDirectories(directory);
    Json.write(
        directory.resolve("input-%s.json".formatted(Path.of(projectInfo.source()).getFileName())),
        projectInfo);
  }

  private static void runGenerator(Path projectRoot, String readme) throws IOException {
    /*
     * In practise the `website` directory will already be present (containing e.g.
     * non-autogenerated Jekyll configuration), but for this test context it must be created
     * explicitly.
     */
    Files.createDirectories(projectRoot.resolve(WEBSITE_ROOT));
    Files.writeString(projectRoot.resolve("README.md"), readme);

    JekyllCollectionGenerator.main(new String[] {projectRoot.toString()});
  }

  private static AbstractStringAssert<?> assertThatPage(
      Path projectRoot, Path collectionRoot, String name) {
    return assertThat(projectRoot.resolve(collectionRoot).resolve(name + ".md")).content(UTF_8);
  }

  /* Bug pattern helpers. */

  // XXX: Introduce another with a different severity level.
  private static BugPatternInfo bugPatternAlpha(Path projectRoot, String module) {
    return bugPattern(projectRoot, module, "Alpha", WARNING);
  }

  private static BugPatternInfo bugPatternGamma(Path projectRoot, String module) {
    return new BugPatternInfo(
        resolvePath(projectRoot, module, "src", "main", "java", "pkg", "Gamma.java").toUri(),
        "pkg.Gamma",
        "Gamma",
        ImmutableList.of(),
        "",
        ImmutableList.of(),
        "Gamma summary",
        "",
        SUGGESTION,
        /* canDisable= */ true,
        ImmutableList.of());
  }

  private static BugPatternInfo bugPattern(
      Path projectRoot, String module, String name, SeverityLevel severity) {
    String pkg = name.toLowerCase(Locale.ROOT);
    return new BugPatternInfo(
        resolvePath(projectRoot, module, "src", "main", "java", pkg, name + ".java").toUri(),
        String.join(".", pkg, name),
        name,
        ImmutableList.of("Alternative" + name),
        BUG_PATTERNS_BASE_URL + name,
        ImmutableList.of(name + "Tag"),
        name + " summary",
        name + " explanation",
        severity,
        /* canDisable= */ true,
        ImmutableList.of(SuppressWarnings.class.getCanonicalName()));
  }

  // XXX: Add a variant with multiple test cases.
  private static BugPatternTestCases bugPatternTestCasesAlpha(Path projectRoot, String module) {
    return bugPatternTestCases(
        projectRoot, module, "Alpha", identificationTestA(), replacementTestB());
  }

  private static BugPatternTestCases bugPatternTestCasesGamma(Path projectRoot, String module) {
    return new BugPatternTestCases(
        resolvePath(projectRoot, module, "src", "test", "java", "pkg", "GammaTest.java").toUri(),
        "pkg.GammaTest",
        ImmutableList.of(
            new BugPatternTestCase(
                "pkg.Gamma",
                ImmutableList.of(
                    new Identification("G.java", "// BUG: Diagnostic contains:\nclass G {}\n")))));
  }

  // XXX: Say something about odd variants not being tested. Can we instead disallow those? Drop the
  // inner `ImmutableList.of`.
  private static BugPatternTestCases bugPatternTestCases(
      Path projectRoot, String module, String name, TestEntry... testEntries) {
    String pkg = name.toLowerCase(Locale.ROOT);
    String typeName = name + "Test";
    return new BugPatternTestCases(
        resolvePath(projectRoot, module, "src", "test", "java", pkg, typeName + ".java").toUri(),
        String.join(".", pkg, typeName),
        ImmutableList.of(
            new BugPatternTestCase(
                String.join(".", pkg, name), ImmutableList.copyOf(testEntries))));
  }

  private static Identification identificationTestA() {
    return new Identification(
        "A.java",
        """
        // BUG: Diagnostic contains:
        class A {}
        """);
  }

  private static Replacement replacementTestB() {
    return new Replacement(
        "B.java",
        """
        class B {}
        """,
        """
        class B { /* changed */ }
        """);
  }

  /* Refaster helpers. */

  private static RefasterRuleCollection refasterRuleCollectionBeta(
      Path projectRoot, String module) {
    return new RefasterRuleCollection(
        resolvePath(projectRoot, module, "src", "main", "java", "beta", "Beta.java").toUri(),
        "Beta",
        "Beta description",
        ImmutableList.of(
            new RefasterRuleCollection.Rule("Rule1", "Rule1 description", WARNING),
            new RefasterRuleCollection.Rule("Rule2", "", SUGGESTION),
            /* Rules without both an input and an output test case are not documented. */
            new RefasterRuleCollection.Rule("Rule3", "Rule3 description", SUGGESTION),
            new RefasterRuleCollection.Rule("Rule4", "Rule4 description", SUGGESTION),
            new RefasterRuleCollection.Rule("Rule5", "Rule5 description", SUGGESTION)));
  }

  private static RefasterTestCases refasterTestCasesBetaInput(Path projectRoot, String module) {
    return createRefasterTestCases(
        projectRoot,
        module,
        "Beta",
        /* isInput= */ true,
        refasterTestCaseInputRule1(),
        refasterTestCaseInputRule2(),
        /* `Rule3` has an input test case, but no output test case. */
        new RefasterTestCase("Rule3", "void testRule3() {}\n"));
  }

  private static RefasterTestCases refasterTestCasesBetaOutput(Path projectRoot, String module) {
    return createRefasterTestCases(
        projectRoot,
        module,
        "Beta",
        /* isInput= */ false,
        refasterTestCaseOutputRule1(),
        refasterTestCaseOutputRule2(),
        /* `Rule4` has an output test case, but no input test case. */
        new RefasterTestCase("Rule4", "void testRule4() { /* changed */ }\n"));
  }

  private static RefasterTestCases createRefasterTestCases(
      Path projectRoot,
      String module,
      String name,
      boolean isInput,
      RefasterTestCase... testCases) {
    String pkg = name.toLowerCase(Locale.ROOT);
    String typeName = name + "Test" + (isInput ? "Input" : "Output");
    return new RefasterTestCases(
        resolvePath(projectRoot, module, "src", "test", "resources", pkg, typeName + ".java")
            .toUri(),
        name,
        isInput,
        ImmutableList.copyOf(testCases));
  }

  private static RefasterTestCase refasterTestCaseInputRule1() {
    return new RefasterTestCase("Rule1", "void testRule1() {}\n");
  }

  private static RefasterTestCase refasterTestCaseOutputRule1() {
    return new RefasterTestCase("Rule1", "void testRule1() { /* changed */ }\n");
  }

  private static RefasterTestCase refasterTestCaseInputRule2() {
    return new RefasterTestCase("Rule2", "void testRule2() {}\n");
  }

  private static RefasterTestCase refasterTestCaseOutputRule2() {
    return new RefasterTestCase("Rule2", "void testRule2() { /* changed */ }\n");
  }

  /* Utility methods. */

  private static Path resolvePath(Path root, String... paths) {
    @Var Path result = root;
    for (String p : paths) {
      result = result.resolve(p);
    }
    return result;
  }
}
