---
applyTo: "**/.github/workflows/**"
---

# GitHub Actions Workflow Conventions

This document describes the conventions for creating and modifying GitHub
Actions workflows in this project. It serves as the canonical reference for
both AI coding agents and human contributors.

## Pin all actions by commit hash
<!-- check: All actions pinned by full SHA with version comment -->

All external actions must be pinned by full commit SHA. Always include a
version comment after the hash.

**Do:**

```yaml
- uses: actions/checkout@de0fac2e4500dabe0009e67214ff5f5447ce83dd # v6.0.2
```

**Don't:**

```yaml
- uses: actions/checkout@v4
- uses: actions/checkout@main
```

## Use consistent action versions
<!-- check: Newly added actions use the same hash/version as existing usages in the repo -->

When adding a step that uses an action already present in another workflow, use
the same commit hash and version comment. Do not upgrade an action as a side
effect of an unrelated change.

When adding an action that is not yet used anywhere in this repository, pin it
to its most recent release.

> Note: the example hashes throughout this file may be outdated. Always check
> the existing workflow files for the current hash and version comment used for
> each action.

## Include `step-security/harden-runner` in every job
<!-- check: `step-security/harden-runner` is the first step of every job -->
<!-- check: `disable-sudo-and-containers: true` (or `disable-sudo: true` if incompatible) -->
<!-- check: `egress-policy` is omitted (defaults to `block`; use `audit` only while developing) -->

The first step of every job must be `step-security/harden-runner`.

- Set `disable-sudo-and-containers: true` by default. Use `disable-sudo: true`
  only when the workflow requires containers (document the reason with a
  comment).
- Do not set `egress-policy`; it defaults to `block`. Set `egress-policy:
  audit` only temporarily while developing a new workflow to discover required
  endpoints; remove it before merging.
- Configure `allowed-endpoints` explicitly.

```yaml
steps:
  - name: Install Harden-Runner
    uses: step-security/harden-runner@fa2e9d605c4eeb9fcad4c99c224cee0c6c7f3594 # v2.16.0
    with:
      disable-sudo-and-containers: true
      allowed-endpoints: >
        github.com:443
        api.github.com:443
```

## Declare least-privilege permissions
<!-- check: `permissions: {}` declared at workflow level -->
<!-- check: Every job declares its own complete `permissions` block -->
<!-- check: Permissions are listed lexicographically -->
<!-- check: Permissions beyond `contents: read` have a trailing explanatory comment -->

Declare `permissions: {}` at workflow level, granting nothing by default. Every
job must declare its own complete `permissions` block, listing exactly what it
needs. Permissions must be sorted alphabetically. Document every permission
scope beyond `contents: read` with a trailing comment explaining why it is
needed; `contents: read` itself needs no comment. Never use `permissions:
write-all`.

**Do:**

```yaml
permissions: {}
jobs:
  build:
    permissions:
      contents: read
  deploy:
    needs: build
    permissions:
      contents: read
      pages: write # To deploy the built site to GitHub Pages.
```

**Don't:**

```yaml
permissions: write-all
```

```yaml
permissions:
  contents: read
jobs:
  build:
    # No permissions block: silently inherits `contents: read` from the
    # workflow level above, whether or not this job needs it.
    runs-on: ubuntu-26.04
  deploy:
    needs: build
    permissions:
      pages: write
```

## Declare least-privilege cache access
<!-- check: `cache-mode` is declared at workflow level, unless the workflow must save the cache on a trusted trigger such as `push` -->
<!-- check: `cache-mode: none` for workflows that do not use the GitHub Actions cache -->
<!-- check: `cache-mode: read` for workflows that only use caches populated by other workflows -->
<!-- check: `cache-mode` is never set to `write` or `write-only` -->
<!-- check: Jobs that may save the cache and install project artifacts remove those artifacts afterwards; other jobs do not -->

Declare [`cache-mode`][cache-mode] at workflow level, overriding it per job
where needed. Without it, GitHub grants write access to `pull_request` runs and
to runs with a trusted trigger such as `push` or `schedule`. Entries saved in
the default branch's scope are restored by all branches, so letting only the
intended job save them limits the impact of cache poisoning (for example by a
job that builds third-party code) and ensures that they contain the
dependencies resolved by that job. It also avoids wasting cache quota.

- Use `none` for workflows that do not use the cache.
- Use `read` for workflows that only use caches populated by other workflows.
- Omit `cache-mode` for workflows that must save the cache on a trusted
  trigger. `cache-mode` does not support expressions, so it cannot vary by
  trigger.
- Never declare `write` or `write-only`: this lifts GitHub's read-only default
  for low-trust triggers such as `issue_comment`, `pull_request_target` and
  `workflow_run`.

Jobs that may save the cache and install project artifacts into the local Maven
repository must remove those artifacts afterwards, so that they do not end up
in the cache. Jobs restricted to `read` access do not need this step.

```yaml
- name: Remove installed project artifacts
  run: mvn dependency:purge-local-repository -DmanualInclude='${project.groupId}' -DresolutionFuzziness=groupId
```

**Do:**

```yaml
on:
  pull_request:
permissions: {}
cache-mode: read
```

**Don't:**

```yaml
on:
  issue_comment:
    types: [ created ]
permissions: {}
# Lets untrusted pull request code populate the default branch's cache.
cache-mode: write
```

## Use explicit runner versions
<!-- check: Runner uses explicit version (not `ubuntu-latest`) -->

Use explicit runner versions, not the `-latest` alias. The `-latest` alias can
change between workflow runs, breaking reproducibility.

- Linux: `ubuntu-26.04`
- macOS: `macos-26`
- Windows: `windows-2025`

## Set a timeout on every job
<!-- check: Every job declares `timeout-minutes`, directly below `runs-on` -->
<!-- check: `timeout-minutes` follows `max(5, roundup5(max(2 * slowest success, 3 * median)))` -->
<!-- check: The formula is based on at least 20 recent successful runs, excluding queueing time -->
<!-- check: Jobs that install a toolchain or call a third-party service have a timeout of at least 10 minutes -->
<!-- check: Matrix jobs use the largest result of the formula across all legs, or a matrix-dependent expression -->
<!-- check: `if:` conditions and result mappings that distinguish `failure` from `cancelled` handle timed-out jobs deliberately -->

Every job must declare `timeout-minutes`, directly below `runs-on`. Without it
GitHub lets a stuck job run for 360 minutes, which delays feedback and the
re-run that usually resolves the problem.

Derive the value from the duration of recent successful runs of the job
(excluding time spent queueing), using the following formula:

```
max(5, roundup5(max(2 * slowest success, 3 * median)))
```

Here `roundup5` rounds up to the next multiple of 5. The aim is a timeout that
is short enough to cut hung jobs short, yet leaves enough headroom for slow
runners and a growing code base, such that the timeout does not itself become a
source of failures.

- Base the figures on at least the 20 most recent successful runs.
- Use a minimum of 10 instead of 5 for jobs that install a toolchain (e.g. a
  JDK or Ruby) or call a third-party service (e.g. to publish artifacts or to
  query an LLM), as their duration is less predictable.
- For matrix jobs, apply the formula to each leg and use the largest result. If
  the results differ substantially, use a matrix-dependent expression instead.
- For a new job without run history, pick a generous estimate and revisit it
  once enough runs have completed.

GitHub documents only that a job exceeding its timeout is cancelled. In
practice its result is `cancelled`, not `failure`, and only that job sees
`cancelled()` as true:

- Its own steps: `always()` and `cancelled()` run; `!cancelled()` and
  `failure()` are skipped.
- Dependent jobs: `needs.<job_id>.result` is `cancelled`, but the workflow run
  is not, so `!cancelled()` and `always()` match while `failure()` does not.
- "Re-run failed jobs" also re-runs timed-out jobs.

**Do:**

```yaml
build:
  runs-on: ${{ matrix.os }}
  timeout-minutes: ${{ matrix.os == 'windows-2025' && 30 || 20 }}
```

**Don't:**

```yaml
build:
  runs-on: ubuntu-26.04
  # No `timeout-minutes`: a stuck job runs for 360 minutes.
```

## Every step must have a name
<!-- check: All steps have a `name:` field -->

All steps must include a `name:` field. Use imperative form for step names.

**Do:**

```yaml
- name: Check out code
  uses: actions/checkout@de0fac2e4500dabe0009e67214ff5f5447ce83dd # v6.0.2
- name: Build project
  run: mvn clean verify
```

**Don't:**

```yaml
- uses: actions/checkout@de0fac2e4500dabe0009e67214ff5f5447ce83dd # v6.0.2
- run: mvn clean verify
```

## Use explicit `uses:` key
<!-- check: Steps use `- uses:` syntax (not shorthand) -->

Always write `- uses: action@hash`. Do not use the shorthand form `-
action@hash`.

## Wrap `if:` expressions in `${{ }}`
<!-- check: All `if:` conditions use `${{ }}` wrapping -->

All `if:` conditions must be wrapped in `${{ }}`.

**Do:**

```yaml
if: ${{ github.ref == github.event.repository.default_branch }}
```

**Don't:**

```yaml
if: github.ref == github.event.repository.default_branch
```

## Never interpolate `${{ }}` expressions into `run:` or `script:` blocks
<!-- check: No `${{ }}` expressions are interpolated into `run:` or `script:` blocks -->

Never embed `${{ expression }}` directly inside a `run:` shell block or a
`github-script` `script:` block. GitHub Actions evaluates the expression before
passing the result to the shell or JavaScript engine. If the expression
contains user-controlled content (e.g. a PR title, comment body, or branch name
from a fork), the substituted value can break out of its string context and
execute arbitrary code.

Pass the value through an environment variable instead; the shell and the
JavaScript runtime then treat it as data, not code.

**Do:**

```yaml
- name: Use value
  run: echo "${MY_VALUE}"
  env:
    MY_VALUE: ${{ github.event.comment.body }}
```

**Don't:**

```yaml
- name: Use value
  run: echo "${{ github.event.comment.body }}"
```

The same rule applies to `github-script` `script:` blocks: pass expressions
through `env:` and read them via `process.env.MY_VAR`.

Exception: runner-owned context values such as `runner.temp` and `runner.os`
cannot contain user-supplied content, so interpolating them directly is safe.

## Omit action inputs that match their default value
<!-- check: Action inputs that match their defaults are omitted -->

Do not specify action `with:` inputs when they match the action's default
value. This reduces noise and makes intentional overrides obvious.

## Naming conventions
<!-- check: Workflow names use imperative form (e.g., "Run mutation tests") -->
<!-- check: Job IDs are short, lowercase identifiers (e.g., `build`, `validate`) -->
<!-- check: Every job has a `name:` field, in imperative form, unique across the repository's workflows -->
<!-- check: Step names use imperative form (e.g., "Install Harden-Runner") -->

- **Workflow names**: use imperative form ("Run mutation tests", "Validate
  review checklist"). Avoid bare noun phrases ("Mutation testing").
- **Job IDs**: short, lowercase identifiers (`build`, `validate`, `deploy`,
  `analyze`).
- **Job names**: every job must have a `name:` field, in imperative form (e.g.
  "Assign milestone"), distinct from its own workflow's name and unique across
  the repository, so it is unambiguous in the GitHub Actions UI even when
  another workflow uses the same job ID.
- **Step names**: use imperative form ("Install Harden-Runner", "Check out
  code", "Build project").

## Java and Maven setup

For workflows that build Java code:

- Use the `s4u/setup-maven-action` for checkout, JDK, and Maven setup in a
  single step.
- Set `cache-enabled: false` on `s4u/setup-maven-action`, and instead restore
  the most recent Maven distribution and local Maven repository cache entry
  using `actions/cache/restore` with key `maven-repository-Linux-`. Do so
  _before_ invoking `s4u/setup-maven-action`, as it downloads Maven if absent.
- Only the `build` job in `build.yml` saves this cache, as it resolves the most
  complete set of dependencies. On Linux it also runs `dependency:go-offline`,
  to cover plugins used only by other jobs. Its keys contain the OS, the ISO
  week and the `pom.xml` hash, but not the JDK or Maven version. Runs that save
  the cache fall back only to entries from the same week, bounding how long a
  poisoned or bloated entry persists; a weekly scheduled run starts each week
  afresh. Jobs that hold publishing secrets restore exact matches only.
- The integration tests additionally cache the dependencies of the projects
  they build. As those builds execute third-party code, they run with
  `cache-mode: read`, and pass resolved dependencies as an artifact to a
  separate job that saves the cache without executing any such code.
- Set `MAVEN_ARGS` as an environment variable at the workflow or job level:
  ```yaml
  env:
    MAVEN_ARGS: --batch-mode -Dstyle.color=always -T1C
  ```
- Use the current standard JDK and Maven versions (see existing workflows for
  the latest values).

### Purge installed project artifacts
<!-- check: Jobs that install this project's artifacts into the local Maven repository end with a `dependency:purge-local-repository` step -->

`s4u/setup-maven-action` caches the local Maven repository. A job that
installs this project's artifacts (e.g. using `mvn install`) must remove them
again in its last step, so that they are not cached and later resolved in
place of freshly built artifacts:

```yaml
- name: Remove installed project artifacts
  run: mvn dependency:purge-local-repository -DmanualInclude='${project.groupId}' -DresolutionFuzziness=groupId
```

Prefer avoiding the installation altogether, e.g. by building only up to a
phase that resolves the project's own modules from the reactor.

## Configure workflow triggers

- Use `paths:` trigger filters when a workflow only applies to specific files.

## YAML formatting

- 2-space indentation.
- Single quotes for simple strings.
- Comments use `#` with a leading space.

### Use bracket notation for short YAML arrays
<!-- check: Bracket arrays use whitespace padding (`[ a, b ]`) -->

Use flow-style bracket notation with whitespace padding for short arrays
(branches, types, needs, matrix values). Use block-style list notation (`-
item`) for longer arrays or multi-line values.

**Do:**

```yaml
branches: [ master ]
types: [ created ]
needs: [ build, test ]
os: [ ubuntu-26.04, macos-26, windows-2025 ]
```

**Don't:**

```yaml
branches: [master]
branches:
  - master
```

[cache-mode]: https://docs.github.com/en/actions/reference/workflows-and-actions/dependency-caching#controlling-cache-access-with-cache-mode
