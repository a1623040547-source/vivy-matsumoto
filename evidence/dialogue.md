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

## Recovery and rendered output

The isolated 653 run used the published inputs and the same real provider. Request 4 failed locally before forwarding. Force-stop, reopen the same room and select Resume check. Request 5 continued the inspection without repeating the project turn. It claimed five checkboxes on a text-only result. See [interruption](dialogue/fault653.png), [reopened](dialogue/reopen653.png) and [false pass](dialogue/inspect653.png). The transport interruption in 649 has no established upstream cause. The reviewer failure in 650 was a test quota limit.

Build 655 at 730cf18 uses a separate, stateless call on the selected model, without project tools. The reviewer gets the original goal, confirmed room changes and parsed rows. It must independently state the required checkbox, flip and poll counts. A mismatch with the rendered structure withholds interaction. This is not a second provider or an independent human review.

- Vocabulary. While Core waited, return to Vivy, queue a one-word response using Send options, inject HTTP 400 before forwarding request 2, then reopen the room. [Resume task](dialogue/pre655.png) restored the predecessor. Requests 3, 4 and 5 produced the [four cards](dialogue/cards655a.png), inspection and queued reply respectively. The last two started 7 ms apart. The successor returned amber once. [Actual flipped](dialogue/actual655.png). Requests 1, 3 and 4 used 15,215 input and 157 output tokens. The queued reply cost another 15,330 input and 4 output.
- Workshop. Requests 6, 7 and 9 used 17,620 input and 245 output tokens. [All five rows](dialogue/full655.png) checked on the emulator. The independent test checks durations and continuity. During work, foreground request 8 returned a first provider token in 1,046 ms. It imposed two questions on someone asking for company. A separate prompt-only probe with reduced context also asked two questions. This remains an editorial failure.
- Compare [653](dialogue/usage653.json), [655](dialogue/usage655.json) and [device inventory](dialogue/inventory655.txt). Local failures have no provider receipts. No extrapolation to long-term cost or uptime. The queue test covered one waiting message. Multi-hour operation, multiple waiting messages, automated repair on live failures and real reader preference remain unproven.
