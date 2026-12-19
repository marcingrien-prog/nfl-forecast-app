import os
from pathlib import Path
ARCHIVE=Path(os.environ['SEVEN_DATA'])
FIXTURES=Path(os.environ['SEVEN_SCHEDULE'])
YEAR,WEEK=map(int,os.environ['SEVEN_ROUND'].split('_'))
ROUND=f'{YEAR}_{WEEK:02}'
from pathlib import Path
import csv,hashlib,math
from collections import defaultdict
import numpy as np
def read(p):
    with open(p,encoding='utf-8-sig',newline='') as f:return list(csv.DictReader(f))
def write(path,rows):
    with open(path,'w',encoding='utf8',newline='') as f:
        out=csv.DictWriter(f,fieldnames=rows[0])
        out.writeheader()
        out.writerows(rows)
def sha(f):return hashlib.sha256(Path(f).read_bytes()).hexdigest()
def sign(v):return (v>0)-(v<0)
ROOT=Path('..')
SOURCES={'1':'predictions','2':'v2/predictions','3':'v3/predictions','3.venue':'v3/venue','4':'v4/predictions','4.rest':'v4/p41','4.long24':'v4/long24_predictions','4.long32':'v4/long32_predictions','DNA':'v4/dna/predictions','X':'v4/errors/splot_x/predictions','X.dir':'v4/errors/splot_x/x1','X.qb':'v4/errors/qb','X.pair':'v4/errors/pairs','X.frag':'v4/errors/fragile/flags','X.schedule':'v4/errors/schedule/schedule','5':'v5/predictions','6':'v6/predictions','6.adapt':'v6/p61','7':'v7/predictions','8':'v8/predictions','9':'v9/predictions','10':'v10/signals'}
SKIP=set('game game_id before cut home_games away_games fav opp pick club side home_club away_club a_team h_team home_last away_last home_main away_main home_listed away_listed home_dt away_dt'.split())
CATS={'location','confidence','split','dissent','reason','kind','path','pair','status','if_win','if_loss'}
def prepare():
    tables={}
    paths=[]
    for src,file in SOURCES.items():
        path=ROOT/(file+'.csv')
        paths.append(path)
        table={}
        for r in read(path):
            i=r.get('game',r.get('game_id'))
            if i[:4]<'2013':continue
            if src=='10':
                table.setdefault(i,{}).update({r['side']+'_'+k:v for k,v in r.items() if k not in SKIP})
            else:
                assert i not in table
                table[i]=r
        tables[src]=table
    ids=sorted(tables['5'])
    assert ids and ids[-1][:7]==ROUND
    old=np.array([int(tables['5'][i]['v5']) for i in ids])
    warm=np.array([i[:4]<'2016' for i in ids])
    vectors=[];family=[];manifest=[];seen={};prior_vectors={}
    for src,tab in tables.items():
        group=src.split('.')[0]
        if group!='X':assert set(tab)==set(ids),src
        for k in next(iter(tab.values())):
            if k in SKIP:continue
            name=src+'.'+k
            side=None
            for prefix,other in [('home_','away_'),('away_','home_'),('h_','a_'),('a_','h_')]:
                if k.startswith(prefix) and other+k[len(prefix):] in next(iter(tab.values())):
                    side=(prefix,other,k[len(prefix):])
                    break
            cat=(side[2] if side else k) in CATS
            raw=[]
            for i,v in zip(ids,old):
                field=side[1]+side[2] if side and v<0 else k
                r=tab.get(i,{})
                val=r.get(field,'')
                if src=='7' and '_listed_' in field and not r[field.split('_')[0]+'_listed']:val=''
                if not val:raw.append(None);continue
                if cat:raw.append(val);continue
                x=float(val)
                assert math.isfinite(x)
                orient=not side and group!='X' and not k.endswith(('_n','_covered')) and not k.startswith('w_') and k not in ('support','n','division','changed')
                if src=='X.qb' and k=='favorite':orient=True
                raw.append(x*int(v) if orient else x)
            if cat:
                # Fixed labels assigned on first use, new labels never borrow a previous label's history.
                map_={}
                vec=np.array([0 if x is None else map_.setdefault(x,len(map_)+1) for x in raw],dtype=np.int32)
                threshold='category'
            else:
                values=np.array([np.nan if x is None else x for x in raw])
                sizes=np.abs(values[warm & np.isfinite(values) & (values!=0)])
                threshold=float(sizes.mean()) if len(sizes) else 1.
                vec=np.where(np.isnan(values),0,np.where(values==0,1,2+(values<0)*2+(np.abs(values)>threshold))).astype(np.int32)
            assert vec.max()<16,name
            key=tuple(x for x,b in zip(raw,warm) if b)
            dup=seen.get(key,'') if len(set(key))>1 else ''
            if dup and name in ('7.dated','10.home_qb_change','10.away_qb_change'):
                vec=np.where(vec==prior_vectors[dup],0,vec)
                dup=''
                name+='.difference'
            prior_vectors[name]=vec
            if not dup:
                seen[key]=name
                vectors.append(vec);family.append(group)
            manifest.append(dict(field=name,group=group,threshold=threshold,duplicate=dup,available=int((vec>0).sum())))
    # Venue side of the favourite is itself a pregame input.
    vectors.append((old+2).astype(np.int32));family.append('3')
    manifest.append(dict(field='3.favorite_home',group='3',threshold='category',duplicate='',available=len(ids)))
    write('manifest.csv',manifest)
    info=[]
    for i,b in zip(ids,old):
        choices=[sign(float(tables[str(j)][i][k])) for j,k in enumerate(['splot','v2','v3','v4','v5','v6','v7','v8','v9'],1)]
        cut=tables['4'][i]['cut']
        for src in ('1','6','7','8','9','10'):
            if src=='10':continue
            assert tables[src][i].get('cut',tables[src][i].get('before'))==cut
        info.append(dict(game=i,cut=cut,old=int(b),vote=sign(sum(choices)) or int(b)))
    print(len(manifest),len(vectors),len(set(family)),flush=True)
    return info,np.array(vectors).T.copy(),family,paths
if __name__=='__main__':prepare()
