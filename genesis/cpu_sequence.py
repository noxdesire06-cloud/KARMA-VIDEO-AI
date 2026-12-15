"""Sequential drawing production. Technical output only, not artistic certification."""
import json, hashlib, subprocess
from pathlib import Path
from cpu_drawing import draw

def produce(plan,root,exe,model,ffmpeg,reference=None):
    root=Path(root); root.mkdir(parents=True,exist_ok=True)
    fps=plan.get("fps",24)
    if fps not in (24,30): raise ValueError("Invalid fps")
    frames=plan["frames"]
    if len(frames)<2 or any(not isinstance(p,str) or not p.strip() for p in frames): raise ValueError("Explicit drawing prompts required")
    if len(set(frames))!=len(frames): raise ValueError("Duplicate drawing prompts")
    manifest={"plan":plan,"model_sha256":digest(model),"reference_sha256":digest(reference) if reference else None}
    marker=root/"request.json"
    if marker.exists():
        if json.loads(marker.read_text(encoding="utf-8"))!=manifest: raise ValueError("Different request")
    else:
        with marker.open("x",encoding="utf-8") as f:json.dump(manifest,f,ensure_ascii=False)
    seen=set()
    for i,prompt in enumerate(frames):
        out=root/("frame_%06d.png"%i)
        if not out.exists():
            draw(exe,model,prompt,out,reference=reference,seed=42)
        from PIL import Image
        with Image.open(out) as im:
            im.load()
            h=hashlib.sha256(im.convert("RGB").tobytes()).hexdigest()
        if h in seen: raise RuntimeError("Repeated drawing")
        seen.add(h)
    video=root/"animation.mp4"
    subprocess.run([str(Path(ffmpeg).resolve()),"-n","-framerate",str(fps),"-i",str(root/"frame_%06d.png"),"-frames:v",str(len(frames)),"-c:v","libx264","-pix_fmt","yuv420p",str(video)],check=True)
    return {"status":"technical_preview_only","frames":len(frames),"video":str(video)}

def digest(path):
    h=hashlib.sha256()
    with open(path,"rb") as f:
        for chunk in iter(lambda:f.read(1048576),b""):h.update(chunk)
    return h.hexdigest()
