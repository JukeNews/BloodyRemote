"""Actual Windows x64, offline metadata only. No server, shells/apps driven by UI buttons, or network listener can run."""
import argparse,os,json,sys,subprocess,tempfile,re,hashlib
from pathlib import Path
from stage_archive import stage,sha_file
from windows_sdk import native_x64,msvc_environment
from win_observe import run_observed
from pe_probe import X64
p=argparse.ArgumentParser()
p.add_argument('--archive',type=Path,required=True);p.add_argument('--source',type=Path,required=True);p.add_argument('--receipt',type=Path,required=True)
a=p.parse_args();root=Path(__file__).resolve().parent
assert_archive='096ab95093b94792736121437f43f5eed7a240d14030196c126db79dd1f6aa0b'
def require(ok,msg):
 if not ok:raise ValueError(msg)
require(not a.receipt.exists(),'receipt exists')
native_x64()
require(sha_file(a.archive)==assert_archive,'wrong .28 Windows archive')
with tempfile.TemporaryDirectory(prefix='blood-offline-catalog-') as td:
 w=Path(td);pro=w/'src';proof=stage(a.archive,w/'tool','0.0.28')
 subprocess.run([sys.executable,'-B',root/'prepare_catalog.py','--source',a.source.resolve(),'--version','0.0.28','--out',pro],check=True,timeout=25,capture_output=True)
 require(sha_file(pro/'tests.blood')=='747c5df600e6b3d5269f63ada08e5386f15eee398e3d6c0bb851377c35d8ccf7','unexpected independent catalog assertions')
 require(sha_file(pro/'catalog.blood')=='498f73d847d53e4fa78efef2426d1464211761451e2c4765871383bbc99fff9a','unexpected bounded menu source')
 require(len([l for l in (pro/'tests.blood').read_text('utf8').splitlines() if l.strip().startswith('assert ')])==187,'wrong assertion count')
 cmd=w/'tool/bin/blood.exe';env,clang=msvc_environment(w)
 for s in ('home','tmp','app','cache'):(w/s).mkdir()
 env.update(dict(HOME=str(w/'home'),USERPROFILE=str(w/'home'),TEMP=str(w/'tmp'),TMP=str(w/'tmp'),APPDATA=str(w/'app'),LOCALAPPDATA=str(w/'app'),BLOOD_OFFLINE='1',BLOOD_HOME=str(w/'home'),BLOOD_CACHE_DIR=str(w/'cache'),BLOOD_STD_STORE=str(w/'tool/share/blood/std-store'),BLOOD_NO_VERDICT_CACHE='1'))
 def observed(args):
  obs,out,err=run_observed(cmd,args,pro,env,X64,X64,240)
  require(obs['rc']==0 and obs['actual_image_matches'] and obs['architecture']['route']=='windows-x64-native-host','actual compiler process failed')
  return (out+err).decode('utf-8',errors='strict'),obs
 banner,obs=observed(['--version']);require(banner.strip()=='blood 0.0.28 (#905363dd, store vintage #b6a0044a)','wrong actual Windows compiler identity')
 observed(['check']);observed(['--frozen','check'])
 out={}
 for engine in ('vm','native'):
  text,_=observed(['--frozen','test','--engine',engine]);summaries=re.findall(r'executed=(\d+) passed=(\d+) failed=(\d+) skipped=(\d+) refused=(\d+)',text)
  require(summaries==[('1','1','0','0','0')],engine+' did not pass catalog assertions')
  out[engine]=187
 receipt=dict(catalog='inert 12-menu definitions; no connection, no action dispatch',compiler=banner.strip(),compiler_sha256=obs['image']['sha256'],compiler_architecture=obs['architecture']['route'],source_sha256=sha_file(a.source),subset_sha256=sha_file(pro/'catalog.blood'),assertions_sha256=sha_file(pro/'tests.blood'),assertions=out,application_validated=False,program_launched=False)
 with a.receipt.open('x',encoding='utf-8') as f:json.dump(receipt,f,indent=2)
 print(json.dumps(receipt))
