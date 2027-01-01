# OSSF Scorecard "Fuzzing" and the cross-check (checked 2026-12-29)

Sources: scorecard v5.7.0 = [d7552fb] (latest tag; also what our `scorecard-action` v2.6.0 pins) and main
`9ecc06bd`. `checks/raw/fuzzing.go`, `probes/fuzzed/impl.go`, `checks/evaluation/fuzzing.go`, `config/`, `sarif.go`,
`check_result.go`, `clients/ossfuzz` do not differ between the two (main changes in `probes/fuzzed/def.yml` are cosmetic).
Permalink base: `S=https://github.com/ossf/scorecard/blob/d7552fb3cdc05e9f6426177d3328887304fce554`

## 1. What is recognized
- Java: exactly one signal ([S/checks/raw/fuzzing.go#L159-L165]):
  `filePatterns: []string{"*.java"}`, `funcPattern: \`com.code_intelligence.jazzer.api.FuzzedDataProvider;\``.
  - A line regex (`regexp.MustCompile`, [#L341]); dots unescaped. Any `.java` file, matched on base name, anywhere.
    No check that it is a test or ever runs.
  - `import com.code_intelligence.jazzer.junit.FuzzTest;` alone does NOT match, though `@FuzzTest` is Jazzer's
    documented JUnit style. Nor do `fuzzerTestOneInput(byte[])`, wildcard or static imports.
  - jqwik, JQF, junit-quickcheck: not recognized (no pattern anywhere in the file).
  - Also listed in [S/docs/checks/fuzzing/README.md#L9-L10] (not in `docs/checks.md`, whose list omits Java).
- Language gate: only "prominent" languages (LoC >= average/4, [#L360-L388]) are searched; Java is ~99% here.
- ClusterFuzzLite: `.clusterfuzzlite/Dockerfile` with at least one non-`#`, non-blank line ([#L256-L270]).
- OSS-Fuzz: repo URI equals a `main_repo` in `oss-fuzz-build-logs.storage.googleapis.com/status.json`
  ([#L272-L287], [S/clients/ossfuzz/client.go#L81-L120]). We are not listed (0 hits).
- Score: binary. Any one detection => 10, else 0 ([S/checks/evaluation/fuzzing.go#L39-L59]). Risk "Medium".
- We use none of these (`git grep` for jazzer, jqwik, JQF, quickcheck, FuzzTest, clusterfuzz: nothing).

## 2. Maintainer annotations
- Location, first that opens wins, valid or not: `scorecard.yml`, `scorecard.yaml`, `.scorecard.yml`,
  `.scorecard.yaml`, `.github/scorecard.yml`, `.github/scorecard.yaml` ([S/pkg/scorecard/scorecard.go#L200-L220]).
- Schema: `annotations: [{checks: [<name>], reasons: [{reason: <value>}]}]` ([S/config/annotations.go],
  [S/config/README.md#L5-L46]). An invalid reason or check name voids the whole file (logged only).
- No free-text field. YAML comments are allowed but never shown; unknown keys are not read.
- Values ([S/config/README.md#L48-L58]); the text shown is the fixed `Doc()` string
  ([S/config/annotations.go#L57-L72]):

| reason | shown text |
|---|---|
| test-data | "The files or code snippets are only used for test or example purposes." |
| remediated | "The dangerous files or code snippets are necessary but remediations were already applied." |
| not-applicable | "The check or probe is not applicable in this case." |
| not-supported | "The check or probe is fulfilled but in a way that is not supported by Scorecard." |
| not-detected | "...fulfilled but in a way that is supported by Scorecard but it was not detected." |

- Score: unchanged; aggregate scoring does not read annotations. Ignored for a check scoring 10
  ([S/checker/check_result.go#L263-L291]).
- Shown: CLI/`serve` with `--show-annotations` only. The action publishes with `Annotations: false // TODO`
  (scorecard-action v2.6.0 `internal/scorecard/format.go`), and our live API result
  (`api.securityscorecards.dev/projects/github.com/PicnicSupermarket/error-prone-support`, 2026-12-28, score 8.9) has
  Fuzzing = 0, "project is not fuzzed", no annotation, also with `?show_annotations=true`. No "annotation" string in the
  web viewer bundle (`ossf/scorecard-webapp` ba1c47f).
- SARIF: not shown either; an annotated check is **omitted** ([S/pkg/scorecard/sarif.go#L673-L676]). Effect here:
  code-scanning alert 35 (Fuzzing, open since 2023-04-16) turned "fixed" on 2026-09-20, the day of the annotation.
- So the annotation's one practical effect is to silence our alert; the public sees a plain 0.

## 3. Our file today (`scorecard.yml`)
```
 5  - checks:
 6      - fuzzing
 7    reasons:
 8      # This project is a compile-time static analysis/refactoring tool. It has
 9      # no network-facing surface and does not parse untrusted inputs, so
10      # fuzzing provides little value.
11      - reason: not-applicable
```
Added in `882c12026` (2026-09-20, PR #2367, "Mark fuzzing as not applicable to this project"); the
file has no other commit; the PR body gives no further rationale.

## 4. Options once the cross-check exists
| Option | Would a sceptic find it untrue? |
|---|---|
| Keep as is | Yes. "Little value" is contradicted by a tool we built to find crashes and broken fixes on generated input. "Does not parse untrusted inputs" is already debatable: a compiler plugin parses whatever code a PR contains. Scorecard cannot know either way. |
| `not-supported`, accurate comment | Defensible, not beyond dispute. Scorecard itself counts property-based testing that generates instances "randomly or exhaustively" ([S/checks/raw/fuzzing.go#L397-L401]). But its docs define fuzzing as "feeding unexpected or random data" ([S/docs/checks.md#L358-L359]); we have no randomness or coverage guidance, and "exhaustive" only holds within a bounded set of variations. |
| `not-detected` | Untrue: means a supported tool is in use but missed. |
| `test-data`, `remediated` | Untrue / meaningless. |
| Remove annotation | Nothing to dispute. Score unchanged; the code-scanning alert reopens (can be dismissed by hand, with free text). |
| Real Jazzer target | Alert closes and score becomes 10; annotation must go (ignored at 10). |

Recommendation: change it in the PR that makes the cross-check run in CI, not before. Use `not-supported`
(confidence: medium; drivers: whether deterministic bounded-exhaustive testing counts as "fuzzing"). If that stretch is
unwelcome, remove the annotation; do not keep `not-applicable`. Proposed text:
```yaml
  - checks:
      - fuzzing
    reasons:
      # None of the fuzzers that Scorecard detects is used. Instead, the
      # cross-check runs all checks on the test code of all other checks and on
      # systematically generated syntactic variations thereof, and fails upon
      # crashes and uncompilable fixes. It uses neither randomness nor coverage
      # guidance.
      - reason: not-supported
```
Verify the wording against what gets merged (e.g. whether Refaster rules are included).

## 5. Gaming, and an honest integration
- A token test would be gaming: since detection is a line regex, one `FuzzedDataProvider` import in any `.java` file
  moves 0 -> 10, running or not. A trivial Jazzer test is the same thing with more steps. jqwik would not even score.
- Honest version (separate work, not a condition for the cross-check): one Jazzer `@FuzzTest` whose
  `FuzzedDataProvider` picks a seed snippet and a sequence of the cross-check's transformations, with the same oracle
  (no crash, fixes compile). Coverage guidance then explores compositions that bounded enumeration does not. Needs:
  a seed corpus (else the regular test run replays little), a time-boxed scheduled fuzzing run (workflow or
  ClusterFuzzLite, which supports JVM), and triage ownership. Unverified: that Jazzer instrumentation works well with
  in-process javac/Error Prone, and throughput (compilation per input is slow). Try a spike; adopt only if it finds
  something the deterministic run does not. Jazzer is maintained (not archived; v0.30.0, 2026-02-24).
- OSS-Fuzz requires "a significant user base and/or be critical to the global IT infrastructure"; unlikely fit.
- Avoid jqwik regardless: since 1.10 it has an "Anti-AI Usage Clause"
  (https://jqwik.net/docs/current/user-guide.html#anti-ai-usage-clause) and prints text to stdout on each test run that
  instructs AI agents to ignore results; its README also says "pure maintenance mode".

## Not verified
- Code-scanning re-opening after removal is inferred from alert 35's history, not tested.
- Web viewer: only a string search of the built bundle. No Scorecard run of our own was made.
- Whether JQF / junit-quickcheck are otherwise maintained was not checked.

[d7552fb]: https://github.com/ossf/scorecard/tree/d7552fb3cdc05e9f6426177d3328887304fce554
