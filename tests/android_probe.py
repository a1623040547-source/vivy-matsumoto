"""Isolated device protocol test only. No model inference and no outbound network."""
import sys,ssl,json
from pathlib import Path
sys.path.insert(0,str(Path(sys.argv[1])/'bench/device'))
import steer_provider as wire

def decide(req):
    msgs=req['messages']
    users=[i for i,m in enumerate(msgs) if m['role']=='user']
    if not users or 'matsumoto' not in str(msgs[users[-1]]['content']).lower():
        return 'Isolated protocol fixture. No action.',False
    trace=[m['content'] for m in msgs[users[-1]:] if m['role']=='tool']
    def call(ns,action,**kw):
        return ('skill_call',dict(namespace=ns,action=action,args=kw)),False
    i=len(trace)
    print('step',i,flush=True)
    if 'matsumoto.recurring' in str(msgs[users[-1]]['content']).lower():
        if i==0:return call('matsumoto','recurring')
        r=json.loads(trace[-1])
        if i==1 and r.get('ok') and r['data']['schedule']>0:
            print('hourly registered',r['data']['schedule'],flush=True)
            return ('schedule',dict(action='list')),False
        if i==2:
            num=json.loads(trace[0])['data']['schedule']
            found=next((x for x in r.get('schedules',[]) if x['id']==num and x['body'].startswith('Matsumoto · ') and x['period']==3600000),None)
            if found:
                print('hourly readback',num,found['state'],flush=True)
                return ('schedule',dict(action='delete',id=num)),False
        if i==3 and r.get('schedules')==[]:
            print('PASS test schedule removed',flush=True)
            return 'Registered and removed a synthetic hourly schedule. No scheduled inference tested.',False
        print('unconfirmed',str(r)[:160],flush=True)
        return 'Inspect the test schedule in chat options.',False
    if not i:
        return ('core_info',dict(member='matsumoto',refresh=True)),False
    try:
        row=json.loads(trace[-1])
        if i==1:
            assert row['members'][0]['available']
            return call('matsumoto','resource',name='workflow')
        if i==2:
            assert row['total']==3
            return call('matsumoto','refresh')
        assert row.get('ok')
        data=row['data']
        if i==3:
            print('choice',data.get('choice'),'revision',data['revision'],flush=True)
            return call('matsu_lens','compare',a='Keep only essentials',b='Group by use',c='Show unpacked first',skip=True,undo=True,continues=True)
        if i==4:
            assert data['issues']==[]
            return call('matsu_proof','fingerprint_file',path='application/skills/matsumoto/skill.json')
        if i==5:
            import hashlib
            sha=hashlib.sha256(Path('application/skills/matsumoto/skill.json').read_bytes()).hexdigest()
            assert data['sha256']==sha
            print('proof',sha,flush=True)
            return call('matsumoto','report',revision=json.loads(trace[2])['data']['revision'],
                goal='Pack a weekend bag',result='Offline checklist verified in desktop Chrome.',
                evidence='Fieldkit · 11 lines exported, including hidden checked items. No phone browser test yet.',
                next='Check the phone layout and saved selections.',a='Keep only essentials',b='Group by use',c='Show unpacked first')
        if i==6:
            assert data['report']['goal']=='Pack a weekend bag'
            return call('matsumoto','inspect')
        if i==7:
            assert data['report']['c']=='Show unpacked first'
            print('PASS persisted report',data['revision'],flush=True)
            return 'Protocol test passed. The project desk has a new report.',False
    except Exception as error:
        print('error',type(error).__name__,str(trace[-1])[:125],flush=True)
    return 'Probe stopped.',False

wire.decide=decide
tls=ssl.SSLContext(ssl.PROTOCOL_TLS_SERVER)
tls.load_cert_chain('.lab/qa.crt','.lab/qa.key')
with wire.ThreadingHTTPServer(('127.0.0.1',39749),wire.Api) as server:
    server.socket=tls.wrap_socket(server.socket,server_side=True)
    server.pause=0
    server.serve_forever()
