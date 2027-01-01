# Releasing Error Prone Support from GitHub

Web sources last checked 2026-12-28.

## Recommendation

A maintainer starts a workflow with a version number, and a second one approves
it. It releases the tip of `master` without creating or changing any commit.

| Job       | Does                                                                   | Has access to             |
| --------- | ---------------------------------------------------------------------- | ------------------------- |
| `build`   | Checks the request, builds and tests, uploads the unsigned bundle.     | No secrets, no cache      |
| `publish` | After approval: signs, has Central validate, publishes, awaits result. | Key and Central token     |
| `release` | Creates the tag and GitHub release.                                    | `contents: write`         |

The job with secrets runs no Maven and has no write access to the repository.
The request check accepts only a direct successor of the latest tag (patch,
minor or major), and rejects bots, which could otherwise start a run that its
real author then approves (presumed, not tested).

## Questions

**1. Tag on `master`: yes.** The tag refers to the commit the run was started
for. As before with `maven-release-plugin`, it is in `master`'s history.

**2. `${revision}`: it works.** All ten POMs use it, `HEAD-SNAPSHOT` is the
default, and `flatten-maven-plugin` (`resolveCiFriendliesOnly`) resolves it.
Built with Maven 3.10.3 ([guide][ci-friendly]):

- Deployed POMs contain no `${revision}`. Those of the nine modules equal
  v0.32.0's on Maven Central, apart from the version. The root POM differs in
  dependency and plugin upgrades since then, plus this change; parent, licences,
  developers and SCM are equal.
- It keeps `<revision>HEAD-SNAPSHOT</revision>` and `${git.commit.time}` as
  unused properties.
- Two clones built in different time zones gave the same 47 JARs and POMs.
- `-pl` works after an install, as before. `help:evaluate` still yields
  `HEAD-SNAPSHOT`, so the integration test script is unaffected.
- The build timestamp is `${git.commit.time}`, so reproducing a release takes
  only its tag and `-Drevision`. In a _linked worktree_ the Git plugin reads the
  main checkout's commit (it already did so for the manifest).
- Traps: `flatten` needs an explicit phase (without it nothing fails, and POMs
  are published with the placeholder), and `sortpom` checks the flattened POM.
  The `build` job therefore rejects a bundle whose POMs contain `${revision}`.
- The constant default version affects tools outside the build. Renovate would
  propose to replace `${revision}` with the latest release, so
  `.renovaterc.json` now has `workarounds:disableMavenParentRoot`. SonarCloud's
  "new code" period would stop moving; its definition must be changed.
- I pinned 1.10.2, released 2026-12-27. Maven 4 would make the plugin
  unnecessary.

**3. Snapshot versions: yes.** `build.yml` computes the next minor of the latest
tag, now `0.33.0-SNAPSHOT`. This also splits the snapshot job: Maven writes the
files to a directory, and a job without Maven uploads them using `curl`,
accepting only this project's snapshot paths. So Maven plugins no longer see a
Central token.

**4. Order: build, validate, publish, await `PUBLISHED`, tag, GitHub release.**

| Step             | Can it be undone?                        | If it, or what follows it, fails            |
| ---------------- | ---------------------------------------- | ------------------------------------------- |
| Build            | Nothing to undo                          | Nothing is left                             |
| Upload, validate | Yes: drop the deployment                 | A deployment in the Portal                  |
| Publish          | **Never** ([immutable][immutable])       | Published without tag: one command          |
| Tag              | In theory; not once protected            | Tag without release: re-run the job         |
| GitHub release   | Notes can be edited; tag and assets not  | -                                           |

Do the irreversible step first, and let the tag record that it happened. A
missing tag can always be added, as the commit is on `master`. A tag for a
version that was never published needs an administrator to delete, and may
burn the version. `VALIDATED` is not enough: publication can still fail. The
previous draft tagged before publishing, because its release commit existed
only through the tag. The price: if publication takes over an hour, or the run
dies after requesting it, a maintainer runs
`gh release create v1.2.3 --target <commit> --generate-notes`.

## Alternatives rejected

- **Tag push as trigger:** runs the workflow of an arbitrary commit.
- **`maven-release-plugin` or a bump PR:** needs commits on `master`.
- **JReleaser:** replaces some shell, but sees all secrets.
- **Trusted publishing:** Sonatype documents no support for it.
- **Merging `release` into `publish`:** then a failed tag cannot be retried by
  itself, and the job with secrets gets write access.

## Risks and open points

1. Only a real run can show: Harden-Runner's endpoints, the approval, the real
   Portal and credentials, the tag ruleset, and the snapshot upload. For the
   latter, the artifact-level `maven-metadata.xml` is now replaced rather than
   merged, so it may list only the latest snapshot version.
2. `GITHUB_TOKEN` reportedly [cannot create a tag][workflow-drift] if workflow
   files on `master` changed since the commit. Not verified; the manual command
   covers it, though it may require `gh auth refresh -s workflow`.
3. A malicious plugin or dependency can alter what is built, as today. It can no
   longer add other artifacts to the signed bundle.
4. An administrator's stolen token can change the environment's rules.

## Verification

- The `run` blocks of both workflows, against mocks of Central and `gh`, with a
  throwaway key and a real bundle: accepted and rejected versions; a hostile
  artifact; rejected upload and validation, missing states, failed, slow and
  refused publication, an outage; refused and repeated tag and release creation;
  290 snapshot files in order, and unexpected file names.
- The POM check, on real bundles with and without the placeholder, and without a
  bundle.
- A local Renovate 44.29.4 dry run reports the `HEAD-SNAPSHOT` dependency as
  disabled.
- `actionlint` 1.7.12 reports only features newer than itself (`cache-mode`,
  `queue`, `ubuntu-26.04`) and an existing ShellCheck note (SC2016) in
  `build.yml`. `zizmor` 1.29.0 reports one existing low finding in `build.yml`.
- `./apply-error-prone-suggestions.sh` changes nothing, and
  `./run-full-build.sh` passes. No POM or Java file changed since.

## Optional

Removals suggested by the final review, not applied:

- The `sign` profile and `maven-gpg-plugin` (about 35 lines in `pom.xml`): no
  workflow uses them any more. Keep them only as a deliberate fallback for releasing from a
  laptop.
- The `central` server in `settings.xml`: Maven no longer uploads anything. The
  same consideration applies.

[ci-friendly]: https://maven.apache.org/guides/mini/guide-maven-ci-friendly.html
[immutable]: https://central.sonatype.org/faq/can-i-change-a-component/
[workflow-drift]: https://github.com/blinkbitcoin/shared-workflows/issues/29
