# Matsumoto 1.0.0

Matsumoto, Product discovery and Delivery review share product version 1.0.0 during initial development. Git revisions and internal build numbers identify test artifacts. Protocol and Heartseed versions evolve separately.

Matsumoto is a project companion for Vivy on Android. Describe what you want, compare directions, and review the work in your project. You can change course without assigning jobs to individual agents.

<img src="evidence/android/pngRooms.png" width="260" alt="Project workspace"> <img src="evidence/android/result.png" width="260" alt="Reviewing a result">

## Using Matsumoto

Open **Applications → Matsumoto** in a project with a configured Vivy connection. Pick a direction if you have a preference, add your goal to the chat draft, and review it before sending. The project workspace brings together feedback, product discovery, and review of delivered files. A report describes what the agent observed. Open the result to see what actually changed.

In builds with the optional [conversation module](integration/README.md), the sidebar opens a conversation directly. Its history belongs to the project and current Vivy thread. Vivy runs the task with the current connection and permissions. During work, ordinary messages remain in chat. Use **Steer task** to change the running task. The + menu opens the desk, response timing and Heartseed. [Field practice](docs/behavior.md) covers independent checks and feedback boundaries.

For an equal split with independent limits, try moving one unit between two rows in the sidebar. Bars show shares of the total. Each row shows its count and limit. The trial stays on this device in the current project until reset or replaced. It never edits the agent's report. **What next?** shares an optional direction with this project's agent. Tap again to withdraw. **Wording preview** changes only the presentation and can read text with an installed offline voice.

Preference learning is off by default. An explicit choice takes precedence over learned preferences. [Heartseed](docs/heartseed.md) transfers selected project preferences between devices. Scheduled follow-ups require a separate request and may consume model quota. Check the schedule in Vivy before relying on a follow-up or assuming it has stopped.

## Development

The Android packages live in [application/skills](application/skills). Product discovery and Delivery review are dependencies of Matsumoto. Each package uses the host's native Skill assembly and PNG renderer. The private conversation module requires an authorized checkout. The standalone packages do not register that sidebar entry.

Use Python 3.9+, Node.js, a JDK, and a separate Vivy checkout. Browser checks use Chrome and playwright-core. For the package comparison, point APK at the original host build and INSTALLED_JSON at the installed source snapshot from an isolated device.

```sh
python3 tools/methods.py --write  # regenerate after reviewing catalog changes
python3 tools/methods.py
python3 tools/package.py
node tests/host.cjs "$VIVY"
python3 tests/readback.py "$APK" "$INSTALLED_JSON"
python3 -m unittest discover -s tests
node tests/fieldkit.mjs
node tests/ordering.mjs
kotlinc -cp "$JSON_JAR" application/skills/matsu_lens/native/Discovery.kt application/skills/matsu_proof/native/Readback.kt tests/RoleTest.kt tests/ProjectRuleTest.kt integration/android/MatsuIndex.kt integration/android/MatsumotoItems.kt integration/android/MatsumotoDialogue.kt integration/android/MatsumotoDelivery.kt integration/android/MatsumotoFacts.kt integration/android/MatsumotoReview.kt tests/DialogueTest.kt tests/ReviewTest.kt -d "$TMPDIR/dialogue.jar"
kotlin -cp "$JSON_JAR:$TMPDIR/dialogue.jar" app.vivy.android.DialogueTestKt
kotlin -cp "$JSON_JAR:$TMPDIR/dialogue.jar" app.vivy.android.ReviewTestKt
kotlin -cp "$JSON_JAR:$TMPDIR/dialogue.jar" app.vivy.android.RoleTestKt
kotlin -cp "$JSON_JAR:$TMPDIR/dialogue.jar" app.vivy.android.ProjectRuleTestKt
# JSON_JAR points to an org.json implementation. Use a temporary class directory.
classes=$(mktemp -d)
javac -cp "$JSON_JAR" -d "$classes" application/skills/matsumoto/native/*.java tests/*.java
for suite in MatsuModelTest HeartseedTest SplitTest
do
  java -cp "$classes:$JSON_JAR" app.vivy.android.$suite || exit 1
done
```

[Initial team tests](evidence/team.md) · [Conversation trials](evidence/dialogue.md) · [Sidebar evidence](evidence/room.md) · [Android checks](evidence/android.md) · [Core task and limitations](evidence/live.md) · [Offline rota](examples/rota/rota.html) · [Field kit](examples/fieldkit/index.html) · [Desktop experiment](docs/architecture.md)

## License

See [LICENSE](LICENSE). This repository does not distribute Vivy, browser binaries, or system fonts.
