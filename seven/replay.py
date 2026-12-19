from pathlib import Path
import os,subprocess,sys
D=Path(__file__).resolve().parent
S=D/'research/splot'
def replay(data,fixtures,season,week,start=0):
 env=dict(os.environ,SEVEN_DATA=str(data.resolve()),SEVEN_SCHEDULE=str(fixtures.resolve()),SEVEN_ROUND=f'{season}_{week:02}',PYTHONHASHSEED='0',PYTHONUTF8='1',POLARS_MAX_THREADS='3',OPENBLAS_NUM_THREADS='1')
 for n,job in enumerate((D/'jobs.txt').read_text().splitlines()):
  if n<start:continue
  p=S/job
  print(n,job,flush=True)
  subprocess.run([sys.executable,'-B',p.name],cwd=p.parent,env=env,check=True)
if __name__=='__main__':replay(Path(sys.argv[1]),Path(sys.argv[2]),int(sys.argv[3]),int(sys.argv[4]),int(sys.argv[5]) if len(sys.argv)>5 else 0)

