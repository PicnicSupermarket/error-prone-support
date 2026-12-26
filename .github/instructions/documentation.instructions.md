---
applyTo: '**/*.html,**/*.js,**/*.md,**/*.scss,**/*.sh,**/*.xml,**/*.yml'
---

# Documentation Conventions

This document describes the writing conventions for documentation in this
repository. These conventions apply to all text files: Markdown, shell script
comments, YAML comments, XML comments, and any other file containing prose or
comments. For Java-specific conventions (including Javadoc), see
[`java-style.instructions.md`][java-style]. Run `./format.sh` to format and
wrap text; do not do so by hand. Comments other than Javadoc are formatted as
Markdown: place code in backticks, and disabled code in a Markdown code block.

## Use only ASCII characters

<!-- check: No non-ASCII characters (no em-dashes, special arrows, etc.) -->

Use only ASCII characters. Do not use em-dashes, Unicode arrows, or other
non-ASCII symbols. Use `->` for arrows. Avoid dashes used as parenthetical
separators (including the ASCII `--` form); rephrase using commas, semicolons,
or parentheses instead.

## Punctuation in lists

<!-- check: Enumerated items end with a period -->

Enumerated and bulleted list items end with a period. Exception: items that are
single words or short noun phrases (e.g., items in a definition list or table
of contents).

## Markdown links

<!-- check: Links use reference style (`[text][ref]`, not `[text](url)`) -->
<!-- check: Link reference definitions are at the bottom of the file -->

Use reference-style links throughout: `[text][ref]` in prose, with `[ref]: url`
definitions collected exclusively at the bottom of the file. Do not use inline
links or scatter definitions through the document.

**Do:**

```md
See [`java-style.instructions.md`][java-style] for Java conventions.

[java-style]: java-style.instructions.md
```

**Don't:**

```md
See [`java-style.instructions.md`](java-style.instructions.md) for Java
conventions.
```

### Link reference naming

<!-- check: Link reference names follow the naming convention -->

Name link references by category:

- **Instruction files**: filename stem without `.instructions.md` (e.g.,
  `[bug-checkers]` for `bug-checkers.instructions.md`).
- **Skill files**: `skill-` prefix + skill name (e.g., `[skill-bug-checker]`
  for `.agents/skills/bug-checker/SKILL.md`).
- **Other files**: descriptive lowercase name (e.g., `[agents-md]` for
  `AGENTS.md`).

Do not abbreviate reference names. Use the full name for consistency.

## Describe the current state

<!-- check: Text describes the current state, not how it changed -->

Do not refer to earlier versions or to the change being made; that belongs in
the commit message. When extending a passage, rewrite it as a whole instead of
appending to it.

## `XXX` comments for future work

<!-- check: Use `XXX:` for future work (not `TODO:` or `FIXME:`) -->

Use `XXX:` (not `TODO:` or `FIXME:`) to mark future work in all file types. In
Markdown, use `<!-- XXX: ... -->`. In shell scripts, use `# XXX: ...`. In Java,
use `// XXX: ...`.

[java-style]: java-style.instructions.md
