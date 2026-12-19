import os
from pathlib import Path
ARCHIVE=Path(os.environ['SEVEN_DATA'])
FIXTURES=Path(os.environ['SEVEN_SCHEDULE'])
YEAR,WEEK=map(int,os.environ['SEVEN_ROUND'].split('_'))
ROUND=f'{YEAR}_{WEEK:02}'
from features import *
from itertools import groupby
class Book:
    def __init__(self,family,pairs):
        fam=np.array(family)
        self.pairs=pairs
        if pairs:
            a,b=np.triu_indices(len(fam),1)
            ok=fam[a]!=fam[b]
            self.a,self.b=a[ok],b[ok]
            labels=['+'.join(sorted((x,y))) for x,y in zip(fam[self.a],fam[self.b])]
        else:labels=family
        self.labels,self.groups=np.unique(labels,return_inverse=True)
        self.groups=self.groups.ravel()
        self.offset=np.arange(len(labels),dtype=np.int32)*(256 if pairs else 16)
        n=len(labels)*(256 if pairs else 16)
        self.count=np.zeros(n,dtype=np.int32)
        self.errors=np.zeros(n,dtype=np.int32)
    def keys(self,x):
        if not self.pairs:return self.offset+x
        a,b=x[self.a],x[self.b]
        return self.offset+np.where((a>0)&(b>0),16*a+b,0)
    def update(self,x,error):
        ix=self.keys(x)
        self.count[ix]+=1
        self.errors[ix]+=error
    def score(self,x,prior):
        ix=self.keys(x)
        n=self.count[ix]
        ok=(n>=24)&(ix!=self.offset)
        shift=2*(self.errors[ix]-prior*n)/np.maximum(n,96)
        denom=np.bincount(self.groups,weights=ok.astype(float))
        means=np.bincount(self.groups,weights=shift*ok)/np.maximum(1,denom)
        return prior+means.sum()/max(1,(denom>0).sum()),int(ok.sum()),means

def replay(info,x,family,events):
    pair=Book(family,True)
    single=Book(family,False)
    n=errors=0
    history=[]
    pending=[]
    out=[]
    for cut,block in groupby(sorted(range(len(info)),key=lambda j:info[j]['cut']),lambda j:info[j]['cut']):
        ids=list(block)
        prefix=info[ids[0]]['game'][:7]
        later=[]
        for j,risk in pending:
            r=info[j];i=r['game']
            if i not in events or events[i]['day']>=cut or i[:7]>=prefix:
                later.append((j,risk));continue
            val=float(events[i]['points'])
            if not val:continue
            err=int(val*r['old']<0)
            n+=1;errors+=err
            for book in (pair,single):book.update(x[j],err)
            if risk is not None:history.append(risk)
        pending=later
        threshold=float(np.quantile(history,.75)) if len(history)>=256 else None
        for j in ids:
            r=info[j];i=r['game']
            assert i[:7]==prefix
            risk=None
            if i[:4]>='2016':
                risk,used,means=pair.score(x[j],errors/n)
                solo,_,_=single.score(x[j],errors/n)
                out.append(dict(**r,prior_n=n,prior=errors/n,used=used,score=risk,solo_score=solo,
                    v11=r['old']*(-1 if risk>.5 else 1),single=r['old']*(-1 if solo>.5 else 1),
                    threshold=threshold,alert=int(risk>=threshold) if threshold is not None else '',
                    **{label:val for label,val in zip(pair.labels,means)}))
            pending.append((j,risk))
    return out
if __name__=='__main__':
    info,x,family,paths=prepare()
    np.save('inputs.npy',x)
    write('index.csv',info)
    events=ROOT/'v4/events.csv'
    assert sha(events) in (ROOT/'v4/hashes.txt').read_text()
    out=replay(info,x,family,{r['game']:r for r in read(events)})
    write('predictions.csv',out)
    write('current.csv',[dict(game=r['game'],alert=r['alert'],**{k:r['game'].split('_')[3 if r[k]>0 else 2] for k in ('old','vote','single','v11')}) for r in out if r['game'].startswith(ROUND)])
    paths+=[events,'features.py','model11.py','protokol.md','inputs.npy','index.csv','manifest.csv','predictions.csv','current.csv']
    Path('hashes.txt').write_text(''.join(f'{sha(f)}  {f}\n' for f in paths))
    print(len(out),x.shape,len(Book(family,True).offset))
