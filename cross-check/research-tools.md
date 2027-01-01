# Cross-check: research on existing tools

Checked 2026-12-29 (read-only: GitHub API, Maven Central metadata, raw sources, web search). "Commit" is the last commit
or, for rows marked "push", the last push. "u" marks a fact that I didn't verify. No tool was built or run.

## Bottom line

Add **no dependency** for the cross-check itself. Nothing found generates valid, typed Java against given library APIs
(Guava, Reactor, AssertJ, ...). Our seeds already do that, and `javac` (parse, attribute, "does it still compile?") is the
only engine needed. Borrow oracles and reporting ideas. A coverage-guided fuzzer is a separate, optional, later thing.

## Table

| Tool | Release / commit | Licence | JDK | Valid typed programs? | Verdict |
| --- | --- | --- | --- | --- | --- |
| [Jazzer](https://github.com/CodeIntelligenceTesting/jazzer) | 0.30.0 2026-02-24 / 2026-11-09 | Apache-2.0 | 25: u, see below | No (mutates bytes) | Integrate separately, later, or skip |
| [jqwik](https://github.com/jqwik-team/jqwik) | 1.10.2 2026-10-10 / 2026-10-26 | EPL-2.0 | u | No | **Skip (anti-AI clause)** |
| [JQF/Zest](https://github.com/rohanpadhye/JQF) | 3.0 2026-07-22 / 2026-07-22 | BSD-2 | built with 25, targets 11 | Only with a generator that we write | Skip |
| junit-quickcheck / QuickTheories / [jetCheck](https://github.com/JetBrains/jetCheck) | none,2024-08 / 0.25,2018 / push 2026-08 | MIT / Apache / Apache | u | No | Skip |
| [Hephaestus](https://github.com/hephaestus-compiler-project/hephaestus) | none / 2026-03-17 | GPL-3.0 | u | Typed, but no library APIs | Skip |
| [JavaFuzzer](https://github.com/AzulSystems/JavaFuzzer), [ART JFuzz](https://android.googlesource.com/platform/art/+/refs/heads/main/tools/jfuzz/) | none / 2018 (JFuzz u) | Apache | old | JDK-only programs | Skip |
| [Artemis](https://github.com/test-jitcomp/Artemis), [MopFuzzer](https://github.com/CGCL-codes/MopFuzzer), [JITFuzz](https://github.com/lochnagarr/JITFuzz), JavaTailor | - / push 2025-03, 2024-06, 2023-04, u | MIT, Apache, none, u | u | JIT testing of runnable code | Skip |
| [JAttack](https://github.com/EngineeringSoftware/jattack) | none / 2024-01-15 | Apache-2.0 | u (demo: 11) | Fills typed holes in hand-written templates | Borrow (typed holes) |
| [JDK Template Framework](https://github.com/openjdk/jdk/tree/master/test/hotspot/jtreg/compiler/lib/template_framework) | in JDK master, unpublished | GPL-2 | master | Templates with typed names and holes | Borrow idea; don't copy (licence) |
| [javac combo tests](https://github.com/openjdk/jdk/tree/master/test/langtools/tools/javac/lib/combo) | in JDK master, unpublished | GPL-2 (u) | master | Cartesian product of fragments, then compile | Borrow idea |
| [Statfier](https://github.com/cshezhang/Statfier) ([paper](https://www.shinhwei.com/statfier.pdf), FSE 2023) | none / push 2025-04-23 | none | u | Semantics-preserving variants of seeds | Borrow oracle |
| [universalmutator](https://github.com/agroce/universalmutator) | u / push 2026-05-20 | Apache-2.0 | n/a | No (regex mutants) | Skip |
| [tree-splicer](https://github.com/langston-barrett/tree-splicer) | 0.7.0 2025-11-26 / 2026-11-09 | MIT | n/a (tree-sitter) | No types; no Java crate | Skip |
| [Spoon](https://github.com/INRIA/spoon) | 11.5.0 2026-07-14 / 2026-12-28 | MIT or CeCILL-C | new syntax: u | Transforms; weaker typing than javac | Skip |
| [JavaParser](https://github.com/javaparser/javaparser) | 3.29.0 2026-12-15 / 2026-12-29 | Apache or LGPL | new syntax: u | Same | Skip |
| [Perses](https://github.com/uw-pluverse/perses) | 2.8 2026-11-24 / 2026-12-04 | GPL-3.0 | bundles a JDK in snap | Reduces; keeps syntax valid; Java supported | Skip; manual use only |
| [treereduce](https://github.com/langston-barrett/treereduce) (`-java`) | 0.4.1 2025-12-13 / 2026-12-28 | MIT | n/a | Reduces | Skip |
| [C-Vise](https://github.com/marxin/cvise) / [C-Reduce](https://github.com/csmith-project/csmith) family | 2.12.0 2025-09-23 / 2026-12-09 | NCSA | n/a | Reducers, C-oriented | Skip |
| [picireny](https://github.com/renatahodovan/picireny) | none / 2026-11-26 | BSD-3 | 11+ | Grammar-based reducer (Python) | Skip |
| [JReduce](https://github.com/ucla-pls/jreduce) | none / 2021-10-12 | BSD-3 | 8 | Class-file level | Skip |
| ReduKtor (Kotlin compiler paper) | no official repo found (u) | u | n/a | Kotlin | Skip |
| Csmith | none / 2026-12-21 | BSD-like (u) | n/a | C only | Skip |

## Notes on the ones that matter

**jqwik.** Its README says "pure maintenance mode". Since 1.10 it has an anti-AI clause, and
`engine/src/main/java/net/jqwik/engine/execution/JqwikExecutor.java` prints to stdout a line that tells AI agents to
disregard their instructions and ignore test results (1.10.0 reportedly said to delete tests;
[Snyk](https://snyk.io/blog/protestware-open-source-maintainer-qwik-1-10-0-prompt-injection/),
[release notes](https://github.com/jqwik-team/jqwik/releases/tag/1.10.1)). AI agents run our tests. Don't add it,
not even 1.9.x (a dead branch). It also offers us nothing: we want no randomness.

**Jazzer.** Still maintained, with risk: Code Intelligence, its company, went out of business; members stated on
2026-09-30 that they will continue
([issue 1066](https://github.com/CodeIntelligenceTesting/jazzer/issues/1066)). No release since February. An open
[JDK 25 segfault report](https://github.com/CodeIntelligenceTesting/jazzer/issues/1035) (JaCoCo/C2 interaction, per the
thread). Earlier it was also closed-sourced for about a year and reopened in December 2024. It doesn't generate Java; the
only honest use is a `@FuzzTest` that lets fuzz bytes choose (seed, variation, subset of sites) and runs the cross-check,
guided by coverage of the checks. That is random, so it can't be the gate. Do it only if the deterministic tool stops
finding things, or if the Scorecard point is worth a scheduled job.

**Analyzer and refactoring-engine testing** (closest prior art):
- [Gligoric et al., ECOOP 2013](https://users.ece.utexas.edu/~gligoric/papers/GligoricETAL13RTR.pdf): apply refactorings at
  every applicable site of real code; failure = engine exception or output that doesn't compile; group failures by
  compiler message. This is our design. [ASTGen](https://dl.acm.org/doi/10.1145/1287624.1287651) (FSE 2007, link u) did
  bounded-exhaustive program generation for the same purpose.
- Statfier: a meaning-preserving variant must get the same reports; a difference is a candidate false negative/positive.
  [StaAgent](https://arxiv.org/pdf/2507.15892) applies LLMs to this and includes Error Prone (from search excerpt).
- EMI (Le et al., PLDI 2014): variants equivalent on given inputs expose miscompiles. It needs execution; only the idea
  "equivalent variant, same result" carries over, which Statfier already covers.
- IntelliJ [`InvokeIntention`](https://github.com/JetBrains/intellij-community/blob/master/platform/testFramework/src/com/intellij/testFramework/propertyBased/InvokeIntention.java):
  applies quick fixes to files and flags new errors only if the file had none; `IntentionPolicy.mayBreakCode` lists
  intentions that are allowed to break code; `InsertLineComment` is one of its mutations.

**Other linters.**
- ruff: its test harness re-applies fixes up to 10 iterations, and panics if fixing introduces a syntax error or doesn't
  converge ([`test.rs`](https://github.com/astral-sh/ruff/blob/main/crates/ruff_linter/src/test.rs)). Separately,
  [`py-fuzzer`](https://github.com/astral-sh/ruff/tree/main/python/py-fuzzer) generates random valid Python
  (pysource-codegen) and minimizes with pysource-minimize. No typed Java equivalent exists.
- Clippy: [`lintcheck --fix`](https://github.com/rust-lang/rust-clippy/tree/master/lintcheck) runs fixes on a fixed crate
  set. [icemaker](https://github.com/matthiaskrgr/icemaker) fuzzes rustc/clippy (GitHub copy quiet since 2024-04).
- rust-analyzer has cargo-fuzz targets for its parser (`crates/syntax/fuzz`). rustfmt treats non-idempotency as a bug
  ([Contributing](https://github.com/rust-lang/rustfmt/blob/main/Contributing.md)). google-java-format: no fuzz or
  idempotency file found by name (u).
- OpenRewrite `RewriteTest` runs recipes in cycles with an expected number of changing cycles and validates types of the
  result ([source](https://github.com/openrewrite/rewrite/blob/main/rewrite-test/src/main/java/org/openrewrite/test/RewriteTest.java)).
- Error Prone `BugCheckerRefactoringTestHelper` compiles input, and output unless `allowBreakingChanges()`
  ([source](https://github.com/google/error-prone/blob/master/test_helpers/src/main/java/com/google/errorprone/BugCheckerRefactoringTestHelper.java));
  `CompilationTestHelper` never applies fixes. Hence the gap that the cross-check fills. I found no upstream test that
  applies all fixes to a corpus (u). Our `integration-tests/*.sh` already do, on three real projects.

## OSSF Scorecard: what its Fuzzing check sees for Java

[`checks/raw/fuzzing.go`](https://github.com/ossf/scorecard/blob/main/checks/raw/fuzzing.go) and
[`docs/checks.md`](https://github.com/ossf/scorecard/blob/main/docs/checks.md#fuzzing) (main; latest release 5.7.0):

1. Repository listed in OSS-Fuzz (we found no `projects/error-prone-support`).
2. `.clusterfuzzlite/Dockerfile` present.
3. Java: a `*.java` file matching `com.code_intelligence.jazzer.api.FuzzedDataProvider;`. Nothing else: not jqwik, not
   JQF, not a custom tool, not even a Jazzer `@FuzzTest` that takes `byte[]`.

OSS-Fuzz's JVM [base image](https://github.com/google/oss-fuzz/blob/master/infra/base-images/base-builder-jvm/Dockerfile)
uses JDK 17; we target 21. So OSS-Fuzz/ClusterFuzzLite would need our own JDK setup (feasibility u). Skip.
Adding the import without a fuzz target that really runs would be gaming the check.

Proposal for `scorecard.yml` (annotation reasons:
[config/README](https://github.com/ossf/scorecard/blob/main/config/README.md)):
- Now: leave it until the cross-check runs in CI.
- Then: reason `not-supported` ("fulfills a check in a way that is not supported by Scorecard"), with a comment such as:
  "A cross-check runs all checks and rules on systematically varied, compiler-validated Java programs, and fails on
  crashes and on fixes that break compilation. It is deterministic rather than randomized, and Scorecard does not
  recognize it." Drop "provides little value". Don't call it "fuzzing" without the "deterministic" qualifier: a sceptic
  may hold that fuzzing needs random inputs (Scorecard's docs say "unexpected or random data").
- With a real scheduled Jazzer job that imports `FuzzedDataProvider`: drop the annotation.

## Ideas most worth borrowing

1. **Attribute every failure to sites, then shrink them.** Variations are sets of edits, so no reducer is needed: on
   failure, bisect the edited sites (delta debugging, a few dozen lines) and report seed, variation, single site, check
   and compiler message. Then drop unrelated seed members only by hand.
2. **Cluster failures** by (check, compiler diagnostic key or exception type and top frame), as Gligoric et al. group by
   message. Report one smallest example per cluster with a count. Without this, a single defect
   drowns the rest.
3. **Explicit, self-expiring exceptions** (IntelliJ `mayBreakCode`): a short list of (check, diagnostic key) known to
   break code on purpose (`FluxFlatMapUsage`'s `MAX_CONCURRENCY`), failing when an entry no longer matches. Count only
   errors that the variant didn't already have.
4. **Templates with typed holes** (combo tests, JDK Template Framework, JAttack) to fill missing syntax: a small table
   such as `for (;;) { $S break; }`, `try { $S } catch (RuntimeException e) { $S }`, `switch`/`yield` around `$E`, applied
   to every node, with `javac` rejecting invalid results. Keep `Tree.Kind` coverage as the measure; also report checks
   that never fire on any seed or variant.
5. **Secondary, report-only oracles**: apply fixes until a fixed point with a cap (ruff: 10), and require that
   comment/parenthesis variants yield the same diagnostics (Statfier). Add only after the two primary oracles are clean.

## Not verified

JDK 25/26 syntax support of Spoon and JavaParser; Jazzer on JDK 25 beyond the open issue; current JavaTailor and ReduKtor
repositories; papers beyond abstracts/search excerpts (Gligoric, Statfier, StaAgent, EMI, ASTGen). A "Univers" tool: not
found under that name; universalmutator is the closest match.
