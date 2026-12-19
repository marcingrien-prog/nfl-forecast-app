import os
from pathlib import Path
ARCHIVE=Path(os.environ['SEVEN_DATA'])
FIXTURES=Path(os.environ['SEVEN_SCHEDULE'])
YEAR,WEEK=map(int,os.environ['SEVEN_ROUND'].split('_'))
ROUND=f'{YEAR}_{WEEK:02}'
"""Splot 1. Only raw event fields enter the prediction."""
from collections import defaultdict, Counter
from pathlib import Path
from datetime import date, timedelta
from hashlib import sha256
from itertools import groupby
import csv
import polars as pl

DATA = ARCHIVE
GAMES = FIXTURES
FIELDS = 'game_id play_id drive qtr posteam play_type down ydstogo yards_gained interception fumble_lost touchdown td_team field_goal_result qb_kneel qb_spike return_touchdown'.split()
def team(t):
    return {'OAK':'LV','STL':'LA','SD':'LAC'}.get(t,t)

def extract(rows, teams):
    # Counters indexed by owner of the ball. 0 = instant win, -1 = loss.
    path = {t:Counter() for t in teams}
    reply = {t:Counter() for t in teams}
    chain = []
    for (half,drive), plays in groupby(rows,lambda r: ((r[3]-1)//2,r[2])):
        if half > 1 or drive is None:
            chain.clear()
            continue
        owner = None
        pending = None
        score = 0
        invalid = False
        for _,pid,_,_,t,kind,d,need,gain,pick,lost,td,scorer,fg,kneel,spike,ret in plays:
            t = team(t)
            if kind in ('no_play',None,'extra_point'):
                continue
            if ret or (td and team(scorer)!=t) or kneel or kind=='qb_kneel':
                invalid = True
            if kind=='kickoff':
                continue
            if t not in teams:
                continue
            if owner and owner!=t:
                invalid = True
            owner = t
            if kind=='field_goal' and fg=='made':
                score = 3
            if kind not in ('pass','run') or spike or kneel:
                pending = None
                continue
            if td and team(scorer)==t:
                score = 6
            if d is None or need is None or gain is None:
                pending = None
                continue
            fail = pick or lost
            win = not fail and (gain>=need or td)
            if d==1 and need==10:
                pending = None
                if win or fail:
                    path[t][(0 if win else -1,int(win))]+=1
                else:
                    left = need-gain
                    pending = (t,2,1 if left<=3 else 2 if left<=7 else 3)
            elif pending and pending[:2]==(t,d):
                if win or fail or d==3:
                    path[t][pending[2],int(win)]+=1
                    pending = None
                else:
                    pending = (t,3,pending[2])
            else:
                pending = None
        if invalid or not owner:
            chain.clear()
            continue
        if chain and (chain[-1][0]!=half or chain[-1][1]==owner):
            chain.clear()
        chain.append((half,owner,score))
        if len(chain)>=4:
            a,b,c,e = chain[-4:]
            hits = int(b[2]>0)+int(c[2]==0)+int(e[2]>0)
            reply[b[1]][a[2],hits+2*(hits==3)]+=1
    return {t:(path[t],path[o],reply[t],reply[o]) for t,o in (teams,teams[::-1])}

def cross(start,finish):
    total = sum(start.values())
    if not total:
        return None
    earned = start[0,1]
    for k in (1,2,3):
        n = start[k,1]+start[k,0]
        m = finish[k,1]+finish[k,0]
        earned += n*finish[k,1]/m if m else start[k,1]
    return earned/total

def reaction(own,allowed,control=False):
    cats = (0,) if control else (3,6)
    def count(c,ks):
        return sum(n for (k,v),n in c.items() if k in ks)
    def value(c,k):
        ks = (k,) if count(c,(k,))>=5 else cats
        return sum(v*n for (j,v),n in c.items() if j in ks)/(5*count(c,ks))
    if min(count(c,cats) for c in (own,allowed))<5:
        return None
    return sum(count(allowed,(k,))*(value(own,k)+value(allowed,k))
               for k in cats)/(2*count(allowed,cats))

def side(a,b):
    x,y = cross(a[0],b[1]),cross(b[1],a[0])
    s = None if None in (x,y) else (x+y)/2
    return s,reaction(a[2],b[3]),reaction(a[2],b[3],True)

def predict(a,b):
    s,r,c = side(a,b)
    t,u,d = side(b,a)
    def diff(x,y):
        return None if None in (x,y) else x-y
    j = diff(s,t)
    if None not in (s,t,r,u):
        j = (s+(1-s)*t*r)-(t+(1-t)*s*u)
    return dict(home_s=s,away_s=t,home_r=r,away_r=u,relay=diff(s,t),
                answer=diff(r,u),control=diff(c,d),splot=j)

def history(records,cut):
    used = [(day,gid,x) for day,gid,x in records if day<cut][-12:]
    assert all(day<cut for day,_,_ in used)
    agg = [Counter() for _ in range(4)]
    for _,_,x in used:
        for i,col in enumerate(x):
            agg[i].update(col)
    return agg,' '.join(gid for _,gid,_ in used)

def generate(fixtures,events):
    past = defaultdict(list)
    for key,week in groupby(sorted(fixtures,key=lambda g:(int(g['season']),int(g['week']),g['gameday'])),
                            lambda g:(int(g['season']),int(g['week']))):
        week = list(week)
        cut = date.fromisoformat(min(g['gameday'] for g in week))-timedelta(days=1)
        if key[0]>=2005:
            for g in week:
                h,hh = history(past[team(g['home_team'])],cut)
                a,aa = history(past[team(g['away_team'])],cut)
                yield dict(game_id=g['game_id'],before=cut.isoformat(),home_games=hh,
                           away_games=aa,**predict(h,a))
        for g in week:
            gid = g['game_id']
            if gid in events:
                for t,x in events[gid].items():
                    past[t].append((date.fromisoformat(g['gameday']),gid,x))
                del events[gid]

def write(file,rows):
    with open(file,'w',newline='') as f:
        out = csv.DictWriter(f,fieldnames=rows[0])
        out.writeheader()
        out.writerows(rows)

def digest(p):
    return sha256(p.read_bytes()).hexdigest()

if __name__=='__main__':
    fields = 'game_id season week gameday home_team away_team'.split()
    with GAMES.open(encoding='utf8') as f:
        games = [{k:g[k] for k in fields} for g in csv.DictReader(f)
                 if g['game_type']=='REG' and 2004<=int(g['season'])<=YEAR
                 and (g['season']!=str(YEAR) or int(g['week'])<=WEEK)]
    files = [Path(__file__),Path('protokol.md'),GAMES]
    output = []
    events = {}
    audit = []
    for y in range(2004,YEAR+1):
        src = DATA / f'archive/pbp/play_by_play_{y}.parquet'
        files.append(src)
        ids = {g['game_id']:(team(g['home_team']),team(g['away_team']))
               for g in games if g['season']==str(y) and (y<YEAR or int(g['week'])<WEEK)}
        frame = pl.read_parquet(src,columns=FIELDS).filter(pl.col('game_id').is_in(list(ids))).sort(['game_id','play_id'])
        for gid,rows in groupby(frame.iter_rows(),lambda r:r[0]):
            events[gid] = extract(rows,ids[gid])
        audit.append(dict(season=y,expected=len(ids),seen=len(ids.keys() & events.keys()),
                          missing=' '.join(sorted(ids.keys()-events.keys())),plays=len(frame)))
    output = list(generate(games,events))
    write('predictions.csv',output)
    write('next.csv',[r for r in output if r['game_id'].startswith(ROUND)])
    write('audit.csv',audit)
    files.append(Path('predictions.csv'))
    Path('hashes.txt').write_text(''.join(f'{digest(p)}  {p.name}\n' for p in files))
    print(len(output),[a for a in audit if a['missing']])

