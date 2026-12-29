# Heartseed v1

![Heartseed](../artwork/heartseed/96.png)

In **Matsumoto → Heartseed**, check the project and selected direction before exporting. Android 10+ publishes verified copies under Downloads/Matsumoto. Android 9 uses a selected local folder. The file picker may show a generic file icon. Keep both file and passphrase out of chat, Git, and shared folders.

The file carries the current round, choice, feedback, up to 48 dated choices, method version, and the last digest and change count for each companion. Disabling learning preserves prior history. Clear it before export if needed. Reports, source files, free text, chat, inferred preferences, permissions, accounts, credentials, and schedules are excluded.

Install the target project and compatible packages first. Back up the destination, cancel follow-ups, and check the Core schedule. Import replaces project preferences and companion summaries and removes the previous report. It grants no permissions. Write failures trigger rollback, but process termination can interrupt the three writes. Verify the sender separately.

An empty passphrase leaves the contents readable and modifiable by anyone with the file. Use a long random passphrase of at least eight characters. Lost passphrases cannot be recovered. Only local document providers are supported.

## File format

Network byte order, at most 1,024 bytes. Header fields are HSEED, format 1, suite, method 1, Proof 1, and Lens 1. Suite 0 uses a SHA-256 checksum. Suite 1 authenticates the header and uses a random 16-byte salt, a 12-byte nonce, PBKDF2-HMAC-SHA256 with 600,000 iterations, and AES-256-GCM.

The payload contains round, choice, feedback, vote count, each vote's round, timestamp in milliseconds and choice, then two counters and their optional digests. The reader rejects unsupported versions, missing or truncated data, excess length, duplicate rounds, and incorrect passphrases.
