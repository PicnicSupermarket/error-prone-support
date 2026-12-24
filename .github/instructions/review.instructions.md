---
description: >
  Auto-generated review checklist derived from the project's instruction files.
  Do not edit manually; edit the source instruction files instead and then run
  `./generate-review-checklist.sh` to regenerate.
---

# Review Checklist

Before committing, or any time you are asked to review some aspect of this
project, verify each applicable item. Items are grouped by source instruction
file. Not all sections apply to every change; focus on the sections relevant to
the files you modified.

## Agent Configuration Conventions (`agents.instructions.md`)

### `AGENTS.md` is the canonical entry point

- [ ] `AGENTS.md` is the single source of truth for agent workflow

### Use symlinks to avoid duplication across agent platforms

- [ ] Agent-specific files use symlinks to canonical sources

## Bug Checker Conventions (`bug-checkers.instructions.md`)

### File locations

- [ ] Checker is in the correct module (contrib vs experimental vs guidelines)

### Checker file structure

- [ ] Checker name describes the flagged code, in line with similar checks
- [ ] `serialVersionUID = 1L` is present
- [ ] Public no-arg constructor with Javadoc is present
- [ ] `SourceCode#treeToString` is used instead of `Tree#toString()`
- [ ] Class Javadoc starts with "A {@link BugChecker} that"
- [ ] `@BugPattern` summary is a concise sentence, preferably imperative, without trailing period

### Test file structure

- [ ] `// BUG: Diagnostic contains:` is on the line before the flagged code
- [ ] `// BUG: Diagnostic contains:` has no message fragment, unless messages differ between cases
- [ ] New cases extend the existing `identification()` and `replacement()` methods where possible
- [ ] `identification()` test cases follow checker validation logic
- [ ] `identification()` lists the negative cases of each checker validation step before its positive ones
- [ ] Removing any single condition from the checker causes a test to fail
- [ ] `replacement()` exercises each distinct way of rewriting code once

### Avoid suggesting breaking changes in fixes

- [ ] Suggested fixes do not introduce compilation errors

## Commit Message Conventions (`commit-message.instructions.md`)

### Subject line format

- [ ] Subject line uses imperative mood, starts capitalized, no trailing period

### Subject line verbs

- [ ] New Refaster rule subjects follow "Introduce `{RuleName}` Refaster rule" pattern
- [ ] New Refaster collection subjects follow "Introduce `{Topic}Rules` Refaster rule collection" pattern
- [ ] Refaster rule extension subjects follow "Extend `{RuleName}` Refaster rule" pattern
- [ ] New BugChecker subjects follow "Introduce `{CheckerName}` check" pattern
- [ ] Dependency upgrade subjects follow "Upgrade {Name} {old} -> {new}" pattern

### Commit body

- [ ] Commit body does not repeat or lightly paraphrase the subject line
- [ ] A single URL is written as `See {URL}`, multiple ones as a `See:` list

### Upgrade commit body: release notes URLs

- [ ] Upgrade commits include release notes URLs matching past commit patterns
- [ ] Upgrades of listed libraries include wiki or release notes page
- [ ] No URLs are hallucinated
- [ ] Release notes are not summarized in commit message

## Documentation Conventions (`documentation.instructions.md`)

### Text width

- [ ] Prose wraps at 79 characters

### Use only ASCII characters

- [ ] No non-ASCII characters (no em-dashes, special arrows, etc.)

### Punctuation in lists

- [ ] Enumerated items end with a period

### Markdown links

- [ ] Links use reference style (`[text][ref]`, not `[text](url)`)
- [ ] Link reference definitions are at the bottom of the file
- [ ] Link reference definitions are in lexicographic order
- [ ] Link reference names follow the naming convention

### Describe the current state

- [ ] Text describes the current state, not how it changed

### Single space after sentences

- [ ] Single space after sentences (not two)

### `XXX` comments for future work

- [ ] Use `XXX:` for future work (not `TODO:` or `FIXME:`)

## GitHub Actions Workflow Conventions (`github-actions.instructions.md`)

### Pin all actions by commit hash

- [ ] All actions pinned by full SHA with version comment

### Use consistent action versions

- [ ] Newly added actions use the same hash/version as existing usages in the repo

### Include `step-security/harden-runner` in every job

- [ ] `step-security/harden-runner` is the first step of every job
- [ ] `disable-sudo-and-containers: true` (or `disable-sudo: true` if incompatible)
- [ ] `egress-policy` is omitted (defaults to `block`; use `audit` only while developing)

### Declare least-privilege permissions

- [ ] `permissions: {}` declared at workflow level
- [ ] Every job declares its own complete `permissions` block
- [ ] Permissions are listed lexicographically
- [ ] Permissions beyond `contents: read` have a trailing explanatory comment

### Declare least-privilege cache access

- [ ] `cache-mode` is declared at workflow level, unless the workflow must save the cache on a trusted trigger such as `push`
- [ ] `cache-mode: none` for workflows that do not use the GitHub Actions cache
- [ ] `cache-mode: read` for workflows that only use caches populated by other workflows
- [ ] `cache-mode` is never set to `write` or `write-only`
- [ ] Jobs that may save the cache and install project artifacts remove those artifacts afterwards; other jobs do not

### Use explicit runner versions

- [ ] Runner uses explicit version (not `ubuntu-latest`)

### Set a timeout on every job

- [ ] Every job declares `timeout-minutes`, directly below `runs-on`
- [ ] `timeout-minutes` follows `max(5, roundup5(max(2 * slowest success, 3 * median)))`
- [ ] The formula is based on at least 20 recent successful runs, excluding queueing time
- [ ] Jobs that install a toolchain or call a third-party service have a timeout of at least 10 minutes
- [ ] Matrix jobs use the largest result of the formula across all legs, or a matrix-dependent expression
- [ ] `if:` conditions and result mappings that distinguish `failure` from `cancelled` handle timed-out jobs deliberately

### Every step must have a name

- [ ] All steps have a `name:` field

### Use explicit `uses:` key

- [ ] Steps use `- uses:` syntax (not shorthand)

### Wrap `if:` expressions in `${{ }}`

- [ ] All `if:` conditions use `${{ }}` wrapping

### Never interpolate `${{ }}` expressions into `run:` or `script:` blocks

- [ ] No `${{ }}` expressions are interpolated into `run:` or `script:` blocks

### Omit action inputs that match their default value

- [ ] Action inputs that match their defaults are omitted

### Naming conventions

- [ ] Workflow names use imperative form (e.g., "Run mutation tests")
- [ ] Job IDs are short, lowercase identifiers (e.g., `build`, `validate`)
- [ ] Every job has a `name:` field, in imperative form, unique across the repository's workflows
- [ ] Step names use imperative form (e.g., "Install Harden-Runner")

### YAML formatting

- [ ] Bracket arrays use whitespace padding (`[ a, b ]`)

## Instruction File Conventions (`instructions.instructions.md`)

### Instruction files serve all agents and humans

- [ ] Each instruction is needed
- [ ] Each instruction is concise
- [ ] Each instruction is stated in one place

### `applyTo` frontmatter

- [ ] `applyTo` frontmatter is present and targets the right files

### Regenerate the review checklist after editing

- [ ] `./generate-review-checklist.sh` executed after instruction file changes

### Section headers must be review-compatible

- [ ] Every section header has an explicit `check:` annotation, or is self-evidently verifiable
- [ ] `check: skip` is used only for non-verifiable sections (context, background, parent groups)

### Bias towards multiple check annotations

- [ ] Sections with multiple verifiable requirements list multiple `check:` annotations

## Java Style Conventions (`java-style.instructions.md`)

### Collections and immutability

- [ ] Use Guava immutable collections
- [ ] Use Guava immutable collectors
- [ ] Use immutable types for parameters and return types
- [ ] Use builder pattern for conditional collection construction
- [ ] Use Guava `Multimap` instead of `Map<K, Collection<V>>`

### Nullability and optionals

- [ ] Prefer `Optional` over `@Nullable`
- [ ] Use JSpecify `@Nullable` and `@NullMarked`
- [ ] Use `requireNonNull` with a descriptive message
- [ ] Use `requireNonNullElse` instead of Guava's `firstNonNull`

### Functional style

- [ ] Favour early returns, simplest cases first
- [ ] Prefer ternary return over `if`/`return` blocks
- [ ] Prefer `Consumer<T>` sink parameters over mutable collection parameters
- [ ] Prefer streams over imperative loops
- [ ] Prefer method references over lambdas
- [ ] Do not pass `Stream` as a method parameter
- [ ] Inline single-use fields and variables

### Error Prone API usage

- [ ] New logic maximally reuses existing APIs
- [ ] Define matchers as `private static final` fields
- [ ] Prefer static `Matcher` fields over manual boolean predicate methods
- [ ] Prefer `instanceof` pattern matching over `Tree#getKind()`
- [ ] Compose matchers with `allOf()`, `anyOf()`, `not()`
- [ ] Use `ASTHelpers` qualified, not statically imported
- [ ] Use guard clauses for `Description.NO_MATCH`
- [ ] Avoid `compilesWithFix` in `BugChecker` implementations
- [ ] `VisitorState` comes last in method signatures

### Imports and formatting

- [ ] No wildcard imports
- [ ] Code formatted with `mvn fmt:format`

### Javadoc and comments

- [ ] Use `{@code}` and `{@link}` in Javadoc
- [ ] Use `<p>` for paragraph breaks
- [ ] Apply `@SuppressWarnings` to the smallest possible scope
- [ ] Use `/* ... */` for explanatory comments
- [ ] Use `// XXX:` for future work, not `// TODO:`
- [ ] Javadoc sentences must end with a period
- [ ] Always include `@param`, `@return`, and `@throws` tags
- [ ] Private methods generally do not need Javadoc

### Class structure and naming

- [ ] Prefer `final` classes and minimal visibility
- [ ] Fields are ordered: static final, static non-final, instance final, instance non-final
- [ ] Constants precede matchers, each group sorted lexicographically unless there is a clear alternative logical ordering, or a dependency forces another order
- [ ] Methods are ordered: constructors, static factory methods, overrides, then by usage order: first instance, then static
- [ ] No empty first line inside a class body
- [ ] Lists and members are sorted lexicographically, unless they clearly follow another order
- [ ] Utility classes are `final` with a private constructor
- [ ] Class and method names follow project naming conventions

### Java language features

- [ ] Multi-line strings use text blocks, except for sources passed as varargs in tests
- [ ] Use `instanceof` pattern matching
- [ ] Use switch expressions
- [ ] Use records for immutable data carriers
- [ ] Do not use `var`

### Guava utilities

- [ ] Use `Preconditions` for validation
- [ ] Use Guava collection utilities for set algebra

## Pull Request Conventions (`pull-request.instructions.md`)

### PR title

- [ ] PR title matches the commit message summary (without `(#N)`)

### Draft status

- [ ] PR opened by an AI agent is created as a draft, not marked ready for review

### Label

- [ ] PR has exactly one label from `.github/release.yml`

### Milestone

- [ ] PR targets the nearest upcoming milestone

### Reviewers

- [ ] PR does not manually assign reviewers

### Description format

- [ ] PR description contains a suggested commit message in a fenced code block
- [ ] PR description has no other text, unless reviewers need information that does not belong in the commit message

## Refaster Rule Conventions (`refaster-rules.instructions.md`)

### Refaster rule or `BugChecker`

- [ ] Refaster is used where it expresses the issue reliably, unless a `BugChecker` is clearly more concise

### Choosing the collection

- [ ] Rules live in the collection matching their `@AfterTemplate` target

### Rule file structure

- [ ] Rule classes use `static final class` (not `abstract`) unless `@Placeholder` is needed
- [ ] Javadoc follows "Prefer X over Y" format
- [ ] Javadoc qualifier is correct (deprecated, less efficient, etc.)
- [ ] `@BeforeTemplate`s use already-rewritten sub-expressions
- [ ] New rule has distinct `@AfterTemplate`
- [ ] New rule does not make existing rules redundant
- [ ] Sibling APIs are covered, or listed in an `XXX` comment
- [ ] Parameter names follow type-based naming conventions
- [ ] Rule class name is derived *only* from `@AfterTemplate` identifiers
- [ ] `@SuppressWarnings` entries have explanatory comments
- [ ] Behavior-changing rules have `<p><strong>Warning:</strong>` in Javadoc
- [ ] Known limitations are documented with `// XXX:` comments
- [ ] Type parameters are as wide as possible; wildcard bounds are eliminated
- [ ] Use the most specific return type

### Advanced patterns

- [ ] Prefer `Refaster.anyOf` over multiple `@BeforeTemplate` methods

### Test input file

- [ ] Test method names match inner class names exactly (`testFooBar` for `FooBar`)
- [ ] Test class is named `{Topic}RulesTest` (not `*TestInput`/`*TestOutput`)
- [ ] Dummy values follow canonical order: integers `1`, `2`, `3`, ...; strings `"foo"`, `"bar"`, `"baz"`, ...
- [ ] `elidedTypesAndStaticImports()` lists all replaced types/imports
- [ ] `elidedTypesAndStaticImports()` is omitted when there are no identifiers to list

### Collection registration

- [ ] Collection is registered in `RefasterRulesTest.java` `@ValueSource`
- [ ] `@ValueSource` entries are in alphabetical order

## Shell Script Conventions (`scripts.instructions.md`)

### Structure

- [ ] Script starts with `#!/usr/bin/env bash` and `set -e -u -o pipefail`
- [ ] Script has a header comment explaining its purpose

### Variables

- [ ] Variables use the correct casing convention
- [ ] All variable expansions are quoted with `"${var}"`
- [ ] Command substitutions use `$(...)` syntax

### Functions

- [ ] Functions use `function name() {` syntax with `local` for all variables

### Conditionals and tests

- [ ] Conditionals use `[ ]` (not `[[ ]]`)

### Error handling

- [ ] Optional arguments use `${1:-}` and required arguments use `${1:?message}`
- [ ] Error and usage messages use `echo "..." >&2`

### Temporary files

- [ ] Temporary files use `mktemp -d` with a `trap` cleanup handler

### Formatting

- [ ] Two-space indentation (no tabs)

## Skill File Conventions (`skills.instructions.md`)

### Skills are small and reference instruction files

- [ ] Skill file is small (under 50 lines) and references instruction files

### Skill naming convention

- [ ] Skill name matches heading slugified to lowercase kebab-case

### Skill description determines when the skill triggers

- [ ] Skill `description` clearly states when to use the skill

### Reference skills by slash-command name

- [ ] Skill references in prose use `` `/skill-name` `` as link text

## Testing Conventions (`testing.instructions.md`)

### General conventions

- [ ] Each new test case is clear and minimal, and covers something no other case does
- [ ] Each new test case fails if the logic it covers is removed
- [ ] New tests match existing ones in every aspect, also implicit ones
- [ ] New test cases are inserted where the existing order places them
- [ ] Sequential values are renumbered after inserting a test case
- [ ] Parallel groups of test cases are kept symmetric
- [ ] Ambiguity about the existing test case order is raised for discussion
- [ ] Test classes are `final` and named `{ClassName}Test`
- [ ] Prefer parameterized tests over multiple similar test methods
- [ ] Use distinct values per test line
- [ ] Use metasyntactic variable names
- [ ] Format test source strings with Google Java Format

### Documentation module testing

- [ ] `documentation-support` tests use `Compilation.compileWithDocumentationGenerator()`
- [ ] `documentation-support` tests verify JSON output with `Json.read()` and AssertJ
- [ ] `documentation-support` tests use `@TempDir` for temporary output directories

### Mutation testing

- [ ] Run mutation tests
- [ ] Kill every killable mutant
- [ ] Each condition in a composed `static final` matcher is covered by a test
- [ ] Document unkillable mutants
