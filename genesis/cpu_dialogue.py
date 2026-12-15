"""Offline dialogue synthesis and audio mux; no claim of phonetic lip sync."""
import subprocess,wave
from pathlib import Path

def dialogue(lines,root,piper,voice,ffmpeg,video,fps,frame_count):
    root=Path(root)
    if fps not in (24,30) or frame_count<1:raise ValueError("Invalid timeline")
    for p in (piper,voice,ffmpeg,video):
        if not Path(p).is_file():raise FileNotFoundError(p)
    tracks=[];last_end=0
    for i,line in enumerate(lines):
        start=line["start_frame"];text=line["text"]
        if not isinstance(start,int) or start<0 or start>=frame_count or not text.strip():raise ValueError("Invalid dialogue")
        target=root/("dialogue_%04d.wav"%i)
        if target.exists():raise FileExistsError(target)
        subprocess.run([str(Path(piper).resolve()),"--model",str(Path(voice).resolve()),"--output_file",str(target.resolve())],input=text.encode("utf-8"),check=True)
        with wave.open(str(target),"rb") as w:
            duration=w.getnframes()/w.getframerate()
        end=start/fps+duration
        if start/fps<last_end or end>frame_count/fps:raise ValueError("Dialogue exceeds allocated timeline or overlaps")
        last_end=end;tracks.append((target,start))
    if not tracks:raise ValueError("No dialogue")
    cmd=[str(Path(ffmpeg).resolve()),"-n","-i",str(video)]
    filters=[]
    for i,(path,start) in enumerate(tracks,1):
        cmd.extend(["-i",str(path)])
        filters.append(f"[{i}:a]adelay={round(start*1000/fps)}:all=1[a{i}]")
    filters.append("".join(f"[a{i}]" for i in range(1,len(tracks)+1))+f"amix=inputs={len(tracks)}:normalize=0,apad[audio]")
    output=root/"animation_dialogue.mp4"
    cmd.extend(["-filter_complex",";".join(filters),"-map","0:v:0","-map","[audio]","-c:v","copy","-c:a","aac","-shortest",str(output)])
    subprocess.run(cmd,check=True)
    return {"video":str(output),"lip_sync":"not_validated","dialogues":len(tracks)}
