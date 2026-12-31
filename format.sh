#!/usr/bin/env bash

# Formats the project's files using the following tools:
#
# - google-java-format: Java files.
# - Prettier: HTML, JavaScript, JSON, Markdown, SCSS, XML and YAML files.
# - SortPom: POM files.
# - SVGO: SVG files.
# - Syntax Tree: the Gemfile.
# - `.github/format-files.js`: shell scripts, dotfiles and similar
#   configuration files, code embedded in GitHub Actions workflows and Markdown
#   files, and comments in most types of files.
#
# This requires Maven, Node.js and Ruby. Files for which the required tool is
# not available are skipped, unless `--force` is specified. Other than by
# Maven, only files known to Git are formatted.
#
# The set of files to format can optionally be restricted using a glob pattern
# relative to the project root, in which `*` also matches slashes. Maven does
# not support this: it formats either all Java and POM files, or none.

set -e -u -o pipefail

force=
if [ "${1:-}" = '--force' ]; then
  force=true
  shift
fi

if [ "${#}" -gt 1 ]; then
  echo "Usage: ${0} [--force] [<file_mask>]" >&2
  exit 1
fi

file_mask="${1:-*}"

# Renovate: rubygems prettier_print
PRETTIER_PRINT_VERSION=1.2.1
# Renovate: rubygems syntax_tree
SYNTAX_TREE_VERSION=6.3.0

# Tells whether the given command, which checks or installs a tool, succeeds.
# If not, reports that the described files are not formatted.
function is_available() {
  local files="${1}"
  shift

  if "${@}" > /dev/null; then
    return
  fi

  if [ -n "${force}" ]; then
    echo "Error: cannot format ${files}, as \`${*}\` failed." >&2
    exit 1
  fi

  echo "Warning: not formatting ${files}, as \`${*}\` failed." >&2
  return 1
}

# Lists the files that match any of the given patterns, as well as the file
# mask, separated by NUL characters.
function list_files() {
  local metadata
  local file

  git ls-files -s -z -- "${@}" \
    | while IFS=$'\t' read -r -d '' metadata file; do
        # Skip symbolic links (which on Windows may be checked out as regular
        # files), deleted files and conflicted files.
        if [[ "${metadata}" == 100*' 0' && -f "${file}" && "${file}" == ${file_mask} ]]; then
          printf '%s\0' "${file}"
        fi
      done
}

# Tells whether there are any files to format that match the given patterns.
function has_files() {
  [ "$(list_files "${@}" | wc -c)" -gt 0 ]
}

pushd "$(dirname "${0}")" > /dev/null

if ! has_files '*'; then
  echo "Error: no files known to Git match \`${file_mask}\`." >&2
  exit 1
fi

# The files that `.github/format-files.js` supports.
CUSTOM_PATTERNS=(
  '*.html' '*.java' '*.js' '*.md' '*.scss' '*.sh' '*.xml' '*.yml'
  .editorconfig .gitattributes '*.gitignore' .npmrc .sdkmanrc
  .github/CODEOWNERS '.mvn/*.config' website/.ruby-version website/Gemfile
)

# Reject any other files, unless formatted by another tool, or deliberately not
# formatted.
unsupported_files="$(
  list_files "${CUSTOM_PATTERNS[@]/#/:!:}" \
      ':!:*.json' ':!:*.svg' ':!:*.webmanifest' \
      ':!:*.ico' ':!:*.patch' ':!:*.png' ':!:*.txt' \
    | tr '\0' '\n'
)"
if [ -n "${unsupported_files}" ]; then
  echo 'Error: use a different file extension or update `format.sh`, as it does not support:' >&2
  echo "${unsupported_files}" >&2
  exit 1
fi

if has_files '*.java' '*pom.xml' && is_available 'Java and POM files' mvn --version; then
  # The `fmt-maven-plugin` bypasses Maven's logger, and so ignores `--quiet`.
  # Discard its output, but not any errors logged by Maven.
  # XXX: Drop this workaround once the plugin uses Maven's logger. See
  # https://github.com/spotify/fmt-maven-plugin/pull/212.
  mvn --quiet -T1C -Dorg.slf4j.simpleLogger.logFile=System.err fmt:format sortpom:sort > /dev/null
fi

# Install the locked package versions, contacting the registry only if some of
# these are neither installed nor cached.
if npm install --offline --silent \
  || is_available 'comments and most non-Java files' npm install --loglevel=error; then
  list_files '*.html' '*.js' '*.json' '*.md' '*.scss' '*.webmanifest' '*.xml' '*.yml' ':!:*pom.xml' \
    | xargs -0 -r node_modules/.bin/prettier --log-level=warn --write

  list_files "${CUSTOM_PATTERNS[@]}" \
    | xargs -0 -r node .github/format-files.js

  list_files '*.svg' \
    | xargs -0 -r node_modules/.bin/svgo --multipass --quiet
fi

if has_files website/Gemfile; then
  export GEM_HOME="${PWD}/.tools/syntax-tree-${SYNTAX_TREE_VERSION}-${PRETTIER_PRINT_VERSION}"
  stree="${GEM_HOME}/bin/stree"

  # The Ruby version to use is specified in the `website` directory.
  pushd website > /dev/null
  if ruby "${stree}" version > /dev/null 2>&1 || is_available 'the Gemfile' \
    gem install --install-dir "${GEM_HOME}" --no-document --silent \
    "prettier_print:${PRETTIER_PRINT_VERSION}" "syntax_tree:${SYNTAX_TREE_VERSION}"; then
    ruby "${stree}" write Gemfile > /dev/null
  fi
  popd > /dev/null
fi
