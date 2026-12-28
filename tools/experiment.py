"""Paired synthetic trials. Run with python3 -B tools/experiment.py [dev-team]."""
import sys, json, time, tempfile
from pathlib import Path
root = Path(__file__).resolve().parents[1]
team = Path(sys.argv[1]).resolve() if len(sys.argv)>1 else root.parent/'dev-team'
sys.path[:0] = [str(root),str(team)]
import cards
from matsumoto import Matsumoto

goals = ['河畔读书','太空 & 月亮','<夏>','画展 🎨','茶话会','Atelier','山'*100,
         '晚餐','新年','雕版','音乐沙龙','春日']
votes = 'CCCCBBBBCAAA'


def exercise(mode):
    start = time.perf_counter()
    with tempfile.TemporaryDirectory() as tmp:
        s=Matsumoto(tmp+'/data',False)
        if mode=='adaptive':
            s.action(dict(action='remember',enabled=True))
        renders=errors=hits=passed=switches=0
        trace=[]
        original=cards.render
        def perturb(goal,k,n):
            nonlocal renders,errors
            renders+=1
            svg=original(goal,k,n)
            if k=='A' and not attempts and index%3==0:
                errors+=1
                return svg.replace('width="720"','width="1"',1)
            return svg
        cards.render=perturb
        try:
            for index,(goal,choice) in enumerate(zip(goals,votes)):
                attempts=0
                s.action(dict(action='create',goal=goal))
                while True:
                    assert s.work()
                    attempts+=1
                    p=s.state()['projects'][0]
                    if p['status']=='review':
                        break
                    assert attempts<3
                    # Advance the retry lease, excluding the idle second from CPU path comparison.
                    with s.tx() as db:
                        db.execute('update projects set lease=0 where lease>0')
                passed+=int(all(c['passed'] for v in p['variants'] for c in cards.verify(v['svg'],goal)))
                hits+=int(p['selected']==choice)
                switches+=int(p['selected']!=choice)
                trace.append(p['selected'])
                s.action(dict(action='pick',id=p['id'],revision=p['revision'],choice=choice))
            return dict(valid=passed,first_choice=hits,changes_needed=switches,preview=''.join(trace),
                        injected=errors,retries=renders-3*len(goals),renders=renders,
                        elapsed_ms=round((time.perf_counter()-start)*1000),model_calls=0)
        finally:
            cards.render=original


if __name__=='__main__':
    if '--fixture' in sys.argv:
        print(json.dumps(exercise('fixed')))
    else:
        from test_team import Workflow
        fixture=Workflow()
        fixture.setUp()
        try:
            path=fixture.root/'projects/sample/features.json'
            fixture.save(path,{'unit':{'check':[sys.executable,'-B',str(Path(__file__).resolve()),str(team),'--fixture']}})
            t=time.perf_counter()
            fixture.cli('init','sample')
            fixture.commit(fixture.src,'new')
            report=json.loads(fixture.cli('verify','sample'))
            assert report['status']=='pass'
            fixed=json.loads(report['output'])
            coordination=round((time.perf_counter()-t)*1000)
        finally:
            fixture.doCleanups()
        adaptive=exercise('adaptive')
        assert all(m['valid']==12 and m['injected']==m['retries']==4 for m in [fixed,adaptive])
        print(json.dumps(dict(team_init_commit_verify_ms=coordination,fixed=fixed,adaptive=adaptive,
                              synthetic_choices=votes),indent=2))
