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
