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

def read(path):
    with open(path,encoding='utf-8-sig') as f:
        return list(csv.DictReader(f))


zones=[(d,z) for d in (1,2,3) for z in ('1-3','4-7','8+')]
def collect(rows,teams):
    stats={t:Counter() for t in teams}
    for _,pid,_,q,t,kind,d,need,gain,pick,lost,td,scorer,fg,kneel,spike,ret in rows:
        t=team(t)
        if (q not in (1,2,3,4) or t not in teams or kind not in ('run','pass')
            or d not in (1,2,3) or not need or need<1 or gain is None or spike or kneel):
            continue
        z='1-3' if need<=3 else '4-7' if need<=7 else '8+'
        ok=not (pick or lost) and ((td and team(scorer)==t) or
             gain*(2 if d==1 else 3 if d==2 else 1)>=need*(2 if d==2 else 1))
        o=teams[1] if teams[0]==t else teams[0]
        for club,lane in [(t,'own'),(o,'allow')]:
            stats[club][lane,int(d),z,kind,'n']+=1
            if ok: stats[club][lane,int(d),z,kind,'v']+=1
    return stats

def impact(a,b):
    def total(c,l,k):
        return sum(v for key,v in c.items() if key[0]==l and key[-1]==k)
    n=total(a,'own','n')
    m=total(b,'allow','n')
    loss=dict(match=0,general=0,reverse=0)
    detail=[]
    if not n or not m: return loss,detail
    overall=total(a,'own','v')/n-total(b,'allow','v')/m
    for d,z in zones:
        samples=[(c[l,d,z,k,'n'],c[l,d,z,k,'v']) for c,l in [(a,'own'),(b,'allow')] for k in ('run','pass')]
        support=min(x for x,y in samples)
        if not support: continue
        run,throw,dr,dt=[y/x for x,y in samples]
        best=int(throw>run)
        strength=abs(run-throw)
        block=dr-dt if best else dt-dr
        share=samples[best][0]/n*min(1,support/12)
        values={k:min(strength,max(0,x))*share for k,x in [('match',block),('general',overall),('reverse',-block)]}
        for k in values: loss[k]+=values[k]
        detail.append(dict(down=d,distance=z,weapon='pass' if best else 'run' if strength else '-',support=support,
                           run=run,throw=throw,allowed_run=dr,allowed_pass=dt,share=share,**values))
    return loss,detail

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


def forecast(p,games,events,trace):
    h,a=[aggregate(p,l,games,events) for l in ('home','away')]
    v=float(p['splot'])
    out=dict(game=p['game_id'],v1=v)
    for side,x,y in [('home',h,a),('away',a,h)]:
        losses,detail=impact(x,y)
        out.update({side+'_'+k:value for k,value in losses.items()})
        trace.extend(dict(game=p['game_id'],side=side,**row) for row in detail)
    for k in ('match','general','reverse'):
        out['v3' if k=='match' else k]=v+(out['away_'+k]-out['home_'+k])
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
    trace=[]
    output=[forecast(p,games,events,trace) for p in base]
    write('predictions.csv',output)
    write('evidence.csv',trace)
    verify2=Path('../v2/current.csv')
    assert digest(verify2) in Path('../v2/hashes.txt').read_text()
    old={p['game']:p for p in read(verify2)}
    write('current.csv',[dict(**old[r['game']],v3=games[r['game']]['home_team' if r['v3']>0 else 'away_team'] if abs(r['v3'])>1e-12 else '-') for r in output if r['game'].startswith(ROUND)])
    Path('hashes.txt').write_text(''.join(f'{digest(Path(p))}  {p}\n' for p in ['protokol.md','experiment.py','predictions.csv','evidence.csv','current.csv']))
    print(len(events),len(output))



