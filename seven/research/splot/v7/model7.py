import os
from pathlib import Path
ARCHIVE=Path(os.environ['SEVEN_DATA'])
FIXTURES=Path(os.environ['SEVEN_SCHEDULE'])
YEAR,WEEK=map(int,os.environ['SEVEN_ROUND'].split('_'))
ROUND=f'{YEAR}_{WEEK:02}'
from pathlib import Path
import sys
sys.path.append(str(Path('../v4').resolve()))
from raw import pl,DATA,team,read,write,digest,defaultdict
from collections import Counter
from datetime import date,timedelta
from math import prod
def index(f):return {r['game']:r for r in read(f)}
def norm(c):
    tot=sum(c.values())
    return {k:n/tot for k,n in c.items() if n>0}
def mix(a,b,x):
    return {k:a.get(k,0)*x+b.get(k,0)*(1-x) for k in a.keys()|b.keys()}
def shared(a,b):return sum(min(x,b.get(k,0)) for k,x in a.items())
def leader(c):
    top=c.most_common(2)
    if not top or (len(top)>1 and top[0][1]==top[1][1]):return ''
    return top[0][0]
def read_inputs(meta):
    files=[]
    squads={}
    passing=defaultdict(list)
    chart=defaultdict(lambda:defaultdict(set))
    coverage=[]
    c=pl.col
    for y in range(2012,YEAR+1):
        snap=DATA/f'archive/snap_counts/snap_counts_new_{y}.parquet'
        pbp=DATA/f'archive/pbp/play_by_play_{y}.parquet'
        files.extend([snap,pbp])
        ids=[i for i in meta if int(i[:4])==y]
        units=defaultdict(lambda:[Counter() for _ in range(5)])
        f=pl.read_parquet(snap,columns='game_id team gsis_id position offense_snaps defense_snaps'.split()).filter(c('game_id').is_in(ids))
        for i,t,q,pos,o,d in f.iter_rows():
            if not q:continue
            u=units[i,team(t)]
            if o:
                j=3 if pos=='QB' else 0 if pos in ('G','T','C','OL','OT','OG','LT','RT','LG','RG') else 1
                u[j][q]+=o
            if d:u[2][q]+=d
        fields='game_id posteam play_type qtr down passer_player_id receiver_player_id rusher_player_id yards_gained ydstogo interception fumble_lost td_team qb_spike qb_kneel two_point_attempt'.split()
        plays=pl.read_parquet(pbp,columns=fields).filter(c('game_id').is_in(ids)&c('down').is_not_null()&c('qtr').is_between(1,4)&c('play_type').is_in(['run','pass'])&pl.all_horizontal([c(k).fill_null(0)==0 for k in ['qb_spike','qb_kneel','two_point_attempt']]))
        passes=0
        credited=0
        for i,t,k,_,_,q,rec,runner,gain,need,pick,lost,td,*_ in plays.iter_rows():
            t=team(t)
            if t not in (meta[i]['home'],meta[i]['away']):continue
            u=units[i,t]
            player=rec if k=='pass' else runner
            if player in u[1]:u[4][player]+=1
            if k!='pass':continue
            passes+=1
            if not q or gain is None or need is None:continue
            credited+=1
            value=min(30,gain)+(5 if not (pick or lost) and (gain>=need or team(td)==t) else 0)-(20 if pick or lost else 0)
            passing[q].append((meta[i]['day'],i,t,value))
        for key,(line,skill,defense,qbs,opps) in units.items():
            w=norm(skill)
            if opps:w=mix(w,norm(opps),.5)
            squads[key]=(norm(line),w,norm(defense),qbs)
        coverage.append(dict(season=y,teams=2*len(ids),complete=sum(all(u[:4]) for u in units.values()),passes=passes,credited=credited))
        if y>=2025:
            path=DATA/f'archive/depth_charts/depth_charts_{y}.parquet'
            files.append(path)
            frame=pl.read_parquet(path,columns=['dt','team','pos_abb','pos_rank','gsis_id']).filter((c('pos_abb')=='QB')&(c('pos_rank')==1))
            for dt,t,_,_,q in frame.iter_rows():
                if dt and q:chart[team(t)][dt].add(q)
    write('coverage.csv',coverage)
    totals=defaultdict(lambda:[0,0])
    for q,records in passing.items():
        for day,i,t,value in records:
            totals[i,t][0]+=value
            totals[i,t][1]+=1
    return (squads,passing,totals,chart),files

def chart_pick(chart,t,cut):
    earliest=(date.fromisoformat(cut)-timedelta(days=7)).isoformat()
    dt=max((d for d in chart.get(t,{}) if earliest<=d[:10]<cut),default='')
    if dt and len(chart[t][dt])==1:return next(iter(chart[t][dt])),dt
    return '',''

def profile(p,side,meta,resources):
    squads,passing,totals,chart=resources
    t=team(p['game'].split('_')[3 if side=='home' else 2])
    ids=p[side+'_games'].split()
    cut=p['cut']
    assert len(set(ids))==16
    for i in ids:assert meta[i]['day']<cut and i[:7]<p['game'][:7] and t in (meta[i]['home'],meta[i]['away'])
    units=[squads.get((i,t),({},{},{},Counter())) for i in ids]
    q=leader(units[0][3])
    pool=Counter()
    for u in units:pool.update(u[3])
    main=leader(pool)
    listed,dt=chart_pick(chart,t,cut)
    start=(date.fromisoformat(cut)-timedelta(days=365)).isoformat()
    n=sum(totals[i,t][1] for i in ids)
    base=sum(totals[i,t][0] for i in ids)/n if n else 0
    def value(player):
        obs=[x for day,i,_,x in passing.get(player,[]) if start<=day<cut and i[:7]<p['game'][:7]]
        if not obs or not n:return 0,0
        return 1.8*(sum(obs)/len(obs)-base)*min(1,len(obs)/180),len(obs)
    effect,count=value(q)
    other,other_n=value(listed or q)
    out=dict(club=t,last=q,main=main,listed=listed,dt=dt,qb=effect,snaps=count,listed_effect=other,listed_n=other_n,
             changed=int(bool(main and q and main!=q)),complete=0,unit=0,line=0,skill=0,defense=0)
    if not all(all(u[:3]) for u in units):return out
    current=[mix(units[0][j],units[1][j],2/3) for j in range(3)]
    marg=[int(meta[i]['points'])*(1 if meta[i]['home']==t else -1) for i in ids]
    weights=[2]*8+[1]*8
    mean=sum(m*w for m,w in zip(marg,weights))/24
    sims=[[shared(c,u[j]) for j,c in enumerate(current)] for u in units]
    def delta(factors):
        return sum((m-mean)*w*s for m,w,s in zip(marg,weights,factors))/48
    out['complete']=1
    out['unit']=delta([prod(v) for v in sims])
    for j,k in enumerate(('line','skill','defense')):out[k]=delta([v[j] for v in sims])
    return out

def predict(p,old,dna,meta,resources):
    h,a=[profile(p,s,meta,resources) for s in ('home','away')]
    base=int(old['v5'])*abs(float(dna['free_mix' if old['split']=='2-2' else 'v41']))
    assert base!=0
    def diff(k):return h[k]-a[k]
    def pick(x):return int(old['v5']) if abs(x)<1e-12 else (1 if x>0 else -1)
    out=dict(game=p['game'],cut=p['cut'],v5=int(old['v5']),base=base,
             qb=pick(base+diff('qb')),unit=pick(base+diff('unit')),v7=pick(base+diff('qb')+diff('unit')),
             dated=pick(base+diff('listed_effect')+diff('unit')),changed=max(h['changed'],a['changed']))
    for k in ('line','skill','defense'):out[k]=pick(base+diff(k))
    for k,x in [('home',h),('away',a)]:out.update({k+'_'+key:v for key,v in x.items()})
    return out

if __name__=='__main__':
    files=[Path(p) for p in ['../v4/events.csv','../v4/predictions.csv','../v4/dna/predictions.csv','../v5/predictions.csv']]
    for path in files:assert digest(path) in (path.parent/'hashes.txt').read_text()
    meta=index(files[0])
    dna=index(files[2])
    old=index(files[3])
    resources,src=read_inputs(meta)
    out=[predict(p,old[p['game']],dna[p['game']],meta,resources) for p in read(files[1]) if int(p['game'][:4])>=2013]
    write('predictions.csv',out)
    write('current.csv',[dict(game=r['game'],**{k:r['game'].split('_')[3 if r[k]>0 else 2] for k in ('v5','v7','dated')}) for r in out if r['game'].startswith(ROUND)])
    files+=src+list(map(Path,['model7.py','protokol.md','coverage.csv','predictions.csv','current.csv']))
    Path('hashes.txt').write_text(''.join(f'{digest(f)}  {f}\n' for f in files))
    print(len(out))
