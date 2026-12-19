import os
from pathlib import Path
ARCHIVE=Path(os.environ['SEVEN_DATA'])
FIXTURES=Path(os.environ['SEVEN_SCHEDULE'])
YEAR,WEEK=map(int,os.environ['SEVEN_ROUND'].split('_'))
ROUND=f'{YEAR}_{WEEK:02}'
from raw import *
from datetime import date
def rest(p,dates):
    i=p['game']
    h=p['home_games'].split()[0]
    a=p['away_games'].split()[0]
    if not (h[:4]==a[:4]==i[:4]):return 0
    assert dates[h]<p['cut'] and dates[a]<p['cut']
    d=(date.fromisoformat(dates[a])-date.fromisoformat(dates[h])).days
    return max(-6,min(6,d))/4 if abs(d)>=2 else 0
def adjust(p,dates):
    extra=rest(p,dates)
    x=float(p['points'])
    others=[float(p[k]) for k in ('v1','allplays','passes')]
    both=(x+sum(others)/3)/2
    agree=min(others)>0 or max(others)<0
    return dict(game=p['game'],confidence=p['confidence'],rest=extra,v41=both+extra,no_rest=both,score_rest=x+extra,agree=(both if agree else x)+extra)
if __name__=='__main__':
    assert digest(Path('predictions.csv')) in Path('hashes.txt').read_text()
    dates={g['game_id']:g['gameday'] for g in read(GAMES)}
    out=[adjust(p,dates) for p in read('predictions.csv')]
    write('p41.csv',out)
    Path('hash41.txt').write_text(''.join(f'{digest(Path(p))}  {p}\n' for p in ['protokol41.md','p41.py','p41.csv']))
