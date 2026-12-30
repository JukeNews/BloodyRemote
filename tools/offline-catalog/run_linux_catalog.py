"""Strict Linux VM/native comparison for the inert menu catalog only."""
import argparse,hashlib,json,os,platform,re,shutil,subprocess,sys,tarfile,tempfile
from pathlib import Path,PurePosixPath
def need(x,m):
 if not x:raise ValueError(m)
def sha(p):
 with p.open('rb') as f:return hashlib.file_digest(f,'sha256').hexdigest()
def run(args,cwd,env):
 p=subprocess.run(args,cwd=cwd,env=env,capture_output=True,timeout=360)
 if p.returncode:raise ValueError('isolated expected-success command refused (exit %d)'%p.returncode)
 return (p.stdout+p.stderr).decode('utf-8','strict')
PINS={'0.0.26':(144212448,'48d8559540831112ae35d5699db990eec5176566eee8e3ac29505fd34e62c1e6','f6f1c44da629d35f7fc79dfb3fe16bbc4ed8aaeaba0877659229b579e2413f40','blood 0.0.26 (#9278c48e, store vintage #33f2e756)'),'0.0.28':(149681457,'6722f48ec0407017595c0539682077132385607710f1657e3766884a6483365b','988ce52183d0709b86602a9cc49d8a83282b25a636c196c384806868568cba10','blood 0.0.28 (#de7e0ab5, store vintage #b6a0044a)')}
p=argparse.ArgumentParser();p.add_argument('--version',choices=PINS,required=True);p.add_argument('--archive',type=Path,required=True);p.add_argument('--source',type=Path,required=True);p.add_argument('--receipt',type=Path,required=True);p.add_argument('--only-vm',action='store_true');a=p.parse_args()
need(platform.system()=='Linux' and platform.machine()=='x86_64' and not a.receipt.exists(),'wrong host or existing output')
n,outer,inner,banner=PINS[a.version];need(a.archive.stat().st_size==n and sha(a.archive)==outer,'wrong archive')
with tempfile.TemporaryDirectory(prefix='blood-offline-menu-') as td:
 w=Path(td);tool=w/'tool';src=w/'src';tool.mkdir()
 with tarfile.open(a.archive,'r:gz') as t:
  seen=set();total=0
  for m in t.getmembers():
   pp=PurePosixPath(m.name);key=pp.as_posix()
   need(pp.parts and not pp.is_absolute() and '..' not in pp.parts and '\\' not in m.name and key not in seen and (m.isfile() or m.isdir()),'nonordinary archive member');seen.add(key);total+=m.size
   need(len(seen)<4096 and total<1024**3,'archive size limits')
  t.extractall(tool,filter='data')
 compiler=tool/'blood';need(sha(compiler)==inner,'wrong compiler identity')
 for sub in ('home','tmp','cache'):(w/sub).mkdir()
 env={'PATH':os.defpath,'HOME':str(w/'home'),'TMPDIR':str(w/'tmp'),'BLOOD_STD_STORE':str(tool/'std-store'),'BLOOD_CACHE_DIR':str(w/'cache'),'BLOOD_OFFLINE':'1','BLOOD_NO_VERDICT_CACHE':'1'}
 native=not a.only_vm
 if native:
  cc=shutil.which('clang',path=os.defpath);need(cc and re.search(r'clang version (?:1[6-9]|[2-9][0-9])\.',run([cc,'--version'],w,env)), 'native job needs Clang 16+');env['BLOOD_CC']=cc
 need(run([compiler,'--version'],w,env).strip()==banner,'wrong actual compiler banner')
 run([sys.executable,'-B',Path(__file__).with_name('prepare_catalog.py'),'--source',a.source.resolve(),'--out',src,'--version',a.version],w,env)
 need(sha(src/'catalog.blood')=='498f73d847d53e4fa78efef2426d1464211761451e2c4765871383bbc99fff9a','wrong subset');need(sha(src/'tests.blood')=='747c5df600e6b3d5269f63ada08e5386f15eee398e3d6c0bb851377c35d8ccf7','wrong independent assertions')
 run([compiler,'check'],src,env);run([compiler,'--frozen','check'],src,env);counts={}
 for engine in (('vm','native') if native else ('vm',)):
  x=run([compiler,'--frozen','test','--engine',engine],src,env)
  need(re.findall(r'executed=(\d+) passed=(\d+) failed=(\d+) skipped=(\d+) refused=(\d+)',x)==[('1','1','0','0','0')],engine+' suite incomplete');counts[engine]=187
 info=dict(compiler=banner,compiler_sha256=inner,archive_sha256=outer,source_sha256=sha(a.source),selected_sha256=sha(src/'catalog.blood'),assertions=counts,application_launched=False)
 with a.receipt.open('x',encoding='utf8') as f:json.dump(info,f,indent=2)
 print(json.dumps(info))
