"""Review the active index before packaging. Only active method bodies go into Skill resources."""
from collections import defaultdict
from datetime import date
from pathlib import Path
import json, sys

ROOT=Path(__file__).resolve().parents[1]
def review(rows,today):
    buckets=defaultdict(list)
    rejected={}
    seen=set()
    for r in rows:
        name=r['role']+'/'+r['key']
        if name in seen:
            raise ValueError('duplicate identity '+name)
        seen.add(name)
        if r.get('retired'):
            rejected[name]='replaced by '+r['retired']
        elif r.get('negative'):
            rejected[name]='negative outcome'
        elif date.fromisoformat(r['review'])<=today:
            rejected[name]='review due'
        elif not r['basis'].strip() or not r['evidence'].startswith('evidence/') or '..' in r['evidence'] or not (ROOT/r['evidence']).is_file():
            rejected[name]='missing evidence'
        else:
            buckets[r['role'],r.get('decision',r['when']).strip().casefold()].append((name,r))
    active={}
    for bucket in buckets.values():
        if len({r['steps'].strip().casefold() for _,r in bucket})>1:
            for name,_ in bucket: rejected[name]='conflicting guidance'
            continue
        for i,(name,r) in enumerate(sorted(bucket)):
            if i: rejected[name]='duplicate of '+min(n for n,_ in bucket)
            else: active[name]=r
    return active,rejected

def export(write=False):
    rows=json.loads((ROOT/'methods/catalog.json').read_text())
    active,skipped=review(rows,date.today())
    print('Methods',len(active),'excluded',skipped)
    for role in ('matsu_lens','matsu_proof'):
        folder=ROOT/'application/skills'/role
        entries=[]
        for name,r in sorted(active.items()):
            if r['role']!=role: continue
            entries.append(dict(title='@'+r['key']+' '+r['when'],text=r['steps']+' Basis: '+r['basis']+'. Source: '+r['evidence']+'. Review by '+r['review']+'.'))
        if not entries: raise ValueError('no active methods')
        index=' '.join(e['title'] for e in entries)
        if len(index)>320:raise ValueError('split the index by topic before publishing')
        data=json.dumps(dict(description=index,entries=entries),ensure_ascii=False,indent=2)+'\n'
        path=folder/'method.json'
        if write:path.write_text(data)
        elif data!=path.read_text():raise ValueError('rebuild reviewed resources: '+role)
    if any(not v.startswith('replaced by ') for v in skipped.values()):
        raise ValueError('review exclusions and record retirement or resolution')

if __name__=='__main__':export('--write' in sys.argv)
