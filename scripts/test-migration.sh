#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
# Work only on a disposable copy of the curated example.
work="$(mktemp -d)"
trap 'rm -rf "$work"' EXIT
cp -R examples/migration-demo/. "$work/"
mvn --batch-mode -f "$work/pom.xml" rewrite:dryRun
test -s "$work/target/rewrite/rewrite.patch"
grep -q 'getId()' "$work/target/rewrite/rewrite.patch"
grep -q 'threadId()' "$work/target/rewrite/rewrite.patch"
grep -q '<maven.compiler.release>8</maven.compiler.release>' "$work/pom.xml"
mvn --batch-mode -f "$work/pom.xml" rewrite:run
grep -q '<maven.compiler.release>21</maven.compiler.release>' "$work/pom.xml"
grep -q 'threadId()' "$work/src/main/java/demo/LegacyThread.java"
mvn --batch-mode -f "$work/pom.xml" clean package
java -cp "$work/target/classes" demo.LegacyThread
echo "OpenRewrite preview, application and Java 21 build passed"
