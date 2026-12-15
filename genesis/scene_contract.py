import json
import re
import sys
from pathlib import Path

def parse_plan(raw):
    decoder = json.JSONDecoder()
    for match in re.finditer(r"\{", raw):
        try:
            plan, _ = decoder.raw_decode(raw[match.start():])
        except ValueError:
            continue
        if not isinstance(plan, dict):
            continue
        scenes = plan.get("scenes")
        character = plan.get("character")
        if not isinstance(character, str) or not character.strip():
            continue
        if not isinstance(scenes, list) or not 2 <= len(scenes) <= 12:
            continue
        if all(isinstance(s, dict) and all(isinstance(s.get(k), str) and s[k].strip() for k in ("visual", "dialogue", "action")) for s in scenes):
            return [{"id": i+1, "prompt": character + ", " + s["visual"], "dialogue": s["dialogue"], "action": s["action"]} for i,s in enumerate(scenes)]
    raise ValueError("No valid structured scene plan; generation must be retried")

if __name__ == "__main__":
    result = parse_plan(Path(sys.argv[1]).read_text(encoding="utf-8"))
    with open(sys.argv[2], "x", encoding="utf-8") as f:
        json.dump(result, f, ensure_ascii=False, indent=2)
