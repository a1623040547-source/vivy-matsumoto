#!/bin/bash
set -euo pipefail
tmp=$(mktemp -d)
trap 'rm -f "$tmp/Recall.kt" "$tmp/MatsuIndex.kt" "$tmp/recall.jar"; rmdir "$tmp"' EXIT
for rev in 76c6431 20c2dba current; do
  if [ "$rev" = current ]; then
    cp integration/android/MatsuIndex.kt "$tmp/MatsuIndex.kt"
    cp tests/Recall.kt "$tmp/Recall.kt"
  else
    git show "$rev:integration/android/MatsuIndex.kt" > "$tmp/MatsuIndex.kt"
    git show 1986578:tests/Recall.kt | sed 's/"unseen","fresh"/"unseen","fresh","blind","mixed"/' > "$tmp/Recall.kt"
  fi
  bash "$KOTLIN_HOME/bin/kotlinc" -cp "$JSON_JAR" "$tmp/MatsuIndex.kt" "$tmp/Recall.kt" -d "$tmp/recall.jar"
  java -cp "$KOTLIN_HOME/lib/kotlin-stdlib.jar:$JSON_JAR:$tmp/recall.jar" app.vivy.android.RecallKt | awk -v rev="$rev" '{print rev "\t" $0}'
done
