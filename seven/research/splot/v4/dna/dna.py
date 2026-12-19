import os
from pathlib import Path
ARCHIVE=Path(os.environ['SEVEN_DATA'])
FIXTURES=Path(os.environ['SEVEN_SCHEDULE'])
YEAR,WEEK=map(int,os.environ['SEVEN_ROUND'].split('_'))
ROUND=f'{YEAR}_{WEEK:02}'
import sys
from pathlib import Path
sys.path.append(str(Path('..').resolve()))
from raw import DATA,pl,team,read,write,digest,defaultdict
LENGTHS=(30,15,10,5)
def build():
    meta={g['game']:g for g in read('../events.csv') if int(g['year'])>=2004}
    files=[]
    c=pl.col
    summary=[]
    for year in range(2004,YEAR+1):
        source=DATA/f'archive/pbp/play_by_play_{year}.parquet'
        files.append(source)
        fields='game_id posteam down play_type yards_gained ydstogo qtr quarter_seconds_remaining score_differential interception fumble_lost td_team two_point_attempt qb_spike qb_kneel'.split()
        ids=[i for i in meta if int(i[:4])==year]
        f=pl.read_parquet(source,columns=fields).filter(c('game_id').is_in(ids) & c('play_type').is_in(['run','pass']) & c('down').is_not_null() & c('qtr').is_between(1,4) & pl.all_horizontal([c(k).fill_null(0)==0 for k in ('qb_spike','qb_kneel','two_point_attempt')]))
        before=len(f)
        f=f.drop_nulls(['posteam','yards_gained','ydstogo','score_differential','quarter_seconds_remaining'])
        loss=(c('interception').fill_null(0)+c('fumble_lost').fill_null(0)>0)
        won=((c('yards_gained')>=c('ydstogo')) | (c('td_team')==c('posteam')).fill_null(False)) & ~loss
        phase=pl.when(c('qtr')<=2).then(0).when(c('qtr')==3).then(1).when(c('quarter_seconds_remaining')>300).then(2).otherwise(3)
        f=f.with_columns(phase.alias('phase'),c('score_differential').sign().cast(pl.Int32).alias('state'),(c('yards_gained').clip(upper_bound=25)+won.cast(pl.Int32)*5-loss.cast(pl.Int32)*20).alias('value'))
        agg=f.group_by('game_id','posteam','phase','state','play_type').agg(pl.len().alias('n'),c('value').sum().alias('total')).sort('game_id','posteam','phase','state','play_type')
        assert set(agg['game_id'])==set(ids)
        summary.append(dict(year=year,games=len(ids),plays=len(f),missing=before-len(f)))
        agg.write_csv(f'cells/{year}.csv')
    write('coverage.csv',summary)
    return files

def load():
    meta={g['game']:g for g in read('../events.csv')}
    data=defaultdict(list)
    for path in sorted(Path('cells').glob('*.csv')):
        for r in read(path):
            i=r['game_id']
            e=meta[i]
            t=team(r['posteam'])
            assert t in (e['home'],e['away'])
            data[i].append((t,int(r['phase']),int(r['state']),r['play_type'],int(r['n']),float(r['total'])))
    return meta,data

def profile(p,side,meta,data):
    t=team(p['game'].split('_')[3 if side=='home' else 2])
    ids=p[side+'_games'].split()
    assert len(set(ids))==16
    cells=defaultdict(lambda:[0,0.,0])
    for i in ids:
        e=meta[i]
        assert t in (e['home'],e['away']) and e['day']<p['cut'] and i[:7]<p['game'][:7]
        seen=set()
        for club,phase,state,kind,n,total in data[i]:
            for ph,st in ((None,None),(phase,None),(phase,state)):
                key=(club==t,ph,st,kind)
                x=cells[key]
                x[0]+=n
                x[1]+=total
                if key not in seen:x[2]+=1
                seen.add(key)
                seen.add((club==t,ph,st,'both'))
        for key in seen:
            if key[-1]=='both':cells[key][2]+=1
    return cells

def blend(base,val,matches,free):
    return base+(val-base)*(1 if free else min(1,matches/8))

def attack(a,b,phase,state,mode):
    levels=[(None,None)]
    if mode!='flat':levels.append((phase,None))
    if mode in ('dna','free'):levels.append((phase,state))
    rate=[0.,0.]
    share=.5
    for ph,st in levels:
        free=ph is None or mode=='free'
        nr=a[True,ph,st,'run'][0]
        np=a[True,ph,st,'pass'][0]
        if nr+np:share=blend(share,nr/(nr+np),a[True,ph,st,'both'][2],free)
    for j,k in enumerate(('run','pass')):
        for c,off in ((a,True),(b,False)):
            value=0.
            for ph,st in levels:
                n,total,m=c[off,ph,st,k]
                if n:value=blend(value,total/n,m,ph is None or mode=='free')
            rate[j]+=value/2
    return share*rate[0]+(1-share)*rate[1]

def duel(h,a,mode):
    edge=0.
    path=[]
    for phase,length in enumerate(LENGTHS):
        state=(edge>0)-(edge<0)
        edge+=length*(attack(h,a,phase,state,mode)-attack(a,h,phase,-state,mode))/10
        path.append(edge)
    return path

def predict(p,base,meta,data):
    h,a=[profile(p,s,meta,data) for s in ('home','away')]
    row=dict(game=p['game'],v41=base)
    for mode in ('dna','flat','phase','free'):
        path=duel(h,a,mode)
        row[mode]=path[-1]
        row[mode+'_mix']=(3*base+path[-1])/4
        if mode=='dna':row.update(half=path[0],third=path[1],last5=path[2])
    return row

if __name__=='__main__':
    Path('cells').mkdir(exist_ok=True)
    inputs=['../events.csv','../predictions.csv','../p41.csv']
    for i in inputs:
        assert digest(Path(i)) in Path('../hash41.txt' if 'p41' in i else '../hashes.txt').read_text()
    files=build()
    meta,data=load()
    base={r['game']:float(r['v41']) for r in read('../p41.csv')}
    out=[predict(p,base[p['game']],meta,data) for p in read('../predictions.csv')]
    write('predictions.csv',out)
    write('current.csv',[dict(game=r['game'],**{k:r['game'].split('_')[3 if r[k]>0 else 2] if abs(r[k])>1e-12 else '-' for k in ('v41','half','third','last5','dna','dna_mix')}) for r in out if r['game'].startswith(ROUND)])
    files+=list(map(Path,inputs+['dna.py','protokol.md','predictions.csv','current.csv']))+sorted(Path('cells').glob('*.csv'))
    Path('hashes.txt').write_text(''.join(f'{digest(p)}  {p}\n' for p in files))
    print(len(out))
