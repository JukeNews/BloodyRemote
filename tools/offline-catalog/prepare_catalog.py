"""Prepare only the inert menu-catalog constructor from exact public source.
No networking, input dispatch, C/FFI bindings, sockets, file browsing, or remote process.
"""
import argparse, hashlib, json, re
from pathlib import Path
HERE=Path(__file__).resolve().parent
SRC_BLOB="5c181a0b7560e23f9d48a551988931873533a8a0"
def select(raw):
 if hashlib.sha1(b'blob '+str(len(raw)).encode()+b'\0'+raw).hexdigest()!=SRC_BLOB:raise ValueError('wrong public remotes.blood Git blob')
 t=raw.decode('utf-8');pre=t.split('pub fn lookup_combo_key',1)[0].rstrip()
 pos=pre.index('@derive(std.Json)\npub struct RemotesResp')
 ui=pre[:pos]+pre[pre.index('priv fn b('):]+'\n'
 if any(s in ui for s in ('Win32Input','dispatch_remote_action','lookup_combo_key','extern ','std.sys.Net','run_combo','std.sys.Process')):raise ValueError('non-UI code in fixture')
 return ui
def main():
 p=argparse.ArgumentParser();p.add_argument('--source',type=Path,required=True);p.add_argument('--out',type=Path,required=True);p.add_argument('--version',choices=('0.0.26','0.0.28'),required=True);a=p.parse_args()
 ui=select(a.source.read_bytes());a.out.mkdir(exist_ok=False,parents=True)
 ptext='Package {\n name: "pc_remote"\n toolchain: "'+a.version+'"\n version: "0.1.0"\n entry: "pc_remote.main"\n}\n'
 files={'catalog.blood':ui,'package.blood':ptext,'tests.blood':(HERE/'fixture-tests.blood').read_text(encoding='utf-8'),'main.blood':'namespace pc_remote\n\npub fn main() needs { std.sys.Stdio } fails { std.sys.IoError } {\n    std.sys.Stdio.write_out("Offline catalog metadata only.\\n")?\n}\n'}
 for n,v in files.items():(a.out/n).write_bytes(v.encode())
 print(json.dumps({'files':sorted(files),'blood':a.version,'source_sha256':hashlib.sha256(a.source.read_bytes()).hexdigest(),'selected_sha256':hashlib.sha256(ui.encode()).hexdigest()}))
if __name__=='__main__':main()
