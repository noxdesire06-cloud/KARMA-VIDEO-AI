"""Offline story-to-drawing prompt compiler using a local llama-cli executable."""
import json,subprocess
from pathlib import Path

def compile_story(story,exe,model,seconds=5,fps=24):
    if not story.strip() or fps not in (24,30) or not 1<=seconds<=180:
        raise ValueError("Invalid story or duration")
    exe,model=Path(exe),Path(model)
    if not exe.is_file() or not model.is_file():raise FileNotFoundError("Local narrative engine required")
    # Small chunks limit context and RAM; each chunk must carry the same character bible.
    def ask(prompt):
        result=subprocess.run([str(exe.resolve()),"-m",str(model.resolve()),"--single-turn","-c","2048","-n","900","-p",prompt],capture_output=True,encoding="utf-8",errors="replace",check=True)
        decoder=json.JSONDecoder()
        for i,c in enumerate(result.stdout):
            if c=="{":
                try:
                    value,_=decoder.raw_decode(result.stdout[i:])
                    if isinstance(value,dict):return value
                except ValueError:pass
        raise ValueError("No valid narrative JSON")
    bible=ask("Return only JSON with character, setting, outline, style and continuity strings. Character: immutable facial features, hair, anatomy, costume and colors. Setting: fixed spatial landmarks and lighting. Outline: ordered physical actions. Style: detailed coherent graphic novel linework, shading and palette, respecting the requested style. Continuity: fixed proportions and props. Story: "+story)
    if not all(isinstance(bible.get(k),str) and bible[k].strip() for k in ("character","setting","outline","style","continuity")):raise ValueError("Invalid character bible")
    frames=[]; total=seconds*fps
    while len(frames)<total:
        count=min(6,total-len(frames))
        context=json.dumps(bible,ensure_ascii=False)
        prev=frames[-1] if frames else "opening pose"
        data=ask(f"Return only JSON object with frames array of exactly {count} distinct short English visual prompts. Each describes a successive tiny physical change: joint position, gaze, expression, weight transfer and action phase as appropriate. Maintain facial identity, costume, spatial landmarks, lighting and linework. No camera movement alone. Avoid abrupt viewpoint changes unless the story explicitly cuts. Frames {len(frames)} to {len(frames)+count-1} of {total}, {fps} fps. Canonical story: {context}. Previous drawing: {prev}")
        batch=data.get("frames")
        if not isinstance(batch,list) or len(batch)!=count or any(not isinstance(p,str) or not p.strip() for p in batch):raise ValueError("Invalid drawing batch")
        batch=[", ".join([bible["character"],bible["setting"],bible["style"],bible["continuity"],p]) for p in batch]
        if len(set(frames+batch))!=len(frames)+len(batch):raise ValueError("Duplicate drawing prompts")
        frames.extend(batch)
    dialogue=ask("Return only JSON with a dialogues array. Each entry has integer start_frame and French text. Use short spoken lines fitting "+str(seconds)+" seconds; silence is allowed. Story: "+story)
    lines=dialogue.get("dialogues")
    if not isinstance(lines,list):raise ValueError("Invalid dialogues")
    for line in lines:
        if not isinstance(line,dict) or type(line.get("start_frame")) is not int or not 0<=line["start_frame"]<total or not isinstance(line.get("text"),str) or not line["text"].strip():raise ValueError("Invalid dialogue entry")
    return {"fps":fps,"frames":frames,"bible":bible,"dialogues":sorted(lines,key=lambda x:x["start_frame"])}
