"""Compare sanitized provider usage. No prompts, live access or prices required."""
from pathlib import Path
import json
import sys


def report(calls):
    rows = list(calls)
    if not rows:
        raise ValueError('No provider calls')
    for call in rows:
        for name in ('input', 'output', 'cached'):
            if type(call.get(name)) is not int or call[name] < 0:
                raise ValueError('Missing or invalid ' + name)
        if call['cached'] > call['input']:
            raise ValueError('Inconsistent cache count')
    # Split on the actual first write, not on a presumed number of turns.
    write = next((i for i, call in enumerate(rows) if 'project_edit' in call['tools']), None)
    tokens = [r['input'] + r['output'] for r in rows]
    result = dict(calls=len(rows), tokens=sum(tokens), cached=sum(r['cached'] for r in rows),
                  before_write=sum(tokens[:write]) if write is not None else None,
                  write_calls=sum('project_edit' in r['tools'] for r in rows))
    if all('schema_bytes' in r and 'same_messages_bytes' in r for r in rows):
        # Compare adjacent requests. Serialized bytes are not provider tokens.
        result.update(schema_bytes=sum(r['schema_bytes'] for r in rows),
                      repeated_schema_bytes=sum(r['schema_bytes'] for r in rows[1:] if r['same_schema']),
                      repeated_message_bytes=sum(r['same_messages_bytes'] for r in rows[1:]))
    return result


if __name__ == '__main__':
    root = Path(__file__).resolve().parents[1] / 'evidence/team'
    prior = json.loads((root / 'lab672.json').read_text())
    print('672 project', report([r for r in prior['calls'] if r['call'] >= 9]))
    for name in sys.argv[1:]:
        record = json.loads(Path(name).read_text())
        for trial in record['trials']:
            print(trial['name'], report(trial['calls']))
