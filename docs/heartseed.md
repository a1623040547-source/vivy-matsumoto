# Heartseed

![Heartseed](../artwork/heartseed/96.png)

In **Matsumoto → Heartseed**, check the project and selected direction before exporting. Android 10+ publishes verified copies under Downloads/Matsumoto. Android 9 uses a selected local folder. The file picker may show a generic file icon. Keep both file and passphrase out of chat, Git, and shared folders.

The preview shows explicit project units, clock format, layout and reply style. Personal defaults and old revisions stay local. The file also carries the current round, choice, feedback, up to 48 dated choices, method version, and the last digest and change count for each companion. Disabling learning preserves prior history. Clear it before export if needed. Reports, source files, free text, chat, inferred preferences, permissions, accounts, credentials, and schedules are excluded.

Install the target project and compatible packages first. Back up the destination, cancel follow-ups, and check the Core schedule. Confirming applies only the settings shown as local revisions. Existing values for other fields and project notes remain local. Learning pauses and pending checks are dropped. Resume learning to use the settings. A copy with comparison or review records also replaces those records and clears the previous report. It grants no permissions. The project, revision history and imported review summaries share one Android preferences commit. After a process stop, reopen the project and check the preview before retrying. Projects without imported summaries still read the original member stores. Verify the sender separately.

An empty passphrase leaves the contents readable and modifiable by anyone with the file. Use a long random passphrase of at least eight characters. Lost passphrases cannot be recovered. Only local document providers are supported.

## File format

Network byte order, at most 1,024 bytes. Header fields are HSEED, format 1 or 2, suite, method 1, Proof 1, and Lens 1. Suite 0 uses a SHA-256 checksum. Suite 1 authenticates the header and uses a random 16-byte salt, a 12-byte nonce, PBKDF2-HMAC-SHA256 with 600,000 iterations, and AES-256-GCM.

The payload contains round, choice, feedback, vote count, each vote's round, timestamp in milliseconds and choice, then two counters and their optional digests. The reader rejects unsupported versions, missing or truncated data, excess length, duplicate rounds, and incorrect passphrases.

Copies without portable settings keep format 1. Format 2 appends four bytes inside the protected payload for units, clock, layout and reply style. Zero leaves the field untouched. Values start at one in the order metric/imperial, 12h/24h, prose/list/table and brief/plain/detailed. Older readers reject format 2.
