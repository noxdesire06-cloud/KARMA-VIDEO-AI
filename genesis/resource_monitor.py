import ctypes, os, time
from pathlib import Path
from cpu_preflight import inspect

def cpu_ticks():
    if os.name=="nt":
        idle,kernel,user=(ctypes.c_ulonglong() for _ in range(3))
        if not ctypes.windll.kernel32.GetSystemTimes(ctypes.byref(idle),ctypes.byref(kernel),ctypes.byref(user)):
            raise OSError("GetSystemTimes failed")
        return idle.value,kernel.value+user.value
    p=Path("/proc/stat")
    if p.exists():
        a=list(map(int,p.read_text().splitlines()[0].split()[1:]))
        return a[3]+a[4],sum(a[:8])
    raise OSError("CPU counters unavailable")

def sample(config,output,interval=.25):
    if not .1<=interval<=5: raise ValueError("Invalid sample interval")
    a,b=cpu_ticks()
    time.sleep(interval)
    c,d=cpu_ticks()
    if d<=b or not 0<=c-a<=d-b: raise OSError("Invalid CPU counters")
    report=inspect(config,output)
    report["cpu_load"]=1-(c-a)/(d-b)
    report["sampled_at"]=time.time()
    return report

def admit(report,ram_required,disk_required,max_cpu_load=.8):
    if min(ram_required,disk_required)<0 or not 0<=max_cpu_load<=1:
        raise ValueError("Invalid resource limits")
    return (report.get("available_ram_bytes") is not None
            and report["available_ram_bytes"]>=ram_required
            and report.get("disk_free_bytes",0)>=disk_required
            and report.get("cpu_load",1)<=max_cpu_load)
