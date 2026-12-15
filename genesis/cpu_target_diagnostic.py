"""Run from the assembled package on the target PC; no downloads or system changes."""
import json, subprocess, platform, sys
from pathlib import Path
from cpu_preflight import inspect

def main():
    root=Path(__file__).resolve().parent
    config=json.loads((root/"local_config.json").read_text(encoding="utf-8-sig"))
    config={k:str(root/v) if isinstance(v,str) else v for k,v in config.items()}
    report=inspect(config,root)
    report["python"]=sys.version
    report["native_checks"]={}
    for key in ("llama","diffusion","ffmpeg","piper"):
        try:
            p=subprocess.run([config[key],"-version" if key=="ffmpeg" else "--help"],capture_output=True,timeout=30)
            report["native_checks"][key]={"returncode":p.returncode,"output":(p.stdout+p.stderr).decode("utf-8","replace")[:2000]}
        except Exception as exc:
            report["native_checks"][key]={"error":str(exc)}
    report["scope"]="Startup checks only; no artistic or memory acceptance"
    from datetime import datetime
    path=root/("DIAGNOSTIC_"+datetime.now().strftime("%Y%m%d_%H%M%S_%f")+".json")
    with path.open("x",encoding="utf-8") as f:json.dump(report,f,ensure_ascii=False,indent=2)
    print(path)
if __name__=="__main__":main()
