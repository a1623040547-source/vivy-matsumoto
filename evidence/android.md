# Android package checks

[PNG package inventory](png-checks.txt) · [Independent baseline review](independent-android.md) · [Core task](live.md) · [Heartseed format](../docs/heartseed.md)

The PNG checks compared successive local builds with the original 634 host. Each package supplies a transparent 192 px PNG with nearest-neighbor sampling. The host owns decoding. Compare file bytes in assets/source.json, except for the project reference map, where Android and desktop JSON serializers may order keys differently.

Use an isolated checkout with org.json 20240303 and a disposable device.

```sh
mkdir -p .lab/jvm
javac --release 8 -cp "$JSON_JAR" -d .lab/jvm application/skills/matsumoto/native/{Heartseed,MatsuModel}.java tests/{HeartseedTest,MatsuModelTest}.java
java -cp ".lab/jvm:$JSON_JAR" app.vivy.android.HeartseedTest
java -cp ".lab/jvm:$JSON_JAR" app.vivy.android.MatsuModelTest
python3 "$VIVY/bench/skill_discovery.py" "$JSON_JAR" "$BASE_WITH_MEMBERS" dist/matsumoto.patch.txt
python3 tests/readback.py "$ORIGINAL_APK" "$INSTALLED_JSON"
```

The earlier [protocol replay](android/protocol.txt) used a loopback fixture with synthetic credentials. It exercised tool dispatch, boolean serialization, [comparison](android/skyAfter.png), [digest extraction](android/proofAfter.png), [review](android/result.png), and [revision](android/revise.png). A scheduled follow-up was registered, checked and removed before firing. Never connect the fixture to a real account. These results do not establish live model or timer behavior.
