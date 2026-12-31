#!/usr/bin/env bash

# Generates `review.instructions.md` from the headings and
# `<!-- check: ... -->` annotations in the other instruction files. This
# requires Node.js.
#
# The output file should be committed to the repository. CI validates that it
# matches the regenerated output.

set -e -u -o pipefail

pushd "$(dirname "${0}")" > /dev/null

# Install the locked package versions, contacting the registry only if some of
# these are neither installed nor cached.
npm install --offline --silent > /dev/null || npm install --loglevel=error > /dev/null

node generate-review-checklist.js
