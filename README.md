# Matsumoto · 松本

Matsumoto is a project companion for Vivy on Android. Describe what you want, compare directions, and review the work in your project. You can change course without assigning jobs to individual agents.

<img src="evidence/android/pngRooms.png" width="260" alt="Project workspace"> <img src="evidence/android/result.png" width="260" alt="Reviewing a result">

## Using Matsumoto

Open **Applications → Matsumoto** in a project with a configured Vivy connection. Pick a direction if you have a preference, add your goal to the chat draft, and review it before sending. The project workspace brings together feedback, interaction review (Lens), and checks on the delivered files (Proof). A report describes what the agent observed. Open the result to see what actually changed.

In builds with the optional [conversation module](integration/README.md), the sidebar opens a conversation directly. Its history belongs to the project and current Vivy thread. Vivy runs the task with the current connection and permissions.

Preference learning is off by default. An explicit choice takes precedence over learned preferences. [Heartseed](docs/heartseed.md) transfers selected project preferences between devices. Scheduled follow-ups require a separate request and may consume model quota. Check the schedule in Vivy before relying on a follow-up or assuming it has stopped.

## Development

The Android packages live in [application/skills](application/skills). Lens and Proof are dependencies of Matsumoto. Each package uses the host's native Skill assembly and PNG renderer. The private conversation module requires an authorized checkout. The standalone packages do not register that sidebar entry.

Use Python 3.9+, Node.js, a JDK, and a separate Vivy checkout. Browser checks use Chrome and playwright-core. For the package comparison, point APK at the original host build and INSTALLED_JSON at the installed source snapshot from an isolated device.

```sh
python3 tools/package.py
node tests/host.cjs "$VIVY"
python3 tests/readback.py "$APK" "$INSTALLED_JSON"
python3 -m unittest discover -s tests
node tests/fieldkit.mjs
node tests/ordering.mjs
```

[Sidebar evidence](evidence/room.md) · [Android checks](evidence/android.md) · [Core task and limitations](evidence/live.md) · [Offline rota](examples/rota/rota.html) · [Field kit](examples/fieldkit/index.html) · [Desktop experiment](docs/architecture.md)

## License

See [LICENSE](LICENSE). This repository does not distribute Vivy, browser binaries, or system fonts.
