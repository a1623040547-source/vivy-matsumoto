"""Offline timing study. Use monotonic milliseconds from one clock per trace."""
from dataclasses import dataclass
import json
from pathlib import Path

@dataclass(frozen=True)
class Trace:
    category: str
    size: str
    events: tuple
    # First entry is admission. A phase owns the interval until the next event.

    def phases(self):
        totals = dict(queue=0, work=0, coordination=0, blocked=0)
        if len(self.events)<2 or self.events[-1][0]!='done':
            raise ValueError('no completed observation')
        for (phase,t),(_,end) in zip(self.events,self.events[1:]):
            if phase not in totals or type(t)!=int or type(end)!=int or not 0<=t<=end:
                raise ValueError('invalid phase or clock')
            totals[phase]+=end-t
        return totals

def forecast(history,category,size,queue=(0,0),blocked=False):
    # Prior queue delay is irrelevant when the current queue is known.
    if blocked or queue is None:
        return None
    if not 0<=queue[0]<=queue[1]:
        raise ValueError('queue')
    durations=[]
    for trace in history:
        if (trace.category,trace.size)!=(category,size):
            continue
        phases=trace.phases()
        if not phases['blocked']:
            durations.append(phases['work']+phases['coordination'])
    recent=durations[-20:]
    if len(recent)<3:
        return None
    return min(recent)+queue[0],max(recent)+queue[1],len(recent)

def replay():
    history=[]
    for build in (658,659,660,661):
        rows=json.loads((Path(__file__).resolve().parents[1]/'evidence'/'voice'/f'android{build}.json').read_text())
        for row in rows:
            # Only the request length is known before the first token.
            if len(row['input'])>35:
                continue
            estimate=forecast(history,'foreground','short')
            actual=row['elapsed']
            if build==661:
                lo,hi,n=estimate
                print(row['request'],n,lo,hi,actual,actual-(lo+hi)/2,lo<=actual<=hi)
            history.append(Trace('foreground','short',(('work',0),('done',actual))))

if __name__=='__main__':
    replay()
