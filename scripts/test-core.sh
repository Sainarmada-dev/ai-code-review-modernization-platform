#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
mkdir -p target/core
java -m jdk.compiler/com.sun.tools.javac.Main -source 21 -target 21 -d target/core src/main/java/dev/sainarmada/review/core/*.java src/test/java/dev/sainarmada/review/core/EngineSmoke.java
java -cp target/core dev.sainarmada.review.core.EngineSmoke
java -cp target/core dev.sainarmada.review.core.Main examples/legacy
if java -cp target/core dev.sainarmada.review.core.Main examples/legacy --fail-on-high; then
  echo "Expected quality gate failure" >&2; exit 1
fi
