package tech.picnic.errorprone.documentation;

import static com.google.common.base.Preconditions.checkArgument;
import static com.google.common.collect.ImmutableList.toImmutableList;
import static com.google.common.collect.ImmutableListMultimap.flatteningToImmutableListMultimap;
import static com.google.common.collect.ImmutableMap.toImmutableMap;
import static com.google.common.collect.ImmutableTable.toImmutableTable;
import static com.google.errorprone.BugPattern.SeverityLevel.SUGGESTION;
import static java.util.Objects.requireNonNull;
import static java.util.Objects.requireNonNullElseGet;
import static java.util.regex.Pattern.MULTILINE;
import static java.util.stream.Collectors.joining;

import com.github.difflib.DiffUtils;
import com.github.difflib.UnifiedDiffUtils;
import com.github.difflib.patch.Patch;
import com.google.common.annotations.VisibleForTesting;
import com.google.common.base.Splitter;
import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableListMultimap;
import com.google.common.collect.ImmutableMap;
import com.google.common.collect.ImmutableTable;
import com.google.common.collect.Maps;
import com.google.common.io.MoreFiles;
import com.google.common.io.RecursiveDeleteOption;
import com.google.errorprone.BugPattern.SeverityLevel;
import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.PathMatcher;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import tech.picnic.errorprone.documentation.ProjectInfo.BugPatternInfo;
import tech.picnic.errorprone.documentation.ProjectInfo.BugPatternTestCases;
import tech.picnic.errorprone.documentation.ProjectInfo.BugPatternTestCases.BugPatternTestCase;
import tech.picnic.errorprone.documentation.ProjectInfo.BugPatternTestCases.TestEntry;
import tech.picnic.errorprone.documentation.ProjectInfo.BugPatternTestCases.TestEntry.Identification;
import tech.picnic.errorprone.documentation.ProjectInfo.BugPatternTestCases.TestEntry.Replacement;
import tech.picnic.errorprone.documentation.ProjectInfo.RefasterRuleCollection;
import tech.picnic.errorprone.documentation.ProjectInfo.RefasterTestCases;
import tech.picnic.errorprone.documentation.ProjectInfo.RefasterTestCases.RefasterTestCase;
import tools.jackson.core.StreamWriteFeature;
import tools.jackson.databind.PropertyNamingStrategies.SnakeCaseStrategy;
import tools.jackson.dataformat.yaml.YAMLMapper;
import tools.jackson.dataformat.yaml.YAMLWriteFeature;

/**
 * A command line utility that produces configuration files for the Jekyll-based Error Prone Support
 * website.
 */
// XXX: Expand the documentation.
// XXX: Rename this type. Then also update the reference in `website/.gitignore`.
// XXX: Now that we have bug checkers in multiple Maven modules, we should likely document the
// source of each check on the website, perhaps even grouping them by module.
public record JekyllCollectionGenerator() {
  // XXX: Externalize this.
  private static final PathMatcher EXTRACTED_DATA_FILE =
      FileSystems.getDefault().getPathMatcher("glob:*/target/docs/*.json");
  private static final int EXTRACTED_DATA_FILE_DEPTH = 4;
  private static final Pattern MULTI_LINE_LINK_DEFINITION =
      Pattern.compile("^(\\[.*]:)\\n *", MULTILINE);
  private static final YAMLMapper YAML_MAPPER =
      YAMLMapper.builder()
          .disable(StreamWriteFeature.AUTO_CLOSE_TARGET)
          .enable(YAMLWriteFeature.MINIMIZE_QUOTES)
          .propertyNamingStrategy(new SnakeCaseStrategy())
          .build();
  @VisibleForTesting static final Path WEBSITE_ROOT = Path.of("website");
  @VisibleForTesting static final Path BUGPATTERNS_ROOT = WEBSITE_ROOT.resolve("_bugpatterns");
  @VisibleForTesting static final Path REFASTER_RULES_ROOT = WEBSITE_ROOT.resolve("_refasterrules");

  /**
   * Runs the application.
   *
   * @param args Arguments to the application; must specify the path to the Error Prone Support
   *     project root, and nothing else.
   * @throws IOException If any file could not be read or written.
   */
  public static void main(String[] args) throws IOException {
    checkArgument(args.length == 1, "Precisely one project root path must be provided");
    Path projectRoot = Path.of(args[0]);

    generateIndex(projectRoot);
    PageGenerator.apply(projectRoot);
  }

  private static void generateIndex(Path projectRoot) throws IOException {
    Path index = projectRoot.resolve(WEBSITE_ROOT).resolve("index.md");
    try (BufferedWriter writer = Files.newBufferedWriter(index)) {
      record IndexFrontMatter(String layout, String title, int navOrder) {}
      writeFrontMatter(writer, new IndexFrontMatter("default", "Home", 1));
      /* Unlike GitHub, Jekyll does not support link definitions that span two lines. */
      writer.write(
          MULTI_LINE_LINK_DEFINITION
              .matcher(Files.readString(projectRoot.resolve("README.md")))
              .replaceAll("$1 ")
              .replace("=\"website/", "=\""));
    }
  }

  private static <T> void writeFrontMatter(BufferedWriter writer, T frontMatter)
      throws IOException {
    /* Write the data as a YAML document, including a document start marker (`---`). */
    YAML_MAPPER.writeValue(writer, frontMatter);
    /*
     * Close the front matter by emitting another three dashes. Note that Jackson emits line feeds
     * irrespective of the platform, so we must not use `BufferedWriter#newLine` here.
     */
    writer.write("---\n");
  }

  // XXX: Review whether this class should be split in two: one for bug patterns and one for
  // Refaster rules.
  private static final class PageGenerator {
    /* The extracted (test) code is line separated using line feeds, irrespective of the platform. */
    private static final String LINE_SEPARATOR = "\n";
    private static final Splitter LINE_SPLITTER = Splitter.on(LINE_SEPARATOR);

    private final List<BugPatternInfo> bugPatterns = new ArrayList<>();
    private final List<BugPatternTestCases> bugPatternTests = new ArrayList<>();
    private final List<RefasterRuleCollection> refasterRuleCollections = new ArrayList<>();
    private final List<RefasterTestCases> refasterRuleCollectionTests = new ArrayList<>();

    static void apply(Path projectRoot) throws IOException {
      PageGenerator pageGenerator = new PageGenerator();
      /*
       * Only the project's own modules are considered, as other checkouts of the project (such as
       * Git worktrees) may be nested inside the project root. The files are sorted to make the
       * generated content reproducible.
       */
      try (Stream<Path> files =
          Files.find(
              projectRoot,
              EXTRACTED_DATA_FILE_DEPTH,
              (file, attributes) -> EXTRACTED_DATA_FILE.matches(projectRoot.relativize(file)))) {
        files
            .sorted()
            .map(file -> Json.read(file, ProjectInfo.class))
            .forEach(pageGenerator::collect);
      }
      pageGenerator.writePages(projectRoot);
    }

    private void collect(ProjectInfo projectInfo) {
      switch (projectInfo) {
        case BugPatternInfo data -> bugPatterns.add(data);
        case BugPatternTestCases data -> bugPatternTests.add(data);
        case RefasterRuleCollection data -> refasterRuleCollections.add(data);
        case RefasterTestCases data -> refasterRuleCollectionTests.add(data);
      }
    }

    private void writePages(Path projectRoot) throws IOException {
      writePages(
          projectRoot.resolve(BUGPATTERNS_ROOT),
          createBugPatternDescriptions(projectRoot),
          BugPatternDescription::name);
      writePages(
          projectRoot.resolve(REFASTER_RULES_ROOT),
          createRefasterRuleCollectionDescriptions(projectRoot),
          RefasterRuleCollectionDescription::name);
    }

    private static <T> void writePages(
        Path directory, ImmutableList<T> documents, Function<T, String> nameExtractor)
        throws IOException {
      if (Files.exists(directory)) {
        /*
         * Drop any pages about since renamed or deleted checks and rule collections. XXX: Omitting
         * `ALLOW_INSECURE` yields an unkillable mutant on platforms that support secure deletion,
         * such as Linux; the option is required on other platforms.
         */
        MoreFiles.deleteRecursively(directory, RecursiveDeleteOption.ALLOW_INSECURE);
      }
      Files.createDirectories(directory);
      for (T document : documents) {
        try (BufferedWriter writer =
            Files.newBufferedWriter(directory.resolve(nameExtractor.apply(document) + ".md"))) {
          writeFrontMatter(writer, document);
        }
      }
    }

    private ImmutableList<BugPatternDescription> createBugPatternDescriptions(Path projectRoot) {
      ImmutableListMultimap<String, TestEntry> bugPatternTestCases =
          bugPatternTests.stream()
              .flatMap(testCases -> testCases.testCases().stream())
              .collect(
                  flatteningToImmutableListMultimap(
                      BugPatternTestCase::classUnderTest, t -> t.entries().stream()));

      return bugPatterns.stream()
          .map(bugPattern ->
              createBugPatternDescription(
                  projectRoot,
                  bugPattern,
                  bugPatternTestCases.get(bugPattern.fullyQualifiedName())))
          .collect(toImmutableList());
    }

    private static BugPatternDescription createBugPatternDescription(
        Path projectRoot, BugPatternInfo bugPattern, ImmutableList<TestEntry> testEntries) {
      ImmutableList.Builder<String> identification = ImmutableList.builder();
      ImmutableList.Builder<String> replacement = ImmutableList.builder();

      for (TestEntry testEntry : testEntries) {
        switch (testEntry) {
          case Identification entry -> identification.add(entry.code());
          case Replacement entry -> replacement.add(generateDiff(entry));
        }
      }

      return new BugPatternDescription(
          bugPattern.name(),
          bugPattern.name(),
          bugPattern.summary(),
          bugPattern.severityLevel(),
          bugPattern.tags(),
          // XXX: Or use (absolute) string paths and derive `Path` from
          // `projectRoot.getFileSystem()`.
          projectRoot.relativize(Path.of(bugPattern.source())).toString(),
          identification.build(),
          replacement.build());
    }

    private ImmutableList<RefasterRuleCollectionDescription>
        createRefasterRuleCollectionDescriptions(Path projectRoot) {
      ImmutableMap<String, RefasterRuleCollection> collectionsByName =
          Maps.uniqueIndex(refasterRuleCollections, RefasterRuleCollection::name);

      ImmutableTable<String, Boolean, ImmutableList<RefasterTestCase>> refasterTests =
          refasterRuleCollectionTests.stream()
              .collect(
                  toImmutableTable(
                      RefasterTestCases::ruleCollection,
                      RefasterTestCases::isInput,
                      RefasterTestCases::testCases));

      return collectionsByName.values().stream()
          .map(collection -> {
            ImmutableMap<Boolean, ImmutableList<RefasterTestCase>> tests =
                refasterTests.row(collection.name());

            return createRefasterRuleCollectionDescription(
                collection,
                projectRoot.relativize(Path.of(collection.source())).toString(),
                requireNonNullElseGet(tests.get(true), ImmutableList::of),
                requireNonNullElseGet(tests.get(false), ImmutableList::of));
          })
          .collect(toImmutableList());
    }

    private static RefasterRuleCollectionDescription createRefasterRuleCollectionDescription(
        RefasterRuleCollection collection,
        String source,
        ImmutableList<RefasterTestCase> inputTests,
        ImmutableList<RefasterTestCase> outputTests) {
      return new RefasterRuleCollectionDescription(
          collection.name(),
          collection.name(),
          collection.description(),
          // XXX: Derive severity from input (or drop this feature).
          SUGGESTION,
          // XXX: Derive tags from input (or drop this feature).
          ImmutableList.of("Simplification"),
          source,
          createRefasterRuleDescriptions(collection, inputTests, outputTests));
    }

    private static ImmutableList<RefasterRuleCollectionDescription.Rule>
        createRefasterRuleDescriptions(
            RefasterRuleCollection collection,
            ImmutableList<RefasterTestCase> inputTests,
            ImmutableList<RefasterTestCase> outputTests) {
      ImmutableMap<String, String> inputs = indexRefasterTestCases(inputTests);
      ImmutableMap<String, String> outputs = indexRefasterTestCases(outputTests);

      // XXX: Consider simply requiring that input and output test cases have the same names.
      return collection.rules().stream()
          .filter(rule -> inputs.containsKey(rule.name()) && outputs.containsKey(rule.name()))
          .map(rule ->
              new RefasterRuleCollectionDescription.Rule(
                  rule.name(),
                  rule.description(),
                  rule.severityLevel(),
                  // XXX: Derive tags from input (or drop this feature).
                  ImmutableList.of("Simplification"),
                  generateDiff(
                      requireNonNull(inputs.get(rule.name()), "No input test case"),
                      requireNonNull(outputs.get(rule.name()), "No output test case"))))
          .collect(toImmutableList());
    }

    private static ImmutableMap<String, String> indexRefasterTestCases(
        ImmutableList<RefasterTestCase> testCases) {
      return testCases.stream()
          .collect(toImmutableMap(RefasterTestCase::name, RefasterTestCase::content));
    }

    private static String generateDiff(Replacement testEntry) {
      return generateDiff(testEntry.input(), testEntry.output());
    }

    private static String generateDiff(String before, String after) {
      List<String> originalLines = LINE_SPLITTER.splitToList(before);
      List<String> replacementLines = LINE_SPLITTER.splitToList(after);

      Patch<String> diff = DiffUtils.diff(originalLines, replacementLines);

      /*
       * The context size is chosen such that the full input is retained; halving
       * `Integer#MAX_VALUE` avoids overflow inside `UnifiedDiffUtils`. The first three lines of the
       * result are dropped, as we're not interested in the `---`, `+++` and `@@` headers.
       */
      return UnifiedDiffUtils.generateUnifiedDiff(
              "", "", originalLines, diff, Integer.MAX_VALUE / 2)
          .stream()
          .skip(3)
          .collect(joining(LINE_SEPARATOR));
    }
  }

  private record BugPatternDescription(
      String title,
      String name,
      String summary,
      SeverityLevel severity,
      ImmutableList<String> tags,
      // XXX: The documentation could link to the original test code. Perhaps even with the correct
      // line numbers.
      String source,
      ImmutableList<String> identification,
      ImmutableList<String> replacement) {}

  private record RefasterRuleCollectionDescription(
      String title,
      String name,
      String description,
      SeverityLevel severity,
      ImmutableList<String> tags,
      // XXX: The documentation could link to the original test code. Perhaps even with the correct
      // line numbers. If we do this, we should do the same for individual rules.
      String source,
      ImmutableList<RefasterRuleCollectionDescription.Rule> rules) {
    private record Rule(
        String name,
        String description,
        SeverityLevel severity,
        ImmutableList<String> tags,
        String diff) {}
  }
}
