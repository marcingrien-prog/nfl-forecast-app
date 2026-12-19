import os
from pathlib import Path
ARCHIVE=Path(os.environ['SEVEN_DATA'])
FIXTURES=Path(os.environ['SEVEN_SCHEDULE'])
YEAR,WEEK=map(int,os.environ['SEVEN_ROUND'].split('_'))
ROUND=f'{YEAR}_{WEEK:02}'
from model6 import *

COMP=('venue','v1','passes','run','risk')
def short(meta):
    rows=[]
    c=pl.col
    for y in range(2004,YEAR+1):
        path=DATA/f'archive/pbp/play_by_play_{y}.parquet'
        f=pl.read_parquet(path,columns='game_id posteam qtr play_type down ydstogo yards_gained td_team interception fumble_lost qb_spike qb_kneel two_point_attempt'.split())
        f=f.filter((c('down')==4)&c('qtr').is_between(1,3)&c('ydstogo').is_between(1,3)&c('play_type').is_in(['run','pass','field_goal','punt'])&pl.all_horizontal([c(k).fill_null(0)==0 for k in ('qb_spike','qb_kneel','two_point_attempt')]))
        go=c('play_type').is_in(['run','pass'])
        ok=go&((c('yards_gained')>=c('ydstogo')).fill_null(False)|(c('td_team')==c('posteam')).fill_null(False))&(c('fumble_lost').fill_null(0)==0)&(c('interception').fill_null(0)==0)
        for i,t,n,a,b in f.group_by('game_id','posteam').agg(pl.len().alias('n'),go.sum().alias('a'),ok.sum().alias('b')).iter_rows():
            if i in meta and t:rows.append(dict(game=i,club=team(t),choices=n,go=a,won=b))
    write('short.csv',sorted(rows,key=lambda r:(r['game'],r['club'])))
def rates(p,side,data,meta):
    club=team(p['game'].split('_')[3 if side=='home' else 2])
    ns=[0,0,0]
    for i in p[side+'_games'].split():
        assert meta[i]['day']<p['cut'] and i[:7]<p['game'][:7]
        for j,k in enumerate(('choices','go','won')):
            ns[j]+=int(data.get((i,club),{}).get(k,0))
    n,a,b=ns
    return (a/n,b/a) if a else None
def cast(r,w):
    total=sum(r[k]*v for k,v in w.items())*len(w)+r['old']*sum(w.values())
    return sign(total) or r['old']
def replay(pred,base,meta,data):
    past=[]
    for cut,block in groupby(pred,lambda p:p['cut']):
        block=list(block)
        known=[x for x in past if x['day']<cut and x['game'][:7]<block[0]['game'][:7] and x['y']][-512:]
        w={k:max(0,min(sum(r[k]*r['y'] for r in window) for window in (known[:256],known[256:]))) for k in COMP}
        pending=[]
        for p in block:
            i=p['game']
            a,b=[rates(base[i],s,data,meta) for s in ('home','away')]
            x,y=[sign(m-n) for m,n in zip(a,b)] if a and b else (0,0)
            r={k:int(p[k]) for k in (*COMP[:-1],'old')}
            r.update(risk=x if x==y else 0)
            yield dict(game=i,v61=cast(r,w),equal=cast(r,dict.fromkeys(COMP,1)) if len(known)==512 else r['old'],no_fourth=cast(r,{k:w[k] for k in COMP[:-1]}),attempt=x,conversion=y,**r,**{'w_'+k:v for k,v in w.items()})
            pending.append((i,r))
        for i,r in pending:
            if i in meta:past.append(dict(game=i,day=meta[i]['day'],y=sign(meta[i]['points']),**r))
        past.sort(key=lambda r:(r['day'],r['game']))
if __name__=='__main__':
    meta=index('../v4/events.csv')
    short(meta)
    data={(r['game'],r['club']):r for r in read('short.csv')}
    out=list(replay(read('predictions.csv'),index('../v4/predictions.csv'),meta,data))
    write('p61.csv',out)
    Path('hash61.txt').write_text(''.join(f'{digest(Path(p))}  {p}\n' for p in ['adaptive.py','protokol61.md','p61.csv','short.csv']))
