import os
from pathlib import Path
ARCHIVE=Path(os.environ['SEVEN_DATA'])
FIXTURES=Path(os.environ['SEVEN_SCHEDULE'])
YEAR,WEEK=map(int,os.environ['SEVEN_ROUND'].split('_'))
ROUND=f'{YEAR}_{WEEK:02}'
from pathlib import Path
import sys
sys.path.append(str(Path('../v4').resolve()))
from raw import read,write,digest,team
FLAGS=('roster','rotation','pressure','units','schedule','disagree')
def index(f):return {r['game']:r for r in read(f)}
def alarm(flags):
    return int(sum(flags[k] for k in FLAGS)>=2 or flags['rotation'])
def raw_score(p,side,events):
    t=team(p['game'].split('_')[3 if side=='home' else 2])
    ids=p[side+'_games'].split()
    assert len(set(ids))==16
    value=0
    for j,i in enumerate(ids):
        e=events[i]
        assert e['day']<p['cut'] and i[:7]<p['game'][:7] and t in (e['home'],e['away'])
        value+=int(e['points'])*(1 if e['home']==t else -1)*(2 if j<8 else 1)
    return value/24
def assess_side(side,p,q,u,z,net):
    i=p['game']
    y,w=map(int,i.split('_')[:2])
    s=1 if side=='home' else -1
    club=team(i.split('_')[3 if s==1 else 2])
    assert club==q[side+'_club']==z[side[0]+'_team']
    assert p['cut']==q['cut']==u['cut']==z['cut']
    listed=q[side+'_listed']
    if listed:assert q[side+'_dt'][:10]<p['cut']
    change=q[side+'_changed']=='1' or bool(listed and listed!=q[side+'_last'])
    line=float(q[side+'_line'])<=-.5
    status=z[side[0]+'_status']
    votes=sum(s*float(p[k])<0 for k in ('points','passes','allplays','v1'))
    edges=sum(s*float(u[k+'_edge'])<0 for k in ('receivers','rushing','mobile'))
    drop=s*(net-float(p['points']))
    flags=dict(roster=int(change or line),rotation=int(status=='fixed' and w>=(16 if y<2021 else 17)),
               pressure=int(s*float(u['protection_edge'])<=-.03),units=int(edges>=2),schedule=int(drop>=2),disagree=int(votes>=2))
    return dict(game=i,cut=p['cut'],side=side,club=club,**flags,count=sum(flags.values()),alert=alarm(flags),qb_change=int(change),line_drop=int(line),status=status,opposing=votes,unit_edges=edges,drop=drop)
def generate(p4,p7,p8,p9,events):
    rows=[]
    for i,q in p7.items():
        p=p4[i]
        net=raw_score(p,'home',events)-raw_score(p,'away',events)
        for side in ('home','away'):
            rows.append(assess_side(side,p,q,p8[i],p9[i],net))
    return rows
if __name__=='__main__':
    files=[Path('../v'+str(v)+'/predictions.csv') for v in (4,7,8,9)]+[Path('../v4/events.csv')]
    for f in files:assert digest(f) in (f.parent/'hashes.txt').read_text()
    rows=generate(*(index(f) for f in files))
    write('signals.csv',rows)
    files+=list(map(Path,['signals.csv','model10.py','protokol.md']))
    Path('hashes.txt').write_text(''.join(f'{digest(f)}  {f}\n' for f in files))
    print(len(rows))
