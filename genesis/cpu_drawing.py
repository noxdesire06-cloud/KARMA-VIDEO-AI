"""Direct offline CPU drawing adapter; no server or network calls."""
import subprocess
from pathlib import Path

def draw(executable, model, prompt, output, *, width=512, height=512, steps=20, seed=42, reference=None, strength=0.65, disk_weights=False, threads=None):
    executable,model,output=map(Path,(executable,model,output))
    if not executable.is_file() or not model.is_file():
        raise FileNotFoundError("Local executable and model required")
    if output.exists(): raise FileExistsError(output)
    if not prompt.strip() or width%64 or height%64 or min(width,height,steps)<=0:
        raise ValueError("Invalid drawing parameters")
    help_result=subprocess.run([str(executable.resolve()),"--help"],capture_output=True,text=True,timeout=30)
    help_text=help_result.stdout+help_result.stderr
    if "--backend" not in help_text:
        raise RuntimeError("CPU backend selection not verified for this binary")
    output.parent.mkdir(parents=True,exist_ok=True)
    temporary=output.with_name(output.stem+".partial.png")
    if temporary.exists(): raise FileExistsError(temporary)
    cmd=[str(executable.resolve()),"-m",str(model.resolve()),"--backend","cpu","-p",prompt,"-W",str(width),"-H",str(height),"--steps",str(steps),"--seed",str(seed),"-o",str(temporary.resolve())]
    if threads is not None:
        if type(threads) is not int or threads<1:raise ValueError("Invalid CPU thread count")
        if "--threads" not in help_text:raise RuntimeError("CPU thread control unavailable")
        cmd.extend(["--threads",str(threads)])
    if "--negative-prompt" in help_text:
        cmd.extend(["--negative-prompt","inconsistent facial features, malformed hands, extra limbs, duplicate character, blurry linework, text, watermark, distorted anatomy"])
    # Use verified memory-management flags, without changing resolution or steps.
    if "--mmap" in help_text:
        cmd.append("--mmap")
    if "--vae-tiling" in help_text:
        cmd.append("--vae-tiling")
    if "--auto-fit" in help_text:
        cmd.extend(["--auto-fit","off"])
    if disk_weights:
        if "--params-backend" not in help_text:
            raise RuntimeError("Disk parameter backend unavailable")
        cmd.extend(["--params-backend","diffusion=disk,clip=cpu"])
    if reference is not None:
        reference=Path(reference)
        if not reference.is_file(): raise FileNotFoundError(reference)
        if "--init-img" not in help_text or "--strength" not in help_text:
            raise RuntimeError("Reference conditioning unavailable")
        if not 0<strength<=1: raise ValueError("Invalid strength")
        cmd.extend(["--init-img",str(reference.resolve()),"--strength",str(strength)])
    subprocess.run(cmd,check=True)
    from PIL import Image,ImageChops,ImageStat
    with Image.open(temporary) as im:
        im.load()
        rgb=im.convert("RGB")
        if im.size!=(width,height) or max(ImageStat.Stat(rgb).stddev)<5:
            raise RuntimeError("Invalid or flat drawing")
        if reference is not None:
            with Image.open(reference) as ref:
                if ref.size==im.size and ImageChops.difference(ref.convert("RGB"),rgb).getbbox() is None:
                    raise RuntimeError("Reference duplicated, not redrawn")
    import os
    os.link(temporary,output)
    temporary.unlink()
    return output
