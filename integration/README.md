# Android integration

Vivy pins this repository at `modules/matsumoto`. Initialize the recorded submodule and select `matsumoto` with the host module loader. The host packages the three Skills and the Kotlin sources under `integration/android` from the same commit. Use a matching host with RoomPort support for named targets, detached scheduling and per-job output verification. A standalone Skill import does not register the sidebar.

The host owns the build, signing, authorization and execution lifecycle. Matsumoto owns its conversation and preferences. The integration never dispatches into the visible chat.

## Conversation review

Review a narrow Android screen with real taps, not just component snapshots.

- Start disconnected. One obvious connection action should leave the draft intact on return.
- Send a file alone, then two with a caption. Check one right-aligned group per send, readable previews after restart, and no invented caption.
- Interrupt a delayed reply after a second question. The status must identify the affected message. Keep the composer available and the other reply unchanged.
- Answer a choice, switch topics, then page back. Verify speaker identity, readable time separators, and read-only past answers. The return path must preserve the reading position.
