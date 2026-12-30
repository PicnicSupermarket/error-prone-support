#!/usr/bin/env bash

# Generates `review.instructions.md` from the headings and
# `<!-- check: ... -->` annotations in the other instruction files. This
# requires Node.js.
#
# The output file should be committed to the repository. CI validates that it
# matches the regenerated output.

set -e -u -o pipefail

pushd "$(dirname "${0}")" > /dev/null

# Install the locked dependencies, unless already present.
npm ls > /dev/null 2>&1 || npm ci --loglevel=error

node generate-review-checklist.js
