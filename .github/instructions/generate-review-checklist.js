// Generates `review.instructions.md` from the other instruction files. This
// script is invoked by `generate-review-checklist.sh`, and requires that the
// `package.json` dependencies are installed.
//
// Each `<!-- check: ... -->` annotation below a heading yields a checklist
// item. In the absence of such annotations, the text of any level three or
// deeper heading is used instead. Headings annotated with
// `<!-- check: skip -->` are ignored.

const { readdir, readFile, writeFile } = require('node:fs/promises');
const prettier = require('prettier');
const { parsers } = require('prettier/plugins/markdown');

const CHECK_PATTERN = /<!--\s*check:\s*(.*?)\s*-->/gs;
const OUTPUT_FILE = 'review.instructions.md';
const HEADER = `---
description: >
  Auto-generated review checklist derived from the project's instruction files.
  Do not edit manually; edit the source instruction files instead and then run
  \`.github/instructions/generate-review-checklist.sh\` to regenerate.
---

# Review Checklist

Before committing, or any time you are asked to review some aspect of this
project, verify each applicable item. Items are grouped by source instruction
file. Not all sections apply to every change; focus on the sections relevant to
the files you modified.
`;

// Returns the document's headings, along with the annotations below each.
function parseHeadings(content) {
  const headings = [];
  for (const node of parsers.markdown.parse(content).children) {
    if (node.type === 'heading') {
      const { start } = node.children[0].position;
      const { end } = node.children.at(-1).position;
      const text = content.slice(start.offset, end.offset);
      headings.push({ level: node.depth, text, checks: [] });
    } else if (node.type === 'html') {
      for (const [, check] of node.value.matchAll(CHECK_PATTERN)) {
        headings.at(-1).checks.push(check);
      }
    }
  }
  return headings;
}

async function generateChecklist(file) {
  const content = await readFile(`${__dirname}/${file}`, 'utf8');
  const headings = parseHeadings(content);

  const lines = [];
  for (const { level, text, checks } of headings) {
    if (level < 3) {
      lines.push(`### ${text}`);
    }
    if (!checks.includes('skip')) {
      const items = level > 2 && checks.length === 0 ? [text] : checks;
      lines.push(...items.map((item) => `- [ ] ${item}`));
    }
  }
  // Omit sections without items.
  const nonEmpty = lines.filter(
    (line, i) => line.startsWith('- ') || lines[i + 1]?.startsWith('- '),
  );
  return [`## ${headings[0].text} (\`${file}\`)`, ...nonEmpty].join('\n');
}

async function generate() {
  const files = (await readdir(__dirname)).filter(
    (file) => file.endsWith('.instructions.md') && file !== OUTPUT_FILE,
  );
  const checklists = await Promise.all(files.sort().map(generateChecklist));

  const path = `${__dirname}/${OUTPUT_FILE}`;
  const options = { ...(await prettier.resolveConfig(path)), filepath: path };
  await writeFile(
    path,
    await prettier.format([HEADER, ...checklists].join('\n'), options),
  );
}

generate();
