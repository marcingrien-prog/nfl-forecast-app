import os
from pathlib import Path
ARCHIVE=Path(os.environ['SEVEN_DATA'])
FIXTURES=Path(os.environ['SEVEN_SCHEDULE'])
YEAR,WEEK=map(int,os.environ['SEVEN_ROUND'].split('_'))
ROUND=f'{YEAR}_{WEEK:02}'
from qb import *
def prior(row,side,club,history,events):
    counts={}
    for i in row[side+'_games'].split():
        assert events[i]['day']<row['cut'] and i[:7]<row['game'][:7]
        r=history.get(i)
        if not r or r['result']!='miss' or team(r[club])!=team(row['game'].split('_')[3 if side=='home' else 2]):continue
        for a,b in [('lost','sacked'),('lost','long'),('sacked','long')]:
            if r['worse_'+a+'_half']==r['worse_'+b+'_half']=='1':
                counts.setdefault(a+'_'+b,set()).add(i)
    return counts

def signal(p,history,events):
    f,u=('home','away') if vote(p)>0 else ('away','home')
    a=prior(p,f,'chosen',history,events)
    b=prior(p,u,'opponent',history,events)
    best=0
    pair=''
    for k in sorted(a.keys() & b.keys()):
        n=min(len(a[k]),len(b[k])) if len(a[k]|b[k])>1 else 0
        if n>best:best,pair=n,k
    return dict(game=p['game'],flag=int(best>0 and abs(float(p['v4']))<5),pair=pair,repeats=best)
if __name__=='__main__':
    history={r['game']:r for r in read('post/games.csv')}
    events={e['game']:e for e in read('../events.csv')}
    save('pairs.csv',[signal(p,history,events) for p in read('../predictions.csv') if vote(p)])

