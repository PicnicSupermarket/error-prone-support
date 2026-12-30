// Formats the commit message read from standard input. This script is used by
// `format-commit-message.sh` and `suggest-commit-message.yml`, and requires
// that the `package.json` dependencies are installed.

const { text } = require('node:stream/consumers');
const prettier = require('prettier');

// A control character that marks blank lines to be removed after formatting.
// Prettier assumes that it has no width.
const MARKER = '\u0001';

function isReference(line) {
  return /^(?:(?:Resolves|Relates to) #\d+\.|See:? https?:\/\/\S+)$/.test(
    line,
  );
}

async function formatCommitMessage(message) {
  const [subject, ...lines] = message
    .trim()
    .split('\n')
    .map((line) => line.trimEnd());

  // Unlike Prettier, do not join references with adjacent lines. To this end,
  // temporarily place each in a separate paragraph.
  const paragraphs = lines.map((line, i) => {
    if (!isReference(line)) {
      return line;
    }
    const prefix = lines[i - 1] ? `\n${MARKER}` : '';
    const suffix =
      lines[i + 1] && !isReference(lines[i + 1]) ? `${MARKER}\n` : '';
    return `${prefix}${line}${suffix}`;
  });
  const body = await prettier.format(paragraphs.join('\n'), {
    // The (nonexistent) file name determines which `overrides` apply.
    ...(await prettier.resolveConfig('commit-message.md')),
    parser: 'markdown',
    printWidth: 72,
  });
  const formatted = body
    .replaceAll(`\n\n${MARKER}`, '\n')
    .replaceAll(`${MARKER}\n\n`, '\n')
    // Unlike Prettier, do not separate a list from the line introducing it.
    .replaceAll(/:\n\n(?=(?:-|1\.) )/g, ':\n')
    // Unlike Prettier, do not move a long URL to a separate line.
    .replaceAll(/^(See:?)\n(?=https?:\/\/\S+$)/gm, '$1 ');
  return `${subject}\n\n${formatted}`.trim();
}

module.exports = { formatCommitMessage };

if (require.main === module) {
  text(process.stdin).then(formatCommitMessage).then(console.log);
}
