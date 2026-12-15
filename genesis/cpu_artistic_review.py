"""Measure drawing changes; never equate pixel metrics with identity or artistic quality."""
from pathlib import Path
from PIL import Image,ImageChops,ImageStat
import json,hashlib

def inspect_sequence(directory):
    paths=sorted(p for p in Path(directory).glob("frame_*.png") if p.stem[6:].isdigit())
    if len(paths)<2:raise ValueError("At least two real drawings required")
    report=[];seen=set();previous=None;size=None
    for p in paths:
        with Image.open(p) as im:rgb=im.convert("RGB")
        if size is None:size=rgb.size
        if rgb.size!=size:raise ValueError("Inconsistent resolution")
        h=hashlib.sha256(rgb.tobytes()).hexdigest()
        if h in seen:raise ValueError("Duplicate drawing")
        seen.add(h)
        if max(ImageStat.Stat(rgb).stddev)<5:raise ValueError("Flat drawing")
        delta=None if previous is None else sum(ImageStat.Stat(ImageChops.difference(previous,rgb)).mean)/3/255
        report.append({"file":p.name,"pixel_sha256":h,"mean_pixel_change":delta,"review_required":True})
        previous=rgb
    return {"distinct_drawings":len(seen),"resolution":list(size),"frames":report,"identity":"unverified","motion":"unverified","artistic_quality":"manual_review_required"}

if __name__=="__main__":
    import sys
    print(json.dumps(inspect_sequence(sys.argv[1]),indent=2))
