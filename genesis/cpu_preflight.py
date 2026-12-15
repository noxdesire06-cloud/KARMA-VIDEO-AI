"""Local hardware preflight; never lowers drawing quality."""
import ctypes,platform,shutil,os
from pathlib import Path

def inspect(config,output):
    result={"platform":platform.platform(),"architecture":platform.machine(),"logical_cpus":os.cpu_count(),"disk_free_bytes":shutil.disk_usage(output).free,"missing":[]}
    for key in ("llama","language_model","diffusion","image_model","ffmpeg","piper","voice"):
        if not config.get(key) or not Path(config[key]).is_file():result["missing"].append(key)
    if os.name=="nt":
        class Memory(ctypes.Structure):
            _fields_=[("length",ctypes.c_ulong),("load",ctypes.c_ulong)]+[(k,ctypes.c_ulonglong) for k in ("total","available","page_total","page_available","virtual_total","virtual_available","extended")]
        m=Memory();m.length=ctypes.sizeof(m)
        if ctypes.windll.kernel32.GlobalMemoryStatusEx(ctypes.byref(m)):
            result.update(total_ram_bytes=m.total,available_ram_bytes=m.available)
    elif Path("/proc/meminfo").exists():
        values={l.split(":")[0]:int(l.split()[1])*1024 for l in Path("/proc/meminfo").read_text().splitlines() if l.startswith(("MemTotal:","MemAvailable:"))}
        result.update(total_ram_bytes=values.get("MemTotal"),available_ram_bytes=values.get("MemAvailable"))
    result["status"]="blocked_missing_files" if result["missing"] else "preflight_only"
    result["cpu_threads_requested"]=config.get("cpu_threads")
    threads=config.get("cpu_threads")
    if threads is not None and (type(threads) is not int or not 1<=threads<=(os.cpu_count() or 1)):
        result["status"]="blocked_invalid_thread_budget"
    # Empirical Linux probe, not a Windows guarantee or a model-specific prediction.
    result["reference_probe_peak_bytes"]=4322736*1024
    available=result.get("available_ram_bytes")
    result["memory_warning"]=available is not None and available<result["reference_probe_peak_bytes"]
    if result["memory_warning"]:
        result["memory_warning_message"]="Available physical RAM is below the measured Q5 probe peak. Paging, severe slowdown or failure possible; no automatic quality reduction."
    result["windows_81_runtime_verified"]=False
    result["quality_downgrade"]=False
    result["hardware_acceptance"]="requires_real_render"
    return result
