"""Single-entry offline production pipeline. Not a validated artistic release."""
import argparse,json
from pathlib import Path
from cpu_story import compile_story
from cpu_sequence import produce
from cpu_boards import boards
from cpu_dialogue import dialogue

def create(story,root,config,reference=None,seconds=5,fps=24):
    root=Path(root)
    root.mkdir(parents=True,exist_ok=False)
    plan=compile_story(story,config["llama"],config["language_model"],seconds,fps)
    result=produce(plan,root,config["diffusion"],config["image_model"],config["ffmpeg"],reference)
    result["boards"]=[str(p) for p in boards(root)]
    result["artistic_validation"]="pending"
    if plan["dialogues"]:
        result["audio"]=dialogue(plan["dialogues"],root,config["piper"],config["voice"],config["ffmpeg"],result["video"],fps,len(plan["frames"]))
        result["audio_validation"]="technical_only"
    else:
        result["audio_validation"]="intentional_silence"
    with (root/"result.json").open("x",encoding="utf-8") as f:json.dump(result,f,ensure_ascii=False,indent=2)
    return result

if __name__=="__main__":
    p=argparse.ArgumentParser()
    p.add_argument("--story",required=True)
    p.add_argument("--output",required=True)
    p.add_argument("--config",required=True)
    p.add_argument("--reference")
    p.add_argument("--seconds",type=int,default=5)
    p.add_argument("--fps",type=int,choices=[24,30],default=24)
    a=p.parse_args()
    config=json.loads(Path(a.config).read_text(encoding="utf-8"))
    print(json.dumps(create(a.story,a.output,config,a.reference,a.seconds,a.fps),ensure_ascii=False))
