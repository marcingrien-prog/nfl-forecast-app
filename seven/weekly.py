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
KEYS={'v1','v4','v5','v6','v7','v8','v12'}

def kickoff(row):
    t=datetime.fromisoformat(row['kickoff_utc'].replace('Z','+00:00'))
    if t.utcoffset() is None:raise ValueError('Missing kickoff zone')
    return t.astimezone(timezone.utc)

def check_votes(rows,ids):
    for i in ids:
        item=rows.get(i)
        clubs=set(i.split('_')[2:])
        if (not isinstance(item,dict) or set(item)!=KEYS|{'game_id'}
                or item['game_id']!=i or any(item[k] not in clubs for k in KEYS)):
            raise ValueError('Invalid or missing frozen ballot: '+i)

def plan(feed,now=None):
    now=now or datetime.now(timezone.utc)
    y,w=int(feed['season']),int(feed['week'])
    if not (2026<=y<=2099 and 1<=w<=18):return
    rows=feed['games']
    if not rows or any(g.get('game_type','REG')!='REG' for g in rows):return
    ids=set()
    for g in rows:
        i=g['game_id']
        if (i in ids or not re.fullmatch(f'{y}_{w:02}_[A-Z]{{2,3}}_[A-Z]{{2,3}}',i)
                or i.split('_')[2:]!=[g['away_team'],g['home_team']]
                or g['away_team']==g['home_team']):raise ValueError('Duplicate or mismatched fixture')
        ids.add(i)
    live={g['game_id'] for g in rows if kickoff(g)>now}
    if not live:return
    file=D/'ballots'/f'{y}_{w:02}.json'
    if file.exists():
        frozen=json.loads(file.read_text(encoding='utf-8'))
        # A published forecast shrinks after kickoff. Frozen past ballots stay immutable.
        if not live<=set(frozen):raise ValueError('Fixture change after freeze')
        check_votes(frozen,live)
        return
    return y,w,live,file

def scheduled_start(g):
    from zoneinfo import ZoneInfo, ZoneInfoNotFoundError
    t=datetime.strptime(g['gameday']+' '+g['gametime'],'%Y-%m-%d %H:%M')
    try:
        zone=ZoneInfo('America/New_York')
    except ZoneInfoNotFoundError:
        import polars as pl
        epoch=pl.Series([t]).dt.replace_time_zone('America/New_York').dt.epoch('s')[0]
        return datetime.fromtimestamp(epoch,timezone.utc)
    return t.replace(tzinfo=zone).astimezone(timezone.utc)

def remaining(feed,games,y,w,now):
    if (int(feed['season']),int(feed['week']))!=(y,w):
        raise ValueError('Forecast week changed')
    expected={}
    for g in games:
        if g['game_type']!='REG' or int(g['season'])!=y or int(g['week'])!=w:continue
        i=g['game_id']
        if i in expected or i!=f"{y}_{w:02}_{g['away_team']}_{g['home_team']}":
            raise ValueError('Duplicate or inconsistent schedule')
        start=scheduled_start(g)
        expected[i]=start
        if start>now and (g['home_score'] or g['away_score']):
            raise ValueError('Unexpected score before kickoff')
    future={i for i,start in expected.items() if start>now}
    live={g['game_id']:kickoff(g) for g in feed['games'] if kickoff(g)>now}
    if future!=set(live) or any(expected[i]!=live[i] for i in live):
        raise ValueError('Upcoming fixtures or start times do not match schedule')
    return future

def save(file,ballots,feed,games,y,w,now):
    ids=remaining(feed,games,y,w,now)
    if not ids:return 0
    check_votes(ballots,ids)
    final={i:ballots[i] for i in ids}
    file.parent.mkdir(exist_ok=True)
    with file.open('x',encoding='utf-8') as out:json.dump(final,out,sort_keys=True,indent=2)
    # Only the private repository receives the compact Android overlay.
    # Do not export the training data, percentages or any completed games.
    starts = {g['game_id']: kickoff(g).isoformat() for g in feed['games']}
    payload = dict(kind='splot_private_v1', season=y, week=w, recorded_utc=now.isoformat(),
                   entries={i: dict(kickoff_utc=starts[i], votes=final[i]) for i in final})
    mobile = file.parent / 'mobile' / file.name
    mobile.parent.mkdir(exist_ok=True)
    with mobile.open('x', encoding='utf-8') as out:
        json.dump(payload, out, sort_keys=True, indent=2)
    return len(final)
def votes(ids):
    sys.path.insert(0,str(S))
    os.environ.update(SEVEN_DATA=str(D),SEVEN_SCHEDULE='unused',SEVEN_ROUND=min(ids)[:7])
    from export_seven import collect
    result=collect(ids)
    if set(result)!=ids:raise ValueError('Missing SPLOT vote')
    return result
def wait_for_data(feed, missing, now):
    """Late data may recover on the next scheduled check. Never fit a partial previous round."""
    pending = {key: len(rows) for key,rows in missing.items() if rows}
    if not pending:
        return False
    starts = [kickoff(g) for g in feed['games'] if kickoff(g)>now]
    msg = 'Waiting for previous games: '+json.dumps(pending,sort_keys=True)
    if starts and (min(starts)-now).total_seconds()<=43200:
        raise ValueError(msg+'; kickoff within 12 hours')
    print('::notice::'+msg)
    return True

def preflight(data, y, past):
    # Check only the current season before fetching decades of history.
    import polars as pl
    keys = [f'{name}_{y}.parquet' for name in ('pbp/play_by_play','snap_counts/snap_counts_new')]
    missing = {}
    for key in keys:
        src=data/'archive'/key
        fetch((key,src))
        recorded=set(pl.read_parquet(src,columns=['game_id'])['game_id'])
        missing[key]=past-recorded
        print('Coverage',key,len(past & recorded),'of',len(past))
    return missing

def main():
    feed=json.loads(get(FEED))
    job=plan(feed)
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
    ids=remaining(feed,games,y,w,datetime.now(timezone.utc))
    if not ids:return
    past={g['game_id'] for g in games if int(g['week'])<w}
    scores={g['game_id'] for g in games if g['game_id'] in past and not (g['home_score'] and g['away_score'])}
    if wait_for_data(feed,{'scores':scores},datetime.now(timezone.utc)):return
    if wait_for_data(feed,preflight(data,y,past),datetime.now(timezone.utc)):return
    paths=[f'pbp/play_by_play_{j}.parquet' for j in range(2001,y)]
    paths+=[f'snap_counts/snap_counts_new_{j}.parquet' for j in range(2012,y)]
    paths+=[f'depth_charts/depth_charts_{j}.parquet' for j in range(2025,y+1)]
    with ThreadPoolExecutor(4) as pool:list(pool.map(fetch,[(k,data/'archive'/k) for k in paths]))
    replay(data,fixtures,y,w)
    current=json.loads(get(FEED))
    now=datetime.now(timezone.utc)
    next_job=plan(current,now)
    if not next_job:return
    pending=remaining(current,games,y,w,now)
    if not pending<=ids:raise ValueError('Fixture added during replay')
    if not pending:return
    result=votes(pending)
    print('Complete ballots',save(file,result,current,games,y,w,datetime.now(timezone.utc)))
if __name__=='__main__':main()

