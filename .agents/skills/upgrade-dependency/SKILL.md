---
name: upgrade-dependency
description: >
  Use this skill when upgrading a Maven dependency, GitHub Action, or other
  versioned dependency in this repository.
---

# Upgrade Dependency

Use this skill when asked to upgrade a dependency version.

Read [`.github/instructions/commit-message.instructions.md`][commit-message]
for the upgrade commit conventions. Then:

1. **Update the version** everywhere it is specified. Use `git grep` to find
   all occurrences, as some dependencies are referenced from multiple files.
   Some versions are annotated with `Renovate: {datasource} {package}`;
   preserve these annotations, including their coordinates (which may reference
   a BOM artifact rather than the dependency itself). After updating a
   formatter, run `./format.sh --force`, which also updates
   `package-lock.json`.
2. **Run a full build** to verify the upgrade. Make only changes that the new
   release requires or enables; leave other improvements for a separate PR.
3. **Check past upgrade commits** for this dependency to learn the URL pattern:
   `git log --grep='^Upgrade {Name}' --format='%B%n---' -n 10`.
4. **Discover intermediate releases** between old and new versions using the
   GitHub API (see commit message conventions).
5. **Write the commit message** following upgrade conventions, including all
   release notes URLs.
6. **Commit** the result.

[commit-message]: ../../../.github/instructions/commit-message.instructions.md
