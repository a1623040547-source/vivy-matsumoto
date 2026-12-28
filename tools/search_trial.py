"""Mac-only diagnostic, not routing logic. Run from repository root."""
import json,re,sqlite3,time,statistics,tracemalloc
from pathlib import Path
from datetime import date
from methods import review,suggest

def terms(s):
    words=re.findall('[a-z]{3,}|[一-龥]+',s.lower())
    return set(t for w in words for t in ([w] if w.isascii() else [w[i:i+2] for i in range(len(w)-1)])
               if t not in 'the and for this that are can was with from who how already let what first when them'.split())
def trial(dataset):
    active=review(json.loads(Path('methods/catalog.json').read_text()),date.today())[0]
    rows=list(active.values())
    aliases=json.loads(Path('methods/aliases.json').read_text())
    tests=json.loads(Path('methods/'+dataset+'.json').read_text())
    sql=sqlite3.connect(':memory:')
    sql.execute('create virtual table docs using fts5(id UNINDEXED, title, body)')
    sql.executemany('insert into docs values (?,?,?)',[(r['key'],' '.join(sorted(terms(r['when']))),' '.join(sorted(terms(r['steps'])))) for r in rows])
    titles={r['key']:terms(r['when']) for r in rows}
    def lookup(q):
        candidates=[(len(q & t),k) for k,t in titles.items() if q&t]
        return max(candidates)[1] if candidates else 'none'
    def ranked(q):
        if not q:return 'none'
        return next(sql.execute('select id from docs where docs match ? order by bm25(docs,0,3,1),id limit 1',(' OR '.join(sorted(q)),)),('none',))[0]
    report={'sqlite':sqlite3.sqlite_version,'dbBytes':sql.execute('pragma page_count').fetchone()[0]*sql.execute('pragma page_size').fetchone()[0]}
    def named(text):return suggest(text,active,aliases)
    for fn in (lookup,ranked,named):
        report[fn.__name__]={}
        for i,lang in enumerate(['zh','en'],1):
            queries=[r[i] if fn==named else terms(r[i]) for r in tests]
            answers=[fn(q) for q in queries]
            assert 'summary_only' not in answers
            hit=sum(k==a for (k,*_),a in zip(tests,answers) if k!='none')
            wrong=sum(a!='none' and k!=a for (k,*_),a in zip(tests,answers))
            t=[]
            tracemalloc.start()
            for _ in range(50):
                for q in queries:
                    start=time.perf_counter_ns()
                    fn(q)
                    t.append(time.perf_counter_ns()-start)
            peak=tracemalloc.get_traced_memory()[1]
            tracemalloc.stop()
            report[fn.__name__][lang]=dict(outputs=answers,hit=hit,expected=sum(k!="none" for k,*_ in tests),wrong=wrong,medianUs=statistics.median(t)/1000,pythonPeak=peak)
    sql.close()
    return report
if __name__=='__main__':print(json.dumps({dataset:trial(dataset) for dataset in ("probes","holdout")},indent=2))
