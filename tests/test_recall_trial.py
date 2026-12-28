"""Re-score stored, shuffled model outputs without network access."""
import json,random,unittest
from pathlib import Path

KEYS=['none','entry','choice','reuse','revision','interval','controls','capacity','status']
ROOT=Path(__file__).resolve().parents[1]
def score(target,labels):
    return (sum(x==y!='none' for x,y in zip(target,labels)),
            sum(x!=y and y not in ('none','invalid') for x,y in zip(target,labels)),
            labels.count('invalid'))

class Replay(unittest.TestCase):
    def test_batches(self):
        totals=[0,0,0]
        for group,seed in [('fresh',160),('unseen',190)]:
            for j in range(1,4):
                rows=json.loads((ROOT/'methods'/(group+'.json')).read_text())
                random.Random(seed+j).shuffle(rows)
                target=[r[0] for r in rows]
                outputs=[]
                for mode in ('ranking','numeric'):
                    r=json.loads((ROOT/'evidence/team'/(mode+'.json')).read_text())[group][j-1]
                    values=json.loads(r['response'].strip().removeprefix('```json').removesuffix('```').strip())
                    self.assertEqual(len(values),len(target))
                    result=[KEYS[n] if mode=='numeric' and type(n)==int and 0<=n<len(KEYS)
                            else n if mode=='ranking' and n in KEYS else 'invalid' for n in values]
                    self.assertEqual(score(target,result),(r['hits'],r['wrong'],r['invalid']))
                    outputs.append(result)
                agreement=[a if a==b else 'none' for a,b in zip(*outputs)]
                totals=[x+y for x,y in zip(totals,score(target,agreement))]
        print('Post hoc agreement hits/wrong/invalid',totals)

    def test_jvm(self):
        for line in (ROOT/'evidence/team/local.tsv').read_text().splitlines():
            rev,dataset,row,language,key,predicted,reads,chars,elapsed=line.split('\t')
            query=json.loads((ROOT/'methods'/(dataset+'.json')).read_text())[int(row)]
            self.assertEqual(query[0],key)
            self.assertTrue(query[int(language)])
            self.assertIn(predicted,KEYS)
            self.assertEqual(int(reads),int(predicted!='none'))
