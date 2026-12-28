from unittest import TestCase
from tools.eta import Trace, forecast

class Timing(TestCase):
    def test_queue(self):
        def job(t):
            return Trace('edit','small',(('queue',0),('work',20),('coordination',20+t),('done',25+t)))
        h=[job(30),job(40),job(50)]
        self.assertEqual(forecast(h,'edit','small',(10,25)),(45,80,3))
        self.assertIsNone(forecast(h,'edit','large'))
        self.assertIsNone(forecast(h,'edit','small',blocked=True))
        self.assertIsNone(forecast(h,'edit','small',None))
        self.assertEqual(forecast(h+[job(80)],'edit','small'),(35,85,4))
        self.assertEqual(forecast(h+[job(20)]*20,'edit','small'),(25,25,20))
        stalled=Trace('edit','small',(('work',0),('blocked',30),('work',100),('done',145)))
        self.assertEqual(stalled.phases()['blocked'],70)
        self.assertIsNone(forecast(h[:2]+[stalled],'edit','small'))
        for events in [(('work',5),('done',4)),(('queue',0),('work',1))]:
            with self.assertRaises(ValueError):
                Trace('edit','small',events).phases()
