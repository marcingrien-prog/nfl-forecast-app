import os
from pathlib import Path
ARCHIVE=Path(os.environ['SEVEN_DATA'])
FIXTURES=Path(os.environ['SEVEN_SCHEDULE'])
YEAR,WEEK=map(int,os.environ['SEVEN_ROUND'].split('_'))
ROUND=f'{YEAR}_{WEEK:02}'
from pathlib import Path
import sys
sys.path.append(str(Path('..').resolve()))
from qb import read,save,team,vote,Counter,hashlib
import polars as pl
from itertools import groupby
DATA=ARCHIVE
KEYS=('sack','loss','cascade','weapon')
def sha(path):return hashlib.sha256(Path(path).read_bytes()).hexdigest()

def extract(rows,clubs):
    scores={t:Counter() for t in clubs}
    window={}
    for gid,pid,t,q,d,k,gain,need,sack,pick,lost,td,scorer in rows:
        t=team(t)
        if t not in scores:continue
        s=scores[t]
        s['plays']+=1
        s['throws']+=int(k=='pass')
        loss=bool(pick or lost)
        bad=bool(loss or sack)
        s['sacks']+=int(bool(sack))
        s['loss']=int(loss or s['loss'])
        if gain is not None and gain>=12 and not loss:s[k]+=1
        half=1 if q<=2 else 2
        fail=d>=3 and need is not None and gain is not None and gain<need and not (td and team(scorer)==t)
        if window.get((t,half),0)>0:
            if bad or fail:s['cascade']=1
            window[t,half]-=1
        if bad:window[t,half]=5
    for s in scores.values():
        s['sack']=int(s['sacks']>=2 and 12*s['sacks']>=s['throws'])
        assert s['plays']>0
    return scores

def build():
    info={r['game']:r for r in read('../../events.csv')}
    fields='game_id play_id posteam qtr down play_type yards_gained ydstogo sack interception fumble_lost touchdown td_team'.split()
    omit=['two_point_attempt','qb_spike','qb_kneel']
    out=[]
    paths=[]
    for year in range(2004,YEAR+1):
        path=DATA/f'archive/pbp/play_by_play_{year}.parquet'
        paths.append(path)
        ids=[i for i in info if int(i[:4])==year]
        c=pl.col
        f=pl.read_parquet(path,columns=fields+omit).filter(c('game_id').is_in(ids)&c('qtr').is_between(1,4)&c('down').is_not_null()&c('play_type').is_in(['run','pass'])&pl.all_horizontal([c(x).fill_null(0)==0 for x in omit])).select(fields).sort(['game_id','play_id'])
        for gid,rows in groupby(f.iter_rows(),lambda r:r[0]):
            g=info[gid]
            clubs=[g['home'],g['away']]
            stats=extract(rows,clubs)
            for t,o in (clubs,clubs[::-1]):
                out.append(dict(game=gid,club=t,rival=o,day=g['day'],**{k:stats[t][k] for k in ('plays','throws','sacks','sack','loss','cascade','pass','run')}))
    assert len(out)==2*sum(int(i[:4])>=2004 for i in info)
    save('events.csv',out)
    return paths
def profile(p,side,events):
    club=team(p['game'].split('_')[3 if side=='home' else 2])
    ids=p[side+'_games'].split()
    assert len(set(ids))==16
    c=Counter()
    for i in ids:
        e=events[i,club]
        assert e['day']<p['cut'] and i[:7]<p['game'][:7]
        for lane,row in [('own',e),('opp',events[i,e['rival']])]:
            for k in KEYS[:3]:c[lane,k]+=int(row[k])
            for k in ('run','pass'):
                c[lane,k]+=int(int(row[k])>0)
                c[lane,k,'count']+=int(row[k])
    return c
def weapon(a,b):
    d=a['own','run','count']-a['own','pass','count']
    if not d:return '',0,0
    k='run' if d>0 else 'pass'
    return k,a['own',k],a['own',k]-b['opp',k]
def decide(a,b):
    out={}
    for k in KEYS[:3]:
        x=a['own',k]-b['own',k]
        y=b['opp',k]-a['opp',k]
        out[k+'_off']=x
        out[k+'_def']=y
        out[k]=int(min(x,y)>=2)
    kind,n,gap=weapon(a,b)
    alt,_,other=weapon(b,a)
    out.update(kind=kind,success=n,gap=gap,other_gap=other,weapon=int(bool(kind and alt) and n>=10 and gap>=4 and gap-other>=2))
    out['alarms']=sum(out[k] for k in KEYS)
    out['flip']=int(out['alarms']>=2)
    return out
def predict(p,events):
    f,u=('home','away') if vote(p)>0 else ('away','home')
    fav,opp=p['game'].split('_')[2:]
    if f=='home':fav,opp=opp,fav
    r=decide(profile(p,f,events),profile(p,u,events))
    return dict(game=p['game'],cut=p['cut'],fav=fav,opp=opp,pick=opp if r['flip'] else fav,**r)
def load():
    return {(r['game'],r['club']):r for r in read('events.csv')}
if __name__=='__main__':
    assert sha('../../predictions.csv') in Path('../../hashes.txt').read_text()
    paths=build()
    events=load()
    guesses=[predict(p,events) for p in read('../../predictions.csv') if vote(p)]
    save('predictions.csv',guesses)
    save('current.csv',[p for p in guesses if p['game'].startswith(ROUND)])
    Path('hashes.txt').write_text(''.join(f'{sha(p)}  {p}\n' for p in ['protokol.md','model.py','../../predictions.csv','../../events.csv','events.csv','predictions.csv','current.csv']+paths))
    print(len(events),len(guesses))
