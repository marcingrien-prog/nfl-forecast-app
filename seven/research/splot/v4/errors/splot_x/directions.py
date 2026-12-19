import os
from pathlib import Path
ARCHIVE=Path(os.environ['SEVEN_DATA'])
FIXTURES=Path(os.environ['SEVEN_SCHEDULE'])
YEAR,WEEK=map(int,os.environ['SEVEN_ROUND'].split('_'))
ROUND=f'{YEAR}_{WEEK:02}'
from model import *
CATS=[k+'_'+d for k in ('run','pass') for d in ('left','middle','right')]
def build_dirs(events):
    stats={key:Counter() for key in events}
    c=pl.col
    for year in range(2004,YEAR+1):
        path=DATA/f'archive/pbp/play_by_play_{year}.parquet'
        f=pl.read_parquet(path,columns='game_id posteam down play_type yards_gained pass_location run_location qb_spike qb_kneel two_point_attempt qtr'.split())
        rows=f.filter(c('down').is_not_null() & c('qtr').is_between(1,4) & (c('yards_gained')>=12) & c('play_type').is_in(['run','pass']) & pl.all_horizontal([c(x).fill_null(0)==0 for x in ('qb_spike','qb_kneel','two_point_attempt')])).select('game_id','posteam','play_type','pass_location','run_location')
        for i,t,k,p,r in rows.iter_rows():
            key=(i,team(t))
            if key in stats:
                loc=p if k=='pass' else r
                stats[key][k+'_'+(loc or 'unknown')]+=1
    save('directions.csv',[dict(game=i,club=t,**{k:c[k] for k in CATS},other=sum(c.values())-sum(c[k] for k in CATS)) for (i,t),c in stats.items()])
def paths(p,side,events,dirs):
    t=team(p['game'].split('_')[3 if side=='home' else 2])
    a,b=Counter(),Counter()
    for i in p[side+'_games'].split():
        e=events[i,t]
        assert e['day']<p['cut'] and i[:7]<p['game'][:7]
        for c,o in [(a,t),(b,e['rival'])]:
            r=dirs[i,o]
            for k in CATS:
                c[k]+=int(int(r[k])>=2)
                c[k,'count']+=int(r[k])
    return a,b
def advantage(a,b):
    ranks=sorted([(a[k],a[k,'count'],k) for k in CATS],reverse=True)
    n,_,k=ranks[0]
    if ranks[0][:2]==ranks[1][:2]:return '',0,0
    return k,n,n-b[k]
def project(p,events,dirs,base):
    f,u=('home','away') if vote(p)>0 else ('away','home')
    a,b=paths(p,f,events,dirs)
    c,d=paths(p,u,events,dirs)
    k,n,gap=advantage(a,d)
    alt,_,other=advantage(c,b)
    alarm=int(bool(k and alt) and n>=6 and gap>=4 and gap-other>=2)
    return dict(game=p['game'],path=k,n=n,gap=gap,weapon=alarm,flip=int(int(base['alarms'])-int(base['weapon'])+alarm>=2))
if __name__=='__main__':
    events=load()
    build_dirs(events)
    dirs={(r['game'],r['club']):r for r in read('directions.csv')}
    base={r['game']:r for r in read('predictions.csv')}
    out=[project(p,events,dirs,base[p['game']]) for p in read('../../predictions.csv') if vote(p)]
    save('x1.csv',out)
    Path('hashes_1.txt').write_text(''.join(f'{sha(p)}  {p}\n' for p in ['directions.py','protokol_1.md','directions.csv','x1.csv']))
