import argparse
import json
import os
import sqlite3
import threading
import time
from contextlib import contextmanager
from functools import partial
from http.server import SimpleHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path
from uuid import uuid4

import cards
import personal

ROOT = Path(__file__).resolve().parent
STYLES = personal.NAMES


def check(condition):
    if not condition:
        raise ValueError('操作已过期或输入有误，请刷新后再试。')


def clean(value, size):
    check(isinstance(value, str))
    s = ' '.join(value.split())
    check(0 < len(s) <= size and s.replace(chr(8205),'').isprintable() and not any(0xd800 <= ord(c) <= 0xdfff for c in s))
    return s


def log(p, message, follow):
    p.update(message=message, next=follow)
    p['history'].append(dict(time=time.strftime('%H:%M'), text=message))


def render(goal, turn):
    variants = []
    for k, name in STYLES.items():
        svg = cards.render(goal, k, turn)
        tests = cards.verify(svg, goal)
        if not tests or not all(t['passed'] for t in tests):
            raise ValueError('check')
        variants.append(dict(key=k, name=name, svg=svg, checks=tests))
    return variants


class Matsumoto:
    def __init__(self, path, seed=True):
        self.path = path
        with self.tx() as db:
            personal.install(db)
            db.execute('create table if not exists projects(id text primary key, data text, lease real, tries int)')
            db.execute('create table if not exists requests(id text primary key)')
            if seed and not db.execute('select 1 from projects').fetchone():
                self.create(db, '周六的河畔读书会')

    @contextmanager
    def tx(self):
        db = sqlite3.connect(self.path)
        try:
            db.execute('pragma foreign_keys=on')
            db.execute('pragma secure_delete=on')
            db.execute('begin immediate')
            yield db
            db.commit()
        finally:
            db.close()

    def save(self, db, p, lease=0, tries=0):
        p['revision'] += 1
        if p['status'] not in ('working','repair'):
            lease=-1
        db.execute('''insert into projects values(?,?,?,?) on conflict(id) do update set
          data=excluded.data,lease=excluded.lease,tries=excluded.tries''',
                   (p['id'],json.dumps(p,ensure_ascii=False),lease,tries))

    def create(self, db, goal):
        uid = uuid4().hex
        key, reason = personal.decide(db, uid)
        p = dict(id=uid,goal=goal,revision=0,status='working',round=1,history=[],variants=[],
                 selected=key,question=personal.interaction(db),preference=reason,choice=None,feedback=None,checks=[])
        log(p,'已收到活动主题','制作三款邀请卡并核对内容')
        self.save(db,p)

    def get(self, db, uid):
        row = db.execute('select data from projects where id=?',(uid,)).fetchone()
        check(row)
        return json.loads(row[0])

    def state(self):
        with self.tx() as db:
            return dict(projects=[json.loads(row[0]) for row in db.execute('select data from projects order by rowid desc')],
                        memory=personal.view(db))

    def action(self, a):
        check(isinstance(a,dict))
        op = a.get('action')
        with self.tx() as db:
            if op=='create':
                if a.get('requestId'):
                    if not db.execute('insert or ignore into requests values(?)',(clean(a['requestId'],100),)).rowcount:
                        return
                self.create(db, clean(a.get('goal'),100))
            elif op=='remember':
                check(type(a.get('enabled')) is bool)
                db.execute('update consent set enabled=?',(a['enabled'],))
                if not a['enabled']:
                    db.execute('delete from forecast')
            elif op=='note':
                check(personal.enabled(db))
                personal.record(db,'','note',clean(a.get('text'),300))
            elif op in ('forget','clear'):
                if op=='clear':
                    db.execute('delete from facts')
                else:
                    db.execute('delete from facts where id=?',(clean(a.get('item'),64),))
                db.execute('delete from forecast')
            else:
                p = self.get(db,clean(a.get('id'),64))
                check(a.get('revision')==p['revision'])
                status = p['status']
                if op=='pause':
                    check(status in ('working','repair','review'))
                    p.update(previous=status,status='paused')
                    log(p,'已暂停','恢复后从当前轮继续')
                elif op=='resume':
                    check(status in ('paused','blocked'))
                    p['status']=p.pop('previous','working')
                    log(p,'已恢复','可查看作品' if p['status']=='review' else '继续制作和核对')
                else:
                    check(status in ('review','done'))
                    if op in ('good','bad'):
                        check(status!='done' or op=='bad')
                        p.update(feedback=op,status='done' if op=='good' else 'repair')
                        msg='采用了当前作品' if op=='good' else '请求换一版'
                        personal.record(db,p['id'],'observation',msg)
                        log(p,msg,'可下载当前版本' if op=='good' else '保留主题，调整构图与配色')
                    else:
                        check(op in ('pick','skip','undo'))
                        v=a.get('choice') if op=='pick' else None
                        check(op!='pick' or v in tuple(STYLES))
                        p['choice']=v or ('skip' if op=='skip' else None)
                        if v:
                            if v!=p['selected']:
                                p.update(status='review',feedback=None)
                            p.update(selected=v,checks=next(x['checks'] for x in p['variants'] if x['key']==v))
                        personal.record(db,p['id'],'choice',v)
                        log(p,'已切换到'+STYLES[v] if v else ('已跳过' if op=='skip' else '已撤回偏好'),
                            '作品可以直接下载')
                self.save(db,p)
            personal.collect(db)

    def claim(self):
        with self.tx() as db:
            for data,tries in db.execute("select data,tries from projects where lease<=? and lease>=0 order by rowid" ,(time.time(),)):
                p=json.loads(data)
                if p['status'] not in ('working','repair'):
                    continue
                if tries>=3:
                    p.update(status='blocked')
                    log(p,'三次执行未完成','请检查后重试')
                    self.save(db,p)
                    continue
                self.save(db,p,time.time()+12,tries+1)
                return p,tries+1

    def work(self, engine=render):
        job=self.claim()
        if not job:
            return False
        p,tries=job
        turn=p['round']+int(bool(p['variants']))
        try:
            output=engine(p['goal'],turn)
        except Exception:
            output=None
        with self.tx() as db:
            if self.get(db,p['id'])['revision']!=p['revision']:
                return True
            if output:
                p.update(variants=output,round=turn,status='review',feedback=None,
                         choice=None,checks=next(x['checks'] for x in output if x['key']==p['selected']))
                log(p,f'第 {turn} 版已完成，三款均通过检查','可下载，也可以换一版')
                self.save(db,p)
            else:
                if tries>=3:
                    p['status']='blocked'
                log(p,'制作或检查未通过','请重试' if tries>=3 else '将自动重试')
                self.save(db,p,time.time()+1,tries)
        return True

    def run(self):
        due=0
        while True:
            if time.monotonic()>=due:
                with self.tx() as db:
                    personal.collect(db)
                due=time.monotonic()+30
            if not self.work():
                time.sleep(.5)


class Web(SimpleHTTPRequestHandler):
    def log_message(self,*args):
        pass

    def end_headers(self):
        self.send_header('Cache-Control','no-store')
        self.send_header('Content-Security-Policy',"default-src 'self'; img-src 'self' blob: data:; style-src 'self' 'unsafe-inline'; frame-ancestors 'none'")
        super().end_headers()

    def api(self,write=False):
        try:
            host='127.0.0.1:'+str(self.server.server_port)
            check(self.headers.get('Host')==host and self.headers.get('Origin') in (None,'http://'+host))
            if write:
                size=int(self.headers.get('Content-Length','0'))
                check(self.headers.get_content_type()=='application/json' and 0<size<=8192)
                self.server.store.action(json.loads(self.rfile.read(size)))
            if not write:
                with self.server.store.tx() as db:
                    version=str(db.execute('pragma schema_version').fetchone()[0])+'-'+str(os.stat(self.server.store.path).st_mtime_ns)
                if self.headers.get('X-Matsumoto-Version')==version:
                    self.send_response(204)
                    self.end_headers()
                    return
            result=self.server.store.state()
            code=200
        except (ValueError,TypeError,sqlite3.ProgrammingError):
            result=dict(error='输入有误或版本已变化，请刷新再试。')
            code=409
        b=json.dumps(result,ensure_ascii=False).encode()
        self.send_response(code)
        if not write and code==200:
            self.send_header('X-Matsumoto-Version',version)
        self.send_header('Content-Type','application/json; charset=utf-8')
        self.send_header('Content-Length',str(len(b)))
        self.end_headers()
        self.wfile.write(b)

    def do_GET(self):
        if self.path=='/api/state':
            return self.api()
        super().do_GET()

    def do_POST(self):
        if self.path=='/api/action':
            return self.api(True)
        self.send_error(404)


if __name__=='__main__':
    parser=argparse.ArgumentParser()
    parser.add_argument('--port',type=int,default=39750)
    parser.add_argument('--db',default=str(ROOT/'local.sqlite'))
    parser.add_argument('--open',action='store_true')
    args=parser.parse_args()
    os.umask(0o077)
    server=ThreadingHTTPServer(('127.0.0.1',args.port),partial(Web,directory=str(ROOT/'web')))
    server.store=Matsumoto(args.db)
    threading.Thread(target=server.store.run,daemon=True).start()
    url=f'http://127.0.0.1:{server.server_port}'
    print(url,flush=True)
    if args.open:
        import webbrowser
        webbrowser.open(url)
    server.serve_forever()
