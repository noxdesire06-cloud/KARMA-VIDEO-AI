"""Create actual contact sheets from independently generated drawings."""
from pathlib import Path
from PIL import Image,ImageOps

def boards(directory,columns=4,rows=3):
    root=Path(directory)
    frames=sorted(p for p in root.glob("frame_*.png") if p.stem[6:].isdigit())
    if not frames:raise ValueError("No generated drawings")
    if not 1<=columns<=8 or not 1<=rows<=8:raise ValueError("Invalid grid")
    outputs=[]
    with Image.open(frames[0]) as im:w,h=im.size
    count=columns*rows
    for start in range(0,len(frames),count):
        page=Image.new("RGB",(columns*w,rows*h),"white")
        for j,path in enumerate(frames[start:start+count]):
            with Image.open(path) as im:
                if im.size!=(w,h):raise ValueError("Inconsistent drawing size")
                page.paste(im.convert("RGB"),((j%columns)*w,(j//columns)*h))
        target=root/("board_%04d.png"%(start//count))
        if target.exists():
            from PIL import ImageChops
            with Image.open(target) as existing:
                if existing.size!=page.size or ImageChops.difference(existing.convert("RGB"),page).getbbox() is not None:
                    raise RuntimeError("Existing board differs from source drawings")
        else:
            import os
            temporary=target.with_suffix(".partial.png")
            with temporary.open("xb") as f:page.save(f,format="PNG")
            os.link(temporary,target)
            temporary.unlink()
        outputs.append(target)
    return outputs
