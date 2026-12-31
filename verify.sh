#!/bin/sh
set -eu
cd "$(dirname "$0")"
out=$(mktemp -d)
trap 'rm -rf "$out"' EXIT
javac --release 17 -Xlint:all -Werror -d "$out" core/src/mtno/*.java core/test/mtno/*.java
java -cp "$out" mtno.Checks
