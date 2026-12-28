import tempfile
import unittest
from unittest.mock import patch
import personal
from matsumoto import Matsumoto, render


class Loop(unittest.TestCase):
    def setUp(self):
        temp = tempfile.TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        self.s = Matsumoto(temp.name+'/data', False)

    def now(self):
        return self.s.state()['projects'][0]

    def create(self):
        self.s.action(dict(action='create',goal='散步 👩‍💻'))
        self.assertTrue(self.s.work())
        return self.now()

    def act(self, op, **kw):
        p = self.now()
        self.s.action(dict(action=op,id=p['id'],revision=p['revision'],**kw))

    def memory(self):
        return self.s.state()['memory']['items']

    def test_silence_and_retry(self):
        req=dict(action='create',goal='散步',requestId='same')
        self.s.action(req)
        self.s.action(req)
        self.assertEqual(len(self.s.state()['projects']),1)
        self.s.work()
        p=self.now()
        self.assertEqual((p['status'],p['feedback']),('review',None))
        self.act('skip')
        self.act('bad')
        with self.assertRaises(ValueError):
            self.s.action(dict(action='bad',id=p['id'],revision=p['revision']))
        self.s.work()
        self.assertNotEqual(self.now()['variants'][0]['svg'],p['variants'][0]['svg'])
        self.assertEqual(self.now()['round'],2)
        self.assertEqual(self.memory(),[])

    def test_suspend_while_running(self):
        self.s.action(dict(action='create',goal='山'))
        def interrupt(*args):
            self.act('pause')
            return render(*args)
        self.s.work(interrupt)
        self.assertEqual(self.now()['status'],'paused')
        self.assertFalse(self.s.work())
        self.act('resume')
        self.s.work()
        self.assertEqual(self.now()['status'],'review')

    def test_process_loss_and_failed_qa(self):
        self.s.action(dict(action='create',goal='雨'))
        self.s.claim()
        s=Matsumoto(self.s.path,False)
        self.assertFalse(s.work())
        for _ in range(2):
            with s.tx() as db:
                db.execute('update projects set lease=0')
            with patch('cards.verify',return_value=[dict(passed=False)]):
                s.work()
        self.assertEqual(self.now()['status'],'blocked')
        self.act('resume')
        s.work()
        self.assertEqual(self.now()['status'],'review')

    def test_correction_and_consent(self):
        self.create()
        self.act('pick',choice='C')
        self.act('remember',enabled=True)
        self.assertFalse(self.memory())
        self.act('pick',choice='B')
        self.act('pick',choice='C')
        self.assertEqual(len(self.memory()),1)
        self.act('remember',enabled=False)
        self.act('pick',choice='A')
        self.assertEqual(len(self.memory()),1)
        self.assertEqual(self.create()['selected'],'A')
        self.act('remember',enabled=True)
        self.assertEqual(self.create()['selected'],'C')
        self.act('pick',choice='B')
        self.assertIn('0/1',self.s.state()['memory']['evaluation'])
        self.assertEqual(self.create()['selected'],'A')
        self.act('forget',item=self.memory()[0]['id'])
        self.assertEqual(self.create()['selected'],'C')
        self.act('clear')
        self.assertEqual(self.create()['selected'],'A')
        self.assertFalse(self.memory())

    def test_periodic_rebuild_and_time(self):
        self.s.action(dict(action='remember',enabled=True))
        with self.s.tx() as db:
            personal.record(db,'first','choice','C')
            personal.record(db,'next','observation','采用')
            self.assertIsNone(personal.estimate(db)[0])
            for _ in range(2):
                personal.collect(db)
            self.assertEqual(personal.estimate(db)[:2],('C',1))
            now=personal.time.time()
            self.assertIsNone(personal.estimate(db,now+28*personal.DAY)[0])
            personal.collect(db,now+91*personal.DAY)
            self.assertFalse(personal.view(db)['items'])

    def test_converge_and_reopen(self):
        self.s.action(dict(action='remember',enabled=True))
        for _ in range(4):
            self.create()
            self.act('pick',choice='B')
        p=self.create()
        self.assertEqual(p['question'],'也可以换个方向')
        self.assertEqual(len(p['variants']),3)
        self.act('pick',choice='C')
        self.act('good')
        self.assertEqual(self.now()['status'],'done')
        self.assertEqual(self.create()['question'],'哪一版更合心意？')
