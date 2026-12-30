#!/bin/sh
set -eu
cd "$(dirname "$0")"
out=$(mktemp -d)
echo "logs: $out"
javac --release 21 -d "$out" Probe.java
cd "$out"
export CLASSPATH=.
java Probe publish
java Probe roots
java -XX:NativeMemoryTracking=summary -XX:+UnlockDiagnosticVMOptions -XX:+PrintNMTStatistics Probe native > native.log
grep 'direct delta' native.log
java -Xlog:class+load,class+init:file=load.log Probe load
javap -c -p Probe > bytecode.txt
for mode in + -; do
  java -Xbatch -XX:${mode}DoEscapeAnalysis -XX:+PrintCompilation Probe jit > "jit$mode.log"
  grep '^local=' "jit$mode.log"
done
for gc in serial g1 zgc; do
  case $gc in
    serial) set -- -XX:+UseSerialGC ;;
    g1) set -- -XX:+UseG1GC -XX:G1HeapRegionSize=1m ;;
    zgc) set -- -XX:+UseZGC -XX:+ZGenerational ;;
  esac
  for slots in 8 384; do
    file=$gc-$slots.log
    java "$@" -Xms96m -Xmx96m "-Xlog:gc*,gc+tlab=debug,safepoint:file=$file:uptimemillis,level,tags" Probe heap "$slots" 64
    grep -q 'GC(' "$file"
    awk -v f="$file" '/Pause/ && /[0-9]ms$/ {n++; t=$NF+0; sum+=t; if(t>max)max=t}
      END {printf "%s pauses=%d total=%.3fms max=%.3fms\n",f,n,sum,max}' "$file"
  done
done
java -Xmx96m -XX:+UseG1GC -XX:G1HeapRegionSize=1m -Xlog:gc+heap=info:file=large.log Probe heap 16 512
grep -Eq 'Humongous regions: [1-9]' large.log
java -Xmx96m -XX:+UseG1GC -XX:StartFlightRecording=filename=heap.jfr,settings=profile Probe heap 384 64
jdk=$(java -XshowSettings:properties -version 2>&1 | sed -n "s/^ *java.home = //p")
"$jdk/bin/jfr" summary heap.jfr > events.txt
grep 'jdk.GarbageCollection ' events.txt
