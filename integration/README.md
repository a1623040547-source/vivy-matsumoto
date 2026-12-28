# Android integration

The Vivy maintainer owns the host build, version number, signing and distribution. Matsumoto owns the conversation, preferences, reports, questions, reading styles, speech and artwork. The only runtime is Vivy Core.

## Authorized build

Use Vivy's BUILDING.md for SDK, JDK, compiler and runtime inputs. In a clean Vivy checkout with the native room contract, run:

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

If a draft, attachment or running job blocks a send, the room keeps the input. Stopping a wait does not submit another request. Read the original chat before retrying. Reading preferences are separate from project votes. Heartseed excludes conversations.

The earlier staging patch and script at e609cee reproduce the isolated experiment only. Do not apply them to an integrated host.

## Report contract

The optional `report.split` value encodes `total|label:cap:count|label:cap:count`. Supply 2–6 distinct labels, 1–20 letters, digits, spaces, hyphens or underscores each. Use decimal integers without padding. Total ranges from 1 to 999, caps and counts from 0 to 999. Every unit must have equal weight and any assignment within these independent caps must be feasible. Do not use this for calendars, paired assignments or minimum quotas.

The module checks the count sum and bounds. Moving one unit from x to y changes squared load by 2(y−x+1). If x exceeds a non-full y by at least two, the report fails before writing. Otherwise convex marginal costs preclude a better allocation. This proves the numeric payload only. Compare the labels, caps, objective and result text with the actual brief separately.

Inspect returns the accepted allocation and cost. Trial counts stay outside the agent response and Heartseed. A new report clears the trial. Review instructions request anonymous, read-only checks. They cannot enforce child permissions or guarantee context isolation. Use synthetic data for reproduction.
