"""Aggregate numeric API receipts. No prompts, tool payloads or hidden reasoning."""
from pathlib import Path
import json,sys

def summarize(rows):
    ids=set()
    totals=dict(prompt=0,completion=0,cached=0,latency_ms=0)
    tools={}
    failures=0
    for row in rows:
        if type(row['request']) is not int or row['request'] in ids:
            raise ValueError("invalid or duplicate request")
        ids.add(row['request'])
        if not row['success']:
            failures+=1
            continue
        for k in totals:
            if type(row[k]) is not int or row[k]<0:
                raise ValueError(k)
            totals[k]+=row[k]
        if row['cached']>row['prompt']:
            raise ValueError('cache exceeds input')
        for name in row['calls']:
            tools[name]=tools.get(name,0)+1
    return dict(requests=len(ids),unmetered_failures=failures,
                uncached=totals['prompt']-totals['cached'],
                measured_tokens=totals['prompt']+totals['completion'],
                requested_tools=tools,**totals)

if __name__=='__main__':
    print(json.dumps(summarize(json.loads(Path(sys.argv[1]).read_text())),indent=2))
