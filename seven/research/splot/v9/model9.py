import os
from pathlib import Path
ARCHIVE=Path(os.environ['SEVEN_DATA'])
FIXTURES=Path(os.environ['SEVEN_SCHEDULE'])
YEAR,WEEK=map(int,os.environ['SEVEN_ROUND'].split('_'))
ROUND=f'{YEAR}_{WEEK:02}'
from pathlib import Path
import sys
sys.path.append(str(Path('../v4').resolve()))
from raw import GAMES,read,write,digest,team,defaultdict,groupby
DIVS=[s.split() for s in ('BUF MIA NE NYJ','BAL CIN CLE PIT','HOU IND JAX TEN','DEN KC LV LAC','DAL NYG PHI WAS','CHI DET GB MIN','ATL CAR NO TB','ARI LA SF SEA')]
DIV={t:j for j,d in enumerate(DIVS) for t in d}
KEYS=('stakes','revenge','blowout','streak','coach')
def index(p):return {r['game']:r for r in read(p)}
def sign(x):return (x>0)-(x<0)
def table(history,season):
    maximum=2*(16 if season<2021 else 17)
    return {t:(sum(1+sign(m) for _,m,_ in history.get(t,[])),maximum-sum(1-sign(m) for _,m,_ in history.get(t,[]))) for t in DIV}
def scenario(bounds,t,o):
    copy=bounds.copy()
    lo,hi=copy[t]
    copy[t]=(lo+2,hi)
    lo,hi=copy[o]
    copy[o]=(lo,hi-2)
    return copy
def status(t,bounds,season):
    cards=2 if season<2020 else 3
    lo,hi=bounds[t]
    own=[q for q in DIVS[DIV[t]] if q!=t]
    division=all(bounds[q][1]<lo for q in own)
    blocked=any(bounds[q][0]>hi for q in own)
    worst=best=0
    seed=1
    fixed=division
    for j,d in enumerate(DIVS):
        if j//4!=DIV[t]//4:continue
        rivals=[q for q in d if q!=t]
        worst+=max(0,sum(bounds[q][1]>=lo for q in rivals)-1)
        best+=max(0,sum(bounds[q][0]>hi for q in rivals)-1)
        if j!=DIV[t]:
            if max(bounds[q][0] for q in rivals)>hi:seed+=1
            elif max(bounds[q][1] for q in rivals)>=lo:fixed=False
    if fixed:return 'fixed',seed
    if division:return 'division',0
    if blocked and best>=cards:return 'out',0
    if worst<cards:return 'in',0
    return 'unknown',0
def profile(t,o,h,bounds,y,w):
    now,seed=status(t,bounds,y)
    win=status(t,scenario(bounds,t,o),y)[0]
    loss=status(t,scenario(bounds,o,t),y)[0]
    if now=='fixed' and w>=(16 if y<2021 else 17):stakes=-3
    elif now=='out':stakes=-1
    elif loss=='out' and win!='out':stakes=1
    elif now=='unknown' and win in ('division','in','fixed'):stakes=.5
    else:stakes=0
    prior=[m for q,m,c in h if q==o]
    streak=0
    if len(h)>=3:
        s=sum(sign(m) for q,m,c in h[-3:])
        if abs(s)==3:streak=sign(s)*.5
    change=len(h)>=2 and h[-2][2] and h[-1][2] and h[-2][2]!=h[-1][2]
    return dict(team=t,status=now,seed=seed,if_win=win,if_loss=loss,stakes=stakes,
                revenge=.5 if prior and prior[-1]<0 else 0,blowout=.5 if h and h[-1][1]<=-21 else 0,
                streak=streak,coach=.5 if change else 0)
def forecast(base,old,dna,games):
    season_games=defaultdict(list)
    for g in games.values():
        if g['game_type']=='REG':season_games[int(g['season'])].append(g)
    for cut,block in groupby(sorted(base,key=lambda p:p['cut']),lambda p:p['cut']):
        block=list(block)
        y,w=map(int,block[0]['game'].split('_')[:2])
        hist=defaultdict(list)
        for g in sorted(season_games[y],key=lambda g:g['gameday']):
            if int(g['week'])>=w or g['gameday']>=cut or not g['home_score'] or not g['away_score']:continue
            diff=int(g['home_score'])-int(g['away_score'])
            for k,l,m in [('home','away',diff),('away','home',-diff)]:
                hist[team(g[k+'_team'])].append((team(g[l+'_team']),m,g[k+'_coach'].strip()))
        b=table(hist,y)
        for p in block:
            i=p['game']
            assert tuple(map(int,i.split('_')[:2]))==(y,w)
            a,h=map(team,i.split('_')[2:])
            divisional=DIV[a]==DIV[h]
            assert divisional==bool(int(games[i]['div_game']))
            home=profile(h,a,hist[h],b,y,w)
            away=profile(a,h,hist[a],b,y,w)
            v=int(old[i]['v5'])
            score=v*abs(float(dna[i]['free_mix' if old[i]['split']=='2-2' else 'v41']))
            def pick(s):return sign(s) or v
            changes={k:home[k]-away[k] for k in KEYS}
            both=score+sum(changes.values())
            row=dict(game=i,cut=cut,v5=v,base=score,division=int(divisional),v9=pick(both-score*.25*divisional),
                     no_div=pick(both),no_stakes=pick(both-score*.25*divisional-changes['stakes']))
            row.update({k:pick(score+d) for k,d in changes.items()})
            for side,data in [('h',home),('a',away)]:
                row.update({side+'_'+k:val for k,val in data.items()})
            yield row

def inputs():
    files=[Path(s) for s in ['../v4/predictions.csv','../v5/predictions.csv','../v4/dna/predictions.csv']]
    for p in files:assert digest(p) in (p.parent/'hashes.txt').read_text()
    games={r['game_id']:r for r in read(GAMES)}
    return (read(files[0]),index(files[1]),index(files[2]),games),files
if __name__=='__main__':
    args,files=inputs()
    rows=list(forecast(*args))
    assert len(rows)==len(args[0])
    write('predictions.csv',rows)
    write('current.csv',[dict(game=r['game'],v5=r['game'].split('_')[3 if r['v5']>0 else 2],v9=r['game'].split('_')[3 if r['v9']>0 else 2],away=r['a_status'],home=r['h_status'],away_stakes=r['a_stakes'],home_stakes=r['h_stakes']) for r in rows if r['game'].startswith(ROUND)])
    files+=[GAMES,Path('protokol.md'),Path('model9.py'),Path('predictions.csv'),Path('current.csv')]
    Path('hashes.txt').write_text(''.join(f'{digest(f)}  {f}\n' for f in files))
    print(len(rows))
