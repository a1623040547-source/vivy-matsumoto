# Desktop invitation studio

This first experiment runs locally for one person on a trusted Mac. For the Android application see the [project overview](../README.md) and [Vivy integration](../integration/README.md).

Run `python3 matsumoto.py --open --port 0` with Python 3.9 or later. Stop with Ctrl+C. State lives in local.sqlite. The browser requires no external service.

A project holds its brief, render attempts, revisions and selected output. A worker claims a job, renders alternatives, checks the result and retries recoverable failures. Interrupted work can resume. The viewer can change direction, pause or download. Titles are limited to 100 characters. Text measurements are approximate and depend on local fonts.

Personalization starts off. Only consented choices inform subsequent ordering. An explicit selection overrides an estimate. A private note stays outside ranking. Test both a change of taste and revoked consent before relying on personalization.

## Design decisions

- [Double Diamond](https://www.designcouncil.org.uk/resources/the-double-diamond/) informed the move from an activity goal to tangible alternatives. A comparison changes multiple visual properties, so it cannot establish a single cause.
- [Time-dependent preferences](https://courses.ischool.berkeley.edu/i290-dm/s11/SECURE/p89-koren.pdf) informed the use of decaying counts for small samples.
- [Multi-agent engineering](https://www.anthropic.com/research/multi-agent-research-system) motivates independent review where it matters. The invitation renderer and its deterministic checks need no model.

See [behavior checks](behavior.md) and the [paired experiment](../evidence/results.md).
