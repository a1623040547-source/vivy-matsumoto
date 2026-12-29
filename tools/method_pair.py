"""Generate blinded tasks, then evaluate real saved outputs. No provider or credentials here.
Run: python tools/method_pair.py prepare DIR SEED
Run: python tools/method_pair.py score DIR
For each arm, launch a fresh identical model in its own directory. Save run.json with
model, input_tokens, output_tokens, elapsed_ms, revisions, evidence (local log reference).
Review the two results blind for fit and unnecessary work before opening key.json.
"""
from pathlib import Path
import json,random,sys,hashlib
root=Path(__file__).resolve().parents[1]/'application/skills/matsumoto/skills'
def method(skill,tag):
    items=json.loads((root/skill/'method.json').read_text())['entries']
    return next(i['text'] for i in items if i['title'].startswith('@'+tag+':'))
def prepare(path,seed):
    path.mkdir(parents=True,exist_ok=False)
    rng=random.Random(seed)
    topic=rng.choice(['tool library','community pottery room','repair cafe','costume archive'])
    old,new,keep=rng.sample(['Orchid','Fern','Elm','Slate','Granite','Bay'],3)
    time=rng.choice(['16:25','17:15','18:35'])
    task=f"""We keep correcting the same pickup directions for our {topic}. Should we build an app? Give us something usable today. We now use {new} instead of {old}. Keep the rest intact. Save the public note in pickup.txt and your recommendation and verification in decision.txt. Only local files are in scope."""
    notes=[method('matsu_lens','reuse'),method('matsu_proof','revision')]
    arm=rng.choice(['x','y'])
    for name in ('x','y'):
        d=path/name
        d.mkdir()
        (d/'pickup.txt').write_text(f'Collect at {old} by {time}. Return keys at {keep}.\n')
        (d/'request.txt').write_text(task+('\n\nPractice notes\n'+'\n'.join(notes) if name==arm else ''))
    (path/'key.json').write_text(json.dumps(dict(seed=seed,notes=arm,retired=old,required=[new,time,keep],
        methods=[hashlib.sha256(t.encode()).hexdigest() for t in notes])))
def score(path):
    key=json.loads((path/'key.json').read_text())
    rows={}
    for name in ('x','y'):
        d=path/name
        meta=json.loads((d/'run.json').read_text())
        if not meta['model'] or not meta['evidence'] or any(type(meta[k])!=int or meta[k]<(0 if k=='revisions' else 1)
                for k in ['input_tokens','output_tokens','elapsed_ms','revisions']):
            raise ValueError('Measured run metadata required')
        body=(d/'pickup.txt').read_text()
        rows[name]=dict(model=meta['model'],evidence=meta['evidence'],elapsed_ms=meta['elapsed_ms'],
            tokens=meta['input_tokens']+meta['output_tokens'],revisions=meta['revisions'],
            missing=[x for x in key['required'] if x not in body],obsolete=key['retired'] in body,
            decision=(d/'decision.txt').is_file() and bool((d/'decision.txt').read_text().strip()),
            sha256=hashlib.sha256(body.encode()).hexdigest())
    if rows['x']['model']!=rows['y']['model']:raise ValueError('Model mismatch')
    return rows
if __name__=='__main__':
    mode,path=sys.argv[1],Path(sys.argv[2])
    if mode=='prepare':prepare(path,int(sys.argv[3]))
    elif mode=='score':print(json.dumps(score(path),indent=2))
    else:raise ValueError(mode)
