import os
from pathlib import Path
ARCHIVE=Path(os.environ['SEVEN_DATA'])
FIXTURES=Path(os.environ['SEVEN_SCHEDULE'])
YEAR,WEEK=map(int,os.environ['SEVEN_ROUND'].split('_'))
ROUND=f'{YEAR}_{WEEK:02}'
from pathlib import Path
import sys
sys.path.append(str(Path('../v11').resolve()))
from features import read,write,sha,np
from itertools import groupby
KEYS=['s12','k2','s11','weak','k3','k4','k5','k6']
def index(path):return {r['game']:r for r in read(path)}
def weights(sim):
    w=np.zeros((7,sim.shape[1]))
    w[0]=1
    for j,row in enumerate(sim):
        for k in range(min(j+1,6),0,-1):
            w[k]+=w[k-1]*row
    return w
def similarity(now,prior,groups):
    sims=[]
    for group in groups:
        cols=group[now[group]!=0]
        if len(cols)==0:
            sims.append(np.zeros(prior.shape[1]));continue
        x=prior[cols,:]
        agree=x==now[cols,None]
        available=x!=0
        freq=agree.sum(axis=1)/np.maximum(1,available.sum(axis=1))
        sims.append(np.maximum(0,(agree.sum(axis=0)-(freq[:,None]*available).sum(axis=0))/len(cols)))
    return np.array(sims)
def combine(sims,errors):
    w=weights(sims)[2:]
    total=w.sum(axis=1)
    squares=(w*w).sum(axis=1)
    eff=total**2/np.where(squares>0,squares,1)
    prior=errors.mean()
    obs=(w*errors).sum(axis=1)/np.where(total>0,total,1)
    scores=prior+(obs-prior)*np.minimum(1,eff/64)
    return scores,eff
def quota(n):return (n+2)//4
def rank(rows,k):
    return {r['game']:i for i,r in enumerate(sorted(rows,key=lambda r:(-float(r[k]),r['game'])),1)}
def inputs():
    files=[Path('../v11')/f for f in ('inputs.npy','index.csv','manifest.csv','predictions.csv')]+[Path('../v4/events.csv'),Path('../v7/predictions.csv')]
    for f in files:assert sha(f) in (f.parent/'hashes.txt').read_text()
    table=read(files[1])
    fam=np.array([r['group'] for r in read(files[2]) if not r['duplicate']])
    x=np.load(files[0])
    groups=[np.where(fam==k)[0] for k in sorted(set(fam))]
    assert x.shape==(len(table),len(fam))
    return (table,x,groups,index(files[3]),index(files[4]),index(files[5])),files
def replay(table,x,groups,eleven,events,base,only=None):
    out=[]
    for cut,block in groupby(sorted(range(len(table)),key=lambda j:table[j]['cut']),lambda j:table[j]['cut']):
        ids=list(block)
        prefix=table[ids[0]]['game'][:7]
        if prefix[:4]<'2016' or (only and prefix not in only):continue
        past=[j for j,r in enumerate(table) if r['game'][:7]<prefix and r['game'] in events and events[r['game']]['day']<cut and float(events[r['game']]['points'])]
        errors=np.array([float(int(table[j]['old'])*float(events[table[j]['game']]['points'])<0) for j in past])
        prior=x[past].T.copy()
        week=[]
        for j in ids:
            r=table[j]
            i=r['game']
            assert i[:7]==prefix and int(eleven[i]['prior_n'])==len(past)
            sims=similarity(x[j],prior,groups)
            scores,eff=combine(sims,errors)
            risk=float(scores[1:].mean())
            p=dict(game=i,cut=cut,old=int(r['old']),n=len(past),s12=risk,s11=float(eleven[i]['score']),weak=-abs(float(base[i]['base'])),v12=int(r['old'])*(-1 if risk>.5 else 1))
            for k in range(2,7):
                p['k'+str(k)]=scores[k-2]
                p['effective'+str(k)]=eff[k-2]
            week.append(p)
        for k in KEYS:
            ranks=rank(week,k)
            for p in week:p['rank_'+k]=ranks[p['game']]
        for p in week:p['alert']=int(p['rank_s12']<=quota(len(week)))
        out.extend(week)
    return out
if __name__=='__main__':
    args,files=inputs()
    rows=replay(*args)
    write('predictions.csv',rows)
    write('current.csv',[dict(game=r['game'],favorite=r['game'].split('_')[3 if r['old']==1 else 2],rank=r['rank_s12'],alert=r['alert'],pick=r['game'].split('_')[3 if r['v12']==1 else 2]) for r in sorted(rows,key=lambda p:p['rank_s12']) if r['game'].startswith(ROUND)])
    files+=['model12.py','protokol.md','predictions.csv','current.csv']
    Path('hashes.txt').write_text(''.join(f'{sha(f)}  {f}\n' for f in files))
    print(len(rows))

