import os
from pathlib import Path
ARCHIVE=Path(os.environ['SEVEN_DATA'])
FIXTURES=Path(os.environ['SEVEN_SCHEDULE'])
YEAR,WEEK=map(int,os.environ['SEVEN_ROUND'].split('_'))
ROUND=f'{YEAR}_{WEEK:02}'
from pathlib import Path
import sys
sys.path.append(str(Path('../v4').resolve()))
from raw import pl,DATA,team,read,write,digest
from collections import Counter,defaultdict
FACTORS=dict(protection=6,receivers=6,rushing=4,mobile=4)
def index(f):return {r['game']:r for r in read(f)}
def sign(x):return int(x>1e-12)-int(x< -1e-12)
def build(meta):
    files=[]
    rows=[]
    coverage=[]
    for y in range(2012,YEAR+1):
        snap=DATA/f'archive/snap_counts/snap_counts_new_{y}.parquet'
        pbp=DATA/f'archive/pbp/play_by_play_{y}.parquet'
        files.extend([snap,pbp])
        ids=[i for i in meta if int(i[:4])==y]
        positions={(i,team(t),pid):pos for i,t,pid,pos in pl.read_parquet(snap,columns=['game_id','team','gsis_id','position']).iter_rows() if pid}
        fields='game_id posteam down ydstogo play_type qb_scramble qb_hit sack air_yards receiver_player_id rusher_player_id run_location complete_pass yards_gained td_team interception fumble_lost qtr qb_spike qb_kneel two_point_attempt'.split()
        c=pl.col
        f=pl.read_parquet(pbp,columns=fields).filter(c('game_id').is_in(ids)&c('qtr').is_between(1,4)&c('down').is_not_null()&c('play_type').is_in(['run','pass'])&pl.all_horizontal([c(k).fill_null(0)==0 for k in ('qb_spike','qb_kneel','two_point_attempt')]))
        counts=defaultdict(Counter)
        audit=Counter()
        def add(kind,bucket,win):
            a=counts[i,t,kind,bucket]
            a['n']+=1
            a['ok']+=int(bool(win))
            audit[kind]+=1
        for i,t,_,need,kind,scr,hit,sack,air,rec,runner,loc,caught,yds,td,pick,lost,*_ in f.iter_rows():
            t=team(t)
            if t not in (meta[i]['home'],meta[i]['away']) or need is None:continue
            zone=0 if need<=3 else 1 if need<=7 else 2
            safe=not (pick or lost)
            success=safe and (team(td)==t or (yds is not None and yds>=min(5,need)))
            if kind=='pass' or scr:
                add('protection',zone,not (hit or sack))
                add('mobile',zone,scr and success)
                if rec and air is not None:
                    audit['targets']+=1
                    pos=positions.get((i,t,rec))
                    if not pos:audit['missing_receiver']+=1
                    if pos in ('WR','TE'):add('receivers',0 if air<10 else 1 if air<20 else 2,caught and safe)
            elif runner and loc in ('left','middle','right'):
                audit['carries']+=1
                pos=positions.get((i,t,runner))
                if not pos:audit['missing_runner']+=1
                if pos in ('RB','FB','HB'):add('rushing',('left','middle','right').index(loc),success)
        for (i,t,k,z),a in sorted(counts.items()):
            rows.append(dict(game=i,club=t,unit=k,zone=z,n=a['n'],ok=a['ok']))
        coverage.append(dict(season=y,games=len(ids),**{k:audit[k] for k in (*FACTORS,'targets','missing_receiver','carries','missing_runner')}))
    write('events.csv',rows)
    write('coverage.csv',coverage)
    return files

def load():
    data=defaultdict(list)
    for r in read('events.csv'):data[r['game']].append((r['club'],r['unit'],int(r['zone']),int(r['n']),int(r['ok'])))
    return data

def profile(p,side,meta,data):
    t=team(p['game'].split('_')[3 if side=='home' else 2])
    ids=p[side+'_games'].split()
    assert len(set(ids))==16
    cells=defaultdict(lambda:[[0,0] for _ in range(3)])
    for j,i in enumerate(ids):
        m=meta[i]
        assert m['day']<p['cut'] and i[:7]<p['game'][:7] and t in (m['home'],m['away'])
        w=2 if j<8 else 1
        for club,k,z,n,ok in data[i]:
            a=cells[club==t,k][z]
            a[0]+=w*n
            a[1]+=w*ok
    return cells

def cross(x,y):
    nx=sum(n for n,v in x)
    ny=sum(n for n,v in y)
    if not nx or not ny:return None
    ax=sum(v for n,v in x)/nx
    ay=sum(v for n,v in y)/ny
    def rate(n,v,avg):return (v+max(0,24-n)*avg)/max(24,n)
    value=sum(n/nx*rate(m,u,ay)+m/ny*rate(n,v,ax) for (n,v),(m,u) in zip(x,y))/2
    return value,(ax+ay)/2

def forecast(p,prev,meta,data):
    h,a=[profile(p,s,meta,data) for s in ('home','away')]
    base=float(prev['base'])
    old=int(prev['v5'])
    line=float(prev['home_line'])-float(prev['away_line'])
    def pick(x):return sign(base+x) or old
    row=dict(game=p['game'],cut=p['cut'],v5=old,line=pick(line),base=base,continuity=line)
    assert row['line']==int(prev['line']) and sign(base)==old
    gain=flat=0
    for k,w in FACTORS.items():
        u=cross(h[True,k],a[False,k])
        v=cross(a[True,k],h[False,k])
        x,y=(u[0]-v[0],u[1]-v[1]) if u and v else (0.,0.)
        gain+=x*w
        flat+=y*w
        row[k]=pick(w*x)
        row[k+'_edge']=x
        row[k+'_flat']=y
        row[k+'_covered']=int(bool(u and v))
    row.update(v8=pick(line+gain),without_line=pick(gain),flat=pick(line+flat),adjustment=gain,flat_adjustment=flat)
    return row

if __name__=='__main__':
    files=[Path(s) for s in ['../v4/events.csv','../v4/predictions.csv','../v7/predictions.csv']]
    for p in files:assert digest(p) in (p.parent/'hashes.txt').read_text()
    meta=index(files[0])
    prev=index(files[2])
    sources=build(meta)
    data=load()
    rows=[forecast(p,prev[p['game']],meta,data) for p in read(files[1]) if p['game'] in prev]
    assert len(rows)==len(prev)
    write('predictions.csv',rows)
    write('current.csv',[dict(game=r['game'],**{k:r['game'].split('_')[3 if r[k]>0 else 2] for k in ('v5','line','flat','v8')}) for r in rows if r['game'].startswith(ROUND)])
    files+=sources+list(map(Path,['protokol.md','model8.py','events.csv','coverage.csv','predictions.csv','current.csv']))
    Path('hashes.txt').write_text(''.join(f'{digest(f)}  {f}\n' for f in files))
    print(len(rows))
