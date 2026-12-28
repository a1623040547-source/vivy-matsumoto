#!/bin/bash
set -eu
out=$(mktemp -d)
trap 'rm -f "$out/check.jar" "$out/app/vivy/android/SourceReference.class"; rmdir "$out/app/vivy/android" "$out/app/vivy" "$out/app" "$out"' EXIT
javac -cp "$JSON_JAR" -d "$out" "$VIVY/android/environment/SourceReference.java"
bash "$KOTLIN_HOME/bin/kotlinc" -cp "$JSON_JAR:$out" integration/android/MatsumotoDelivery.kt tests/DeliveryTest.kt -d "$out/check.jar"
java -cp "$KOTLIN_HOME/lib/kotlin-stdlib.jar:$JSON_JAR:$out:$out/check.jar" app.vivy.android.DeliveryTestKt
