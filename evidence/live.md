# Core review of a volunteer rota

[Offline result](../examples/rota/rota.html) · [Mobile viewport](live/phone.png) · [Project report](live/desk22.png) · [Tool receipts](live/roles.json)

Both live trials required a follow-up request for independent review. The final working example includes desktop repairs. Neither run demonstrates unattended delivery.

## Building the rota

An early connection closure required a resume. One child read the first file and identified a timezone bug. The second revision fixed the timezone difference but still retained obsolete assignments and allocated shifts unevenly. A desktop correction addressed those cases and keyboard focus. The browser checks used synthetic input, three time zones and a 320 px viewport.

| Check | [First](live/first.txt) | [Reviewed](live/reviewed.txt) | [Corrected](live/final.txt) |
|---|---:|---:|---:|
| Page width in px | 369 | 369 | 320 |
| Zones retaining invalid shifts | 3/3 | 3/3 | 0/3 |
| Consistent across time zones | No | Yes | Yes |
| Sum of squared shift counts in UTC | 25 | 25 | 17 |

## Checking a decision

The [first report](live/first-report.json) incorrectly claimed that 3² + 3² + 1² was 17. It is 19. A reviewer checked the [corrected report](live/corrected-report.json) against the [arithmetic](live/arithmetic.txt). Allocating 2, 3 and 2 shifts reaches 17. This checks one week only.

| Trial | Requests | Input | Cached input | Output | Child input / output |
|---|---:|---:|---:|---:|---:|
| [Build](live/usage.json) | 26 | 590429 | 522752 | 12821 | 20351 / 420 |
| [Decision](live/usage22.json) | 14 | 168282 | 131840 | 2119 | 37014 / 1083 |

Child attribution uses tool-call continuity and the wait window. No separate provider invoice was available.

## Replay

Set CHROME and PLAYWRIGHT_CORE to trusted local installations. Use the supplied fixtures offline. Live model output can differ.

```sh
node tests/rota_oracle.mjs
node tests/rota.mjs tests/fixtures/first.html.txt --baseline
node tests/rota.mjs tests/fixtures/reviewed.html.txt --baseline
node tests/rota.mjs
python3 tools/run_metrics.py evidence/live/usage.json
python3 tools/run_metrics.py evidence/live/usage22.json
```
