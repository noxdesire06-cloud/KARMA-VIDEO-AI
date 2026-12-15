"""Sequential drawing production. Technical output only, not artistic certification."""
import json, hashlib, subprocess
from pathlib import Path
from cpu_drawing import draw

def produce(plan,root,exe,model,ffmpeg,reference=None, *, threads=None):
    root=Path(root); root.mkdir(parents=True,exist_ok=True)
    fps=plan.get("fps",24)
    if fps not in (24,30): raise ValueError("Invalid fps")
    frames=plan["frames"]
    if len(frames)<2 or any(not isinstance(p,str) or not p.strip() for p in frames): raise ValueError("Explicit drawing prompts required")
    if len(set(frames))!=len(frames): raise ValueError("Duplicate drawing prompts")
    manifest={"plan":plan,"model_sha256":digest(model),"reference_sha256":digest(reference) if reference else None}
    if threads is not None:manifest["threads"]=threads
    marker=root/"request.json"
    if marker.exists():
        if json.loads(marker.read_text(encoding="utf-8"))!=manifest: raise ValueError("Different request")
    else:
        with marker.open("x",encoding="utf-8") as f:json.dump(manifest,f,ensure_ascii=False)
    seen=set()
    import time
    from PIL import Image,ImageStat
    timings=[]
    checkpoint=root/"progress.json"
    previous=json.loads(checkpoint.read_text(encoding="utf-8")) if checkpoint.exists() else []
    if not isinstance(previous,list) or len(previous)>len(frames):raise RuntimeError('Invalid checkpoint')
    for i,record in enumerate(previous):
        if record.get('frame')!=i or not (root/('frame_%06d.png'%i)).is_file():
            raise RuntimeError('Previously verified drawing missing; restore before resuming')
    for i,prompt in enumerate(frames):
        out=root/("frame_%06d.png"%i)
        started=time.monotonic()
        reused=out.exists()
        if not reused:
            anchor=reference if i==0 else root/("frame_%06d.png"%(i-1))
            draw(exe,model,prompt,out,reference=anchor,seed=42,threads=threads)
        from PIL import Image
        with Image.open(out) as im:
            im.load()
            rgb=im.convert("RGB")
            if rgb.size!=(512,512) or max(ImageStat.Stat(rgb).stddev)<5:raise RuntimeError("Invalid cached drawing")
            h=hashlib.sha256(rgb.tobytes()).hexdigest()
        if i<len(previous) and (not reused or previous[i]["pixel_sha256"]!=h):
            raise RuntimeError("Previously verified drawing changed or missing")
        if h in seen: raise RuntimeError("Repeated drawing")
        seen.add(h)
        timings.append({"frame":i,"seconds":time.monotonic()-started,"reused":reused,"pixel_sha256":h})
        progress=root/"progress.tmp"
        progress.write_text(json.dumps(timings+previous[len(timings):],indent=2),encoding="utf-8")
        progress.replace(root/"progress.json")
    video=root/"animation.mp4"
    seal=root/"video_seal.json"
    expected={"frames":[item["pixel_sha256"] for item in timings],"fps":fps}
    if video.exists():
        if not seal.exists():raise RuntimeError("Unsealed existing video; preserve for inspection")
        record=json.loads(seal.read_text(encoding="utf-8"))
        if record!={"input":expected,"sha256":digest(video)}:raise RuntimeError("Existing video integrity mismatch")
    else:
        import os
        partial=root/"animation.partial.mp4"
        subprocess.run([str(Path(ffmpeg).resolve()),"-n","-framerate",str(fps),"-i",str(root/"frame_%06d.png"),"-frames:v",str(len(frames)),"-c:v","libx264","-pix_fmt","yuv420p",str(partial)],check=True)
        os.link(partial,video)
        partial.unlink()
        with seal.open("x",encoding="utf-8") as f:json.dump({"input":expected,"sha256":digest(video)},f)
    return {"status":"technical_preview_only","frames":len(frames),"video":str(video)}

def digest(path):
    h=hashlib.sha256()
    with open(path,"rb") as f:
        for chunk in iter(lambda:f.read(1048576),b""):h.update(chunk)
    return h.hexdigest()
