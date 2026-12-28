# Desktop browser review

[Review log and file digests](review-session.json) · [Preferences](review-preferences.png) · [Interrupted request](review-interrupted.png) · [Final selection](review-done.png)

The reviewer checked opting in, correcting and withdrawing a choice, turning learning off and clearing history. Previously saved preferences survived a later edit with learning off. Clearing preferences preserved the invitation. A failed revision left the previous download available. A lost creation receipt followed by resubmission produced one project.

Use a disposable database. Set CHROME and PLAYWRIGHT_CORE to a trusted browser and its driver. Run the two commands in separate terminals.

```sh
python3 -B matsumoto.py --db "$(mktemp -d)/review.sqlite" --port 39751
node tests/independent.mjs http://127.0.0.1:39751 --isolated
```
