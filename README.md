# Matsumoto 1.0.0

Matsumoto is a composite Skill for Vivy on Android. Its members are Product discovery and Delivery review. The sidebar conversation uses the host's native module loader.

## Using Matsumoto

Open Matsumoto from the sidebar in a compatible build with a configured connection. Name one local project in the request. The host checks the target before reserving an isolated task. You can keep talking while work runs. Readback excerpts identify a changed text file at completion, not its business correctness.

In **Conversation & privacy**, turn off **Let Matsumoto say hello first** for this project without pausing learning or task updates. Turning it back on skips past results. A return greeting needs a recent project result from a previous local day.

The device conversation follows you across Vivy chats. The first launch adopts only the selected legacy chat. Project choices remain scoped separately. Controlled Android tests covered two local projects and process recovery. Live routing accuracy, arbitrary references and always-on execution remain unverified.

New local profiles learn by default. Explicit pauses survive upgrades. Reply styles and typed preferences for units, time format and layout retain revision history without copying messages. Project values override personal defaults. In **Review saved items**, expand a dated setting to restore its previous value as a new revision or remove its history. Reviewing a paused profile does not resume learning. Verbatim excerpts require the separate Project notes switch (off by default). Switching it off pauses access. Removing a note clears its revisions. Recall joins recent observations in the active project. `work_refs` lists completed assignment IDs for `task_status` in the room and project where you sent the message. When available, sourceSentAt dates the original message. It does not measure work duration or renew authorization. The worker may run in another workspace. Missing or ambiguous message bindings stop the lookup. Older chat text requires host history support. Unversioned legacy styles, optional comparisons and measured checks expire within 90 days. Comparisons never set a standing style. Restores stay paused. Sharing from other apps requires its own permission. An explicit choice takes precedence over learned preferences. [Heartseed](docs/heartseed.md) transfers explicit project units, clock format, layout and reply style alongside comparison records. Scheduled follow-ups require a separate request and may consume model quota. Check the schedule in Vivy before relying on a follow-up or assuming it has stopped.

For running delegated work, the optional time hint compares up to twelve completed jobs from the same room, workspace, target, mode, requested effort and revision class. It requires three samples with dispatch times. The range includes queueing through saved reply. A queue-dominated history suppresses the estimate. Traced local operations, provider calls and dispatch/status checks are measured separately. Unattributed time stays unknown. These are elapsed spans, not labor or notification delivery.

## Development

In a [Vivy](https://github.com/a1623040547-source/Vivy) source project, send this request in chat. Review the changes before installing the updated host. Native Skills run with Vivy’s permissions.

> Add Matsumoto with its members matsu_lens and matsu_proof from https://github.com/a1623040547-source/vivy-matsumoto

The [two member Skills](application/skills/matsumoto/skills/) live under Matsumoto in the source tree. Each [standalone patch](dist/) contains one package. Include all three in the same build. Installing the Skills does not add the sidebar. See the [host integration](integration/README.md) for that separate build. Keep the [license](LICENSE) with any redistributed source patches.

Use Python 3.9+, Node.js, a JDK, and a separate Vivy checkout. Browser checks use Chrome and playwright-core. For the package comparison, point APK at the original host build and INSTALLED_JSON at the installed source snapshot from an isolated device.

```sh
python3 tools/package.py
node tests/host.cjs "$VIVY"
python3 tests/readback.py "$APK" "$INSTALLED_JSON"
# For a bundled build, compare the APK and its installed copy instead.
python3 tests/readback.py "$APK" "$INSTALLED_APK" --integrated
python3 -m unittest discover -s tests
node tests/fieldkit.mjs
node tests/ordering.mjs
# JSON_JAR points to an org.json implementation. Use a temporary class directory.
classes=$(mktemp -d)
JSON_JAR="$JSON_JAR" bash tests/restore-crash.sh
javac -cp "$JSON_JAR" -d "$classes" application/skills/matsumoto/native/*.java application/skills/matsumoto/skills/matsu_proof/native/Quantity.java tests/*.java
for suite in QuantityTest MatsuModelTest HeartseedTest SplitTest PracticeTest PracticeMethodTest ReplyPartsTest
do
  java -cp "$classes:$JSON_JAR" app.vivy.android.$suite || exit 1
done
kotlinc -cp "$classes:$JSON_JAR" application/skills/matsumoto/native/{MatsuText,StyleHistory,ProjectEvidence,PreferenceIndex,WorkReferences}.kt \
  application/skills/matsumoto/skills/{matsu_lens/native/Discovery,matsu_proof/native/Readback}.kt \
  integration/android/{MatsumotoDialogue,MatsumotoItems}.kt tests/{RoleTest,CoreConversationTest,MemoryReplay,ProfileReplay,HeartseedReplay}.kt -d "$classes/tests.jar"
kotlin -cp "$classes:$classes/tests.jar:$JSON_JAR" app.vivy.android.RoleTestKt
kotlin -cp "$classes:$classes/tests.jar:$JSON_JAR" app.vivy.android.CoreConversationTestKt
for phase in write reopen
do
  kotlin -cp "$classes:$classes/tests.jar:$JSON_JAR" app.vivy.android.MemoryReplayKt "$phase" "$classes/profile.json" || exit 1
  kotlin -cp "$classes:$classes/tests.jar:$JSON_JAR" app.vivy.android.HeartseedReplayKt "$phase" "$classes/copy.heartseed" || exit 1
  kotlin -cp "$classes:$classes/tests.jar:$JSON_JAR" app.vivy.android.ProfileReplayKt "$phase" "$classes/work.json" || exit 1
done
```

[Sidebar evidence](evidence/room.md) · [Android checks](evidence/android.md) · [Core task and limitations](evidence/live.md) · [Offline rota](examples/rota/rota.html) · [Field kit](examples/fieldkit/index.html) · [Desktop experiment](docs/architecture.md)

## License

Original work is available under [MITNC-1.0](LICENSE). It excludes certain parties and is not OSI-approved. Third-party terms still apply. This repository does not distribute Vivy, browser binaries, or system fonts.
