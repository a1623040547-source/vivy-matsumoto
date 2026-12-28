# Android integration

The Vivy maintainer owns the host build, version number, signing and distribution. Matsumoto owns the conversation, preferences, reports, questions, reading styles, speech and artwork. The only runtime is Vivy Core.

## Authorized build

The conversation experiment requires [the bounded host port](room-port.patch) on Vivy 3a3e9fa in an isolated checkout. Apply with `git apply --index` and review before changing the local pin. Unmodified hosts should keep their existing release pin. Use Vivy's BUILDING.md for SDK, JDK, compiler and runtime inputs. In a clean Vivy checkout with the native room contract, run:

```sh
git submodule update --init --checkout -- modules/matsumoto
git ls-tree HEAD modules/matsumoto
git -C modules/matsumoto rev-parse HEAD
VIVY_OUT="$PWD/../private-out" gradle --offline --no-build-cache -PskillModules=matsumoto assembleRelease
```

The two revisions must match. The builder uses the pinned application/skills packages and integration/android sources. It sets the room entry point, records module ownership, and respects conflicting project bindings. Do not put credentials in the checkout or build arguments. A public build omits the property and uses a different output directory. It requires no private files.

Compare same-revision builds with `python3 tests/verify_room.py PUBLIC_APK PRIVATE_APK` from this repository at the pinned revision or an identical module tree. A third argument accepts the corresponding unmounted source.json. The private APK contains **readable source**. Restrict access to authorized recipients.

## Ownership and recovery

The installed native app implements SideRoom. RoomPort borrows the current project, thread and model connection. A room keeps its own draft and up to 32 exchanges per project and thread. Replies are matched to the accepted job, cursor and original request. Existing chat history may influence the result. Clearing a room preserves the Core conversation and project files.

Foreground chat uses a separate no-tool call on the selected connection with at most four successful short exchanges and the new message. Each saved reply carries its conversation mode separately from the displayed text. Long messages keep their full body and move the reply instructions into the system field. Unrecognized output is shown as text and does not start work. It does not load role guides or project files. Reopening after interruption restores the saved user message without replay. A task marker hands only the original explicit request to Core. The model chooses this route and can make mistakes. Host permissions remain authoritative. Existing chat context can affect Core. No background service, second agent loop or new credentials are added.

Task work uses the existing job, thread and cursor. A separate steer control calls the running Core turn. A rejected steer retains the draft. Conversation timing measures first nonempty text and completion at the client, before display rendering. The proposed port adds an independent tool-free inspection call and delegates continuation to the existing host restore path. A waiting message may follow its own unfinished predecessor. Eligibility is refreshed when the task signal changes and checked again on click. A stale job, another predecessor or a changed workspace must never trigger resubmission.

In-room inspection compares one original goal, confirmed room corrections and parsed rows. The check has a 45-second cancellation request, one optional rewrite and a fresh check. A stopped inspection keeps the draft for manual continuation. A contradictory count withholds controls. No long-running Core task is automatically retried. The shared Core transcript and external files are outside this presentation check. A local interaction is enabled only after a final reply. Checklist toggles, card flips and optional polls stay in the original room entry. These events never change the public answer or count as project votes. Closing a page stops local speech and an unfinished foreground request. Project work is subject to the existing host lifecycle.

If a draft, attachment or running job blocks project dispatch, check the original chat before retrying. Stopping a wait does not submit another request. Read the original chat before retrying. Reading preferences are separate from project votes. Heartseed excludes conversations.

The earlier staging patch and script at e609cee reproduce the isolated experiment only. Do not apply them to an integrated host.

## Report contract

The optional `report.split` value encodes `total|label:cap:count|label:cap:count`. Supply 2–6 distinct labels, 1–20 letters, digits, spaces, hyphens or underscores each. Use decimal integers without padding. Total ranges from 1 to 999, caps and counts from 0 to 999. Every unit must have equal weight and any assignment within these independent caps must be feasible. Do not use this for calendars, paired assignments or minimum quotas.

The module checks the count sum and bounds. Moving one unit from x to y changes squared load by 2(y−x+1). If x exceeds a non-full y by at least two, the report fails before writing. Otherwise convex marginal costs preclude a better allocation. This proves the numeric payload only. Compare the labels, caps, objective and result text with the actual brief separately.

Inspect returns the accepted allocation and cost. Trial counts stay outside the agent response and Heartseed. A new report clears the trial. Review instructions request anonymous, read-only checks. They cannot enforce child permissions or guarantee context isolation. Use synthetic data for reproduction.
