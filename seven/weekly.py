"""Private weekly production replay. No Android credentials or external prediction service."""
import csv, json, os, re, sys, time
from pathlib import Path
from datetime import datetime, timezone
from concurrent.futures import ThreadPoolExecutor
from urllib.request import Request, urlopen
from replay import D,S,replay

FEED='https://raw.githubusercontent.com/marcingrien-prog/nfl-forecast-feed/main/public/forecast.json'
DATA='https://github.com/nflverse/nflverse-data/releases/download/'
def get(url):
    for attempt in range(3):
        try:
            with urlopen(Request(url,headers={'User-Agent':'NFL-Forecast/Seven'}),timeout=100) as f:return f.read()
        except OSError:
            if attempt==2:raise
            time.sleep(3*(attempt+1))
def fetch(pair):
    suffix,dest=pair
    dest.parent.mkdir(parents=True,exist_ok=True)
    b=get(DATA+suffix)
    if not b.startswith(b'PAR1') or not b.endswith(b'PAR1'):raise ValueError(suffix)
    dest.write_bytes(b)
def plan(feed):
    y,w=int(feed['season']),int(feed['week'])
    if not (2026<=y<=2099 and 1<=w<=18):return
    rows=feed['games']
    if not rows or any(g.get('game_type','REG')!='REG' for g in rows):return
    ids={g['game_id'] for g in rows}
    assert len(ids)==len(rows) and all(re.fullmatch(f'{y}_{w:02}_[A-Z]{{2,3}}_[A-Z]{{2,3}}',i) for i in ids)
    file=D/'ballots'/f'{y}_{w:02}.json'
    if file.exists():
        if set(json.loads(file.read_text()))!=ids:raise ValueError('Fixture change after freeze')
        return
    if all(datetime.fromisoformat(g['kickoff_utc'])<=datetime.now(timezone.utc) for g in rows):return
    return y,w,ids,file
def votes(ids):
    sys.path.insert(0,str(S))
    os.environ.update(SEVEN_DATA=str(D),SEVEN_SCHEDULE='unused',SEVEN_ROUND=min(ids)[:7])
    from export_seven import collect
    result=collect(ids)
    if set(result)!=ids:raise ValueError('Missing SPLOT vote')
    return result
def main():
    job=plan(json.loads(get(FEED)))
    if sys.argv[1]=='check':
        with open(os.environ['GITHUB_OUTPUT'],'a') as f:print('due='+('yes' if job else 'no'),file=f)
        return
    if not job:return
    y,w,ids,file=job
    data=D/'data'
    data.mkdir(exist_ok=True)
    fixtures=data/'games.csv'
    fixtures.write_bytes(get(DATA+'schedules/games.csv'))
    with fixtures.open(encoding='utf-8-sig',newline='') as f:games=[g for g in csv.DictReader(f) if g['game_type']=='REG' and int(g['season'])==y]
    assert ids=={g['game_id'] for g in games if int(g['week'])==w}
    past={g['game_id'] for g in games if int(g['week'])<w}
    if any(not g['home_score'] or not g['away_score'] for g in games if g['game_id'] in past):raise ValueError('Incomplete prior week')
    paths=[f'pbp/play_by_play_{j}.parquet' for j in range(2001,y+1)]
    paths+=[f'snap_counts/snap_counts_new_{j}.parquet' for j in range(2012,y+1)]
    paths+=[f'depth_charts/depth_charts_{j}.parquet' for j in range(2025,y+1)]
    with ThreadPoolExecutor(4) as pool:list(pool.map(fetch,[(k,data/'archive'/k) for k in paths]))
    import polars as pl
    for name in ('pbp/play_by_play','snap_counts/snap_counts_new'):
        src=data/'archive'/f'{name}_{y}.parquet'
        if not past<=set(pl.read_parquet(src,columns=['game_id'])['game_id']):raise ValueError('Waiting for '+name)
    replay(data,fixtures,y,w)
    result=votes(ids)
    file.parent.mkdir(exist_ok=True)
    with file.open('x') as out:json.dump(result,out,sort_keys=True,indent=2)
    print('Complete ballots',len(result))
if __name__=='__main__':main()

