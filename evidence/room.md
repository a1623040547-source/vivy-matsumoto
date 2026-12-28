# Sidebar checks

[Integration](../integration/README.md) · [Original gitlink](room/gitlink.txt) · [Core task](live.md)

The original experiment used an isolated host at c4acc0d and a private checkout under external/matsumoto. Its staging patch and script are reproducible at e609cee. The integrated host now uses modules/matsumoto.

- [Inventory](room/inventory.txt) compared 314 unchanged host entries with 20 additional module files. The emulator retained synthetic chats across an update. The [sidebar](room/sidebar.png) opened the [room](room/roomEntry.png) directly. Closing a test connection and cancelling left a [stale wait](room/cancelled.png).
- [End the wait](room/recover639.png) recovered the [draft](room/kept639.png). Only an explicit [send](room/send639.png) retried. The [provider trace](room/usage639.json) includes two rejected calls. The model replied but [tool discovery failed](room/blocked639.png). That staging build had omitted root Skill bindings.
- [Brief](room/open639.png), [detailed](room/detail639.png) and [selected](room/selected639.png) views checked local reading choices. Android TTS connected but no suitable offline voice was verified. The [retry state](room/tts639.png) is not evidence of playback.
- The staging regression checks preserve unrelated bindings, reject incompatible or denied pins, and refuse repeated assembly. A later build must separately verify live tool use.
