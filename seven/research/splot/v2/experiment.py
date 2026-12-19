import os
from pathlib import Path
ARCHIVE=Path(os.environ['SEVEN_DATA'])
FIXTURES=Path(os.environ['SEVEN_SCHEDULE'])
YEAR,WEEK=map(int,os.environ['SEVEN_ROUND'].split('_'))
ROUND=f'{YEAR}_{WEEK:02}'
from pathlib import Path
import sys
sys.path.insert(0,str(Path(__file__).resolve().parents[1]))
from splot import DATA, GAMES, FIELDS, csv, pl, digest, team, groupby, write, Counter

mods=('breakdown','switch','chaos')
def read(path):
    with open(path,encoding='utf-8-sig') as f:
        return list(csv.DictReader(f))

def collect(rows,teams):
    stats={t:Counter() for t in teams}
    chain=[]
    def add(t,k,v):
        o=teams[1] if teams[0]==t else teams[0]
        for club,lane in [(t,'own'),(o,'allow')]:
            stats[club][lane,k,'n']+=1
            stats[club][lane,k,'v']+=v
    for (half,drive), seq in groupby(rows,lambda r:((r[3]-1)//2,r[2])):
        if half>1 or drive is None:
            chain.clear()
            continue
        owner=opening=None
        bad=score=loss=closed=False
        for _,pid,_,_,t,kind,d,need,gain,pick,lost,td,scorer,fg,kneel,spike,ret in seq:
            t=team(t)
            if kind in (None,'no_play','extra_point'):
                continue
            if kind=='kickoff':
                bad |= bool(ret or lost)
                continue
            if t not in teams or kneel or kind=='qb_kneel':
                bad=True
                opening=None
                continue
            if owner and owner!=t:
                bad=True
            owner=t
            if kind in ('field_goal','punt'):
                closed=True
                score=kind=='field_goal' and fg=='made'
                bad |= bool(ret or td or lost)
                opening=None
                continue
            if kind not in ('run','pass') or spike:
                opening=None
                continue
            turnover=bool(pick or lost)
            if opening and d==2 and opening[0]==t and kind!=opening[1] and need and gain is not None:
                add(t,'switch',int(not turnover and (gain*2>=need or (td and team(scorer)==t))))
            opening=(t,kind) if d==1 and need==10 and gain is not None and gain<=2 and not turnover and not td else None
            if turnover:
                loss=closed=True
                if td and team(scorer)!=t:
                    add(t,'chaos',0)
                    bad=True
            elif td:
                score=closed=True
                bad |= team(scorer)!=t
            elif d==4 and gain is not None and need and gain<need:
                closed=True
        if bad or not owner or not closed:
            chain.clear()
            continue
        if chain and (chain[-1][0]!=half or chain[-1][1]==owner):
            chain.clear()
        chain.append((half,owner,score,loss))
        if len(chain)>=3:
            a,b,c=chain[-3:]
            if a[3]:
                add(owner,'chaos',(int(not b[2])+int(c[2]))/2)
            elif not a[2] and b[2]:
                add(owner,'breakdown',int(c[2]))
    return stats

def correction(h,a,k):
    counts=[s[l,k,'n'] for l in ('own','allow') for s in (h,a)]
    n=min(counts)
    if not n:
        return 0,n
    def rate(s,l):
        return s[l,k,'v']/s[l,k,'n']
    x=rate(h,'own')-rate(a,'own')
    y=rate(a,'allow')-rate(h,'allow')
    if x*y<=0:
        return 0,n
    return (1 if x>0 else -1)*min(abs(x),abs(y))*min(n,12)/48,n

def aggregate(p,side,games,events):
    t=team(games[p['game_id']][side+'_team'])
    ids=p[side+'_games'].split()
    assert len(set(ids))==len(ids)==12
    c=Counter()
    for gid in ids:
        g=games[gid]
        assert g['gameday']<p['before'] and (int(g['season']),int(g['week']))<(int(games[p['game_id']]['season']),int(games[p['game_id']]['week']))
        c.update(events[gid][t])
    return c

def forecast(p,games,events):
    h,a=[aggregate(p,l,games,events) for l in ('home','away')]
    v=float(p['splot'])
    out=dict(game=p['game_id'],v1=v)
    for k in mods:
        delta,n=correction(h,a,k)
        out[k]=delta
        out[k+'_n']=n
        out['plus_'+k]=v+delta
    out['v2']=v+sum(out[k] for k in mods)
    for k in mods:
        out['without_'+k]=out['v2']-out[k]
    return out

if __name__=='__main__':
    hashes={n:h for h,n in (ln.split() for ln in Path('../hashes.txt').read_text().splitlines())}
    def verify(path):
        assert digest(path)==hashes[path.name],path
    verify(Path('../predictions.csv'))
    verify(GAMES)
    base=read('../predictions.csv')
    games={r['game_id']:{k:r[k] for k in ('home_team','away_team','season','week','gameday')} for r in read(GAMES)}
    wanted={gid for p in base for side in ('home_games','away_games') for gid in p[side].split()}
    events={}
    for y in range(2004,YEAR+1):
        src=DATA/f'archive/pbp/play_by_play_{y}.parquet'
        verify(src)
        ids=[gid for gid in wanted if gid.startswith(str(y))]
        frame=pl.read_parquet(src,columns=FIELDS).filter(pl.col('game_id').is_in(ids)).sort(['game_id','play_id'])
        for gid,rows in groupby(frame.iter_rows(),lambda r:r[0]):
            events[gid]=collect(rows,[team(games[gid][k+'_team']) for k in ('home','away')])
    assert set(events)==wanted
    output=[forecast(p,games,events) for p in base]
    write('predictions.csv',output)
    write('evidence.csv',[dict(game=gid,club=t,**{'_'.join((l,k,s)):c[l,k,s] for k in mods for l in ('own','allow') for s in ('n','v')}) for gid in sorted(events) for t,c in events[gid].items()])
    write('current.csv',[dict(game=r['game'],**{v:games[r['game']]['home_team' if r[v]>0 else 'away_team'] if abs(r[v])>1e-12 else '-' for v in ('v1','v2')}) for r in output if r['game'].startswith(ROUND)])
    Path('hashes.txt').write_text(''.join(f'{digest(Path(p))}  {p}\n' for p in ['protokol.md','experiment.py','predictions.csv','evidence.csv','current.csv']))
    print(len(events),len(output))

