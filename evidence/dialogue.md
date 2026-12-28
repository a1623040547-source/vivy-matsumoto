# Conversation trials

Private QA only. Product 1.0.0 on an isolated Android emulator, host 3a3e9fa plus the proposed Room port. Open the sidebar, select Matsumoto and send the synthetic inputs in [the fixture](dialogue/intents.txt). Use fresh chats for the two delivery trials. Never request a reviewer in the user input. Inspect the actual rows, interact, force-stop and reopen. Numeric receipts in [dialogue](dialogue/) omit credentials, request bodies and project data. Kimi K2.6 streamed real foreground responses. Core handled the background. Fault injection is identified separately.

Build 648 hit a short output cap. On 649 the greeting took 698 ms to the first provider token, 992 ms to first app text and 1,138 ms to finish (one sample, 194 input tokens). The lake reply added an assumption about the user's thoughts. A follow-up recalled the lake in about 1.06 s during a 20 s background request. A rename reached the checklist. After a connection failure we resumed once in Vivy. A separate injected 400 before upstream delivery preserved a recoverable draft. After updating to 650 the checkmark remained and manual resubmission worked.

| Build and request indices | Input / cached subset / output tokens | Sum of request seconds | Independent result |
|---|---|---:|---|
| 649 workshop 3–11 except 6 | 96368 / 73264 / 5707 | 96.66 | No child. Ended at 10:25 |
| 650 workshop 2–8 | 65587 / 41728 / 639 | 19.66 | Child derived the right constraints. Parent ended at 10:19 |
| 650 vocabulary 9–16 | 87778 / 59392 / 731 | 25.28 | Child interrupted at local request limit. Parent disclosed fallback. UI rendered five cards |

These are request sums, not elapsed time or billed amounts. Trials differ in context, steering and recovery. The local ceiling was extended once to finish the parent reply. A reviewer ran a shell echo despite a read-only instruction. Another opened unnecessary project files. Isolation needs host enforcement. The one workshop poll offered an incorrect total and was unnecessary by desk review. No user preference or satisfaction estimate follows.

The independent oracle in tests/test_delivery.py pins the recorded schedule failure. It does not validate live submissions. On 651 (c4302e5) we replayed the **same** stored vocabulary response offline. Compare [before](dialogue/flips650.png), [after](dialogue/deck651.png) and [restored](dialogue/restored651.png). Only four cards remain and the revealed answer persisted. The meaning of asistir is contextual. The APK pulled from the device matched the local build byte for byte. See [inventory](dialogue/inventory651.txt).

The latest planning guidance, optional profile use, independent checking of final results and interruption policy still need fresh field trials. No unattended acceptance gate, sustained uptime or superiority over another team is established.
