set -e
S=$(dirname "$0"); W=/path/to/error-prone-support
CP=$(cat $S/cp.txt)
mkdir -p $S/out; javac -nowarn -parameters -d $S/out -cp $W/error-prone-contrib/target/classes:$CP $(find $S/src -name '*.java') 2>&1 | grep -E 'error|\^' -B1 -A2 | head -40
mkdir -p $S/tmpdir; java -Djava.io.tmpdir=$S/tmpdir -XX:-StackTraceInThrowable -Xmx2g -cp $S/out:$S/dout:$W/error-prone-contrib/target/classes:$CP "$@" 2>$S/stderr.log
