import os
from pathlib import Path
ARCHIVE=Path(os.environ['SEVEN_DATA'])
FIXTURES=Path(os.environ['SEVEN_SCHEDULE'])
YEAR,WEEK=map(int,os.environ['SEVEN_ROUND'].split('_'))
ROUND=f'{YEAR}_{WEEK:02}'
import csv
from pathlib import Path
out=Path(__file__).resolve().parent
v=out.parent.parent
def rows(file):
    with file.open(encoding='utf-8-sig') as f:
        yield from csv.DictReader(f)

keys=['points','allplays','passes']
events={r['game']:r for r in rows(v/'events.csv')}
def probe(p):
    direction=1 if float(p['v1'])>0 else -1
    lead=[direction*float(p[k]) for k in keys]
    if min(lead)<=0 or not float(p['v1']): return 0
    values=[]
    away,home=p['game'].split('_')[-2:]
    for t,col,sign in [(home,'home_games',direction),(away,'away_games',-direction)]:
        t={'OAK':'LV','STL':'LA','SD':'LAC'}.get(t,t)
        team=[]
        for i,g in enumerate(p[col].split()):
            e=events[g]
            assert e['day']<p['cut'] and t in (e['home'],e['away'])
            d=sign if e['home']==t else -sign
            team.append(([d*float(e[k]) for k in keys],2 if i<8 else 1))
        assert len(team)==16
        avg=[sum(a[j]*w for a,w in team)/24 for j in range(3)]
        effects=[[w*(a[j]-avg[j])/(24-w) for j in range(3)] for a,w in team]
        values.append(max(effects,key=min))
    return int(all(a+b>l for a,b,l in zip(*values,lead)))
flags={p['game']:probe(p) for p in rows(v/'predictions.csv')}
with (out/'flags.csv').open('w',newline='') as f:
    w=csv.writer(f)
    w.writerow(['game','flag'])
    w.writerows(flags.items())
