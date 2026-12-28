# Sidebar checks

[Integration](../integration/README.md) · [Original gitlink](room/gitlink.txt) · [Core task](live.md)

The original experiment used an isolated host at c4acc0d and a private checkout under external/matsumoto. Its staging patch and script are reproducible at e609cee. The integrated host now uses modules/matsumoto.

- [Inventory](room/inventory.txt) compared 314 unchanged host entries with 20 additional module files. The emulator retained synthetic chats across an update. The [sidebar](room/sidebar.png) opened the [room](room/roomEntry.png) directly. Closing a test connection and cancelling left a [stale wait](room/cancelled.png).
- [End the wait](room/recover639.png) recovered the [draft](room/kept639.png). Only an explicit [send](room/send639.png) retried. The [provider trace](room/usage639.json) includes two rejected calls. The model replied but [tool discovery failed](room/blocked639.png). That staging build had omitted root Skill bindings.
- [Brief](room/open639.png), [detailed](room/detail639.png) and [selected](room/selected639.png) views checked local reading choices. Android TTS connected but no suitable offline voice was verified. The [retry state](room/tts639.png) is not evidence of playback.
- The staging regression checks preserve unrelated bindings, reject incompatible or denied pins, and refuse repeated assembly. A later build must separately verify live tool use.

## Live handoff and cold start in the isolated 640 experiment

The [inventory](room/final-inventory.txt) confirms three version bindings, 20 private files and 314 shared seed files. The private APK was 137,105,496 bytes. The comparison used an unmounted seed from the same build. The public APK was checked separately for absence of private files.

1. The reviewer opened an existing synthetic rota chat from the [sidebar](room/side640.png). The emulator showed unrelated application recovery prompts. [Core failed to start](room/send640.png) and no request reached the model. The reviewer force-stopped, reopened and retyped the message. This did not establish the cause or prove draft persistence.
2. After [submission](room/check640.png), Kimi K2.6 discovered the module via core_info. [Tool receipts](room/tools640.json) show inspect reading round 2, revision 3, then report writing round 3, revision 4. The [answer](room/answer640.png) and [card](room/round640.png) assigned Ana to Monday. This transferred a prior decision without recalculating the schedule or spawning another agent.
3. The reviewer marked the result [accepted](room/accepted640.png). After a forced stop, opening the [same conversation](room/restored640.png) restored the result, acceptance and reading style B without a second handoff. These were synthetic choices.
4. Recompute [usage](room/usage640.json) with `python3 tools/run_metrics.py evidence/room/usage640.json`. Four requests used 75,301 input tokens, including 55,552 cached tokens, and 299 output tokens. Model time totaled 13.56 seconds excluding UI wait. No invoice was available.

The experiment verified live tool use and completed-result recovery in one project and thread. It did not verify interrupted work, long-running tasks across threads, or the final integrated release. Long histories required scrolling to the result.

## Capped allocation in the integrated room

Isolated Vivy 3a3e9fa with a local test gitlink, API 35, [new chat](room/side646.png), Kimi K2.6 through a loopback TLS test connection. No user files. In each clean thread the operator sent [one identical goal](room/sent646.png).

> Divide 7 identical kits fairly among Oak Pine and Elm. Their limits are 7 7 and 2. Is 3 3 1 best by sum of squares. Let me try the best split.

The [earlier decision](live.md) asked about the same arithmetic bound in a kitchen rota. Here the constraints are independent caps. This tests a related failure, not full scheduling. The task, host and history changed. Cost differences do not establish a general improvement.

| Run | Requests | Input / cached / output | Outcome |
|---|---:|---:|---|
| Earlier decision | 14 | 168282 / 131840 / 2119 | Operator requested a reviewer |
| [646](room/usage646.json) | 1 | 11524 / 256 / 900 | [Output ceiling](room/chat646.png), no tool call |
| [646 retry](room/usage646b.json) | 9 | 92621 / 64256 / 2430 | Autonomous reviewer, correct [answer](room/end646.png), missing card |

Only the completion limit changed on retry, from 900 to 2400. The parent spawned verify_split_optimization and waited. The child received anonymized variables **and the proposed answer**. This was independent computation, not a blind review. After unsuccessful interpreter probes it used Android awk to enumerate [all 21 feasible assignments](room/enumeration.csv). Requests 3–8 used 56377 input and 1596 output tokens. The parent resumed on request 9. No manual review request was sent. Check arithmetic without a model using SplitTest. It compares all 3250 nonzero three-way candidates with caps 0–4 to exhaustive minima, including 1300 ties or unique optima. The test also covers invalid payloads, replacement, invalid trial transfers and withdrawing a vote after pausing learning.

### Delivery check on 647

The module at 25b7762 made tool delivery explicit. The host clone differs from 3a3e9fa only at its test gitlink. Build 647 was installed over 646 and pulled back from the emulator. Its SHA-256 matched the build. [Inventory](room/inventory647.txt) compares 21 module files, all 316 entries in the same host's unmounted seed and three bindings. The public APK line uses an earlier unmounted build for a separate absence check.

- [Same input](room/sent647.png), fresh conversation. After three unavailable interpreter attempts the agent used Android shell arithmetic. Two stale writes failed before [revision 1](room/tools647.json) succeeded. The structured split was optimal. The [text](room/answer647.png) wrongly suggested any permutation works. Elm cannot receive three. Select **Revise**, try moving Oak to [full Elm](room/cap647.png), then [move one to Pine](room/moved647.png). The trial increases cost from 17 to 21. Select [C](room/choice647.png). [Force stop and reopen](room/restored647.png) retains the choice and trial.
- In the same chat send “The last card says any order works. This matters for our delivery. Now 11 kits for Oak Pine Elm and Ash with limits 1 3 9 9. Show a fair plan I can try and which swaps really work.” Inspect returned Revise and C at revision 4, without the trial counts. Report replaced the old trial at revision 5. Of 72 feasible tuples only [1,3,3,4](room/card647.png) and [1,3,4,3](room/swap647.png) minimize squared load at 35. The [reply](room/follow647.png) correctly limits the swap. The [offline voice](room/voice647.png) was unavailable.

| Run | Requests | Uncached input | Output | Summed request time |
|---|---:|---:|---:|---:|
| Earlier decision | 14 | 36442 | 2119 | 50.60 s |
| [647 first](room/usage647.json) | 12 | 25256 | 2087 | 47.21 s |
| [647 follow-up](room/usage647c.json) | 7 | 8114 | 1263 | 28.65 s |

Neither 647 turn spawned a child. No run demonstrated both autonomous review and interactive publication together. The numeric guard is independent of model output prose. Test billing was unavailable. Each row excludes other runs and UI latency. The room hides its request instructions, but the borrowed Vivy chat still exposes them. A separate host instruction channel and verifiable reviewer receipts would let the room distinguish review from a single agent's answer without dispatching extra model calls.
