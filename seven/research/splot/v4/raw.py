import os
from pathlib import Path
ARCHIVE=Path(os.environ['SEVEN_DATA'])
FIXTURES=Path(os.environ['SEVEN_SCHEDULE'])
YEAR,WEEK=map(int,os.environ['SEVEN_ROUND'].split('_'))
ROUND=f'{YEAR}_{WEEK:02}'
import sys
from pathlib import Path
sys.path.insert(0,str(Path(__file__).resolve().parents[1]))
from splot import pl,DATA,team,GAMES,write,digest,csv,defaultdict,groupby
def read(p):
    with open(p,encoding='utf-8-sig') as f: return list(csv.DictReader(f))

def build():
    hashes={n:h for h,n in (ln.split() for ln in Path('../hashes.txt').read_text().splitlines())}
    assert digest(GAMES)==hashes[GAMES.name]
    data=[]
    for y in range(2001,YEAR+1):
        src=DATA/f'archive/pbp/play_by_play_{y}.parquet'
        if y>=2004: assert digest(src)==hashes[src.name]
        fields='game_id posteam down ydstogo yards_gained touchdown td_team interception fumble_lost play_type qb_kneel qb_spike qtr'.split()
        c=pl.col
        f=pl.read_parquet(src,columns=fields).filter(c('down').is_not_null() & c('posteam').is_not_null() & c('play_type').is_in(['run','pass']) & (c('qtr')<=4) & (c('qb_kneel').fill_null(0)==0) & (c('qb_spike').fill_null(0)==0) & c('yards_gained').is_not_null())
        lost=(c('interception').fill_null(0)+c('fumble_lost').fill_null(0)>0)
        first=((c('yards_gained')>=c('ydstogo')) | (c('posteam')==c('td_team')).fill_null(False)) & ~lost
        val=c('yards_gained').clip(upper_bound=30)+first.cast(pl.Int32)*5-lost.cast(pl.Int32)*20
        passing=c('play_type')=='pass'
        stats=f.group_by('game_id','posteam').agg(pl.len().alias('n'),val.sum().alias('yards'),passing.sum().alias('np'),val.filter(passing).sum().alias('pyards'))
        by={(i,team(t)):(n,a,np,b) for i,t,n,a,np,b in stats.iter_rows()}
        for g in games:
            if int(g['season'])!=y or not g['home_score']:continue
            i=g['game_id']
            row=dict(game=i,year=y,week=g['week'],day=g['gameday'],home=team(g['home_team']),away=team(g['away_team']),field=int(g['location']=='Home'))
            def side(t):
                n,a,np,b=by[i,t]
                return (6*a/n,3.6*b/np)
            a,b=side(row['home']),side(row['away'])
            data.append(dict(**row,points=max(-28,min(28,int(g['home_score'])-int(g['away_score']))),allplays=a[0]-b[0],passes=a[1]-b[1]))
    write('events.csv',sorted(data,key=lambda x:(x['day'],x['game'])))

if __name__=='__main__':
    games=[g for g in read(GAMES) if g['game_type']=='REG' and (int(g['season'])<YEAR or int(g['week'])<WEEK)]
    build()
    print(len(read('events.csv')))
