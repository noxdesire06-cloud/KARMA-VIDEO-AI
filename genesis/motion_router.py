"""Conservative routing to existing V50 rig. Unsupported actions stay explicit."""
import re
import unicodedata

def route(action):
    s="".join(c for c in unicodedata.normalize("NFD",action.lower()) if unicodedata.category(c)!="Mn")
    patterns={"chute":r"\b(tomb\w*|chut\w*|fall\w*)\b","saut":r"\b(saut\w*|jump\w*)\b","salut":r"\b(salu\w*|wave\w*)\b","marche":r"\b(march\w*|walk\w*)\b","danse":r"\b(dans(?:e|er|ant|ent)|danc\w*)\b"}
    matches=[name for name,pattern in patterns.items() if re.search(pattern,s)]
    if len(matches)==1:
        return {"action":action,"rig_motion":matches[0],"status":"supported"}
    return {"action":action,"rig_motion":None,"status":"requires_choreography"}

if __name__=="__main__":
    import json,sys
    from pathlib import Path
    scenes=json.loads(Path(sys.argv[1]).read_text())
    result=[{"id":s["id"],**route(s["action"])} for s in scenes]
    with open(sys.argv[2],"x") as f: json.dump(result,f,ensure_ascii=False,indent=2)
