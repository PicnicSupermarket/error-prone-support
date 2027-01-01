#!/usr/bin/env bash
# Throwaway. Usage: CP=<classpath> EPS=<checkout> ./run.sh <output directory> <mode>
#
# CP must contain `error-prone-contrib` (compiled), all its dependencies incl. optional and test ones, `jmh-core` and
# `jmh-generator-annprocess`, all as absolute paths.
#   program    generates benchmarks for the scenarios with the standalone program, and compiles them
#   processor  does the same with the annotation processor, in a single compilation
#   coverage   generates, compiles and runs default benchmarks for all rules (without JMH)
#   realcode   derives `After` from `Before` with the `Refaster` check
# Then run JMH: java -cp <output directory>/<mode>[/classes]:<output directory>/rt:$CP org.openjdk.jmh.Main -prof gc
set -euo pipefail

cd "$(dirname "$0")"
out="$(realpath -m "$1")"
rules="${EPS}/error-prone-contrib/src/main/java"
package=tech.picnic.errorprone.refasterrules
scenarios="${SCENARIOS:-scenarios/${package//.//}/ExampleScenarios.java}"
exports=()
for p in api code comp file main model parser processing tree util; do
  exports+=("--add-exports=jdk.compiler/com.sun.tools.javac.${p}=ALL-UNNAMED")
done
exports+=("--add-opens=jdk.compiler/com.sun.tools.javac.code=ALL-UNNAMED" "--add-opens=jdk.compiler/com.sun.tools.javac.comp=ALL-UNNAMED")

rm -rf "${out:?}/$2" "${out}/src"
mkdir -p "${out}/$2"
javac -nowarn -parameters -proc:none -cp "${CP}" -d "${out}/rt" runtime/bench/*.java
javac -nowarn -proc:none -d "${out}/gen" gen/*.java check/*.java
cp="${out}/rt:${CP}"

case "$2" in
  program)
    java -cp "${out}/gen" gen.Main "${out}/src" "${cp}" "${rules}:scenarios" NONE "${package}.ExampleScenarios"
    mapfile -t sources < <(find "${out}/src" -name '*.java')
    javac -nowarn -d "${out}/$2" -cp "${cp}" -processor org.openjdk.jmh.generators.BenchmarkProcessor "${scenarios}" "${sources[@]}"
    ;;
  processor)
    javac -nowarn -d "${out}/$2" -cp "${cp}" -sourcepath "${rules}" -Xprefer:source -implicit:none \
      -processorpath "${out}/gen:${cp}" -processor gen.BenchmarkProcessor,org.openjdk.jmh.generators.BenchmarkProcessor \
      ${RULES:+"-Abenchmark.rules=${RULES}"} "${scenarios}"
    ;;
  coverage)
    mapfile -t collections < <(cd "${rules}" && ls "${package//.//}"/*Rules.java | sed 's,/,.,g; s,\.java$,,')
    java -cp "${out}/gen" gen.Main "${out}/src" "${cp}" "${rules}" ".*" "${collections[@]}"
    cd "${out}/$2" # The file rules create files.
    java "${exports[@]}" -cp "${out}/gen:${cp}" Coverage "${out}/src" "${out}/$2" "${cp}" "${out}/coverage.tsv"
    cut -f2 "${out}/coverage.tsv" | sort | uniq -c
    ;;
  realcode)
    realcode/run.sh "${out}/$2" "${cp}" "${exports[*]/#/-J}"
    ;;
esac
