#!/usr/bin/env python3
"""Compare actual render measurements; no inference or quality simulation."""
import argparse
import json
import math
from pathlib import Path

def load(path):
    d = json.loads(Path(path).read_text())
    for k in ("seconds", "peak_rss_mib", "frames", "width", "height", "fps"):
        v = d[k]
        if isinstance(v, bool) or not isinstance(v, (int,float)) or not math.isfinite(v) or v <= 0:
            raise ValueError(f"{path}: invalid {k}")
    for k in ("device", "input_sha256", "prompt", "seed"):
        if k not in d:
            raise ValueError(f"{path}: missing {k}")
    return d

def compare(a,b):
    keys = ("device","input_sha256","prompt","seed","frames","width","height","fps")
    mismatches = [k for k in keys if a[k] != b[k]]
    if mismatches:
        raise ValueError("Non-comparable runs: " + ", ".join(mismatches))
    return {"speedup": a["seconds"]/b["seconds"],
            "rss_ratio": b["peak_rss_mib"]/a["peak_rss_mib"],
            "baseline_seconds": a["seconds"], "candidate_seconds": b["seconds"],
            "quality_verified": False,
            "note": "Timing only; visual motion and identity require independent review."}

if __name__ == "__main__":
    p=argparse.ArgumentParser(description=__doc__)
    p.add_argument("baseline")
    p.add_argument("candidate")
    args=p.parse_args()
    print(json.dumps(compare(load(args.baseline),load(args.candidate)),indent=2))
