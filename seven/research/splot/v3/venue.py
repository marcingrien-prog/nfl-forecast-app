import os
from pathlib import Path
ARCHIVE=Path(os.environ['SEVEN_DATA'])
FIXTURES=Path(os.environ['SEVEN_SCHEDULE'])
YEAR,WEEK=map(int,os.environ['SEVEN_ROUND'].split('_'))
ROUND=f'{YEAR}_{WEEK:02}'
from experiment import *
from splot import extract

def gap(stats):
    assert len(stats)==32
    return sum(c['home_v']/c['home_n']-c['away_v']/c['away_n'] for c in stats.values())/len(stats)

def adjust(v,location,edge):
    assert location in ('Home','Neutral')
    return v+edge if location=='Home' else v

if __name__=='__main__':
    hashes={n:h for h,n in (ln.split() for ln in Path('../hashes.txt').read_text().splitlines())}
    assert digest(GAMES)==hashes[GAMES.name]
    assert digest(Path('../splot.py'))==hashes['splot.py']
    fixtures={r['game_id']:{k:r[k] for k in ('home_team','away_team','season','location','gameday')} for r in read(GAMES) if r['game_type']=='REG'}
    edges={}
    audit=[]
    for y in range(2004,YEAR):
        src=DATA/f'archive/pbp/play_by_play_{y}.parquet'
        assert digest(src)==hashes[src.name]
        ids=[gid for gid,r in fixtures.items() if int(r['season'])==y and r['location']=='Home']
        assert max(fixtures[i]['gameday'] for i in ids)<min(g['gameday'] for g in fixtures.values() if int(g['season'])==y+1)
        frame=pl.read_parquet(src,columns=FIELDS).filter(pl.col('game_id').is_in(ids)).sort(['game_id','play_id'])
        stats={}
        seen=set()
        for gid,rows in groupby(frame.iter_rows(),lambda r:r[0]):
            teams=[team(fixtures[gid][k+'_team']) for k in ('home','away')]
            seen.add(gid)
            data=extract(rows,teams)
            for loc,t in zip(('home','away'),teams):
                paths=data[t][0]
                c=stats.setdefault(t,Counter())
                c[loc+'_n']+=sum(paths.values())
                c[loc+'_v']+=sum(n for (_,ok),n in paths.items() if ok)
        assert seen==set(ids)
        edges[y+1]=gap(stats)
        audit.extend(dict(source=y,season=y+1,club=t,**c,edge=edges[y+1]) for t,c in stats.items())
    write('venue_evidence.csv',audit)
    assert digest(Path('predictions.csv')) in Path('hashes.txt').read_text()
    out=[]
    for p in read('predictions.csv'):
        g=fixtures[p['game']]
        edge=edges[int(g['season'])]
        out.append(dict(game=p['game'],location=g['location'],v1=p['v1'],v3=p['v3'],**{k+'home':adjust(float(p[k]),g['location'],edge) for k in ('v1','v3')}))
    write('venue.csv',out)
    old={r['game']:r for r in read('current.csv')}
    write('all_current.csv',[dict(**old[r['game']],**{k:fixtures[r['game']]['home_team' if r[k]>0 else 'away_team'] if abs(r[k])>1e-12 else '-' for k in ('v1home','v3home')}) for r in out if r['game'] in old])
    Path('venue_hashes.txt').write_text(''.join(f'{digest(Path(p))}  {p}\n' for p in ['miejsce.md','venue.py','venue.csv','venue_evidence.csv','all_current.csv']))
    print(edges)
