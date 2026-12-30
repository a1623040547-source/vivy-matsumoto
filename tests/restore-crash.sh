#!/bin/bash
# Compile the actual store against an isolated, file-backed Android editor double.
set -eu
out=$(mktemp -d)
native=application/skills/matsumoto/native
javac -cp "$JSON_JAR" -d "$out" "$native"/*.java
{
  echo 'package app.vivy.android'
  echo 'import org.json.JSONObject'
  sed -n '/^internal class MatsuStore/,/^}/p' "$native/MatsumotoModule.kt"
} > "$out/Store.kt"
echo 'package android.os
object Looper { fun myLooper()=1; fun getMainLooper()=1 }' > "$out/Looper.kt"
kotlinc -cp "$out:$JSON_JAR" "$native"/{StyleHistory,PreferenceIndex,ProjectEvidence}.kt "$out"/{Store,Looper}.kt tests/RestoreCrash.kt -d "$out/store.jar"
run(){ kotlin -cp "$out:$JSON_JAR:$out/store.jar" app.vivy.android.RestoreCrashKt "$out/$fault" "$@"; }
fault=taste
mkdir "$out/$fault"
run taste
fault=removal
mkdir "$out/$fault"
run forget
run delayed
for fault in personal legacy empty cleanupFailure stage1 stage2 stage3 stage4 stage5 before failed after matsu_proof matsu_lens; do
  mkdir "$out/$fault"
  run init
  code=0
  run "$fault" || code=$?
  test "$code" = 73
  if [ "$fault" = legacy ]; then run split; else run verify "$fault"; fi
done
if [ -n "${COPY_OUT:-}" ]; then cp "$out/$fault/mixed.heartseed" "$COPY_OUT"; fi
