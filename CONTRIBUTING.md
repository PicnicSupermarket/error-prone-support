# Contributing

Thank you for checking this document! This project is free software, and we
(the maintainers) encourage and value any contribution.

Here are some guidelines to help you get started.

## 🐛 Reporting a bug

Like any non-trivial piece of software, this library is probably not bug-free.
If you found a bug, feel free to [report the issue][error-prone-support-issues]
on GitHub.

Before doing so, please:

- Verify that the issue is reproducible against the latest version of the
  project.
- Search through the existing set of issues to see whether the problem is
  already known. With some luck a solution is already in place, or a workaround
  may have been provided.

When filing a bug report, please include the following:

- Any relevant information about your environment: the operating system, the
  output of `java --version`, and the versions of Error Prone and Error Prone
  Support you're using.
- A description of what is going on (e.g. logging output, stacktraces) and of
  the behavior you expected.
- A minimum reproducible example, so that other developers can try to reproduce
  (and optionally fix) the bug.
- Any additional information that may be relevant.

The GitHub web UI presents these items as an [issue form][bug-report-form]. If
you file the issue some other way (e.g. using the GitHub CLI), please use the
same headings as that form.

## 💡 Reporting an improvement

If you would like to see an improvement, you can file a [GitHub
issue][error-prone-support-issues]. This is also a good idea when you're
already working towards opening a pull request, as this allows for discussion
around the idea.

## 🚀 Opening a pull request

All submissions, including submissions by project members, require approval by
at least two reviewers. We use [GitHub pull
requests][error-prone-support-pulls] for this purpose.

Before opening a pull request, please check whether there are any existing
(open or closed) issues or pull requests addressing the same problem. This
avoids double work or lots of time spent on a solution that may ultimately not
be accepted. When in doubt, make sure to first raise an
[issue][error-prone-support-issues] to discuss the idea.

To the extent possible, the pull request process guards our coding guidelines.
Some pointers:

- Try to make sure that the
  [`./run-full-build.sh`][error-prone-support-full-build] script completes
  successfully, ideally before opening a pull request. See the [development
  instructions][error-prone-support-developing] for details on how to
  efficiently resolve many of the errors and warnings that may be reported. (In
  particular, make sure to run [`./format.sh`][error-prone-support-format] and
  [`./apply-error-prone-suggestions.sh`][error-prone-support-patch].) That
  said, if you feel that the build fails for invalid or debatable reasons, or
  if you're unsure how to best resolve an issue, don't let that discourage you
  from opening a PR with a failing build; we can have a look at the issue
  together!
- Checks should be _topical_: ideally they address a single concern.
- Where possible checks should provide _fixes_, and ideally these are
  completely behavior-preserving. In order for a check to be adopted by users
  it must not "get in the way". So for a check that addresses a relatively
  trivial stylistic concern it is doubly important that the violations it
  detects can be auto-patched.
- Make sure you have read Error Prone's [criteria for new
  checks][error-prone-criteria]. Most guidelines described there apply to this
  project as well, except that this project _does_ focus quite heavy on style
  enforcement. But that just makes the previous point doubly important.
- Make sure that a check's [(mutation) test
  coverage][error-prone-support-mutation-tests] is or remains about as high as
  it can be. Not only does this lead to better tests, it also points out
  opportunities to simplify the code.
- Please restrict the scope of a pull request to a single feature or fix. Don't
  sneak in unrelated changes; instead just open more than one pull request 😉.

## 🔧 Development guide

This section describes the project's architecture, development patterns, and
testing conventions.

### Project module overview

- `error-prone-contrib`: Contains the main bug checkers and Refaster rules.
- `error-prone-experimental`: Contains experimental bug checkers.
- `error-prone-guidelines`: Contains bug checkers that enforce project-specific
  guidelines checks.
- `error-prone-utils`: Contains shared utilities (`MoreASTHelpers`,
  `SourceCode`, `Documentation`, etc.)
- `refaster-compiler`: Contains a custom Refaster rule compiler.
- `refaster-runner`: Contains a Bug Checker that applies Refaster rules found
  on the classpath.
- `refaster-support`: Contains custom annotations and parameter matchers for
  Refaster rules.
- `refaster-test-support`: Contains testing utilities for Refaster rules.
- `documentation-support`: Contains documentation generation helpers.

### `BugChecker` development

Bug checkers live in `error-prone-contrib`, `error-prone-experimental`, and
`error-prone-guidelines`. External contributors will generally want to improve
or introduce checkers in `error-prone-contrib`. See
[`.github/instructions/bug-checkers.instructions.md`][bug-checkers] for the
conventions covering checker implementation, testing, and advanced patterns.

### Refaster rule development

Refaster rules live in
`error-prone-contrib/src/main/java/tech/picnic/errorprone/refasterrules/`. See
[`.github/instructions/refaster-rules.instructions.md`][refaster-rules] for the
conventions covering rule implementation, testing, and advanced patterns.

### Testing conventions

See [`.github/instructions/testing.instructions.md`][testing] for detailed
testing conventions, including patterns for bug checker tests, Refaster rule
tests, utility/matcher tests, and mutation testing requirements.

### Code style and key utilities

See [`.github/instructions/java-style.instructions.md`][java-style] for
detailed code style conventions and a list of key utilities from the
`error-prone-utils` module.

## 📦 Releasing

Maintainers release the tip of `master` as follows:

1. Check that the build of that commit succeeded.
2. Start the [`release.yml`][release-workflow] workflow. The version must
   directly follow that of the latest tag:
   ```sh
   gh workflow run release.yml -f version=1.2.3
   ```
3. Have another maintainer approve the run. They should check the version (in
   the run's name), who started it, and that the run's commit is the intended
   one. A wrong run is rejected; until then no new one can start.
4. Once done, close the release's milestone, and make sure that the next one
   exists.

The workflow publishes the release to Maven Central, and only then creates the
tag and GitHub release. No commit is made: the version is passed to Maven using
`-Drevision`. Builds without that option have version `HEAD-SNAPSHOT`, while
the snapshots deployed for `master` are named after the next minor release.

### If a release fails

A published version cannot be changed or removed; if it is broken, release a
new one. Where the run failed determines what to do:

- **Before the step "Validate and publish bundle" requested publication:**
  nothing was released. Drop the deployment in the [Central
  Portal][central-portal], if there is one; do not publish it there. Then
  re-run the failed jobs, or merge a fix and start a new run.
- **After publication was requested:** check the deployment in the Central
  Portal. If publication failed, drop it and start a new run. If it is
  published, or becomes so, create the tag and GitHub release yourself:
  ```sh
  gh release create v1.2.3 --target {commit} --generate-notes
  ```
- **In the job "Create tag and GitHub release":** re-run it. If GitHub refuses
  to create the tag, which may happen if workflow files on `master` changed in
  the meantime, use the command above; this may require
  `gh auth refresh -s workflow`.

### Release credentials

The signing key and Maven Central token are secrets of the `maven-release`
[environment][environment-settings]; repository administrators can replace
them. Both expire:

- **Token:** [generate a new one][central-token] using the Central account that
  has access to the `tech.picnic` namespace, and update `MAVEN_CENTRAL_USER`
  and `MAVEN_CENTRAL_PASS`.
- **Signing key:** extend its expiry date, or create a new one. Publish the
  public key to `keyserver.ubuntu.com`, and update `MAVEN_GPG_KEY`. The private
  key and revocation certificate are backed up in the team's password manager.

The token used to deploy snapshots is stored in the `maven-deploy` environment.

[bug-checkers]: .github/instructions/bug-checkers.instructions.md
[bug-report-form]: .github/ISSUE_TEMPLATE/bug_report.yml
[central-portal]: https://central.sonatype.com/publishing/deployments
[central-token]: https://central.sonatype.com/usertoken
[documentation-java]:
  https://github.com/PicnicSupermarket/error-prone-support/blob/master/error-prone-utils/src/main/java/tech/picnic/errorprone/utils/Documentation.java
[environment-settings]:
  https://github.com/PicnicSupermarket/error-prone-support/settings/environments
[error-prone-criteria]: https://errorprone.info/docs/criteria
[error-prone-support-developing]:
  https://github.com/PicnicSupermarket/error-prone-support/tree/master#-developing-error-prone-support
[error-prone-support-format]:
  https://github.com/PicnicSupermarket/error-prone-support/blob/master/format.sh
[error-prone-support-full-build]:
  https://github.com/PicnicSupermarket/error-prone-support/blob/master/run-full-build.sh
[error-prone-support-issues]:
  https://github.com/PicnicSupermarket/error-prone-support/issues
[error-prone-support-mutation-tests]:
  https://github.com/PicnicSupermarket/error-prone-support/blob/master/run-branch-mutation-tests.sh
[error-prone-support-patch]:
  https://github.com/PicnicSupermarket/error-prone-support/blob/master/apply-error-prone-suggestions.sh
[error-prone-support-pulls]:
  https://github.com/PicnicSupermarket/error-prone-support/pulls
[java-style]: .github/instructions/java-style.instructions.md
[refaster-rules]: .github/instructions/refaster-rules.instructions.md
[refaster-rules-test]:
  https://github.com/PicnicSupermarket/error-prone-support/blob/master/error-prone-contrib/src/test/java/tech/picnic/errorprone/refasterrules/RefasterRulesTest.java
[release-workflow]: .github/workflows/release.yml
[testing]: .github/instructions/testing.instructions.md
