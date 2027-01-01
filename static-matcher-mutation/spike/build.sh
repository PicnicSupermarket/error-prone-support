#!/usr/bin/env bash
# Compiles the plugin and installs it in the Maven repository given as the first argument.
set -e -u -o pipefail
cd "$(dirname "${0}")"
pit=~/.m2/repository/org/pitest
out="$(mktemp -d)"
trap 'rm -rf "${out}"' EXIT
javac --release 21 -d "${out}/classes" \
  -cp "${pit}/pitest/1.31.1/pitest-1.31.1.jar:${pit}/pitest-entry/1.31.1/pitest-entry-1.31.1.jar" ./*.java
mkdir -p "${out}/classes/META-INF" "${1}/eps/mutator/1"
cp -r services "${out}/classes/META-INF/"
# Pitest only passes the plugin on to its child processes if these match the Maven coordinates.
printf 'Implementation-Title: mutator\nImplementation-Vendor: eps\nImplementation-Version: 1\n' > "${out}/manifest"
jar cfm "${1}/eps/mutator/1/mutator-1.jar" "${out}/manifest" -C "${out}/classes" .
