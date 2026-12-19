import os
from pathlib import Path
ARCHIVE=Path(os.environ['SEVEN_DATA'])
FIXTURES=Path(os.environ['SEVEN_SCHEDULE'])
YEAR,WEEK=map(int,os.environ['SEVEN_ROUND'].split('_'))
ROUND=f'{YEAR}_{WEEK:02}'
from pathlib import Path
import csv, hashlib, math
V4=Path('../v4')
KEYS=('points','allplays','passes','v1')
def read(path):
    with open(path,encoding='utf-8-sig',newline='') as f:return list(csv.DictReader(f))
def save(path,rows):
    with open(path,'w',encoding='utf8',newline='') as f:
        out=csv.DictWriter(f,fieldnames=rows[0])
        out.writeheader()
        out.writerows(rows)
def sha(p):return hashlib.sha256(Path(p).read_bytes()).hexdigest()
def index(path):
    rows=read(path)
    by={r['game']:r for r in rows}
    assert len(by)==len(rows)
    return by
def sign(v):
    x=float(v)
    if not math.isfinite(x):raise ValueError(v)
    return int(x>1e-12)-int(x< -1e-12)
def decide(p,d,a,b):
    votes={k:sign(p[k]) for k in KEYS}
    total=sum(votes.values())
    base=sign(d['v41'])
    mode='tie' if 0 in votes.values() else {4:'4-0',2:'3-1',0:'2-2'}[abs(total)]
    result=base
    dissent=''
    support=''
    reason='base'
    if mode=='4-0':
        support=sum(sign(x)==sign(total) for x in (a['v41'],b['v41'],d['dna']))
    elif mode=='3-1':
        contrary=-sign(total)
        dissent=next(k for k in KEYS if votes[k]==contrary)
        support=sum(sign(x)==contrary for x in (a['points'],d['third'],d['dna']))
        if support==3:
            result=contrary
            reason='confirmed'
    elif mode=='2-2':
        result=sign(d['free_mix'])
        reason='dna'
    return dict(game=p['game'],split=mode,dissent=dissent,support=support,reason=reason,
                v41=base,dna_mix=sign(d['dna_mix']),free_mix=sign(d['free_mix']),
                only22=result if mode=='2-2' else base,v5=result)
def name(i,v):
    return i.split('_')[3 if v>0 else 2] if v else '-'
if __name__=='__main__':
    files=['predictions.csv','dna/predictions.csv','long24_predictions.csv','long32_predictions.csv']
    for file,h in zip(files,['hashes.txt','dna/hashes.txt','hash42.txt','hash42.txt']):
        assert sha(V4/file) in (V4/h).read_text()
    p,d,a,b=[index(V4/k) for k in files]
    assert p.keys()==d.keys()==a.keys()==b.keys()
    dates={r['game']:r['day'] for r in read(V4/'events.csv')}
    rows=[]
    for i,r in p.items():
        for side in ('home_games','away_games'):
            prev=[]
            for data,n in ((r,16),(a[i],24),(b[i],32)):
                ids=data[side].split()
                assert len(ids)==len(set(ids))==n and ids[:len(prev)]==prev
                assert all(dates[x]<r['cut'] and x[:7]<i[:7] for x in ids)
                prev=ids
        rows.append(decide(r,d[i],a[i],b[i]))
    save('predictions.csv',rows)
    save('current.csv',[dict(game=r['game'],split=r['split'],v41=name(r['game'],r['v41']),v5=name(r['game'],r['v5']),reason=r['reason']) for r in rows if r['game'].startswith(ROUND)])
    Path('hashes.txt').write_text(''.join(f'{sha(f)}  {f}\n' for f in ['model.py','protokol.md','predictions.csv','current.csv']+[V4/k for k in files]))
    print(len(rows))
