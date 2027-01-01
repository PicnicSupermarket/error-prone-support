# Website: state and remaining work

State as of 2026-12-30 of the local branch `sschroevers/website-refresh`, at
commit `d0558f3b`; the work tree is clean. Phase 1 is complete. Nothing has
been pushed. The branch is based on `master`, which contains the formatting
work ([#2557][pr-2557]).

## What works

- A page for each of 58 checks and 78 Refaster rule collections (1181 rules),
  with summary, severity, tags, source link, suppression instructions and
  samples derived from the tests.
- The Jekyll build succeeds, and HTMLProofer's internal link validation passes
  (139 files). External links were not revalidated.
- On the final code: the full build, `apply-error-prone-suggestions.sh`,
  `format.sh` and the `documentation-support` tests (JDK 25 and 21) pass.
  Mutation tests of that module: 226 of 235 mutants killed. Four survivors are
  explained by `XXX` comments; five are in code this branch does not change.
- 58 of the 60 checks have a page. `Refaster` (`refaster-runner`) and
  `RefasterRuleCollection` (`refaster-test-support`) do not: data extraction is
  not enabled for those modules.

## View the site locally

From the repository root. Note that `mvn install` puts this branch's snapshots in `~/.m2`.

```sh
mvn -T1C clean install -DskipTests -Dverification.skip
mvn exec:java@generate-docs -pl documentation-support
cd website
mise exec ruby@4.0.7 -- bundle install
mise exec ruby@4.0.7 -- bundle exec jekyll serve --host 127.0.0.1
```

Then open <http://127.0.0.1:4000>, and stop the server with Ctrl-C. The
internal links are validated with:

```sh
mise exec ruby@4.0.7 -- bundle exec jekyll build
mise exec ruby@4.0.7 -- bundle exec htmlproofer --disable-external \
  --no-check-external-hash \
  --swap-url 'https\://error-prone.picnic.tech:' ./_site
```

## Shortcomings that visitors will notice

1.  **Search finds page titles only.** All 58 check pages and 78 rule
    collection pages have an empty entry in `search-data.json`, because their
    content is produced by the layout, while Just the Docs indexes only the
    page itself. None of the 1181 rules, nor any summary, can be found. Likely
    fix: have the generator (or an include) emit the content into the pages.
    With `search.heading_level: 2`, each rule then gets its own search result.
2.  **There are no overview pages.** `/bugpatterns/` and `/refasterrules/`
    exist on `master` as empty placeholders. The branch drops them, so there is
    no index page: `jekyll serve` shows a directory listing, and GitHub Pages
    should yield a 404. Better: a table with each check's summary, severity and
    module, and likewise for the rule collections.
3.  **The samples are raw test code.** They show every edge case, often without
    saying which is which. Consider marking one representative test per check.
4.  **Severity and tags of rule collections are hardcoded** to `SUGGESTION` and
    `Simplification`; the tags of individual rules are, too. Derive or drop
    them.
5.  **Checks lack an explanation.** Refaster rules show their Javadoc, but
    checks only their one-line summary. `MarkdownRenderer` makes it easy to
    include the Javadoc of checks as well.
6.  Not shown for checks: alternative names, `canDisable`, custom suppression
    annotations, supported `-XepOpt` flags, and the Maven module (relevant for
    `guidelines` and `experimental`).
7.  Not extracted for rules: `@TypeMigration`, `@PossibleSourceIncompatibility`
    and custom `@OnlineDocumentation` URLs.
8.  Check pages have the generic site description as their SEO description;
    their front matter has a `summary`, but no `description`.
9.  `{@link}` references are rendered as code, not as links.
10. The terminology is mixed: "bug pattern", "bug checker" and "check".
11. The `Refaster` and `RefasterRuleCollection` checks have no page (see
    above). Decide whether they should.
12. The pages were checked by reading their HTML and text. Nobody has looked at
    the result in a browser yet, neither on mobile nor in dark mode.

## Build and deployment

1.  Only pushes to the `website` branch deploy. Dropping that branch requires
    changing the condition to `master`, and the `github-pages` environment's
    branch restrictions, which I did not check. `website/README.md` says that a
    merge to `master` deploys the website, which is not so.
2.  The workflow changes have not been run. That includes the Harden-Runner
    endpoints, for which the repository's current list was merged by hand, and
    the 15-minute timeout, which is a guess: the convention derives it from at
    least 20 recent runs.
3.  Validating external links on every pull request can cause unrelated build
    failures. Consider doing so on a schedule instead.
4.  `website/_layouts/*.liquid` are excluded from `format.sh`: Prettier
    separates kramdown attributes such as `{: .note-title }` from the block
    they apply to. If the layouts were plain HTML,
    `@shopify/prettier-plugin-liquid` might be able to format them.
5.  `website/Gemfile.lock` is now tracked. I did not check whether Renovate
    keeps it up to date.

## Code

1.  `JekyllCollectionGenerator` needs a better name and documentation, and
    should perhaps be split into one class for checks and one for rules.
2.  Rules without both an input and an output test are silently omitted.
    Currently there are none; make this an error.
3.  `DocumentationGenerator` and `DocumentationGeneratorTaskListener` don't
    generate documentation: they extract it.
4.  External `{@snippet}`s are not supported, and yield an exception.
5.  Several `XXX` comments in `JekyllCollectionGeneratorTest` ask for more
    cases: severities, multiple tests per check, naming.
6.  Five mutants survive in `documentation-support` code that this branch does
    not change: one each in `BugPatternTestExtractor` and
    `DocumentationGeneratorTaskListener#started`, and three in
    `RefasterRuleCollectionTestExtractor`.
7.  `ErrorProneTestHelperSourceFormat` could also format `@Language("java")`
    arguments.

## Proposed pull requests

Each is stacked on the previous one. PR texts have not been written.

1.  Link to Maven Central's current website from `README.md`, and fix its
    SDKMAN! link, a typo on `master` (`43ac2b4e`). Independent of the rest.
2.  Model extracted documentation data using a sealed `ProjectInfo` type
    (`7c8c6147`). A refactoring without any effect on the website.
3.  Extract documentation data from Refaster rule collections, including the
    rendering of Javadoc as Markdown (`77518254`, `c976d610`).
4.  Extract documentation data from `error-prone-experimental` (`61a45f0e`).
5.  Generate a website page for each check and Refaster rule collection: the
    generator, templates, configuration and workflow (`73193f7e`). This is the
    large one. The external link validation can be split off. Include
    `Gemfile.lock` tracking (`137f11db`), here or as a small PR before it.

The hunks of the final commit, `d0558f3b`, must be folded into these: the
`DocumentationGeneratorTaskListener` change into PR 2, which introduces the
record, and the `JekyllCollectionGenerator` changes, its test
and the java-diff-utils upgrade into PR 5. Verify that each PR builds on its
own.

[pr-2557]: https://github.com/PicnicSupermarket/error-prone-support/pull/2557
