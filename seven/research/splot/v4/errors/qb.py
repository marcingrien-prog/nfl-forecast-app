import os
from pathlib import Path
ARCHIVE=Path(os.environ['SEVEN_DATA'])
FIXTURES=Path(os.environ['SEVEN_SCHEDULE'])
YEAR,WEEK=map(int,os.environ['SEVEN_ROUND'].split('_'))
ROUND=f'{YEAR}_{WEEK:02}'
import csv,hashlib
from pathlib import Path
from collections import Counter
GAMES=FIXTURES
def read(f):
    with open(f,encoding='utf-8-sig',newline='') as h:return list(csv.DictReader(h))
def save(f,rows):
    with open(f,'w',encoding='utf8',newline='') as h:
        w=csv.DictWriter(h,fieldnames=rows[0]);w.writeheader();w.writerows(rows)
def team(t):return {'SD':'LAC','STL':'LA','OAK':'LV'}.get(t,t)
def vote(p):
    x=[float(p[k]) for k in ('points','allplays','passes','v1')]
    return 1 if min(x)>1e-12 else -1 if max(x)<-1e-12 else 0
def shift(p,side,events,fixtures):
    t=team(fixtures[p['game']][side+'_team'])
    ids=p[side+'_games'].split()
    assert len(set(ids))==16
    data=[]
    for i in ids:
        e=events[i]
        assert e['day']<p['cut'] and i[:7]<p['game'][:7]
        assert t in (e['home'],e['away'])
        s=1 if t==e['home'] else -1
        qb=fixtures[i][('home' if s==1 else 'away')+'_qb_id']
        data.append((qb,s*float(e['points']),s*float(e['allplays'])))
    q=data[0][0]
    own=[x for x in data if x[0]==q]
    old=[x for x in data if x[0] and x[0]!=q]
    if not q or data[1][0]!=q or len(old)<4: return 0,len(own),0
    def gap(j):
        return (sum(x[j] for x in own)/len(own)-sum(x[j] for x in old)/len(old))*min(len(own),len(old))/16
    x,y=gap(1),gap(2)
    return (min(x,y) if min(x,y)>0 else max(x,y) if max(x,y)<0 else 0),len(own),1
def run():
    fixtures={r['game_id']:{k:r[k] for k in ('home_team','away_team','home_qb_id','away_qb_id')} for r in read(GAMES)}
    events={e['game']:e for e in read('../events.csv')}
    out=[]
    for p in read('../predictions.csv'):
        v=vote(p)
        if not v: continue
        h,nh,oh=shift(p,'home',events,fixtures)
        a,na,oa=shift(p,'away',events,fixtures)
        delta=v*(h-a)
        out.append(dict(game=p['game'],flag=int(abs(float(p['v4']))+delta<0),favorite=v,old_margin=abs(float(p['v4'])),shift=delta,fav_starts=nh if v>0 else na,opp_starts=na if v>0 else nh,fav_change=oh if v>0 else oa,opp_change=oa if v>0 else oh))
    save('qb.csv',out)
    print(len(out),sum(r['flag'] for r in out))
if __name__=='__main__':run()
