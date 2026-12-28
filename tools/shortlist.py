"""Score recorded predictions offline. Run from the project root after tools/replay.sh."""
from pathlib import Path
import json,sys,statistics

def summarize(path):
    rows={}
    support={}
    for line in Path(path).read_text().splitlines():
        rev,group,i,j,truth,label,reads,chars,elapsed,*tail=line.split('\t')
        key=(group,int(i),int(j))
        assert truth==json.loads(Path(f'methods/{group}.json').read_text())[int(i)][0]
        assert int(reads)==(label!='none')
        candidate=tail[0].split(',') if tail and tail[0] else []
        if rev=="current":support[key]=tail[1]
        rows.setdefault(rev,{})[key]=(truth,label,candidate,int(elapsed))
    for rev,run in rows.items():
        for group in sorted({k[0] for k in run}):
            cases=[v for k,v in run.items() if k[0]==group]
            print(rev,group,len(cases),'eligible',sum(t!='none' for t,*_ in cases),
                'hits',sum(t==a!='none' for t,a,*_ in cases),
                'wrong',sum(t!=a and a!='none' for t,a,*_ in cases),
                'top3',sum(t in c for t,a,c,_ in cases) if rev=='current' else '-',
                'medianUs',statistics.median(v[-1] for v in cases))
    rerank=rows['current'].copy()
    trace=json.loads(Path('evidence/team/shortlist.json').read_text())
    visited=set()
    for b in trace['batches']:
        votes=json.loads(b['response'])
        assert len(votes)==len(b['rows'])
        for raw,v in zip(b['rows'],votes):
            key=tuple(raw)
            assert key not in visited
            visited.add(key)
            truth,a,c,elapsed=rerank[key]
            assert a=='none' and c
            if type(v)==int and 0<v<=len(c):rerank[key]=(truth,c[v-1],c,elapsed)
    agreed={k:v if v[1]==support[k] else rows['current'][k] for k,v in rerank.items()}
    for name,predictions in [('model',rerank),('agreement',agreed)]:
        for group in ('fresh','unseen','blind'):
            cases=[v for k,v in predictions.items() if k[0]==group]
            print(name,group,'hits',sum(t==a!='none' for t,a,*_ in cases),
                'wrong',sum(t!=a and a!='none' for t,a,*_ in cases),
                'false activation',sum(t=='none'!=a for t,a,*_ in cases))
    print('batches',len(trace['batches']),'input + output tokens',
        sum(b['prompt']+b['completion'] for b in trace['batches']))
if __name__=='__main__':summarize(sys.argv[1])
