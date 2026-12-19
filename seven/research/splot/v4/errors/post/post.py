import os
from pathlib import Path
ARCHIVE=Path(os.environ['SEVEN_DATA'])
FIXTURES=Path(os.environ['SEVEN_SCHEDULE'])
YEAR,WEEK=map(int,os.environ['SEVEN_ROUND'].split('_'))
ROUND=f'{YEAR}_{WEEK:02}'
"""Retrospective only. Run with Python and Polars from any directory."""
from pathlib import Path
import csv
import polars as pl

OUT = Path(__file__).resolve().parent
V4 = OUT.parents[1]
DATA = ARCHIVE

def read(path):
    with path.open(encoding="utf-8-sig") as f:
        return list(csv.DictReader(f))

def team(t):
    return {"OAK":"LV", "STL":"LA", "SD":"LAC"}.get(t,t)

def actions(year):
    fields = "game_id posteam down play_type interception fumble_lost sack yards_gained qtr two_point_attempt".split()
    pbp = pl.read_parquet(DATA / f"archive/pbp/play_by_play_{year}.parquet", columns=fields)
    c = pl.col
    valid = (c("play_type").is_in(["run","pass"]) & c("down").is_not_null()
             & (c("two_point_attempt").fill_null(0)==0))
    metrics = {
        "lost": (c("interception")==1) | (c("fumble_lost")==1),
        "long": c("yards_gained")>=20,
        "sacked": c("sack")==1,
    }
    stats = pbp.filter(valid).group_by("game_id","posteam").agg([
        (flag & (c("qtr")<=q)).sum().alias(key+suffix)
        for key,flag in metrics.items() for q,suffix in [(2,"_half"),(4,"")]
    ])
    return {(r.pop("game_id"),team(r.pop("posteam"))):r for r in stats.iter_rows(named=True)}

games = {g["game_id"]:g for g in read(FIXTURES)}
rows = []
for year in range(2005,YEAR+1):
    stats = actions(year)
    for p in read(V4 / "predictions.csv"):
        i = p["game"]
        if int(i[:4])!=year or i.startswith(ROUND): continue
        votes = sum(float(p[k])>0 for k in ("v1","points","allplays","passes"))
        assert (votes in (0,4)) == (p["confidence"]=="high")
        if votes not in (0,4): continue
        g = games[i]
        assert g["game_type"]=="REG"
        diff = (int(g["home_score"])-int(g["away_score"]))*(1 if votes else -1)
        if not diff: continue
        a,b = g["home_team"],g["away_team"]
        if not votes: a,b = b,a
        own,opp = stats[i,team(a)],stats[i,team(b)]
        row = dict(game=i,chosen=a,opponent=b,result="hit" if diff>0 else "miss",
                   margin=diff,close=int(abs(diff)<=8),ot=int(g["overtime"]))
        for key in own:
            row["own_"+key] = own[key]
            row["opp_"+key] = opp[key]
            row["worse_"+key] = int(own[key]<opp[key] if key.startswith("long") else own[key]>opp[key])
        row["both"] = row["worse_long"] * row["worse_lost"]
        row["neither"] = int(not (row["worse_long"] or row["worse_lost"]))
        rows.append(row)

assert len(rows)==len(set(r["game"] for r in rows))
df = pl.DataFrame(rows)
df.write_csv(OUT / "games.csv")
