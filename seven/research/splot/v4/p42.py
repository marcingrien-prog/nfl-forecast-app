import os
from pathlib import Path
ARCHIVE=Path(os.environ['SEVEN_DATA'])
FIXTURES=Path(os.environ['SEVEN_SCHEDULE'])
YEAR,WEEK=map(int,os.environ['SEVEN_ROUND'].split('_'))
ROUND=f'{YEAR}_{WEEK:02}'
from longer import *
from p41 import adjust
sys.path.insert(0,str(Path.cwd()))

if __name__=='__main__':
    fixtures={g['game_id']:{k:g[k] for k in ('home_team','away_team','location','gameday')} for g in read(GAMES)}
    dates={i:g['gameday'] for i,g in fixtures.items()}
    for n in (24,32):
        stem=f'long{n}_'
        output=[]
        for p in make(read('events.csv'),read('../predictions.csv'),fixtures,n):
            q=adjust(p,dates)
            q['points']=p['points']
            q['home_games']=p['home_games']
            q['away_games']=p['away_games']
            output.append(q)
        write(stem+'predictions.csv',output)
    Path('hash42.txt').write_text(''.join(f'{digest(Path(p))}  {p}\n' for p in ['protokol42.md','longer.py','p42.py','long24_predictions.csv','long32_predictions.csv']))
