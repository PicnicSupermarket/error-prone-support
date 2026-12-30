#!/usr/bin/env bash

# Formats the commit message read from standard input: wraps the body at 72
# characters, and normalizes whitespace. This requires Node.js.

set -e -u -o pipefail

pushd "$(dirname "${0}")" > /dev/null

# Install the locked dependencies, unless already present.
npm ls > /dev/null 2>&1 || npm ci --loglevel=error >&2

node format-commit-message.js
