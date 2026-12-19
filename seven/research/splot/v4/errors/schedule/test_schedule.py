import os
from pathlib import Path
ARCHIVE=Path(os.environ['SEVEN_DATA'])
FIXTURES=Path(os.environ['SEVEN_SCHEDULE'])
YEAR,WEEK=map(int,os.environ['SEVEN_ROUND'].split('_'))
ROUND=f'{YEAR}_{WEEK:02}'
import csv
from pathlib import Path
from collections import defaultdict
from itertools import groupby

OUT = Path(__file__).resolve().parent
ROOT = OUT.parents[1]

def read(p):
    with p.open(encoding="utf-8-sig") as f:
        yield from csv.DictReader(f)

def cap(v):
    return max(-14, min(14, v))

def flags():
    history = defaultdict(list)
    events = iter(sorted(read(ROOT/'events.csv'), key=lambda e:e['day']))
    e = next(events, None)
    for cut, rows in groupby(sorted(read(ROOT/'predictions.csv'), key=lambda r:r['cut']), key=lambda r:r['cut']):
        while e and e['day'] < cut:
            for side, other, sign in [('home','away',1),('away','home',-1)]:
                history[e[side]].append((e['game'], e[other], cap(sign*(int(e['points'])-2*int(e['field'])))))
            e = next(events, None)
        for r in rows:
            gid = r['game']
            def profile(t, ids):
                t = {'OAK':'LV','STL':'LA','SD':'LAC'}.get(t,t)
                def recent(team):
                    return [x for x in history[team][-20:] if x[0][:7]<gid[:7]][-16:]
                games = recent(t)[::-1]
                assert [x[0] for x in games] == ids.split()
                tests = []
                for _, opp, margin in games[:6]:
                    strength = sum(m for _, rival, m in recent(opp) if rival!=t)/16
                    tests.append((strength, strength+margin))
                tests.sort(key=lambda x:-x[0])
                return sum(v for _,v in tests[:3])/3
            votes = [float(r[k]) for k in ('points','passes','allplays','v1')]
            sign = 1 if min(votes)>0 else -1 if max(votes)<0 else 0
            flag = False
            if sign:
                _,_,away,home = gid.split('_')
                h = profile(home,r['home_games'])
                a = profile(away,r['away_games'])
                flag = sign*(h-a+2) < -7 and abs(float(r['v4'])) < 5
            yield gid, int(flag), sign

if __name__ == '__main__':
    rows = list(flags())
    with (OUT/'schedule.csv').open('w',newline='') as f:
        w = csv.writer(f)
        w.writerow(['game','flag'])
        w.writerows((g,b) for g,b,_ in rows)
