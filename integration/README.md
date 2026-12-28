# Android integration

Vivy pins this repository at `modules/matsumoto`. Initialize the recorded submodule and select `matsumoto` with the host module loader. The host packages the three Skills and the Kotlin sources under `integration/android` from the same commit. Use a matching host with RoomPort support for named targets, detached scheduling and per-job output verification. A standalone Skill import does not register the sidebar.

The host owns the build, signing, authorization and execution lifecycle. Matsumoto owns its conversation and preferences. The integration never dispatches into the visible chat.
