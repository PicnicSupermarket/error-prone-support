# Ideas, drafts and spikes

Plans, design notes, draft pull request texts and experimental code for Error
Prone Support, kept here so that they don't get lost. This branch shares no
history with `master`, has no build, and must not be merged.

Everything here is a snapshot of 2027-01-01. Most of it was written with an AI
coding agent and hasn't been fully reviewed by a maintainer: check a claim
before relying on it. "I" in these texts is often that agent. Line numbers and
commit hashes refer to `master` in late December 2026. Branches that are
mentioned may not have been pushed yet.

## Index

| Path | Contents |
|---|---|
| [`backlog.md`](backlog.md) | Short list of ideas without a design |
| [`pull-requests.md`](pull-requests.md) | Draft descriptions for pushed branches without a pull request |
| [`design-notes/`](design-notes) | Decisions and rejected alternatives, mostly for these branches |
| [`refaster-extensions.md`](refaster-extensions.md) | Triage of the Refaster ideas in `error-prone-contrib/README.md` |
| [`cross-check/`](cross-check) | Applying each check's fixes to synthetic code, to find fixes that don't compile; includes research on existing tools |
| [`hot-code/`](hot-code) | Letting Refaster rules behave differently in performance-critical code |
| [`refaster-mutation-testing/`](refaster-mutation-testing) | Mutating Refaster rules to find gaps in their tests |
| [`rule-tests-and-benchmarks/`](rule-tests-and-benchmarks) | Generating behavior tests and JMH benchmarks from Refaster rules |
| [`static-matcher-mutation/`](static-matcher-mutation) | Mutating `static final Matcher` fields using Pitest |
| [`upstream/`](upstream) | Drafts of issues and pull requests for Error Prone and Pitest; `*-evidence.md` lists affected public code |

## Spikes

The code in the `spike/` directories, and `hot-code/spike.diff`, shows that an
idea works. It isn't maintained, and doesn't meet this project's standards.

- `hot-code/spike.diff` applies to 1e35f00f3 on the
  `sschroevers/refaster-non-statements` branch.
- The other spikes run against a local build of this project. They need its
  class path, and the `--add-exports` flags for `javac` in `.mvn/jvm.config`.
- `rule-tests-and-benchmarks/spike/run.sh` runs the behavior tests, and
  `spike/benchmarks/run.sh` next to it the benchmark generator.
- `Refaster.java` in `rule-tests-and-benchmarks/` is a replacement written for
  that spike, not a copy of Error Prone's class.
- `upstream/refaster-class-literal.patch` changes [Error Prone][error-prone]
  (Apache License 2.0), and applies to its commit b0cb60f6c.

[error-prone]: https://github.com/google/error-prone
