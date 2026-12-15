"""Offline dialogue synthesis and audio mux; no claim of phonetic lip sync."""
import subprocess,wave,json,os
from cpu_sequence import digest
from pathlib import Path

def prepare_dialogue(lines,root,piper,voice,fps,frame_count):
    root=Path(root)
    if fps not in (24,30) or frame_count<1:raise ValueError("Invalid timeline")
    for p in (piper,voice):
        if not Path(p).is_file():raise FileNotFoundError(p)
    tracks=[];last_end=0
    for i,line in enumerate(lines):
        start=line["start_frame"];text=line["text"]
        if not isinstance(start,int) or start<0 or start>=frame_count or not text.strip():raise ValueError("Invalid dialogue")
        target=root/("dialogue_%04d.wav"%i)
        seal=target.with_suffix(".json")
        request={"text":text,"voice":digest(voice),"start":start}
        if target.exists():
            if not seal.exists() or json.loads(seal.read_text(encoding="utf-8"))!={"request":request,"sha256":digest(target)}:
                raise RuntimeError("Unverified existing dialogue")
        else:
            partial=target.with_suffix(".partial.wav")
            if partial.exists():raise FileExistsError(partial)
            subprocess.run([str(Path(piper).resolve()),"--model",str(Path(voice).resolve()),"--output_file",str(partial.resolve())],input=text.encode("utf-8"),check=True)
            with wave.open(str(partial),"rb") as w:
                if w.getnframes()==0:raise RuntimeError("Empty dialogue")
            os.link(partial,target)
            partial.unlink()
            with seal.open("x",encoding="utf-8") as f:json.dump({"request":request,"sha256":digest(target)},f)
        with wave.open(str(target),"rb") as w:
            duration=w.getnframes()/w.getframerate()
        end=start/fps+duration
        if start/fps<last_end or end>frame_count/fps:raise ValueError("Dialogue exceeds allocated timeline or overlaps")
        last_end=end;tracks.append((target,start))
    if not tracks:raise ValueError("No dialogue")
    return tracks

def dialogue(lines,root,piper,voice,ffmpeg,video,fps,frame_count):
    root=Path(root)
    for p in (ffmpeg,video):
        if not Path(p).is_file():raise FileNotFoundError(p)
    tracks=prepare_dialogue(lines,root,piper,voice,fps,frame_count)
    cmd=[str(Path(ffmpeg).resolve()),"-n","-i",str(video)]
    filters=[]
    for i,(path,start) in enumerate(tracks,1):
        cmd.extend(["-i",str(path)])
        filters.append(f"[{i}:a]adelay={round(start*1000/fps)}:all=1[a{i}]")
    filters.append("".join(f"[a{i}]" for i in range(1,len(tracks)+1))+f"amix=inputs={len(tracks)}:normalize=0,apad[audio]")
    output=root/"animation_dialogue.mp4"
    seal=root/"dialogue_video_seal.json"
    request={"video":digest(video),"tracks":[{"sha256":digest(p),"start":s} for p,s in tracks],"fps":fps}
    if output.exists():
        if not seal.exists() or json.loads(seal.read_text(encoding="utf-8"))!={"request":request,"sha256":digest(output)}:
            raise RuntimeError("Unverified existing audiovisual export")
    else:
        partial=root/"animation_dialogue.partial.mp4"
        cmd.extend(["-filter_complex",";".join(filters),"-map","0:v:0","-map","[audio]","-c:v","copy","-c:a","aac","-shortest",str(partial)])
        subprocess.run(cmd,check=True)
        os.link(partial,output)
        partial.unlink()
        with seal.open("x",encoding="utf-8") as f:json.dump({"request":request,"sha256":digest(output)},f)
    return {"video":str(output),"lip_sync":"not_validated","dialogues":len(tracks)}
