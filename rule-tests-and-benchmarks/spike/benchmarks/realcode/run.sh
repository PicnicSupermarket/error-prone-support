# Usage: run.sh <output directory> <classpath> <javac flags for Error Prone>: derives `After` from `Before` by applying the `Refaster` check.
set -e; mkdir -p $1/src/bench $1/classes; cp $(dirname $0)/bench/Before.java $1/src/bench/
sed 's/\bBefore\b/After/' $1/src/bench/Before.java > $1/src/bench/After.java
javac $3 -XDcompilePolicy=simple -XDaddTypeAnnotationsToSymbol=true --should-stop=ifError=FLOW -proc:none -cp $2 -processorpath $2 "-Xplugin:ErrorProne -XepPatchChecks:Refaster -XepPatchLocation:IN_PLACE" -d $1/classes $1/src/bench/After.java
diff $1/src/bench/Before.java $1/src/bench/After.java || true
javac -cp $2 -processor org.openjdk.jmh.generators.BenchmarkProcessor -d $1/classes $1/src/bench/*.java
