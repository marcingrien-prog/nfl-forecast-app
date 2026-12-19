import os
from pathlib import Path
ARCHIVE=Path(os.environ['SEVEN_DATA'])
FIXTURES=Path(os.environ['SEVEN_SCHEDULE'])
YEAR,WEEK=map(int,os.environ['SEVEN_ROUND'].split('_'))
ROUND=f'{YEAR}_{WEEK:02}'
"""Private pregame export. Takes seven independently generated prediction tables, never scores."""
from pathlib import Path
import csv, json, sys, math
root=Path(__file__).resolve().parent
def read(file):
    with file.open(encoding='utf-8-sig', newline='') as f:
        yield from csv.DictReader(f)
def collect(ids):
    result={i:{'game_id':i} for i in ids}
    for v in (1,4,5,6,7,8,12):
        k='v'+str(v)
        for row in read(root/('v'+str(max(2,v)))/'predictions.csv'):
            i=row['game']
            if i not in result:continue
            val=float(row[k])
            if not math.isfinite(val) or abs(val)<=1e-12:continue
            if k in result[i]:raise ValueError('duplicate '+i)
            result[i][k]=i.split('_')[3 if val>0 else 2]
    return {i:r for i,r in result.items() if len(r)==8}
if __name__=='__main__':
    source,dest=map(Path,sys.argv[1:3])
    data=json.loads(source.read_text(encoding='utf-8-sig'))
    ids=[g['game_id'] for g in data['games'] if g.get('game_type','REG')=='REG']
    votes=collect(ids)
    if not ids or len(votes)!=len(ids):raise ValueError('Incomplete round, retaining previous export')
    for g in data['games']:
        if g['game_id'] in votes:g['splot_seven_v1']=votes[g['game_id']]
    dest.write_text(json.dumps(data,ensure_ascii=False,indent=2)+'\n',encoding='utf8')
    print(len(votes),'complete ballots')

