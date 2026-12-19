import os
from pathlib import Path
ARCHIVE=Path(os.environ['SEVEN_DATA'])
FIXTURES=Path(os.environ['SEVEN_SCHEDULE'])
YEAR,WEEK=map(int,os.environ['SEVEN_ROUND'].split('_'))
ROUND=f'{YEAR}_{WEEK:02}'
from pathlib import Path
import sys
sys.path.append(str(Path('../v4').resolve()))
from raw import pl,DATA,GAMES,team,read,write,digest
from collections import defaultdict
from itertools import groupby
KEYS=('points','allplays','passes','v1','dna','run','fourth','venue')
def index(p):return {r['game']:r for r in read(p)}
def sign(x):return int(float(x)>1e-12)-int(float(x)<-1e-12)
def build(meta):
    c=pl.col
    games=[]
    league=[]
    files=[]
    for y in range(2004,YEAR+1):
        path=DATA/f'archive/pbp/play_by_play_{y}.parquet'
        files.append(path)
        ids=[i for i in meta if int(i[:4])==y]
        f=pl.read_parquet(path,columns='game_id posteam qtr play_type down ydstogo yards_gained touchdown td_team interception fumble_lost qb_spike qb_kneel two_point_attempt'.split())
        f=f.filter(c('game_id').is_in(ids)&c('qtr').is_between(1,4)&c('down').is_not_null()&c('posteam').is_not_null()&pl.all_horizontal([c(k).fill_null(0)==0 for k in ('qb_spike','qb_kneel','two_point_attempt')]))
        run=c('play_type')=='run'
        passing=c('play_type')=='pass'
        play=run|passing
        fourth=(c('down')==4)&play
        short=(c('down')==4)&c('ydstogo').is_between(1,3)&(c('qtr')<=3)
        choice=short&(play|c('play_type').is_in(['punt','field_goal']))
        success=(((c('yards_gained')>=c('ydstogo')).fill_null(False))|(c('posteam')==c('td_team')).fill_null(False))&(c('fumble_lost').fill_null(0)==0)&(c('interception').fill_null(0)==0)
        stats=f.group_by('game_id','posteam').agg(c('yards_gained').filter(run).mean().alias('run'),((fourth&success).sum().cast(pl.Int32)*2-fourth.sum().cast(pl.Int32)).alias('fourth'))
        by={(i,team(t)):(v,w) for i,t,v,w in stats.iter_rows()}
        home=[]
        for i in ids:
            g=meta[i]
            h,a=by[i,g['home']],by[i,g['away']]
            games.append(dict(game=i,run=h[0]-a[0],fourth=h[1]-a[1]))
            if int(g['field']):home.append(int(g['points']))
        nr,np,nf,nc,yr,yp=f.select(run.sum().alias('r'),passing.sum().alias('p'),(short&play).sum().alias('n'),choice.sum().alias('c'),c('yards_gained').filter(run).mean().alias('yr'),c('yards_gained').filter(passing).mean().alias('yp')).row(0)
        league.append(dict(season=y,games=len(ids),runs=nr,passes=np,run_share=100*nr/(nr+np),yards_run=yr,yards_pass=yp,fourth_go=nf,fourth_total=nc,go_share=100*nf/nc,home_net_cap28=sum(home)/len(home)))
    write('league.csv',league)
    write('events.csv',games)
    return files

def style(p,side,meta,events):
    t=team(p['game'].split('_')[3 if side=='home' else 2])
    ids=p[side+'_games'].split()
    assert len(set(ids))==16
    values=[0.,0.]
    for j,i in enumerate(ids):
        m=meta[i]
        assert m['day']<p['cut'] and i[:7]<p['game'][:7] and t in (m['home'],m['away'])
        w=(2 if j<8 else 1)*(1 if m['home']==t else -1)
        for k,key in enumerate(('run','fourth')):values[k]+=w*float(events[i][key])/24
    return values

def choose(old,signals,weights):
    against=[w for k,w in weights.items() if w>0 and signals[k]==-old]
    keep=sum(w for k,w in weights.items() if w>0 and signals[k]==old)
    return -old if len(against)>=2 and sum(against)>=6 and sum(against)>keep else old

def generate(base,dna,v5,meta,events,venues):
    past=[]
    for cut,block in groupby(sorted(base,key=lambda p:(p['cut'],p['game'])),lambda p:p['cut']):
        block=list(block)
        gid=block[0]['game']
        year=int(gid[:4])
        prior=[i for i in meta if meta[i]['day']<cut and i[:7]<gid[:7] and int(meta[i]['field'])]
        prior.sort(key=lambda i:(meta[i]['day'],i))
        def avg(ids):
            return sum(int(meta[i]['points']) for i in ids)/len(ids)
        edge=avg(prior[-256:])-avg([i for i in prior if year-4<=int(i[:4])<year])
        known=[x for x in past if x['day']<cut and x['game'][:7]<gid[:7] and x['y']][-512:]
        def gains(window):
            return {k:sum((x[k]-x['old'])*x['y']/2 for x in window) for k in KEYS}
        recent=gains(known[-256:]) if len(known)>=256 else dict.fromkeys(KEYS,0)
        early=gains(known[:256]) if len(known)==512 else dict.fromkeys(KEYS,0)
        weights={k:max(0,min(early[k],recent[k])) for k in KEYS}
        reduced={k:weights[k] for k in KEYS[:5]}
        pending=[]
        for p in block:
            i=p['game']
            assert i[:7]==gid[:7]
            h,a=[style(p,l,meta,events) for l in ('home','away')]
            signals={k:sign(p[k]) for k in KEYS[:4]}
            signals.update(dna=sign(dna[i]['dna']),run=sign(h[0]-a[0]),fourth=sign(h[1]-a[1]),venue=sign(float(p['points'])+edge*venues[i]))
            old=int(v5[i]['v5'])
            assert old in (-1,1)
            yield dict(game=i,cut=cut,old=old,v6=choose(old,signals,weights),single=choose(old,signals,recent),reduced=choose(old,signals,reduced),n=len(known),edge_change=edge*venues[i],**signals,**{'w_'+k:w for k,w in weights.items()})
            pending.append((i,old,signals))
        for i,old,signals in pending:
            if i in meta:past.append(dict(game=i,day=meta[i]['day'],y=sign(meta[i]['points']),old=old,**signals))
        past.sort(key=lambda x:(x['day'],x['game']))

if __name__=='__main__':
    paths=['../v4/events.csv','../v4/predictions.csv','../v4/dna/predictions.csv','../v5/predictions.csv']
    for p in paths:assert digest(Path(p)) in (Path(p).parent/'hashes.txt').read_text()
    meta=index(paths[0])
    files=build(meta)
    venues={r['game_id']:int(r['location']=='Home') for r in read(GAMES)}
    rows=list(generate(read(paths[1]),index(paths[2]),index(paths[3]),meta,index('events.csv'),venues))
    write('predictions.csv',rows)
    write('current.csv',[dict(game=r['game'],**{k:r['game'].split('_')[3 if r[k]>0 else 2] for k in ('old','v6','single','reduced')}) for r in rows if r['game'].startswith(ROUND)])
    files+=list(map(Path,paths+['protokol.md','model6.py','predictions.csv','current.csv','events.csv','league.csv']))+[GAMES]
    Path('hashes.txt').write_text(''.join(f'{digest(p)}  {p}\n' for p in files))
    print(len(rows))
