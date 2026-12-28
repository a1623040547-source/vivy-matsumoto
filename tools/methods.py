"""Review the active index before packaging. Only active method bodies go into Skill resources."""
from collections import defaultdict
from datetime import date
from pathlib import Path
import re
import json, sys, hashlib

ROOT=Path(__file__).resolve().parents[1]
def review(rows,today):
    buckets=defaultdict(list)
    rejected={}
    seen=set()
    for r in rows:
        if r['role'] not in ('matsu_lens','matsu_proof') or not re.fullmatch('[a-z_][a-z0-9_]{0,23}',r['key']):
            raise ValueError('invalid identifier')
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
            entries.append(dict(title='@'+r['key']+': '+r['when'],text=r['steps']))
        index=' '.join(e['title'] for e in entries)
        if len(index)>320:raise ValueError('split the index by topic before publishing')
        data=json.dumps(dict(description=index,entries=entries),ensure_ascii=False,indent=2)+'\n'
        path=folder/'method.json'
        if write:path.write_text(data)
        elif data!=path.read_text():raise ValueError('rebuild reviewed resources: '+role)
    aliases=json.loads((ROOT/'methods/aliases.json').read_text())
    topics=json.loads((ROOT/'methods/topics.json').read_text())
    table=[]
    for name,r in sorted(active.items()):
        cues=aliases[r['key']]
        if not cues or not all(re.fullmatch('[a-z 一-龥]+',t) for t in cues):
            raise ValueError('invalid cue')
        encoded=json.dumps('|'.join(cues),ensure_ascii=False)
        key=r['key']
        labels=topics[key]
        if len(labels)!=3 or not all(t and all(c.isalpha() or c==' ' for c in t) for t in labels):
            raise ValueError('invalid topic')
        topic=json.dumps(' '.join(labels),ensure_ascii=False)
        digest=hashlib.sha256(r['steps'].encode()).hexdigest()
        table.append(f'        Entry("{r["role"]}","@{key}:",{encoded},{topic},"{digest}",{date.fromisoformat(r["review"]).toordinal()-719163}L)')
    path=ROOT/'integration/android/MatsuIndex.kt'
    source=path.read_text()
    head,marker,tail=source.partition('    private val entries=listOf(\n')
    if not marker or '\n    )\n' not in tail:
        raise ValueError('catalog delimiters not found')
    data=head+marker+',\n'.join(table)+tail[tail.index('\n    )\n'):]
    if write:path.write_text(data)
    elif data!=path.read_text():raise ValueError('rebuild alias index')
    if any(not v.startswith('replaced by ') for v in skipped.values()):
        raise ValueError('review exclusions and record retirement or resolution')



def suggest(text,active,aliases):
    """Mac experiment. Return an unambiguous tag or abstain. Never pass raw evidence."""
    matched={r['key'] for r in active.values()
             if any((term in text.casefold() if not term.isascii() else re.search(r'(?<![a-z])'+re.escape(term)+r'(?![a-z])',text.casefold())) for term in aliases.get(r['key'],()))}
    return next(iter(matched)) if len(matched)==1 else 'none'
if __name__=='__main__':export('--write' in sys.argv)
