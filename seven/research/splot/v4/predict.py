import os
from pathlib import Path
ARCHIVE=Path(os.environ['SEVEN_DATA'])
FIXTURES=Path(os.environ['SEVEN_SCHEDULE'])
YEAR,WEEK=map(int,os.environ['SEVEN_ROUND'].split('_'))
ROUND=f'{YEAR}_{WEEK:02}'
from raw import *
from functools import lru_cache

def mean(pairs):
    sums=[0.,0.,0.]
    n=0
    for vals,w in pairs:
        n+=w
        for j in range(3): sums[j]+=vals[j]*w
    return tuple(v/(n or 1) for v in sums)

def make(events,base,fixtures):
    keys=['points','allplays','passes']
    edges={}
    for y in range(2005,YEAR+1):
        edges[y]=mean(([float(e[k]) for k in keys],1) for e in events if y-4<=int(e['year'])<y and int(e['field']))
    past=defaultdict(list)
    it=iter(sorted(events,key=lambda e:e['day']))
    e=next(it,None)
    for cut,block in groupby(sorted(base,key=lambda p:p['before']),lambda p:p['before']):
        block=list(block)
        year,week=map(int,block[0]['game_id'].split('_')[:2])
        edge=edges[year]
        while e and e['day']<cut:
            for t,o,s in [('home','away',1),('away','home',-1)]:
                past[e[t]].append((e[o],s,e))
            e=next(it,None)
        @lru_cache(None)
        def recent(t):
            rows=[r for r in past[t] if (int(r[2]['year']),int(r[2]['week']))<(year,week)][-16:]
            return [(o,tuple(s*(float(m[k])-int(m['field'])*edge[j]) for j,k in enumerate(keys)),2 if i<8 else 1,m['game']) for i,(o,s,m) in enumerate(reversed(rows))]
        @lru_cache(None)
        def other(t,exclude):
            return mean((v,w) for o,v,w,_ in recent(t) if o!=exclude)
        def profile(t):
            rec=recent(t)
            assert len(rec)==16
            return other(t,None),mean((other(o,t),w) for o,v,w,i in rec),' '.join(i for o,v,w,i in rec)
        for p in block:
            gid=p['game_id']
            g=fixtures[gid]
            h,r,hh=profile(team(g['home_team']))
            a,s,aa=profile(team(g['away_team']))
            field=int(g['location']=='Home')
            plain=[h[j]-a[j]+field*edge[j] for j in range(3)]
            votes=[plain[j]+(r[j]-s[j])/2 for j in range(3)]
            old=float(p['splot'])*100
            count=sum(v>0 for v in votes+[old])
            yield dict(game=gid,cut=cut,home_games=hh,away_games=aa,points=votes[0],allplays=votes[1],passes=votes[2],v1=old,
                v4=(sum(votes)+old)/4,three=sum(votes)/3,plain=(sum(plain)+old)/4,confidence=['low','middle','high'][abs(count-2)])

if __name__=='__main__':
    assert digest(Path('../predictions.csv')) in Path('../hashes.txt').read_text()
    fixtures={g['game_id']:{k:g[k] for k in ('home_team','away_team','location')} for g in read(GAMES)}
    out=list(make(read('events.csv'),read('../predictions.csv'),fixtures))
    write('predictions.csv',out)
    write('current.csv',[dict(game=r['game'],confidence=r['confidence'],**{k:fixtures[r['game']]['home_team' if r[k]>0 else 'away_team'] if r[k] else '-' for k in ('v1','v4','three','plain')}) for r in out if r['game'].startswith(ROUND)])
    files=[Path(p) for p in ['raw.py','predict.py','protokol.md','events.csv','predictions.csv','current.csv']]+[DATA/f'archive/pbp/play_by_play_{y}.parquet' for y in range(2001,2004)]
    Path('hashes.txt').write_text(''.join(f'{digest(p)}  {p.name}\n' for p in files))
