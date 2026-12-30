---
name: review-changes
description: >
  Use this skill when reviewing code changes against the project's review
  checklist. Guides multi-pass structured review through several lenses.
---

# Review Changes

Use this skill after implementing changes, or when asked to review code.

Read [`.github/instructions/review.instructions.md`][review] for the full
checklist. Then:

1. **Determine applicable sections** by identifying which file types were
   changed (Java, workflows, scripts, documentation, etc.).
   - Any `*.md` changes always require checking the _Documentation Conventions_
     section.
2. **Walk through each applicable checklist item.** Flag and fix violations.
3. **Review through each lens** listed in step 6 of [`AGENTS.md`][agents-md].
4. **Commit** any improvements.

[agents-md]: ../../../AGENTS.md
[review]: ../../../.github/instructions/review.instructions.md
