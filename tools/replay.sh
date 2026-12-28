#!/bin/bash
set -euo pipefail
tmp=$(mktemp -d)
trap 'rm -f "$tmp/MatsuIndex.kt" "$tmp/recall.jar"; rmdir "$tmp"' EXIT
for rev in 76c6431 20c2dba; do
  git show "$rev:integration/android/MatsuIndex.kt" > "$tmp/MatsuIndex.kt"
  bash "$KOTLIN_HOME/bin/kotlinc" -cp "$JSON_JAR" "$tmp/MatsuIndex.kt" tests/Recall.kt -d "$tmp/recall.jar"
  java -cp "$KOTLIN_HOME/lib/kotlin-stdlib.jar:$JSON_JAR:$tmp/recall.jar" app.vivy.android.RecallKt | awk -v rev="$rev" '{print rev "\t" $0}'
done
