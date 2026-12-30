#!/bin/sh
set -eu
cd "$(dirname "$0")"
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
mvn -B -q org.apache.maven.plugins:maven-dependency-plugin:3.8.1:build-classpath -Dmdep.outputFile="$work/cp"
cp=$(cat "$work/cp")
javac -proc:none -cp "$cp" -d "$work" Lifecycle.java Transactions.java Allocation.java Offsets.java
for lab in Lifecycle Transactions Allocation Offsets; do
  java -cp "$work:$cp" "$lab"
done
