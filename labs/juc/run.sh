#!/bin/sh
set -eu
cd "$(dirname "$0")"
build=$(mktemp -d)
trap 'rm -rf "$build"' EXIT
javac -encoding UTF-8 -d "$build" ./*.java
for file in ./*.java; do
  name=$(basename "$file" .java)
  printf '%s: ' "$name"
  java -cp "$build" "$name"
done
