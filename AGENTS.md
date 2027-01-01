# Agent Instructions

This file provides guidance to AI coding agents such as Claude Code, Google
Gemini, GitHub Copilot and OpenAI Codex when working with code in this
repository.

## Project overview

Error Prone Support is a Picnic-opinionated extension of Google's Error Prone
static analysis tool for Java. It provides additional `BugChecker`
implementations and Refaster rules that improve code quality, focusing on
maintainability, consistency, and avoidance of common pitfalls.

- **Maven Group ID**: `tech.picnic.error-prone-support`
- **License**: MIT
- **Docs**: https://error-prone.picnic.tech

See the [task-specific instructions][task-specific-instructions] below and the
files in `.github/instructions/` for detailed conventions.
[CONTRIBUTING.md][contributing] provides additional context for human
contributors (bug reporting, PR process, module overview).

This project's quality bar is as high as it gets, far above that of nearly all
other open source projects: what would pass review elsewhere is often not good
enough here. This holds both for what the code does and for how it is written,
and as much for tests as for the code under test:

- **Behaviour.** Checks and rules rewrite other people's code, so a rewrite
  that fails to compile, or that changes behaviour without saying so, is a
  defect even if only one obscure case triggers it. The same goes for a crash
  on any valid Java code. Find the edge cases, cover each with a test, and
  document any remaining change in behaviour with an `XXX` comment. Favour
  correctness and precision over speed.
- **Scope.** Leaving a case alone is always safe, so each supported case must
  be worth its code and tests. Common cases are, and so are rare ones that cost
  next to nothing or that keep the treatment of similar code consistent.
  Document an unsupported case with an `XXX` comment if users would expect it
  to be supported.
- **Code.** Code that works is only a first draft. Consistency and cleanliness
  are taken much further than is usual: solve the same problem the same way
  everywhere, down to naming, the order of members and test cases, and the
  phrasing of documentation. Follow the closest precedent; if you can improve
  on it, improve every instance, in a separate commit. Brevity and clarity
  matter greatly: every line, abstraction and word has to earn its place, yet
  nothing salient may be missing.

Existing code that falls short of this is not a precedent.

## Build commands

Building requires **JDK 25** (use `sdk env` with SDKMAN). The project targets
JDK 21.

```sh
# Standard build and install.
mvn clean install

# Fast build skipping checks.
mvn clean install -Dverification.skip

# Build with non-fatal warnings.
mvn clean install -Dverification.warn

# Format all code.
./format.sh

# Full build: first against vanilla Error Prone, then against Picnic fork with
# self-check.
./run-full-build.sh

# Apply Error Prone auto-fixes to this project.
./apply-error-prone-suggestions.sh

# Run mutation tests on changed code (vs. upstream default branch).
./run-branch-mutation-tests.sh
```

### Running a single test

```sh
mvn test -pl error-prone-contrib -Dtest=DirectReturnTest -Dverification.skip
```

Replace the module (`-pl`) and test class (`-Dtest=`) as needed. Other modules
are resolved from `~/.m2` instead of the working tree. If you changed any of
those, add `-am -Dsurefire.failIfNoSpecifiedTests=false`.

### Key Maven flags

- `-Dverification.skip`: disable non-essential plugins (fastest build).
- `-Dverification.warn`: make warnings non-fatal.
- `-Pself-check`: apply this project's checks against itself.

## Workflow

Implementation tasks must adhere to the following procedure:

1.  Read the [task-specific instructions][task-specific-instructions] for the
    files you will change.
    - Before adding a check or Refaster rule, search Error Prone's checks, this
      repository's code, and its issues and pull requests (including closed
      ones) for the same idea. If Error Prone already covers it, or an earlier
      attempt was rejected, ask the user before implementing it.
    - Look for generalizations too: an existing rule or check that could be
      extended to cover the case, or a broader one that would subsume both the
      new idea and existing code.
    - Before writing code, list the forms of code to support, including those
      that the request does not name, such as sibling APIs and other ways to
      write the same. Use code search (e.g., on GitHub) to see which ones
      occur, and how people write them. Then decide which are in scope.
    - For any non-trivial design choice that this repository's conventions do
      not settle, weigh the alternatives. Look up how other well-maintained
      open source projects solve the problem, and consult primary sources
      (documentation, source code, issue trackers) for best practices and
      pitfalls. Judge each option on its merits, not its popularity. If none is
      clearly best, present the trade-offs to the user, with links, before
      implementing one.
2.  Implement the desired changes and associated tests. When creating new files
    that must ultimately be committed, stage them immediately using
    `git add <file>`.
3.  Run the tests, and iterate until the tests pass.
4.  Commit your changes. Run `./format.sh` before this and every later commit.
    Follow the conventions in
    [`.github/instructions/commit-message.instructions.md`][commit-message].
5.  Critically review your changes (both code and tests). Go through the
    applicable sections of
    [`.github/instructions/review.instructions.md`][review] and verify each
    item.
6.  Review your changes again, using a separate subagent for each of these
    lenses, or a separate pass if you cannot launch subagents:
    - **Behaviour.** Run the code on unusual and extreme input; reading it is
      not enough. Does it crash, suggest code that does not compile, or do
      anything that its messages and documentation do not say?
    - **Purpose.** Who would write the flagged code deliberately, and what do
      they lose by following the advice? Which code with the same problem is
      missed?
    - **Repository.** What did the change make outdated or redundant? Consider
      other checks and rules, callers, documentation and recorded test results.
    - **Minimality.** Is each method, abstraction, conditional, comment and
      test case necessary? Would another design avoid the need for it? Reduce
      the change to its minimal correct form.

    Confirm each finding before acting on it, and check that the case it
    describes is in scope. Resolve it with as little code as possible, which
    can mean supporting less. Have the changed code reviewed again, until only
    minor findings remain.

7.  Commit your new changes (if any).
8.  Run a quick build using
    `mvn clean install -DskipTests -Dverification.skip`.
9.  Run `./run-branch-mutation-tests.sh` to determine mutation test coverage
    using Pitest (PIT) and resolve all surviving mutants listed in
    `<module>/target/pit-reports/mutations.csv`. See
    [`.github/instructions/testing.instructions.md`][testing] for guidance on
    interpreting results and documenting unkillable mutants.
10. If there are changes, commit them.
11. Run `./apply-error-prone-suggestions.sh` to clean up the code and inspect
    the resultant changes using `git diff`.
    - If this command fails, try to understand why and fix the issue.
    - If there are changes, validate that they make sense. If not, and they are
      due to newly introduced changes, undo the changes and attempt to fix the
      bug.
12. Once again, if there are changes, commit them.
13. Run `./run-full-build.sh` and attempt to resolve any build failures. Be
    efficient by attempting to resolve multiple warnings and errors in one go.
    - If the changes affect what checks or rules match or suggest, then also
      run the integration tests, using
      `./integration-tests/<project>.sh --sync` for each project. These are
      slow, so do not run them earlier. Inspect the updated expected results
      using `git diff`. If a difference is not intended, undo it and fix its
      cause.
14. If applicable, commit changes once more.

Do not push, or open a pull request, unless asked. Do not fix unrelated faults
either: report them, along with skipped steps and unresolved findings, to
whoever assigned the task.

## Improving this repository for agents

After completing a task, mention improvements only if you hit significant
concrete friction during it, such as:

- A command, script or convention you had to discover by trial and error.
- Documentation that was missing, outdated or contradicted the code.
- A setup or tooling gap that cost you noticeable time.

Keep it to a short note at the end of your reply: what slowed you down, and
where the fix belongs (preferably an automated check; otherwise `AGENTS.md`, an
instruction file or a skill).

Rules:

- Skip it entirely if nothing slowed you down. Do not pad.
- Only suggest. Do not edit `AGENTS.md`, instruction files, skills or build
  tooling for this purpose unless the user asks.
- Do not repeat a suggestion you already made in the same session.

## Skills

Skills in `.agents/skills/` provide focused guidance for specific task types.
Invoke them by name (e.g., `/write-java-code` in Claude Code) or let the agent
platform activate them automatically based on context.

**Implementation:** [`bug-checker`][skill-bug-checker],
[`refaster-rule`][skill-refaster-rule],
[`write-java-code`][skill-write-java-code],
[`write-documentation`][skill-write-documentation],
[`write-github-actions-workflow`][skill-write-github-actions-workflow],
[`write-shell-script`][skill-write-shell-script].

**Workflow:** [`write-commit-message`][skill-write-commit-message],
[`open-pull-request`][skill-open-pull-request],
[`upgrade-dependency`][skill-upgrade-dependency].

**Validation:** [`review-changes`][skill-review-changes],
[`run-mutation-tests`][skill-run-mutation-tests],
[`apply-self-check`][skill-apply-self-check],
[`finalize-changes`][skill-finalize-changes].

## Code style

When writing or modifying Java code in this repository, follow the conventions
in [`.github/instructions/java-style.instructions.md`][java-style].

When writing or modifying tests, also follow
[`.github/instructions/testing.instructions.md`][testing].

## Task-specific instructions

When working on Refaster rules (files with `*/refasterrules/*` paths), read
[`.github/instructions/refaster-rules.instructions.md`][refaster-rules] for
detailed conventions.

When working on `BugChecker` implementations (files with `*/bugpatterns/*`
paths), read
[`.github/instructions/bug-checkers.instructions.md`][bug-checkers] for
detailed conventions.

When working on GitHub Actions workflows (files in `.github/workflows/`), read
[`.github/instructions/github-actions.instructions.md`][github-actions] for
detailed conventions.

When working on shell scripts (`*.sh`), read
[`.github/instructions/scripts.instructions.md`][scripts] for detailed
conventions.

## Writing conventions

When writing or editing documentation (Markdown files, comments), follow
[`.github/instructions/documentation.instructions.md`][documentation].

When writing or editing instruction files, also follow
[`.github/instructions/instructions.instructions.md`][instructions].

When writing or editing skill files, follow
[`.github/instructions/skills.instructions.md`][skills].

For the conventions governing agent configuration files themselves, see
[`.github/instructions/agents.instructions.md`][agents].

Whenever creating a commit, follow
[`.github/instructions/commit-message.instructions.md`][commit-message].

When creating a pull request, follow
[`.github/instructions/pull-request.instructions.md`][pull-request] for title,
label, milestone, reviewer, and description conventions.

[agents]: .github/instructions/agents.instructions.md
[bug-checkers]: .github/instructions/bug-checkers.instructions.md
[commit-message]: .github/instructions/commit-message.instructions.md
[contributing]: CONTRIBUTING.md
[documentation]: .github/instructions/documentation.instructions.md
[github-actions]: .github/instructions/github-actions.instructions.md
[instructions]: .github/instructions/instructions.instructions.md
[java-style]: .github/instructions/java-style.instructions.md
[pull-request]: .github/instructions/pull-request.instructions.md
[refaster-rules]: .github/instructions/refaster-rules.instructions.md
[review]: .github/instructions/review.instructions.md
[scripts]: .github/instructions/scripts.instructions.md
[skill-apply-self-check]: .agents/skills/apply-self-check/SKILL.md
[skill-bug-checker]: .agents/skills/bug-checker/SKILL.md
[skill-finalize-changes]: .agents/skills/finalize-changes/SKILL.md
[skill-open-pull-request]: .agents/skills/open-pull-request/SKILL.md
[skill-refaster-rule]: .agents/skills/refaster-rule/SKILL.md
[skill-review-changes]: .agents/skills/review-changes/SKILL.md
[skill-run-mutation-tests]: .agents/skills/run-mutation-tests/SKILL.md
[skill-upgrade-dependency]: .agents/skills/upgrade-dependency/SKILL.md
[skill-write-commit-message]: .agents/skills/write-commit-message/SKILL.md
[skill-write-documentation]: .agents/skills/write-documentation/SKILL.md
[skill-write-github-actions-workflow]:
  .agents/skills/write-github-actions-workflow/SKILL.md
[skill-write-java-code]: .agents/skills/write-java-code/SKILL.md
[skill-write-shell-script]: .agents/skills/write-shell-script/SKILL.md
[skills]: .github/instructions/skills.instructions.md
[task-specific-instructions]: #task-specific-instructions
[testing]: .github/instructions/testing.instructions.md
