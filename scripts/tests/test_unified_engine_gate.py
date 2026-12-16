import json
import math
import sys
import unittest

MATCH = ("model_sha256", "input_sha256", "seed", "width", "height", "frames", "steps", "sampler", "fps")

def compare(cpu, gpu):
    for key in MATCH:
        if key not in cpu or key not in gpu or cpu[key] != gpu[key]:
            raise ValueError("Unmatched benchmark parameter: " + key)
    for run in (cpu, gpu):
        if run.get("exit_code") != 0 or run.get("decoded_frames") != run["frames"]:
            raise ValueError("Incomplete inference")
        if run.get("visual_review") != "pass":
            raise ValueError("Visual quality not validated")
        for key in ("seconds", "peak_rss_bytes"):
            if not isinstance(run.get(key), (int, float)) or not math.isfinite(run[key]) or run[key] <= 0:
                raise ValueError("Invalid measurement: " + key)
    return {"speedup": cpu["seconds"] / gpu["seconds"],
            "gpu_peak_rss_bytes": gpu["peak_rss_bytes"],
            "cpu_peak_rss_bytes": cpu["peak_rss_bytes"]}

class GateTest(unittest.TestCase):
    def setUp(self):
        self.cpu = dict(model_sha256="a", input_sha256="b", seed=42, width=256, height=448,
                        frames=17, steps=4, sampler="euler", fps=16, exit_code=0,
                        decoded_frames=17, visual_review="pass", seconds=120, peak_rss_bytes=3000000000)
        self.gpu = dict(self.cpu, seconds=60)
    def test_speedup(self):
        self.assertEqual(compare(self.cpu, self.gpu)["speedup"], 2)
    def test_reject_different_seed(self):
        with self.assertRaises(ValueError):
            compare(self.cpu, dict(self.gpu, seed=43))
    def test_reject_failed_render(self):
        with self.assertRaises(ValueError):
            compare(self.cpu, dict(self.gpu, decoded_frames=1))
    def test_reject_unreviewed(self):
        with self.assertRaises(ValueError):
            compare(self.cpu, dict(self.gpu, visual_review="pending"))

if __name__ == "__main__":
    if len(sys.argv) == 3:
        with open(sys.argv[1]) as a, open(sys.argv[2]) as b:
            print(json.dumps(compare(json.load(a), json.load(b)), indent=2))
    else:
        unittest.main()
