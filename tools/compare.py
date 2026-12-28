"""Run both catalog strategies on the same active bodies. Pass the desktop methods.py path."""
from pathlib import Path
import hashlib,json,re,sys,tempfile,importlib.util
from datetime import date
from methods import review,suggest
spec=importlib.util.spec_from_file_location('desktop',sys.argv[1])
desktop=importlib.util.module_from_spec(spec)
spec.loader.exec_module(desktop)
active=review(json.loads(Path('methods/catalog.json').read_text()),date.today())[0]
aliases=json.loads(Path('methods/aliases.json').read_text())

def scoring(text):
    if not re.search('查阅|查一下|参照|参考|依据|验收|核对|验证|复核|怎么|如何|怎样|[?？]|consult|look up|refer to|verify|audit|how to|review',text,re.I):
        return 'none'
    ranked=[]
    for item in active.values():
        k=item['key']
        spans=[m.span() for w in aliases[k] if (m:=re.search('(?<![a-z])'+re.escape(w)+'(?![a-z])' if w.isascii() else w,text.lower()))]
        end=count=0
        for a,b in sorted(spans,key=lambda p:p[1]):
            if a>=end:
                count+=1
                end=b
        if count:ranked.append((count,k))
    ranked.sort(reverse=True)
    if not ranked or len(ranked)>1 and ranked[0][0]-ranked[1][0]<2:return 'none'
    return ranked[0][1]

with tempfile.TemporaryDirectory() as tmp:
    root=Path(tmp)
    rows=[]
    for item in active.values():
        name='roles/'+item['role']+'/'+item['key']+'.md'
        f=root/name
        f.parent.mkdir(exist_ok=True,parents=True)
        f.write_text(item['steps'])
        rows.append(dict(role=item['role'],project='',file=name,state='active',decision=item['key'],when=item['when'],evidence=item['evidence'],sha256=hashlib.sha256(f.read_bytes()).hexdigest()))
    (root/'roles/methods.json').write_text(json.dumps(rows))
    assert len(desktop.catalog(root)[0])==len(active)
    report={'desktop':hashlib.sha256(Path(sys.argv[1]).read_bytes()).hexdigest(),'originalSize':len(desktop.catalog()[0])}
    for dataset in ['holdout','conflicts']:
        result=[]
        for key,*qs in json.loads(Path('methods/'+dataset+'.json').read_text()):
            for q in qs:
                found=desktop.search('',q,root=root)
                result.append([key,Path(found[0]['file']).stem if found else 'none',suggest(q,active,aliases),scoring(q)])
        report[dataset]=dict(rows=result,expected=sum(r[0]!='none' for r in result))
        for n,method in enumerate(['desktop','unique','foreground'],1):
            report[dataset][method]=dict(hits=sum(r[n]==r[0]!='none' for r in result),wrong=sum(r[n]!='none' and r[n]!=r[0] for r in result))
    print(json.dumps(report,indent=2))
