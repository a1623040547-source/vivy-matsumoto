# Matsumoto 1.0.0

Matsumoto, Lens and Proof are compiled Vivy Skills. The optional sidebar conversation is a separate host integration.

Matsumoto is a project companion for Vivy on Android. Describe what you want, compare directions, and review the work in your project. You can change course without assigning jobs to individual agents.

<img src="evidence/android/pngRooms.png" width="260" alt="Project workspace"> <img src="evidence/android/result.png" width="260" alt="Reviewing a result">

## Using Matsumoto

Open **Applications → Matsumoto** in a project with a configured Vivy connection. Pick a direction if you have a preference, add your goal to the chat draft, and review it before sending. The project workspace brings together feedback, interaction review (Lens), and checks on the delivered files (Proof). A report describes what the agent observed. Open the result to see what actually changed.

In builds with the optional [conversation module](integration/README.md), the sidebar opens a conversation directly. Its history belongs to the project and current Vivy thread. Vivy runs the task with the current connection and permissions.

For an equal split with independent limits, try moving one unit between two rows in the sidebar. Bars show shares of the total. Each row shows its count and limit. The trial stays on this device in the current project until reset or replaced. It never edits the agent's report. **What next?** shares an optional direction with this project's agent. Tap again to withdraw. **Wording preview** changes only the presentation and can read text with an installed offline voice.

Preference learning is off by default. An explicit choice takes precedence over learned preferences. [Heartseed](docs/heartseed.md) transfers selected project preferences between devices. Scheduled follow-ups require a separate request and may consume model quota. Check the schedule in Vivy before relying on a follow-up or assuming it has stopped.

## Development

In a [Vivy](https://github.com/a1623040547-source/Vivy) source project, send this request in chat. Review the changes before installing the updated host. Native Skills run with Vivy’s permissions.

> Add Matsumoto with its members matsu_lens and matsu_proof from https://github.com/a1623040547-source/vivy-matsumoto

The [three packages](application/skills/) belong in the same build. A parent-only import omits the two members. Installing the Skills does not add the sidebar. See the [host integration](integration/README.md) for that separate build. Keep the [license](LICENSE) with any redistributed source patches.

Use Python 3.9+, Node.js, a JDK, and a separate Vivy checkout. Browser checks use Chrome and playwright-core. For the package comparison, point APK at the original host build and INSTALLED_JSON at the installed source snapshot from an isolated device.

```sh
python3 tools/package.py
node tests/host.cjs "$VIVY"
python3 tests/readback.py "$APK" "$INSTALLED_JSON"
python3 -m unittest discover -s tests
node tests/fieldkit.mjs
node tests/ordering.mjs
# JSON_JAR points to an org.json implementation. Use a temporary class directory.
classes=$(mktemp -d)
javac -cp "$JSON_JAR" -d "$classes" application/skills/matsumoto/native/*.java tests/*.java
for suite in MatsuModelTest HeartseedTest SplitTest
do
  java -cp "$classes:$JSON_JAR" app.vivy.android.$suite || exit 1
done
```

[Sidebar evidence](evidence/room.md) · [Android checks](evidence/android.md) · [Core task and limitations](evidence/live.md) · [Offline rota](examples/rota/rota.html) · [Field kit](examples/fieldkit/index.html) · [Desktop experiment](docs/architecture.md)

## License

Original work is available under [MITNC-1.0](LICENSE). It excludes certain parties and is not OSI-approved. Third-party terms still apply. This repository does not distribute Vivy, browser binaries, or system fonts.
