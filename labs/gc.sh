#!/bin/sh
set -eu
cd "$(dirname "$0")"
dir=$(mktemp -d)
trap 'rm -f "$dir/Heap.class" "$dir"/*.log; rmdir "$dir"' EXIT
javac -d "$dir" Heap.java
for gc in G1 Serial; do
  for size in 8 48; do
    file="$dir/$gc-$size.log"
    java "-XX:+Use${gc}GC" -Xms32m -Xmx32m "-Xlog:gc:file=$file" -cp "$dir" Heap "$size"
    awk -v gc="$gc" -v n="$size" '/Pause/ && /->/ {
      count++; ms += $(NF)+0; last=$0
    } END {
      if (!count) exit 1
      printf "%s slots=%d pauses=%d total=%.2fms\n%s\n",gc,n,count,ms,last
    }' "$file"
  done
done
