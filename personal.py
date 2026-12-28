"""A single local person's opt-in, domain-scoped preference projection."""
import time
from uuid import uuid4

DAY = 86400
NAMES = dict(A='文艺风景', B='几何海报', C='极简留白')


def install(db):
    db.executescript("""
    create table if not exists consent(enabled integer);
    insert into consent select 0 where not exists(select 1 from consent);
    create table if not exists facts(id text primary key, source text, kind text,
      value text, prediction text, created real);
    create table if not exists signals(id text primary key references facts(id) on delete cascade,
      project text, key text, t real);
    create table if not exists forecast(project text primary key, key text);
    """)


def enabled(db):
    return bool(db.execute('select enabled from consent').fetchone()[0])


def record(db, source, kind, value):
    if not enabled(db):
        return
    if kind == 'choice':
        db.execute("delete from facts where source=? and kind='choice'", (source,))
    if not value:
        return
    p = db.execute('select key from forecast where project=?', (source,)).fetchone()
    db.execute('insert into facts values(?,?,?,?,?,?)',
               (uuid4().hex, source, kind, value, p[0] if p and kind == 'choice' else None, time.time()))


def collect(db, now=None):
    # Periodic catch-up uses source IDs. No scanning project history after opt-in.
    now = now or time.time()
    db.execute("delete from facts where kind!='note' and created<?", (now-90*DAY,))
    if enabled(db):
        db.execute("""insert into signals select f.id,source,value,created from facts f
          left join signals s on f.id=s.id where s.id is null and kind='choice'""")


def estimate(db, now=None):
    now = now or time.time()
    scores = dict.fromkeys(NAMES, 1.)
    count = 0
    for k, t in db.execute('select key,t from signals where t>=?', (now-90*DAY,)):
        scores[k] += .5 ** (max(0, now-t)/(14*DAY))
        count += 1
    a, b, _ = sorted(scores, key=scores.get, reverse=True)
    lead = (scores[a]-scores[b])/sum(scores.values())
    return (a if lead >= .10 else None), count, scores[a]/sum(scores.values())


def decide(db, project):
    if enabled(db):
        collect(db)
        key, n, _ = estimate(db)
        if key:
            db.execute('insert into forecast values(?,?)', (project, key))
            return key, f'参考 {n} 次选择，先看{NAMES[key]}。另两款也可选。'
    return 'A', '默认先看文艺风景。'


def consistent(db, key, n, share):
    recent = db.execute('select key from signals order by t desc limit 1').fetchone()
    return key and n >= 4 and share > .6 and recent and recent[0] == key


def interaction(db):
    if enabled(db):
        key, n, share = estimate(db)
        if consistent(db, key, n, share):
            return '也可以换个方向'
    return '哪一版更合心意？'


def view(db):
    key, n, share = estimate(db)
    items, hits, trials = [], 0, 0
    for i, kind, v, pred, t in db.execute('select id,kind,value,prediction,created from facts order by created desc'):
        if pred:
            hits += int(v == pred)
            trials += 1
        items.append(dict(id=i, kind=kind, text='选了'+NAMES[v] if kind=='choice' else v,
                          time=time.strftime('%m-%d %H:%M', time.localtime(t))))
    return dict(enabled=enabled(db), items=items,
                updated=items[0]['time'] if items else '',
                summary=('近期可能喜欢'+NAMES[key] if key else '还没有明确的倾向') if enabled(db) else '未使用跨项目偏好',
                confidence=f'{n} 次选择 · '+('线索较一致' if consistent(db, key, n, share) else '仍不确定'),
                evaluation=f'预选与后续选择一致 {hits}/{trials} 次' if trials else '还没有可对照的后续选择')
